package com.personalspace.llm.usage;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 管理端：用量聚合与调用明细。
 */
@RestController
@RequestMapping("/api/llm/admin")
public class UsageAdminController {

    private final UsageService usageService;

    public UsageAdminController(UsageService usageService) {
        this.usageService = usageService;
    }

    @GetMapping("/usage")
    public UsageSummary usage(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long channelId) {
        return usageService.summary(from, to, channelId);
    }

    @GetMapping("/requests")
    public RequestLogPage requests(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long channelId,
            @RequestParam(required = false) String status) {
        return usageService.requests(page, size, channelId, status);
    }
}
