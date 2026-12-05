package com.personalspace.llm.usage;

import java.util.List;

/**
 * 调用明细分页。
 */
public record RequestLogPage(List<RequestLogView> items, long total, int page, int size) {
}
