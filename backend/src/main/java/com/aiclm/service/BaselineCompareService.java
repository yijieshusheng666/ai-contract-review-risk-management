package com.aiclm.service;

import com.aiclm.ai.ClauseSplitter;
import com.aiclm.ai.ClauseUnit;
import com.aiclm.ai.RuleEngine;
import com.aiclm.common.Consts;
import com.aiclm.common.LegalConsts;
import com.aiclm.dto.LegalDtos.BaselineCompareVO;
import com.aiclm.dto.LegalDtos.BaselineDiffVO;
import com.aiclm.entity.BaselineDiff;
import com.aiclm.entity.BaselineRule;
import com.aiclm.entity.Contract;
import com.aiclm.entity.ContractVersion;
import com.aiclm.entity.OfficialTemplate;
import com.aiclm.entity.Template;
import com.aiclm.mapper.BaselineDiffMapper;
import com.aiclm.mapper.BaselineRuleMapper;
import com.aiclm.mapper.ContractMapper;
import com.aiclm.mapper.ContractVersionMapper;
import com.aiclm.mapper.OfficialTemplateMapper;
import com.aiclm.mapper.TemplateMapper;
import com.aiclm.common.BizException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 合同与官方示范文本的比对
 *
 * 比对基准来自市场监管总局「全国合同示范文本库」（htsfwb.samr.gov.cn），
 * 合法性依据为《民法典》第四百七十条第二款；同时参照法释〔2023〕13号第九条，
 * 使用示范文本并不排除格式条款规则的适用。
 *
 * 基准规则由官方风险提示、签章规范、条款对等性与重点条款标注转化而来，
 * 复用 RuleEngine 的确定性表达式执行，保证比对结果可复核、可解释。
 */
@Service
@RequiredArgsConstructor
public class BaselineCompareService {

    private final ContractMapper contractMapper;
    private final ContractVersionMapper versionMapper;
    private final TemplateMapper templateMapper;
    private final BaselineRuleMapper baselineRuleMapper;
    private final BaselineDiffMapper diffMapper;
    private final OfficialTemplateMapper officialTemplateMapper;
    private final LegalSourceService legalSourceService;
    private final ClauseSplitter splitter;
    private final RuleEngine ruleEngine;
    private final DataScopeService dataScopeService;

    /**
     * 执行比对并按版本保存结果：同一版本重复比对时覆盖旧结果，避免历史结论堆积
     */
    @Transactional
    public BaselineCompareVO compare(Long contractId, Integer versionNo) {
        Contract contract = contractMapper.selectById(contractId);
        if (contract == null) {
            throw BizException.notFound("合同不存在：" + contractId);
        }
        dataScopeService.assertContractAccess(contract);
        int targetVersion = versionNo == null ? contract.getCurrentVersion() : versionNo;
        ContractVersion version = versionMapper.selectOne(new QueryWrapper<ContractVersion>()
                .eq("contract_id", contractId).eq("version_no", targetVersion));
        if (version == null) {
            throw BizException.notFound("合同版本不存在：" + targetVersion);
        }

        OfficialTemplate baseline = resolveBaseline(contract, version);
        List<ClauseUnit> units = splitter.split(version.getContent());
        // 通用基准规则（template_id 为空）对所有示范文本生效；
        // 针对特定示范文本的附加规则仅在基准命中该文本时参与比对
        QueryWrapper<BaselineRule> ruleWrapper = new QueryWrapper<BaselineRule>().eq("enabled", 1);
        if (baseline == null) {
            ruleWrapper.isNull("template_id");
        } else {
            Long baselineId = baseline.getId();
            ruleWrapper.and(w -> w.isNull("template_id").or().eq("template_id", baselineId));
        }
        ruleWrapper.orderByAsc("sort_no", "id");
        List<BaselineRule> rules = baselineRuleMapper.selectList(ruleWrapper);

        List<BaselineDiff> diffs = evaluate(rules, units, contract, version, baseline);

        diffMapper.delete(new QueryWrapper<BaselineDiff>()
                .eq("contract_id", contractId).eq("version_id", version.getId()));
        for (BaselineDiff diff : diffs) {
            diff.setContractId(contractId);
            diff.setVersionId(version.getId());
            diff.setOfficialTemplateId(baseline == null ? null : baseline.getId());
            diff.setBaselineName(baseline == null ? null : baseline.getName());
            diff.setGfNo(baseline == null ? null : baseline.getGfNo());
            diff.setBaselineUrl(baseline == null ? null : baseline.getDocUrl());
            diffMapper.insert(diff);
        }
        return toVO(contractId, version, baseline, diffs);
    }

