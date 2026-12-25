package com.aiclm.controller;

import com.aiclm.common.ApiResponse;
import com.aiclm.entity.ClauseRule;
import com.aiclm.entity.RuleNegativeSample;
import com.aiclm.service.ClauseRuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 条款风险规则库与负样本池
 */
@RestController
@RequestMapping("/api/clause-rules")
@RequiredArgsConstructor
public class ClauseRuleController {

    private final ClauseRuleService clauseRuleService;

    @PreAuthorize("hasAuthority('rule:read')")
    @GetMapping
    public ApiResponse<List<ClauseRule>> list(@RequestParam(required = false) String clauseType,
                                              @RequestParam(required = false) Integer enabled) {
        return ApiResponse.ok(clauseRuleService.list(clauseType, enabled));
    }

    @PreAuthorize("hasAuthority('rule:write')")
    @PostMapping
    public ApiResponse<ClauseRule> create(@RequestBody ClauseRule rule) {
        return ApiResponse.ok(clauseRuleService.create(rule));
    }

    @PreAuthorize("hasAuthority('rule:write')")
    @PutMapping("/{id}")
    public ApiResponse<ClauseRule> update(@PathVariable Long id, @RequestBody ClauseRule rule) {
        return ApiResponse.ok(clauseRuleService.update(id, rule));
    }

    @PreAuthorize("hasAuthority('rule:read')")
    @GetMapping("/{id}/negative-samples")
    public ApiResponse<List<RuleNegativeSample>> negativeSamples(@PathVariable Long id) {
        return ApiResponse.ok(clauseRuleService.negativeSamples(id));
    }
}
