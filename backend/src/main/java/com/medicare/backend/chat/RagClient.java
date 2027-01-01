package com.medicare.backend.chat;

import com.medicare.backend.dto.chat.ChatRequest;
import com.medicare.backend.dto.chat.ChatResponse;
import com.medicare.backend.exception.ApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;

/** Sends one question to the RAG service. Nothing about the user leaves with it. */
@Slf4j
@Component
public class RagClient {

    private final RestClient restClient;

    public RagClient(RagProperties properties) {
        // HTTP/1.1 only: uvicorn can lose the body of a request that asks for an HTTP/2 upgrade
        var httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(properties.readTimeout());
        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl().toString())
                .requestFactory(factory)
                .build();
    }

    public ChatResponse ask(ChatRequest request) {
        ChatResponse response;
        try {
            response = restClient.post().uri("/ask")
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(ChatResponse.class);
        } catch (RestClientResponseException exception) {
            log.warn("RAG service answered HTTP {}", exception.getStatusCode().value());
            throw unavailable();
        } catch (RestClientException exception) {
            if (isTimeout(exception)) {
                log.warn("RAG service timed out");
                throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "chat_timeout", "The assistant took too long to answer.");
            }
            log.warn("RAG service unreachable: {}", exception.getClass().getSimpleName());
            throw unavailable();
        }
        if (response == null || response.answer() == null || response.answer().isBlank() || response.sources() == null) {
            log.warn("RAG service returned an incomplete answer");
            throw unavailable();
        }
        return response;
    }

    // A connection that cannot open means the service is down, not slow
    private boolean isTimeout(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof HttpConnectTimeoutException) return false;
            if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) return true;
        }
        return false;
    }

    private ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "chat_unavailable", "The assistant is unavailable, try again later.");
    }
}
