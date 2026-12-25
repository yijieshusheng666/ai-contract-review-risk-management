package com.aiclm.common;

import java.util.List;

/**
 * 分页响应：total、list
 */
public record PageResult<T>(long total, List<T> list) {
}
