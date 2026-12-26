package com.aiclm.service;

import com.aiclm.common.Consts;
import com.aiclm.dto.ReportDtos.MonthlyAmount;
import com.aiclm.dto.ReportDtos.PartyConcentration;
import com.aiclm.dto.ReportDtos.ReportSummary;
import com.aiclm.dto.ReportDtos.RiskDistribution;
import com.aiclm.dto.ReportDtos.TypeDistribution;
import com.aiclm.entity.Contract;
import com.aiclm.entity.Party;
import com.aiclm.mapper.ContractMapper;
import com.aiclm.mapper.PartyMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 统计报表：按类型、金额区间、相对方、风险等级多维汇总，钻取明细复用合同列表查询
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private final ContractMapper contractMapper;
    private final PartyMapper partyMapper;
    private final DataScopeService dataScopeService;

    public ReportSummary summary(Integer year) {
        int targetYear = year == null ? LocalDate.now().getYear() : year;
        QueryWrapper<Contract> wrapper = new QueryWrapper<>();
        dataScopeService.applyScope(wrapper);
        if (year != null) {
            if (year < 1000 || year > 9999) throw com.aiclm.common.BizException.badRequest("年份无效");
            wrapper.between("sign_date", LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
        }
        List<Contract> contracts = contractMapper.selectList(wrapper);

        Map<String, List<Contract>> byMonth = contracts.stream()
                .filter(c -> c.getSignDate() != null && c.getSignDate().getYear() == targetYear)
                .collect(Collectors.groupingBy(c -> String.format("%02d", c.getSignDate().getMonthValue()),
                        LinkedHashMap::new, Collectors.toList()));
        List<MonthlyAmount> monthly = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            List<Contract> list = byMonth.getOrDefault(String.format("%02d", month), List.of());
            monthly.add(new MonthlyAmount(targetYear + "-" + String.format("%02d", month),
                    sumAmount(list), list.size()));
        }

        Map<String, List<Contract>> byType = contracts.stream()
                .collect(Collectors.groupingBy(Contract::getType, LinkedHashMap::new, Collectors.toList()));
        List<TypeDistribution> typeDistribution = byType.entrySet().stream()
                .map(e -> new TypeDistribution(e.getKey(), e.getValue().size(), sumAmount(e.getValue())))
                .toList();

        Map<Long, List<Contract>> byParty = contracts.stream()
                .filter(c -> c.getPartyId() != null)
                .collect(Collectors.groupingBy(Contract::getPartyId, LinkedHashMap::new, Collectors.toList()));
        Map<Long, String> partyNames = byParty.isEmpty() ? Map.of()
                : partyMapper.selectBatchIds(byParty.keySet()).stream()
                .collect(Collectors.toMap(Party::getId, Party::getName, (a, b) -> a));
        List<PartyConcentration> partyConcentration = byParty.entrySet().stream()
                .map(e -> new PartyConcentration(e.getKey(), partyNames.get(e.getKey()), e.getValue().size(),
                        sumAmount(e.getValue())))
                .sorted(Comparator.comparing(PartyConcentration::amount,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(10)
                .toList();

        Map<String, Long> byRisk = contracts.stream()
                .collect(Collectors.groupingBy(c -> c.getRiskLevel() == null ? Consts.RISK_NONE : c.getRiskLevel(),
                        LinkedHashMap::new, Collectors.counting()));
        List<RiskDistribution> riskDistribution = byRisk.entrySet().stream()
                .map(e -> new RiskDistribution(e.getKey(), e.getValue()))
                .toList();

        long abnormal = contracts.stream()
                .filter(c -> c.getPerformanceAbnormal() != null && c.getPerformanceAbnormal() == 1)
                .count();
        return new ReportSummary(targetYear, contracts.size(), sumAmount(contracts), abnormal, monthly,
                typeDistribution, partyConcentration, riskDistribution);
    }

    private BigDecimal sumAmount(List<Contract> contracts) {
        return contracts.stream()
                .map(Contract::getAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
