package com.aiclm.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 日期解析与格式化
 */
public final class DateUtils {

    public static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
            .withResolverStyle(java.time.format.ResolverStyle.STRICT);

    private DateUtils() {
    }

    public static LocalDate parseDate(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim(), DATE);
        } catch (Exception e) {
            throw BizException.badRequest("日期格式不正确（应为 yyyy-MM-dd）：" + field);
        }
    }

    public static LocalDateTime parseDateTime(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.trim(), DATE_TIME);
        } catch (Exception e) {
            throw BizException.badRequest("时间格式不正确（应为 yyyy-MM-dd HH:mm:ss）：" + field);
        }
    }

    public static String format(LocalDate value) {
        return value == null ? null : value.format(DATE);
    }

    public static String format(LocalDateTime value) {
        return value == null ? null : value.format(DATE_TIME);
    }
}
