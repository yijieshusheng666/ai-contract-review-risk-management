package com.aiclm.service;

import com.aiclm.common.BizException;
import com.aiclm.common.Consts;
import com.aiclm.dto.ReportDtos.Department;
import com.aiclm.dto.ReportDtos.MonthlyAmount;
import com.aiclm.dto.ReportDtos.PartyConcentration;
import com.aiclm.dto.ReportDtos.ReportSummary;
import com.aiclm.dto.ReportDtos.RiskDistribution;
import com.aiclm.dto.ReportDtos.TypeDistribution;
import com.aiclm.entity.Contract;
import com.aiclm.entity.Party;
import com.aiclm.entity.PerformanceNode;
import com.aiclm.mapper.ContractMapper;
import com.aiclm.mapper.PartyMapper;
import com.aiclm.mapper.PerformanceNodeMapper;
import com.aiclm.mapper.ReviewTaskMapper;
import com.aiclm.mapper.SysDeptMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

    private final SysDeptMapper deptMapper;
    private final ReviewTaskMapper taskMapper;
    private final PerformanceNodeMapper nodeMapper;

    public ReportSummary summary(Integer year, LocalDate from, LocalDate to) {
        if (year != null && (year < 1000 || year > 9999)) throw BizException.badRequest("年份无效");
        int targetYear = year == null ? LocalDate.now().getYear() : year;
        var first = YearMonth.of(targetYear, 1);
        var last = first.plusMonths(11);
        if ((from == null) != (to == null) || (year != null && from != null)) {
            throw BizException.badRequest("请指定年度或完整的签署日期区间");
        }
        if (from != null) {
            first = YearMonth.from(from);
            last = YearMonth.from(to);
            if (from.isAfter(to) || first.plusMonths(11).isBefore(last)) {
                throw BizException.badRequest("统计范围需在十二个月内");
            }
        }
        QueryWrapper<Contract> wrapper = new QueryWrapper<>();
        dataScopeService.applyScope(wrapper);
        if (year != null) {
            wrapper.between("sign_date", LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
        }
        if (from != null) wrapper.ge("sign_date", from);
        if (to != null) wrapper.le("sign_date", to);
        wrapper.select("id", "dept_id", "party_id", "sign_date", "amount", "type", "risk_level", "performance_abnormal");
        List<Contract> contracts = contractMapper.selectList(wrapper);

        Map<YearMonth, List<Contract>> byMonth = contracts.stream()
                .filter(c -> c.getSignDate() != null)
                .collect(Collectors.groupingBy(c -> YearMonth.from(c.getSignDate())));
        List<MonthlyAmount> monthly = new ArrayList<>();
        for (var m = first; !m.isAfter(last); m = m.plusMonths(1)) {
            var list = byMonth.getOrDefault(m, List.of());
            monthly.add(new MonthlyAmount(m.toString(), sumAmount(list), list.size()));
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
        // 工作台仅展示总览和月度金额，避免为每次首页加载扫描全部历史审查和履约记录。
        if (year == null && from == null) {
            return new ReportSummary(targetYear, contracts.size(), sumAmount(contracts), abnormal, monthly,
                    typeDistribution, partyConcentration, riskDistribution, List.of(), null, 0, 0, 0, 0);
        }
        List<Long> ids = contracts.stream().map(Contract::getId).toList();
        Map<Long, Double> hours = new HashMap<>();
        var detected = new HashSet<Long>();
        long due = 0;
        long onTime = 0;
        // 仅统计本次查询范围内的合同。预审首次开始到最近一次送审，含退回修改时间。
        for (int i = 0; i < ids.size(); i += 500) {
            var batch = ids.subList(i, Math.min(i + 500, ids.size()));
            for (var row : taskMapper.reviewDurations(batch)) {
                long id = ((Number) row.get("cid")).longValue();
                if (row.get("secondsSpent") instanceof Number seconds && seconds.longValue() >= 0) {
                    hours.put(id, seconds.doubleValue() / 3600);
                }
                if (((Number) row.get("flagged")).intValue() > 0) detected.add(id);
            }
            var nodes = nodeMapper.selectList(new QueryWrapper<PerformanceNode>()
                    .select("due_date", "finished_at").in("contract_id", batch)
                    .ne("status", Consts.PERF_CANCELLED).le("due_date", LocalDate.now()));
            due += nodes.size();
            onTime += nodes.stream().filter(n -> n.getFinishedAt() != null
                    && !n.getFinishedAt().toLocalDate().isAfter(n.getDueDate())).count();
        }
        long resolved = contracts.stream().filter(c -> detected.contains(c.getId())
                && c.getRiskLevel() != null && !Consts.RISK_HIGH.equals(c.getRiskLevel())).count();
        var groups = contracts.stream().collect(Collectors.groupingBy(Contract::getDeptId));
        List<Department> departments = groups.isEmpty() ? List.of() : deptMapper.selectBatchIds(groups.keySet())
                .stream().map(dept -> {
                    var rows = groups.get(dept.getId());
                    long high = rows.stream().filter(c -> Consts.RISK_HIGH.equals(c.getRiskLevel())).count();
                    return new Department(dept.getName(), rows.size(), sumAmount(rows), high, averageHours(rows, hours));
                }).sorted(Comparator.comparingLong(Department::count).reversed()).toList();
        return new ReportSummary(targetYear, contracts.size(), sumAmount(contracts), abnormal, monthly,
                typeDistribution, partyConcentration, riskDistribution, departments, averageHours(contracts, hours),
                detected.size(), resolved, due, onTime);
    }

    private Double averageHours(List<Contract> rows, Map<Long, Double> hours) {
        var average = rows.stream().map(c -> hours.get(c.getId())).filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue).average();
        return average.isPresent() ? average.getAsDouble() : null;
    }

    private BigDecimal sumAmount(List<Contract> contracts) {
        return contracts.stream()
                .map(Contract::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
