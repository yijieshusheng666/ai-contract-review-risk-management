package com.aiclm.ai;

import com.aiclm.common.Consts;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 模型结构化输出校验：输出必须通过 JSON Schema 校验，校验失败的条款降级为规则比对。
 * 约定 Schema：
 * {
 *   "type": "object",
 *   "required": ["elements", "matchedRuleIds"],
 *   "properties": {
 *     "elements": {"type": "array", "items": {"type": "object", "required": ["type", "value"],
 *                  "properties": {"type": {"enum": ["SUBJECT","OBJECT","AMOUNT","PAYMENT_METHOD","LIABILITY","DISPUTE"]},
 *                                 "value": {"type": "string"}}}},
 *     "matchedRuleIds": {"type": "array", "items": {"type": "integer"}}
 *   }
 * }
 */
@Component
public class ModelOutputValidator {

    private static final Set<String> ELEMENT_TYPES = Set.of(
            Consts.ELEMENT_SUBJECT, Consts.ELEMENT_OBJECT, Consts.ELEMENT_AMOUNT,
            Consts.ELEMENT_PAYMENT_METHOD, Consts.ELEMENT_LIABILITY, Consts.ELEMENT_DISPUTE);

    private final ObjectMapper mapper = new ObjectMapper();

    public record ModelOutput(List<ElementExtractor.ElementResult> elements, List<Long> matchedRuleIds) {
    }

    public static class SchemaViolationException extends RuntimeException {
        public SchemaViolationException(String message) {
            super(message);
        }
    }

    public ModelOutput validateAndParse(String json, Set<Long> candidateRuleIds) {
        JsonNode root;
        try {
            root = mapper.readTree(json);
        } catch (Exception e) {
            throw new SchemaViolationException("输出不是合法 JSON：" + e.getMessage());
        }
        if (root == null || !root.isObject()) {
            throw new SchemaViolationException("根节点必须为对象");
        }
        JsonNode elements = root.get("elements");
        if (elements == null || !elements.isArray()) {
            throw new SchemaViolationException("缺少 elements 数组");
        }
        JsonNode matched = root.get("matchedRuleIds");
        if (matched == null || !matched.isArray()) {
            throw new SchemaViolationException("缺少 matchedRuleIds 数组");
        }

        List<ElementExtractor.ElementResult> elementResults = new ArrayList<>();
        for (JsonNode element : elements) {
            if (!element.isObject()) {
                throw new SchemaViolationException("elements 项必须为对象");
            }
            JsonNode type = element.get("type");
            JsonNode value = element.get("value");
            if (type == null || !type.isTextual() || !ELEMENT_TYPES.contains(type.asText())) {
                throw new SchemaViolationException("elements.type 不合法");
            }
            if (value == null || !value.isTextual() || value.asText().isBlank()) {
                throw new SchemaViolationException("elements.value 必须为非空字符串");
            }
            elementResults.add(new ElementExtractor.ElementResult(null, type.asText(), value.asText(),
                    Consts.SOURCE_MODEL));
        }

        List<Long> ruleIds = new ArrayList<>();
        for (JsonNode id : matched) {
            if (!id.isIntegralNumber() || !id.canConvertToLong()) {
                throw new SchemaViolationException("matchedRuleIds 项必须为整数");
            }
            long ruleId = id.asLong();
            if (!candidateRuleIds.contains(ruleId)) {
                throw new SchemaViolationException("matchedRuleIds 包含非候选规则：" + ruleId);
            }
            if (!ruleIds.contains(ruleId)) ruleIds.add(ruleId);
        }
        return new ModelOutput(elementResults, ruleIds);
    }
}