    /** 读取已保存的比对结果，不重新执行比对 */
    public BaselineCompareVO result(Long contractId, Integer versionNo) {
        Contract contract = contractMapper.selectById(contractId);
        if (contract == null) {
            throw BizException.notFound("合同不存在：" + contractId);
        }
        dataScopeService.assertContractAccess(contract);
        int targetVersion = versionNo == null ? contract.getCurrentVersion() : versionNo;
        ContractVersion version = versionMapper.selectOne(new QueryWrapper<ContractVersion>()
                .eq("contract_id", contractId).eq("version_no", targetVersion));
        if (version == null) {
            throw BizException.notFound("合同版本不存在：" + targetVersion);
        }
        List<BaselineDiff> diffs = diffMapper.selectList(new QueryWrapper<BaselineDiff>()
                .eq("contract_id", contractId).eq("version_id", version.getId())
                .orderByAsc("rule_type", "id"));
        OfficialTemplate baseline = null;
        if (!diffs.isEmpty() && diffs.get(0).getOfficialTemplateId() != null) {
            baseline = officialTemplateMapper.selectById(diffs.get(0).getOfficialTemplateId());
        } else {
            baseline = resolveBaseline(contract, version);
        }
        return toVO(contractId, version, baseline, diffs);
    }

    // ---------- 内部实现 ----------

    /**
     * 基准优先级：合同中引用的模板所关联的示范文本 > 按合同类型匹配的通用示范文本
     * 模板关联在模板库维护时写入，避免每次比对都按名称猜测
     */
    private OfficialTemplate resolveBaseline(Contract contract, ContractVersion version) {
        if (version.getTemplateId() != null) {
            Template template = templateMapper.selectById(version.getTemplateId());
            if (template != null && template.getOfficialTemplateId() != null) {
                OfficialTemplate matched = officialTemplateMapper.selectById(template.getOfficialTemplateId());
                if (matched != null) {
                    return matched;
                }
            }
        }
        return legalSourceService.matchBaseline(contract.getType());
    }

    private List<BaselineDiff> evaluate(List<BaselineRule> rules, List<ClauseUnit> units, Contract contract,
                                        ContractVersion version, OfficialTemplate baseline) {
        List<BaselineDiff> diffs = new ArrayList<>();
        List<BaselineRule> ruleMode = rules.stream()
                .filter(r -> Consts.MATCH_RULE.equalsIgnoreCase(defaultMode(r)))
                .toList();
        for (BaselineRule rule : ruleMode) {
            String expr = rule.getTriggerExpr() == null ? "" : rule.getTriggerExpr().trim();
            if (expr.isBlank()) {
                continue;
            }
            if (expr.toLowerCase().startsWith("missing(")) {
                // 合同级缺失：该类型条款整体未出现
                boolean present = Consts.CLAUSE_ANY.equals(rule.getClauseType())
                        ? !units.isEmpty()
                        : units.stream().anyMatch(u -> rule.getClauseType().equals(u.clauseType()));
                if (!present) {
                    diffs.add(build(rule, null, "", LegalConsts.DIFF_MISSING));
                }
                continue;
            }
            if (expr.toLowerCase().contains("absent(")) {
                // 条款级缺失：按条款类型分组后判断该类型整体缺少某项约定
                List<ClauseUnit> group = Consts.CLAUSE_ANY.equals(rule.getClauseType())
                        ? units
                        : units.stream().filter(u -> rule.getClauseType().equals(u.clauseType())).toList();
                if (group.isEmpty()) {
                    diffs.add(build(rule, null, "", LegalConsts.DIFF_MISSING));
                    continue;
                }
                String joined = String.join("\n", group.stream().map(ClauseUnit::text).toList());
                if (ruleEngine.evaluate(expr, joined)) {
                    diffs.add(build(rule, group.get(0), "", diffTypeOf(rule)));
                }
                continue;
            }
            for (ClauseUnit unit : units) {
                if (!Consts.CLAUSE_ANY.equals(rule.getClauseType())
                        && !rule.getClauseType().equals(unit.clauseType())) {
                    continue;
                }
                if (ruleEngine.evaluate(expr, unit.text())) {
                    diffs.add(build(rule, unit, unit.text(), diffTypeOf(rule)));
                }
            }
        }
        return diffs;
    }

