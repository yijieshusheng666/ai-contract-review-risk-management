package com.aiclm.ai;

/**
 * 条款单元：保留条款序号与原文位置，用于结果回显定位
 */
public record ClauseUnit(int seq, String clauseNo, String text, int startOffset, int endOffset, String clauseType) {

    public static final String HEAD = "首部";

    public boolean isArticle() {
        return clauseNo != null && clauseNo.startsWith("第") && clauseNo.endsWith("条");
    }
}
