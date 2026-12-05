package com.personalspace.restart.content;

import java.time.LocalDateTime;

public record ContentEvent(
        Long id,
        Long contentId,
        String eventType,
        String actorSubject,
        ContentStatus fromStatus,
        ContentStatus toStatus,
        String note,
        LocalDateTime createdAt
) {
}