    /** 基准规则均按确定性表达式执行，默认走规则比对 */
    private String defaultMode(BaselineRule rule) {
        return Consts.MATCH_RULE;
    }

    /** 差异类型由基准规则类型映射：对等性、签章、重点标注分别对应不同结论 */
    private String diffTypeOf(BaselineRule rule) {
        return switch (rule.getRuleType() == null ? "" : rule.getRuleType()) {
            case LegalConsts.RULE_EQUALITY -> LegalConsts.DIFF_UNEQUAL;
            case LegalConsts.RULE_HIGHLIGHT -> LegalConsts.DIFF_UNMARKED;
            case LegalConsts.RULE_SEAL -> LegalConsts.DIFF_DEVIATED;
            default -> LegalConsts.DIFF_DEVIATED;
        };
    }

    private BaselineDiff build(BaselineRule rule, ClauseUnit unit, String clauseText, String diffType) {
        BaselineDiff diff = new BaselineDiff();
        diff.setRuleId(rule.getId());
        diff.setRuleType(rule.getRuleType());
        diff.setClauseNo(unit == null ? "全文" : unit.clauseNo());
        diff.setClauseText(clauseText == null || clauseText.isBlank() ? null : clauseText);
        diff.setDiffType(diffType);
        diff.setRiskLevel(rule.getRiskLevel());
        diff.setDiffDesc(rule.getRiskDesc());
        diff.setSuggestion(rule.getSuggestion());
        diff.setLegalBasis(rule.getLegalBasis());
        diff.setSourceUrl(rule.getSourceUrl());
        diff.setCreatedAt(LocalDateTime.now());
        return diff;
    }

    private BaselineCompareVO toVO(Long contractId, ContractVersion version, OfficialTemplate baseline,
                                   List<BaselineDiff> diffs) {
        List<BaselineDiffVO> items = diffs.stream().map(d -> new BaselineDiffVO(d.getId(),
                d.getBaselineName(), d.getGfNo(), d.getBaselineUrl(), d.getRuleType(),
                LegalConsts.ruleTypeLabel(d.getRuleType()), d.getClauseNo(), d.getClauseText(),
                d.getDiffType(), LegalConsts.diffLabel(d.getDiffType()), d.getRiskLevel(), d.getDiffDesc(),
                d.getSuggestion(), d.getLegalBasis(), d.getSourceUrl())).toList();
        int high = (int) diffs.stream().filter(d -> Consts.RISK_HIGH.equals(d.getRiskLevel())).count();
        int medium = (int) diffs.stream().filter(d -> Consts.RISK_MEDIUM.equals(d.getRiskLevel())).count();
        int low = (int) diffs.stream().filter(d -> Consts.RISK_LOW.equals(d.getRiskLevel())).count();
        Template template = version.getTemplateId() == null ? null : templateMapper.selectById(version.getTemplateId());
        List<String> keyClauses = List.of();
        if (baseline != null && baseline.getKeyClauses() != null && !baseline.getKeyClauses().isBlank()) {
            keyClauses = parseList(baseline.getKeyClauses());
        }
        return new BaselineCompareVO(contractId, version.getId(), version.getVersionNo(),
                template == null ? null : template.getName(),
                baseline == null ? null : baseline.getId(),
                baseline == null ? null : baseline.getName(),
                baseline == null ? null : baseline.getGfNo(),
                baseline == null ? null : baseline.getDocUrl(),
                baseline == null ? null : baseline.getValidity(),
                LegalConsts.validityLabel(baseline == null ? null : baseline.getValidity()),
                baseline == null ? null : baseline.getRemark(),
                LegalConsts.NOTICE_BASELINE_BASIS,
                baseline == null ? null : baseline.getRiskNotice(),
                keyClauses,
                baseline == null ? null : baseline.getSealNote(),
                baseline == null ? null : baseline.getEqualityNote(),
                baseline == null ? null : baseline.getObtainDept(),
                baseline != null && baseline.getIndustryOnly() != null && baseline.getIndustryOnly() == 1,
                diffs.size(), high, medium, low, items);
    }

    private List<String> parseList(String json) {
        try {
            return com.aiclm.common.JsonUtils.fromJson(json,
                    new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {
                    });
        } catch (Exception e) {
            return List.of();
        }
    }
}
