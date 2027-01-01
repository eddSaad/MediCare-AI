package com.medicare.backend.chat;

import com.jayway.jsonpath.JsonPath;
import com.medicare.backend.dto.chat.ChatRequest;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The chat route against a fake RAG server. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class ChatFlowTest {

    private static final String QUESTION = "ما هو النشاط البدني المناسب؟";
    private static final String ANSWER = """
            {"answer":"امشِ كل يوم.","sources":[{"document":"guide.pdf","page":31}]}
            """;
    private static final List<String> BODIES = new CopyOnWriteArrayList<>();
    private static final List<Map<String, List<String>>> HEADERS = new CopyOnWriteArrayList<>();
    private static volatile int replyStatus;
    private static volatile String replyBody;
    private static volatile long replyDelay;
    private static final HttpServer RAG = startRag();

    @Autowired private MockMvc mvc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> "jdbc:h2:mem:chat-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE");
        registry.add("rag.base-url", () -> "http://127.0.0.1:" + RAG.getAddress().getPort());
        registry.add("rag.read-timeout", () -> "500ms");
        registry.add("rag.max-questions", () -> 2);
    }

    @BeforeEach
    void reset() {
        BODIES.clear();
        HEADERS.clear();
        replyStatus = 200;
        replyBody = ANSWER;
        replyDelay = 0;
    }

    @AfterAll
    static void stop() {
        RAG.stop(0);
    }

    @Test
    void onlyTheQuestionIsSentAndTheAnswerComesBackWithItsPages(CapturedOutput output) throws Exception {
        ask(register(), "  " + QUESTION + " ")
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.answer").value("امشِ كل يوم."))
                .andExpect(jsonPath("$.sources[0].page").value(31));

        assertThat(BODIES).hasSize(1);
        assertThat(JsonPath.<Map<String, Object>>read(BODIES.getFirst(), "$")).isEqualTo(Map.of("question", QUESTION));
        // No token or identity, and no HTTP/2 upgrade that would lose the body
        assertThat(HEADERS.getFirst()).doesNotContainKeys("Authorization", "Cookie", "Upgrade");
        assertThat(HEADERS.getFirst().toString()).doesNotContain("example.test");
        assertThat(output).doesNotContain(QUESTION);
    }

    @Test
    void guestsAreRejected() throws Exception {
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"Bonjour\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(BODIES).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2, 501})
    void invalidLengthsAreRejectedBeforeTheCall(int length) throws Exception {
        ask(register(), "a".repeat(length))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.details[0].field").value("question"));
        assertThat(BODIES).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"503|{}", "422|{}", "500|private detail", "200|{}", "200|not json"})
    void ragFailuresBecomeAClear503(int status, String body, CapturedOutput output) throws Exception {
        replyStatus = status;
        replyBody = body;
        ask(register(), "private question")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("chat_unavailable"))
                .andExpect(jsonPath("$.error.message").value("The assistant is unavailable, try again later."));
        assertThat(output).doesNotContain("private question").doesNotContain("private detail");
    }

    @Test
    void aSlowAnswerTimesOut() throws Exception {
        replyDelay = 900;
        ask(register(), "Bonjour").andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.error.code").value("chat_timeout"));
    }

    @Test
    void aStoppedServiceIsUnavailable() {
        var closedPort = new RagProperties(URI.create("http://127.0.0.1:1"), Duration.ofSeconds(1),
                Duration.ofSeconds(1), 1, Duration.ofMinutes(1));
        assertThatThrownBy(() -> new RagClient(closedPort).ask(new ChatRequest("Bonjour")))
                .hasFieldOrPropertyWithValue("code", "chat_unavailable");
    }

    @Test
    void theLimitIsPerUser() throws Exception {
        String first = register();
        ask(first, "Bonjour").andExpect(status().isOk());
        ask(first, "Bonjour").andExpect(status().isOk());
        ask(first, "Bonjour").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("too_many_questions"));
        ask(register(), "Bonjour").andExpect(status().isOk());
        assertThat(BODIES).hasSize(3);
    }

    private ResultActions ask(String token, String question) throws Exception {
        return mvc.perform(post("/api/chat").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"%s\"}".formatted(question)));
    }

    private String register() throws Exception {
        String response = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"chat-%s@example.test","password":"Password1"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(response, "$.token");
    }

    private static HttpServer startRag() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/ask", exchange -> {
                try (exchange) {
                    HEADERS.add(Map.copyOf(exchange.getRequestHeaders()));
                    BODIES.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    if (replyDelay > 0) Thread.sleep(replyDelay);
                    byte[] bytes = replyBody.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(replyStatus, bytes.length);
                    exchange.getResponseBody().write(bytes);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to start the fake RAG server", exception);
        }
    }
}
