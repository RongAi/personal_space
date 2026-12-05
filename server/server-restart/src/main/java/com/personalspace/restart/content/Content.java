package com.personalspace.restart.content;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDateTime;

public record Content(
        Long id,
        ContentType type,
        String title,
        String summary,
        String body,
        JsonNode extra,
        String ownerSubject,
        String ownerUsername,
        ContentStatus status,
        String rejectReason,
        String reviewerSubject,
        LocalDateTime reviewedAt,
        LocalDateTime publishedAt,
        long version,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
