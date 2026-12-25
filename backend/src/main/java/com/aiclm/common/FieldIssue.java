package com.aiclm.common;

/**
 * 校验问题项：定位到具体字段（要素校验逐条列出问题）
 */
public record FieldIssue(String field, String message) {
}
