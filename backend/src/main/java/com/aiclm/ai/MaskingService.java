package com.aiclm.ai;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 模型调用脱敏：相对方名称、联系人姓名、银行账号替换为占位符，输出后回填。
 * 脱敏映射表只存在于单次请求的内存中，不落库、不写日志。
 */
@Component
public class MaskingService {

    private static final Pattern BANK_ACCOUNT = Pattern.compile("(?<!\\d)\\d{16,25}(?!\\d)");

    public record Masked(String text, Map<String, String> mapping) {
    }

    public Masked mask(String text, List<String> sensitiveValues) {
        Map<String, String> mapping = new LinkedHashMap<>();
        String result = text == null ? "" : text;
        List<String> values = new ArrayList<>();
        if (sensitiveValues != null) {
            for (String value : sensitiveValues) {
                if (value != null && !value.isBlank() && result.contains(value)) {
                    values.add(value);
                }
            }
        }
        int index = 1;
        for (String value : values) {
            String placeholder = "{{MASK_" + index++ + "}}";
            result = result.replace(value, placeholder);
            mapping.put(placeholder, value);
        }
        Matcher matcher = BANK_ACCOUNT.matcher(result);
        StringBuilder builder = new StringBuilder();
        while (matcher.find()) {
            String placeholder = "{{BANK_" + index++ + "}}";
            mapping.put(placeholder, matcher.group());
            matcher.appendReplacement(builder, Matcher.quoteReplacement(placeholder));
        }
        matcher.appendTail(builder);
        return new Masked(builder.toString(), mapping);
    }

    public String unmask(String text, Map<String, String> mapping) {
        if (text == null) {
            return null;
        }
        String result = text;
        for (Map.Entry<String, String> entry : mapping.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }
}
