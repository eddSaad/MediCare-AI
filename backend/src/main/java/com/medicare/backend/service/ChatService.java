package com.medicare.backend.service;

import com.medicare.backend.chat.QuestionLimiter;
import com.medicare.backend.chat.RagClient;
import com.medicare.backend.dto.chat.ChatRequest;
import com.medicare.backend.dto.chat.ChatResponse;
import com.medicare.backend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Questions and answers are never saved or logged. */
@Service
@RequiredArgsConstructor
public class ChatService {

    private final CurrentUser currentUser;
    private final QuestionLimiter limiter;
    private final RagClient ragClient;

    public ChatResponse ask(ChatRequest request) {
        limiter.check(currentUser.get().getId());
        return ragClient.ask(request);
    }
}
