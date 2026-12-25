package com.aiclm.ai;

import com.aiclm.common.Consts;
import com.aiclm.common.DateUtils;
import com.aiclm.common.LegalConsts;
import com.aiclm.dto.ReviewDtos;
import com.aiclm.entity.Contract;
import com.aiclm.entity.ContractVersion;
import com.aiclm.entity.ReviewClause;
import com.aiclm.entity.ReviewElement;
import com.aiclm.entity.ReviewTask;
import com.aiclm.entity.RiskItem;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 审查报告生成：汇总审查结论，输出可下载的结构化报告（Markdown）
 */
@Component
public class ReportBuilder {

    public String build(Contract contract, String partyName, ContractVersion version, ReviewTask task,
                        List<ReviewClause> clauses, List<ReviewElement> elements, List<RiskItem> risks,
                        Map<Long, String> ruleNames, ReviewDtos.ReviewStats stats, int semanticIncomplete,
                        String semanticNotice) {
        StringBuilder out = new StringBuilder();
        out.append("# 合同审查报告\n\n");
        out.append("- 合同编号：").append(contract.getContractNo()).append("\n");
        out.append("- 合同标题：").append(contract.getTitle()).append("\n");
        out.append("- 合同类型：").append(contract.getType()).append("\n");
        out.append("- 相对方：").append(partyName == null ? "-" : partyName).append("\n");
        out.append("- 合同金额：").append(contract.getAmount() == null ? "-" : contract.getAmount()).append(" 元\n");
        out.append("- 审查版本：v").append(version.getVersionNo()).append("\n");
        out.append("- 审查状态：").append(task.getStatus()).append("\n");
        out.append("- 审查模型：").append(task.getModelName() == null ? "未启用（规则审查）" : task.getModelName()).append("\n");
        out.append("- 报告生成时间：").append(DateUtils.format(LocalDateTime.now())).append("\n\n");

        out.append("## 一、审查结论\n\n");
        out.append("风险项合计 ").append(risks.size()).append(" 项：高 ")
                .append(count(risks, Consts.RISK_HIGH)).append(" 项，中 ")
                .append(count(risks, Consts.RISK_MEDIUM)).append(" 项，低 ")
                .append(count(risks, Consts.RISK_LOW)).append(" 项。\n\n");
        out.append("复核情况：已复核 ").append(stats.reviewed()).append("/").append(stats.total())
                .append("，采纳率 ").append(String.format("%.2f", stats.adoptionRate() * 100)).append("%。\n\n");

        out.append("## 二、语义分析说明\n\n");
        out.append(semanticNotice == null ? "语义分析已完成。" : semanticNotice).append("\n\n");

        out.append("## 三、条款切分结果\n\n");
        out.append("| 序号 | 条款编号 | 条款类型 | 语义分析 | 原文摘录 |\n|---|---|---|---|---|\n");
        for (ReviewClause clause : clauses) {
            out.append("| ").append(clause.getSeq())
                    .append(" | ").append(nullToDash(clause.getClauseNo()))
                    .append(" | ").append(nullToDash(clause.getClauseType()))
                    .append(" | ").append(semanticLabel(clause.getSemanticStatus()))
                    .append(" | ").append(escape(clause.getClauseText(), 120))
                    .append(" |\n");
        }
        out.append("\n");

        out.append("## 四、要素字典\n\n");
        if (elements.isEmpty()) {
            out.append("未抽取到结构化要素。\n\n");
        } else {
            out.append("| 条款 | 要素类型 | 要素值 | 来源 |\n|---|---|---|---|\n");
            for (ReviewElement element : elements) {
                out.append("| ").append(nullToDash(element.getClauseNo()))
                        .append(" | ").append(element.getElementType())
                        .append(" | ").append(escape(element.getElementValue(), 120))
                        .append(" | ").append(element.getSource())
                        .append(" |\n");
            }
            out.append("\n");
        }

        out.append("## 五、风险项（按风险等级排序）\n\n");
        if (risks.isEmpty()) {
            out.append("未发现风险项。\n\n");
        } else {
            int index = 1;
            for (RiskItem risk : risks) {
                out.append("### ").append(index++).append(". [").append(levelLabel(risk.getRiskLevel()))
                        .append("] 条款位置：").append(nullToDash(risk.getClauseNo()))
                        .append("；命中规则：").append(nullToDash(ruleNames.get(risk.getRuleId())))
                        .append("（规则 ID ").append(risk.getRuleId()).append("）\n\n");
                out.append("- 原文摘录：").append(escape(risk.getClauseText(), 300)).append("\n");
                out.append("- 判断依据：").append(risk.getRiskDesc()).append("\n");
                if (risk.getLegalBasis() != null && !risk.getLegalBasis().isBlank()) {
                    out.append("- 法律依据：").append(risk.getLegalBasis()).append("\n");
                }
                out.append("- 修改建议：").append(risk.getSuggestion()).append("\n");
                out.append("- 复核结论：").append(reviewLabel(risk.getReviewResult()));
                if (risk.getRejectReason() != null && !risk.getRejectReason().isBlank()) {
                    out.append("；驳回理由：").append(risk.getRejectReason());
                }
                if (risk.getModifiedText() != null && !risk.getModifiedText().isBlank()) {
                    out.append("；修改后文本：").append(escape(risk.getModifiedText(), 300));
                }
                out.append("\n\n");
            }
        }

        out.append("## 六、复核统计\n\n");
        out.append("- 风险项总数：").append(stats.total()).append("\n");
        out.append("- 已复核：").append(stats.reviewed()).append("\n");
        out.append("- 采纳：").append(stats.accepted()).append("\n");
        out.append("- 修改：").append(stats.modified()).append("\n");
        out.append("- 驳回：").append(stats.rejected()).append("\n");
        out.append("- 采纳率：").append(String.format("%.2f", stats.adoptionRate() * 100)).append("%\n\n");

        out.append("## 七、法律依据与引用核对\n\n");
        List<RiskItem> withBasis = risks.stream()
                .filter(r -> r.getLegalBasis() != null && !r.getLegalBasis().isBlank())
                .toList();
        if (withBasis.isEmpty()) {
            out.append("本次审查的风险项未关联法律依据，请在规则库中补充依据后再行引用。\n\n");
        } else {
            out.append("| 序号 | 条款位置 | 风险等级 | 法律依据 |\n|---|---|---|---|\n");
            int basisIndex = 1;
            for (RiskItem risk : withBasis) {
                out.append("| ").append(basisIndex++)
                        .append(" | ").append(nullToDash(risk.getClauseNo()))
                        .append(" | ").append(levelLabel(risk.getRiskLevel()))
                        .append(" | ").append(escape(risk.getLegalBasis(), 200))
                        .append(" |\n");
            }
            out.append("\n");
        }
        out.append("引用提示：\n\n");
        out.append("1. ").append(LegalConsts.NOTICE_NPC_STANDARD_TEXT).append("\n");
        out.append("2. ").append(LegalConsts.NOTICE_SPC_VERIFY).append("\n");
        out.append("3. ").append(LegalConsts.NOTICE_GOV_VERIFY).append("\n");
        out.append("4. ").append(LegalConsts.NOTICE_TEMPLATE_NATURE).append("\n\n");

        out.append("## 八、说明\n\n");
        out.append("本报告由系统自动生成，AI 审查结论仅作为法务审阅的辅助输入，不构成法律意见，")
                .append("也不作为签署与否的最终决策依据。\n");
        return out.toString();
    }

    private long count(List<RiskItem> risks, String level) {
        return risks.stream().filter(r -> level.equals(r.getRiskLevel())).count();
    }

    private String nullToDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    private String escape(String value, int max) {
        if (value == null) {
            return "-";
        }
        String text = value.replace("|", "\\|").replace("\n", " ");
        return text.length() > max ? text.substring(0, max) + "…" : text;
    }

    private String semanticLabel(String status) {
        if (status == null) {
            return "未执行";
        }
        return switch (status) {
            case Consts.SEMANTIC_DONE -> "已完成";
            case Consts.SEMANTIC_FAILED -> "未完成";
            default -> "未执行";
        };
    }

    private String levelLabel(String level) {
        return switch (level == null ? "" : level) {
            case Consts.RISK_HIGH -> "高风险";
            case Consts.RISK_MEDIUM -> "中风险";
            case Consts.RISK_LOW -> "低风险";
            default -> level;
        };
    }

    private String reviewLabel(String result) {
        if (result == null) {
            return "未复核";
        }
        return switch (result) {
            case Consts.REVIEW_ACCEPTED -> "采纳";
            case Consts.REVIEW_MODIFIED -> "修改";
            case Consts.REVIEW_REJECTED -> "驳回";
            default -> result;
        };
    }
}
