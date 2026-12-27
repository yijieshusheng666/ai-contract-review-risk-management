package com.aiclm.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 统计报表响应：月度签约金额趋势、类型分布、相对方集中度、风险等级分布
 */
public final class ReportDtos {

    private ReportDtos() {
    }

    public record MonthlyAmount(String month, BigDecimal amount, long count) {
    }

    public record TypeDistribution(String type, long count, BigDecimal amount) {
    }

    public record PartyConcentration(Long partyId, String partyName, long count, BigDecimal amount) {
    }

    public record RiskDistribution(String riskLevel, long count) {
    }

    public record Department(String name, long count, BigDecimal amount, long highCount, Double reviewHours) {
    }

    public record ReportSummary(int year, long totalContracts, BigDecimal totalAmount, long abnormalContracts,
                                List<MonthlyAmount> monthlySignAmount, List<TypeDistribution> typeDistribution,
                                List<PartyConcentration> partyConcentration,
                                List<RiskDistribution> riskLevelDistribution, List<Department> departments,
                                Double reviewHours, long highDetected, long highResolved,
                                long dueNodes, long onTimeNodes) {
    }
}
