package com.medicare.backend.dto.chat;

import java.util.List;

/** Answer from the guide. Sources are empty when the guide does not cover the question. */
public record ChatResponse(String answer, List<Source> sources) {

    public record Source(String document, int page) {}
}
