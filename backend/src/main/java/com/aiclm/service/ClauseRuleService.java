package com.aiclm.service;

import com.aiclm.ai.RuleEngine;
import com.aiclm.common.AuditService;
import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.common.LegalConsts;
import com.aiclm.entity.ClauseRule;
import com.aiclm.entity.RuleNegativeSample;
import com.aiclm.mapper.ClauseRuleMapper;
import com.aiclm.mapper.RuleNegativeSampleMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/**
 * 条款风险规则库维护与负样本池查询
 */
@Service
@RequiredArgsConstructor
public class ClauseRuleService {

    private static final Set<String> RISK_LEVELS = Set.of(Consts.RISK_HIGH, Consts.RISK_MEDIUM, Consts.RISK_LOW);
    private static final Set<String> MATCH_MODES = Set.of(Consts.MATCH_RULE, Consts.MATCH_SEMANTIC);

    /** 依据主题白名单，避免规则库出现无法聚合的散乱主题 */
    private static final Set<String> TOPICS = Set.of(
            LegalConsts.TOPIC_INTERPRETATION, LegalConsts.TOPIC_FORM_CLAUSE, LegalConsts.TOPIC_DAMAGES,
            LegalConsts.TOPIC_VALIDITY, LegalConsts.TOPIC_PARITY, LegalConsts.TOPIC_SIGNATURE,
            LegalConsts.TOPIC_PERFORMANCE, LegalConsts.TOPIC_FORCE_MAJEURE);

    /** 官方来源站点白名单 */
    private static final List<String> OFFICIAL_HOSTS = List.of(
            "https://flk.npc.gov.cn", "https://www.court.gov.cn", "https://www.gov.cn",
            "https://htsfwb.samr.gov.cn", "https://www.samr.gov.cn");

    private final ClauseRuleMapper ruleMapper;
    private final RuleNegativeSampleMapper sampleMapper;
    private final RuleEngine ruleEngine;
    private final AuditService auditService;

    public List<ClauseRule> list(String clauseType, Integer enabled) {
        QueryWrapper<ClauseRule> wrapper = new QueryWrapper<>();
        if (clauseType != null && !clauseType.isBlank()) {
            wrapper.eq("clause_type", clauseType);
        }
        if (enabled != null) {
            wrapper.eq("enabled", enabled);
        }
        wrapper.orderByAsc("id");
        return ruleMapper.selectList(wrapper);
    }

    public ClauseRule create(ClauseRule rule) {
        validate(rule);
        rule.setId(null);
        if (rule.getEnabled() == null) {
            rule.setEnabled(1);
        }
        ruleMapper.insert(rule);
        auditService.record(Consts.AUDIT_EDIT, "clause_rule", rule.getId(), "新增风险规则：" + rule.getRuleName());
        return rule;
    }

    public ClauseRule update(Long id, ClauseRule rule) {
        ClauseRule existing = ruleMapper.selectById(id);
        if (existing == null) {
            throw BizException.notFound("规则不存在：" + id);
        }
        validate(rule);
        rule.setId(id);
        ruleMapper.updateById(rule);
        auditService.record(Consts.AUDIT_EDIT, "clause_rule", id, "修改风险规则：" + rule.getRuleName());
        return ruleMapper.selectById(id);
    }

    /** 负样本池：驳回理由与修改后的条款文本，供规则调整参考 */
    public List<RuleNegativeSample> negativeSamples(Long ruleId) {
        return sampleMapper.selectList(new QueryWrapper<RuleNegativeSample>()
                .eq("rule_id", ruleId).orderByDesc("id"));
    }

    private void validate(ClauseRule rule) {
        if (rule.getRuleName() == null || rule.getRuleName().isBlank()) {
            throw BizException.badRequest("规则名称不能为空");
        }
        if (rule.getClauseType() == null || rule.getClauseType().isBlank()) {
            throw BizException.badRequest("适用条款类型不能为空");
        }
        if (rule.getRiskLevel() == null || !RISK_LEVELS.contains(rule.getRiskLevel())) {
            throw BizException.badRequest("风险等级必须为 HIGH、MEDIUM 或 LOW");
        }
        if (rule.getRiskDesc() == null || rule.getRiskDesc().isBlank()) {
            throw BizException.badRequest("风险说明不能为空");
        }
        if (rule.getSuggestion() == null || rule.getSuggestion().isBlank()) {
            throw BizException.badRequest("建议表述不能为空");
        }
        String matchMode = rule.getMatchMode() == null ? Consts.MATCH_RULE : rule.getMatchMode();
        if (!MATCH_MODES.contains(matchMode)) {
            throw BizException.badRequest("匹配方式必须为 RULE 或 SEMANTIC");
        }
        rule.setMatchMode(matchMode);
        normalizeBasis(rule);
        try {
            ruleEngine.validateExpression(rule.getTriggerExpr());
        } catch (Exception e) {
            throw BizException.badRequest("触发条件表达式不合法：" + e.getMessage());
        }
    }

    /**
     * 法律依据规范化
     * 依据来源只允许指向官方站点：国家法律法规数据库、最高人民法院、国务院政策文件库、
     * 全国合同示范文本库。允许为空（规则可先上线后补依据），但一旦填写就必须可追溯。
     */
    private void normalizeBasis(ClauseRule rule) {
        if (rule.getLegalBasis() != null) {
            String basis = rule.getLegalBasis().trim();
            rule.setLegalBasis(basis.isEmpty() ? null : basis);
        }
        if (rule.getBasisTopic() != null) {
            String topic = rule.getBasisTopic().trim();
            if (topic.isEmpty() || "-".equals(topic)) {
                rule.setBasisTopic(null);
            } else if (!LegalConsts.topicLabel(topic).equals(topic) && !TOPICS.contains(topic)) {
                throw BizException.badRequest("依据主题不合法：" + topic);
            } else {
                rule.setBasisTopic(topic);
            }
        }
        if (rule.getSourceUrl() != null) {
            String url = rule.getSourceUrl().trim();
            if (url.isEmpty()) {
                rule.setSourceUrl(null);
            } else if (!OFFICIAL_HOSTS.stream().anyMatch(url::startsWith)) {
                throw BizException.badRequest("依据来源链接必须指向官方站点（flk.npc.gov.cn、court.gov.cn、"
                        + "gov.cn、htsfwb.samr.gov.cn）：" + url);
            } else {
                rule.setSourceUrl(url);
            }
        }
    }
}
