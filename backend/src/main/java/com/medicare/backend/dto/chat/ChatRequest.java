package com.medicare.backend.dto.chat;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChatRequest(@NotNull @Size(min = 3, max = 500) String question) {

    public ChatRequest {
        question = question == null ? null : question.strip();
    }

    // The question must not reach a log through this record
    @Override
    public String toString() {
        return "ChatRequest[question=hidden]";
    }
}
