package com.aiclm.service;

import com.aiclm.common.BizException;
import com.aiclm.common.DateUtils;
import com.aiclm.common.LegalConsts;
import com.aiclm.dto.LegalDtos.CitationVO;
import com.aiclm.dto.LegalDtos.OfficialTemplateVO;
import com.aiclm.dto.LegalDtos.ProvisionVO;
import com.aiclm.dto.LegalDtos.SourceVO;
import com.aiclm.entity.LegalProvision;
import com.aiclm.entity.LegalSource;
import com.aiclm.entity.OfficialTemplate;
import com.aiclm.mapper.LegalProvisionMapper;
import com.aiclm.mapper.LegalSourceMapper;
import com.aiclm.mapper.OfficialTemplateMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 法律依据知识库：官方来源目录、条文检索、正式引用与全国合同示范文本库
 * 来源均为官方免费资源：国家法律法规数据库、最高人民法院官网/公报、
 * 国务院政策文件库、市场监管总局全国合同示范文本库
 */
@Service
@RequiredArgsConstructor
public class LegalSourceService {

    private final LegalSourceMapper sourceMapper;
    private final LegalProvisionMapper provisionMapper;
    private final OfficialTemplateMapper templateMapper;

    // ---------- 来源目录 ----------

    public List<SourceVO> listSources(String sourceType, String keyword, Boolean onlyValid) {
        QueryWrapper<LegalSource> wrapper = new QueryWrapper<>();
        if (sourceType != null && !sourceType.isBlank()) {
            wrapper.eq("source_type", sourceType);
        }
        if (Boolean.TRUE.equals(onlyValid)) {
            wrapper.in("validity", LegalConsts.VALID, LegalConsts.AMENDED);
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like("name", keyword).or().like("authority", keyword)
                    .or().like("doc_no", keyword).or().like("version_no", keyword));
        }
        wrapper.orderByAsc("sort_no", "id");
        List<LegalSource> sources = sourceMapper.selectList(wrapper);
        Map<Long, Long> counts = provisionCounts(sources.stream().map(LegalSource::getId).toList());
        return sources.stream().map(s -> toSourceVO(s, counts.getOrDefault(s.getId(), 0L).intValue())).toList();
    }

    public SourceVO getSource(Long id) {
        LegalSource source = sourceMapper.selectById(id);
        if (source == null) {
            throw BizException.notFound("法律依据来源不存在：" + id);
        }
        Map<Long, Long> counts = provisionCounts(List.of(id));
        return toSourceVO(source, counts.getOrDefault(id, 0L).intValue());
    }

    // ---------- 条文检索与引用 ----------

    /**
     * 条文检索：关键词命中条文正文、主旨与审查要点；主题与来源可组合过滤
     */
    public List<ProvisionVO> searchProvisions(String topic, Long sourceId, String keyword) {
        QueryWrapper<LegalProvision> wrapper = new QueryWrapper<>();
        if (topic != null && !topic.isBlank()) {
            wrapper.eq("topic", topic);
        }
        if (sourceId != null) {
            wrapper.eq("source_id", sourceId);
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like("content", keyword).or().like("title", keyword)
                    .or().like("keywords", keyword).or().like("article_no", keyword)
                    .or().like("business_note", keyword));
        }
        wrapper.orderByAsc("source_id", "sort_no");
        List<LegalProvision> provisions = provisionMapper.selectList(wrapper);
        return toProvisionVOs(provisions);
    }

    public List<ProvisionVO> provisionsOf(Long sourceId) {
        return searchProvisions(null, sourceId, null);
    }

    /**
     * 正式引用：返回完整出处与核对提示
     * 电子文本与标准文本不一致时以标准文本为准，该提示随引用一并返回，避免前端遗漏
     */
    public CitationVO cite(Long provisionId) {
        LegalProvision provision = provisionMapper.selectById(provisionId);
        if (provision == null) {
            throw BizException.notFound("条文不存在：" + provisionId);
        }
        LegalSource source = sourceMapper.selectById(provision.getSourceId());
        String sourceName = source == null ? "未知来源" : source.getName();
        String citation = buildCitation(source, provision);
        List<String> notices = new ArrayList<>();
        notices.add(LegalConsts.noticeOf(source == null ? null : source.getSourceType()));
        if (source != null && source.getCaveat() != null && !source.getCaveat().isBlank()) {
            notices.add(source.getCaveat());
        }
        if (source != null && !LegalConsts.VALID.equals(source.getValidity())) {
            notices.add("该来源当前效力状态为「" + LegalConsts.validityLabel(source.getValidity())
                    + "」，引用前请确认是否已被替代或废止。");
        }
        return new CitationVO(citation, provision.getArticleNo(), sourceName,
                source == null ? null : LegalConsts.typeLabel(source.getSourceType()),
                source == null ? null : source.getOfficialUrl(),
                DateUtils.format(source == null ? null : source.getPublishDate()),
                DateUtils.format(source == null ? null : source.getEffectiveDate()),
                source == null ? null : source.getValidity(),
                LegalConsts.validityLabel(source == null ? null : source.getValidity()),
                provision.getContent(), notices);
    }

    /**
     * 批量引用：审查报告与风险项依据展示使用，一文一条，避免逐条查询
     */
    public Map<Long, String> citationsOf(Collection<Long> provisionIds) {
        if (provisionIds == null || provisionIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, LegalProvision> provisions = provisionMapper.selectBatchIds(provisionIds).stream()
                .collect(Collectors.toMap(LegalProvision::getId, p -> p, (a, b) -> a, LinkedHashMap::new));
        Map<Long, LegalSource> sources = sourceMapper.selectBatchIds(
                        provisions.values().stream().map(LegalProvision::getSourceId).distinct().toList())
                .stream().collect(Collectors.toMap(LegalSource::getId, s -> s, (a, b) -> a));
        Map<Long, String> result = new LinkedHashMap<>();
        provisions.forEach((id, provision) ->
                result.put(id, buildCitation(sources.get(provision.getSourceId()), provision)));
        return result;
    }

    /**
     * 按主题取依据：规则库仅记录主题时，据此给出该主题下的首条依据，用于报告兜底展示
     */
    public List<ProvisionVO> byTopic(String topic, int limit) {
        QueryWrapper<LegalProvision> wrapper = new QueryWrapper<LegalProvision>().eq("topic", topic)
                .orderByAsc("source_id", "sort_no")
                .last("limit " + Math.max(1, limit));
        return toProvisionVOs(provisionMapper.selectList(wrapper));
    }

    // ---------- 全国合同示范文本库 ----------

    public List<OfficialTemplateVO> listOfficialTemplates(String category, String keyword,
                                                          Boolean includeAbolished) {
        QueryWrapper<OfficialTemplate> wrapper = new QueryWrapper<>();
        if (category != null && !category.isBlank()) {
            wrapper.eq("category", category);
        }
        if (!Boolean.TRUE.equals(includeAbolished)) {
            wrapper.ne("validity", LegalConsts.ABOLISHED);
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like("name", keyword).or().like("gf_no", keyword)
                    .or().like("authority", keyword));
        }
        wrapper.orderByAsc("sort_no", "id");
        return templateMapper.selectList(wrapper).stream().map(this::toTemplateVO).toList();
    }

    public OfficialTemplateVO getOfficialTemplate(Long id) {
        OfficialTemplate template = templateMapper.selectById(id);
        if (template == null) {
            throw BizException.notFound("示范文本不存在：" + id);
        }
        return toTemplateVO(template);
    }

    /** 按模板分类匹配示范文本条目，用于模板库与合同比对确定基准 */
    public OfficialTemplate matchBaseline(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        String target = switch (category) {
            case "PURCHASE", "SALES" -> "SALES";
            case "SERVICE" -> "SERVICE";
            case "LEASE" -> "LEASE";
            case "CONFIDENTIAL" -> "COMMISSION";
            case "LABOR" -> "COMMISSION";
            default -> category;
        };
        return templateMapper.selectOne(new QueryWrapper<OfficialTemplate>()
                .eq("category", target)
                .ne("validity", LegalConsts.ABOLISHED)
                .orderByAsc("sort_no", "id")
                .last("limit 1"));
    }

    /** 行业专用文本与获取部门清单 */
    public List<OfficialTemplateVO> industryTemplates() {
        return templateMapper.selectList(new QueryWrapper<OfficialTemplate>()
                        .eq("industry_only", 1).orderByAsc("sort_no", "id"))
                .stream().map(this::toTemplateVO).toList();
    }

    // ---------- 内部转换 ----------

    private String buildCitation(LegalSource source, LegalProvision provision) {
        if (source == null) {
            return provision.getArticleNo();
        }
        StringBuilder out = new StringBuilder();
        out.append(source.getName());
        if (provision.getArticleNo() != null && !provision.getArticleNo().isBlank()) {
            out.append(" ").append(provision.getArticleNo());
        }
        if (source.getDocNo() != null && !source.getDocNo().isBlank()) {
            out.append("（").append(source.getDocNo()).append("）");
        }
        return out.toString();
    }

    private Map<Long, Long> provisionCounts(List<Long> sourceIds) {
        if (sourceIds == null || sourceIds.isEmpty()) {
            return Map.of();
        }
        List<LegalProvision> provisions = provisionMapper.selectList(
                new QueryWrapper<LegalProvision>().select("source_id").in("source_id", sourceIds));
        return provisions.stream().collect(Collectors.groupingBy(LegalProvision::getSourceId, Collectors.counting()));
    }

    private SourceVO toSourceVO(LegalSource s, int provisionCount) {
        return new SourceVO(s.getId(), s.getCode(), s.getName(), s.getSourceType(),
                LegalConsts.typeLabel(s.getSourceType()), s.getAuthority(), s.getDocNo(), s.getVersionNo(),
                DateUtils.format(s.getPublishDate()), DateUtils.format(s.getEffectiveDate()),
                DateUtils.format(s.getAbolishDate()), s.getValidity(), LegalConsts.validityLabel(s.getValidity()),
                s.getOfficialUrl(), s.getMirrorUrl(), s.getIndustry(), s.getObtainDept(), s.getCaveat(),
                s.getRemark(), provisionCount);
    }

    private List<ProvisionVO> toProvisionVOs(List<LegalProvision> provisions) {
        if (provisions.isEmpty()) {
            return List.of();
        }
        Map<Long, LegalSource> sources = sourceMapper.selectBatchIds(
                        provisions.stream().map(LegalProvision::getSourceId).distinct().toList())
                .stream().collect(Collectors.toMap(LegalSource::getId, s -> s, (a, b) -> a));
        return provisions.stream().map(p -> {
            LegalSource source = sources.get(p.getSourceId());
            return new ProvisionVO(p.getId(), source == null ? null : source.getName(),
                    source == null ? null : source.getSourceType(),
                    source == null ? null : source.getOfficialUrl(),
                    p.getArticleNo(), p.getTitle(), p.getContent(), p.getTopic(),
                    LegalConsts.topicLabel(p.getTopic()), p.getBusinessNote(),
                    source == null ? null : source.getValidity(),
                    LegalConsts.validityLabel(source == null ? null : source.getValidity()),
                    buildCitation(source, p),
                    LegalConsts.noticeOf(source == null ? null : source.getSourceType()));
        }).toList();
    }

    private OfficialTemplateVO toTemplateVO(OfficialTemplate t) {
        return new OfficialTemplateVO(t.getId(), t.getName(), t.getCategory(),
                LegalConsts.categoryLabel(t.getCategory()),
                t.getGfNo(), t.getAuthority(), DateUtils.format(t.getPublishDate()),
                DateUtils.format(t.getEffectiveDate()), t.getVersionNo(), t.getValidity(),
                LegalConsts.validityLabel(t.getValidity()), t.getDocUrl(), t.getRiskNotice(),
                parseKeyClauses(t.getKeyClauses()), t.getEqualityNote(), t.getSealNote(),
                t.getIndustryOnly() != null && t.getIndustryOnly() == 1, t.getObtainDept(), t.getRemark());
    }

    private List<String> parseKeyClauses(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return com.aiclm.common.JsonUtils.fromJson(json,
                    new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {
                    });
        } catch (Exception e) {
            return List.of();
        }
    }
}
