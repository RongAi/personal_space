package com.personalspace.restart.content;

import com.fasterxml.jackson.databind.JsonNode;

public record ContentInput(
        ContentType type,
        String title,
        String summary,
        String body,
        JsonNode extra,
        Long version
) {
}
