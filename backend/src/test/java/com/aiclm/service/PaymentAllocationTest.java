package com.aiclm.service;

import com.aiclm.common.BizException;
import com.aiclm.entity.PerformanceNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class PaymentAllocationTest {
    private PerformanceNode node(String status, String amount, Integer ratio) {
        var node = new PerformanceNode();
        node.setNodeType("PAYMENT");
        node.setStatus(status);
        node.setAmount(new BigDecimal(amount));
        if (ratio != null) node.setRatio(BigDecimal.valueOf(ratio));
        return node;
    }

    @Test
    void keepsPaidAndFixedAmountsAndDistributesOnlyTheOutstandingBalance() {
        var paid = node("FINISHED", "50", 50);
        var fixed = node("PENDING", "10", null);
        var a = node("PENDING", "25", 25);
        var b = node("PENDING", "25", 25);
        var cancelled = node("CANCELLED", "500", 10);
        var changed = PerformanceService.reallocatePayments(new BigDecimal("130.01"),
                List.of(paid, fixed, a, b, cancelled));
        assertThat(changed).containsExactly(a, b);
        assertThat(a.getAmount()).isEqualByComparingTo("35.01");
        assertThat(b.getAmount()).isEqualByComparingTo("35.00");
        assertThat(paid.getAmount()).isEqualByComparingTo("50");
        assertThat(fixed.getAmount()).isEqualByComparingTo("10");
    }

    @Test
    void refusesToReduceTheContractBelowTheAmountAlreadyPaid() {
        var paid = node("FINISHED", "100", 100);
        assertThatThrownBy(() -> PerformanceService.reallocatePayments(BigDecimal.TEN, List.of(paid)))
                .isInstanceOf(BizException.class);
    }
}
