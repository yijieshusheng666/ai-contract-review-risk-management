package com.aiclm.ai;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.Resource;
import java.util.Locale;
import java.util.Set;

/**
 * 合同文档文本抽取
 *
 * 会话式分析的第一步是把文件变成可审查的文本：
 * - PDF 走 PDFBox 抽取文本层
 * - DOCX / DOC 走 POI 提取段落
 * - TXT / MD 直接按 UTF-8 读取
 * - 图片不在此处处理：OCR 属于可插拔能力，未配置时必须如实告知，不能假装识别
 *
 * 抽取结果的准确性直接决定后续规则比对是否可信，因此所有降级都返回说明而非静默成功。
 */
@Component
public class DocumentExtractor {

    private static final Logger log = LoggerFactory.getLogger(DocumentExtractor.class);

    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_UNSUPPORTED = "UNSUPPORTED";

    /** 可抽取文本的扩展名 */
    private static final Set<String> TEXT_EXTENSIONS = Set.of("txt", "md", "markdown");
    private static final Set<String> PDF_EXTENSIONS = Set.of("pdf");
    private static final Set<String> DOCX_EXTENSIONS = Set.of("docx");
    private static final Set<String> DOC_EXTENSIONS = Set.of("doc");
    /** 图片扩展名，仅用于给出明确的 OCR 提示 */
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "bmp", "gif", "webp", "tif", "tiff");

    /** 单个文件允许抽取的最大字符数，防止超长正文拖垮规则引擎与模型调用 */
    private static final int MAX_CHARS = 200_000;

    public record ExtractResult(String status, String text, String note, int charCount) {
    }

    /**
     * 按扩展名路由抽取
     *
     * @param path 已落盘的文件
     * @param ext  小写扩展名
     */
    public ExtractResult extract(Resource path, String ext) {
        String extension = ext == null ? "" : ext.toLowerCase(Locale.ROOT);
        try {
            if (TEXT_EXTENSIONS.contains(extension)) {
                return plainText(path);
            }
            if (PDF_EXTENSIONS.contains(extension)) {
                return pdf(path);
            }
            if (DOCX_EXTENSIONS.contains(extension)) {
                return docx(path);
            }
            if (DOC_EXTENSIONS.contains(extension)) {
                return doc(path);
            }
            if (IMAGE_EXTENSIONS.contains(extension)) {
                return new ExtractResult(STATUS_UNSUPPORTED, null,
                        "当前未配置 OCR 服务，无法从图片中识别文字。请上传 PDF、DOCX、DOC 或 TXT 文本文件；"
                                + "或先使用系统自带的文字识别工具转成文本后再上传。", 0);
            }
            return new ExtractResult(STATUS_UNSUPPORTED, null,
                    "不支持的文件类型：" + (extension.isEmpty() ? "未知" : extension)
                            + "。支持 PDF、DOCX、DOC、TXT、MD。", 0);
        } catch (Exception e) {
            log.warn("文档抽取失败：{}，原因：{}", path.getFilename(), e.getMessage());
            return new ExtractResult(STATUS_FAILED, null, "文件解析失败：" + describe(e), 0);
        }
    }

    // ---------- 各格式实现 ----------

    private ExtractResult plainText(Resource path) throws Exception {
        String text = path.getContentAsString(StandardCharsets.UTF_8);
        return success(text, "按 UTF-8 文本读取");
    }

    private ExtractResult pdf(Resource path) throws Exception {
        try (PDDocument document = Loader.loadPDF(path.getContentAsByteArray())) {
            if (document.isEncrypted()) {
                return new ExtractResult(STATUS_FAILED, null,
                        "该 PDF 已加密，无法抽取文本。请提供未加密版本，或先另存为可复制的 PDF。", 0);
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String text = stripper.getText(document);
            int pages = document.getNumberOfPages();
            if (text == null || text.isBlank()) {
                // 扫描件没有文本层，这是最常见的失败场景，必须明确提示
                return new ExtractResult(STATUS_FAILED, null,
                        "该 PDF 共 " + pages + " 页，但未抽取到文本层，很可能是扫描件或图片版 PDF。"
                                + "请提供可复制文字的版本，或先做 OCR 转换。", 0);
            }
            return success(text, "PDF 文本层抽取，共 " + pages + " 页");
        }
    }

    private ExtractResult docx(Resource path) throws Exception {
        try (InputStream in = path.getInputStream();
             XWPFDocument document = new XWPFDocument(in);
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            String text = extractor.getText();
            if (text == null || text.isBlank()) {
                return new ExtractResult(STATUS_FAILED, null, "DOCX 文档内容为空，或正文均为图片。", 0);
            }
            return success(text, "DOCX 段落抽取");
        }
    }

    private ExtractResult doc(Resource path) throws Exception {
        try (InputStream in = path.getInputStream();
             HWPFDocument document = new HWPFDocument(in);
             WordExtractor extractor = new WordExtractor(document)) {
            String text = extractor.getText();
            if (text == null || text.isBlank()) {
                return new ExtractResult(STATUS_FAILED, null, "DOC 文档内容为空。", 0);
            }
            return success(text, "DOC 段落抽取");
        }
    }

    // ---------- 内部工具 ----------

    private ExtractResult success(String rawText, String note) {
        String normalized = normalize(rawText);
        if (normalized.isBlank()) {
            return new ExtractResult(STATUS_FAILED, null, "抽取结果为空，请确认文件内容。", 0);
        }
        if (normalized.length() > MAX_CHARS) {
            String truncated = normalized.substring(0, MAX_CHARS);
            return new ExtractResult(STATUS_SUCCESS, truncated,
                    note + "；正文超过 " + MAX_CHARS + " 字，已截断，仅分析前部分内容。", truncated.length());
        }
        return new ExtractResult(STATUS_SUCCESS, normalized, note, normalized.length());
    }

    /**
     * 归一化空白：合并连续空行、去除行尾空白、统一换行符
     * 条款切分依赖换行与编号形态，脏空白会直接影响切分准确性
     */
    private String normalize(String text) {
        if (text == null) {
            return "";
        }
        String unified = text.replace("\r\n", "\n").replace("\r", "\n");
        String[] lines = unified.split("\n", -1);
        StringBuilder out = new StringBuilder(unified.length());
        int blankRun = 0;
        for (String line : lines) {
            String trimmed = line.strip();
            if (trimmed.isEmpty()) {
                blankRun++;
                if (blankRun <= 1) {
                    out.append('\n');
                }
                continue;
            }
            blankRun = 0;
            out.append(trimmed).append('\n');
        }
        return out.toString().strip();
    }

    /** 把异常转成用户能看懂的说明，避免把堆栈直接抛给前端 */
    private String describe(Exception e) {
        String message = e.getMessage();
        if (message == null || message.isBlank()) {
            return e.getClass().getSimpleName();
        }
        return message.length() > 200 ? message.substring(0, 200) : message;
    }
}
