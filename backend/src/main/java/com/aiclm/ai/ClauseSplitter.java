package com.aiclm.ai;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 文本处理层：按“第 X 条”编号与段落语义边界切分条款单元
 * 条款单元以“条”为粒度，款、项保留在单元文本内，保证切分结果条款数与原文一致、序号无错位
 */
@Component
public class ClauseSplitter {

    private static final Pattern ARTICLE = Pattern.compile(
            "(?m)^\\h*(第\\h*[一二三四五六七八九十百零〇0-9０-９]+\\h*条)");

    private final ClauseClassifier classifier;

    public ClauseSplitter(ClauseClassifier classifier) {
        this.classifier = classifier;
    }

    public List<ClauseUnit> split(String content) {
        String text = content == null ? "" : content;
        List<int[]> ranges = new ArrayList<>();
        List<String> numbers = new ArrayList<>();

        Matcher matcher = ARTICLE.matcher(text);
        List<Integer> starts = new ArrayList<>();
        List<String> articleNos = new ArrayList<>();
        while (matcher.find()) {
            starts.add(matcher.start());
            articleNos.add(matcher.group(1));
        }

        if (!starts.isEmpty()) {
            if (starts.get(0) > 0 && !text.substring(0, starts.get(0)).isBlank()) {
                ranges.add(new int[]{0, starts.get(0)});
                numbers.add(ClauseUnit.HEAD);
            }
            for (int i = 0; i < starts.size(); i++) {
                int start = starts.get(i);
                int end = (i + 1 < starts.size()) ? starts.get(i + 1) : text.length();
                ranges.add(new int[]{start, end});
                numbers.add(articleNos.get(i));
            }
        } else {
            // 无条款编号时按段落语义边界切分
            int index = 0;
            int seq = 1;
            for (String paragraph : text.split("\\R\\s*\\R")) {
                if (paragraph.isBlank()) {
                    continue;
                }
                int start = text.indexOf(paragraph, index);
                if (start < 0) {
                    start = index;
                }
                int end = Math.min(text.length(), start + paragraph.length());
                ranges.add(new int[]{start, end});
                numbers.add("段落" + seq++);
                index = end;
            }
        }

        List<ClauseUnit> units = new ArrayList<>();
        for (int i = 0; i < ranges.size(); i++) {
            int[] range = ranges.get(i);
            while (range[0] < range[1] && Character.isWhitespace(text.charAt(range[0]))) range[0]++;
            while (range[1] > range[0] && Character.isWhitespace(text.charAt(range[1] - 1))) range[1]--;
            String clauseText = text.substring(range[0], range[1]);
            if (clauseText.isEmpty()) {
                continue;
            }
            String clauseNo = numbers.get(i);
            units.add(new ClauseUnit(units.size() + 1, clauseNo, clauseText, range[0], range[1],
                    classifier.classify(clauseNo, clauseText)));
        }
        return units;
    }
}
