package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.common.LegalConsts;
import com.aiclm.dto.LegalDtos.BaselineCompareVO;
import com.aiclm.dto.LegalDtos.CitationVO;
import com.aiclm.dto.LegalDtos.OfficialTemplateVO;
import com.aiclm.dto.LegalDtos.ProvisionVO;
import com.aiclm.dto.LegalDtos.SourceVO;
import com.aiclm.service.BaselineCompareService;
import com.aiclm.service.LegalSourceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 法律依据知识库
 *
 * 数据全部来自官方免费资源，接口不承担权威性判断，只负责按库内元数据如实呈现：
 * - 国家法律法规数据库 flk.npc.gov.cn：宪法、法律、行政法规、地方性法规、司法解释及效力状态
 * - 最高人民法院官网/公报：司法解释原文、答记者问与起草组解读
 * - 国务院政策文件库 gov.cn：行政法规、部门规章的权威版本
 * - 市场监管总局全国合同示范文本库 htsfwb.samr.gov.cn：合同示范文本与比对基准
 */
@RestController
@RequestMapping("/api/legal")
@RequiredArgsConstructor
public class LegalController {

    private final LegalSourceService legalSourceService;
    private final BaselineCompareService baselineCompareService;

    // ---------- 来源目录 ----------

    /** 来源目录：按类型过滤，默认含全部效力状态，供管理员核对废止情况 */
    @PreAuthorize("hasAuthority('rule:read')")
    @GetMapping("/sources")
    public ApiResponse<List<SourceVO>> sources(@RequestParam(required = false) String sourceType,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) Boolean onlyValid) {
        return ApiResponse.ok(legalSourceService.listSources(sourceType, keyword, onlyValid));
    }

    @PreAuthorize("hasAuthority('rule:read')")
    @GetMapping("/sources/{id}")
    public ApiResponse<SourceVO> source(@PathVariable Long id) {
        return ApiResponse.ok(legalSourceService.getSource(id));
    }

    /** 某一来源下的条文清单 */
    @PreAuthorize("hasAuthority('rule:read')")
    @GetMapping("/sources/{id}/provisions")
    public ApiResponse<List<ProvisionVO>> provisionsOfSource(@PathVariable Long id) {
        return ApiResponse.ok(legalSourceService.provisionsOf(id));
    }

    // ---------- 条文检索与引用 ----------

    /** 条文检索：支持主题、来源、关键词组合，用于规则编辑时挑选依据 */
    @PreAuthorize("hasAuthority('rule:read')")
    @GetMapping("/provisions")
    public ApiResponse<List<ProvisionVO>> provisions(@RequestParam(required = false) String topic,
                                                     @RequestParam(required = false) Long sourceId,
                                                     @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(legalSourceService.searchProvisions(topic, sourceId, keyword));
    }

    /**
     * 正式引用：返回完整出处与核对提示
     * 提示文案随引用返回，前端不得省略展示
     */
    @PreAuthorize("hasAuthority('rule:read')")
    @GetMapping("/provisions/{id}/citation")
    public ApiResponse<CitationVO> citation(@PathVariable Long id) {
        return ApiResponse.ok(legalSourceService.cite(id));
    }

    /** 依据主题字典，供前端筛选器与规则表单下拉使用 */
    @PreAuthorize("hasAuthority('rule:read')")
    @GetMapping("/topics")
    public ApiResponse<List<Map<String, String>>> topics() {
        List<Map<String, String>> list = List.of(
                topicItem(LegalConsts.TOPIC_INTERPRETATION),
                topicItem(LegalConsts.TOPIC_FORM_CLAUSE),
                topicItem(LegalConsts.TOPIC_DAMAGES),
                topicItem(LegalConsts.TOPIC_VALIDITY),
                topicItem(LegalConsts.TOPIC_PARITY),
                topicItem(LegalConsts.TOPIC_SIGNATURE),
                topicItem(LegalConsts.TOPIC_PERFORMANCE),
                topicItem(LegalConsts.TOPIC_FORCE_MAJEURE));
        return ApiResponse.ok(list);
    }

    /** 来源类型字典 */
    @PreAuthorize("hasAuthority('rule:read')")
    @GetMapping("/source-types")
    public ApiResponse<List<Map<String, String>>> sourceTypes() {
        return ApiResponse.ok(List.of(
                typeItem(LegalConsts.TYPE_CONSTITUTION),
                typeItem(LegalConsts.TYPE_LAW),
                typeItem(LegalConsts.TYPE_ADMIN_REGULATION),
                typeItem(LegalConsts.TYPE_LOCAL_REGULATION),
                typeItem(LegalConsts.TYPE_JUDICIAL_INTERPRETATION),
                typeItem(LegalConsts.TYPE_DEPARTMENT_RULE),
                typeItem(LegalConsts.TYPE_POLICY_DOC),
                typeItem(LegalConsts.TYPE_TEMPLATE_LIB)));
    }

    // ---------- 全国合同示范文本库 ----------

    @PreAuthorize("hasAuthority('template:read')")
    @GetMapping("/official-templates")
    public ApiResponse<List<OfficialTemplateVO>> officialTemplates(@RequestParam(required = false) String category,
                                                                   @RequestParam(required = false) String keyword,
                                                                   @RequestParam(required = false) Boolean includeAbolished) {
        return ApiResponse.ok(legalSourceService.listOfficialTemplates(category, keyword, includeAbolished));
    }

    @PreAuthorize("hasAuthority('template:read')")
    @GetMapping("/official-templates/{id}")
    public ApiResponse<OfficialTemplateVO> officialTemplate(@PathVariable Long id) {
        return ApiResponse.ok(legalSourceService.getOfficialTemplate(id));
    }

    /** 行业专用文本：附带获取部门，提示到对应部委获取最新版本 */
    @PreAuthorize("hasAuthority('template:read')")
    @GetMapping("/official-templates/industry")
    public ApiResponse<List<OfficialTemplateVO>> industryTemplates() {
        return ApiResponse.ok(legalSourceService.industryTemplates());
    }

    /** 全库固定提示：前端页脚统一展示，说明资料性质与权威来源 */
    @PreAuthorize("hasAuthority('rule:read')")
    @GetMapping("/notices")
    public ApiResponse<Map<String, String>> notices() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("standardText", LegalConsts.NOTICE_NPC_STANDARD_TEXT);
        map.put("spcVerify", LegalConsts.NOTICE_SPC_VERIFY);
        map.put("govVerify", LegalConsts.NOTICE_GOV_VERIFY);
        map.put("templateNature", LegalConsts.NOTICE_TEMPLATE_NATURE);
        map.put("baselineBasis", LegalConsts.NOTICE_BASELINE_BASIS);
        map.put("industryOnly", LegalConsts.NOTICE_INDUSTRY_ONLY);
        return ApiResponse.ok(map);
    }

    // ---------- 示范文本比对 ----------

    /** 执行比对并保存结果：重复执行覆盖同一版本的旧结果 */
    @PreAuthorize("hasAuthority('review:trigger')")
    @PostMapping("/contracts/{contractId}/baseline-compare")
    public ApiResponse<BaselineCompareVO> compare(@PathVariable Long contractId,
                                                  @RequestParam(required = false) Integer versionNo) {
        return ApiResponse.ok(baselineCompareService.compare(contractId, versionNo));
    }

    /** 读取已保存的比对结果，不触发计算 */
    @PreAuthorize("hasAuthority('contract:read')")
    @GetMapping("/contracts/{contractId}/baseline-compare")
    public ApiResponse<BaselineCompareVO> compareResult(@PathVariable Long contractId,
                                                        @RequestParam(required = false) Integer versionNo) {
        return ApiResponse.ok(baselineCompareService.result(contractId, versionNo));
    }

    private Map<String, String> topicItem(String code) {
        Map<String, String> item = new LinkedHashMap<>();
        item.put("code", code);
        item.put("label", LegalConsts.topicLabel(code));
        return item;
    }

    private Map<String, String> typeItem(String code) {
        Map<String, String> item = new LinkedHashMap<>();
        item.put("code", code);
        item.put("label", LegalConsts.typeLabel(code));
        return item;
    }
}
