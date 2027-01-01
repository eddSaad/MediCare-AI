package com.medicare.backend.prediction;

import com.medicare.backend.config.MlProperties;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.exception.PredictionUnavailableException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(OutputCaptureExtension.class)
class RemotePredictionClientTest {

    private static final String PATH = "/api/v1/predictions/diabetes";
    private static final String VALID = """
            {"prediction_id": "p-1", "model_name": "diabetes_risk_model", "model_version": "1.0.0",
             "risk_label": "medium", "probability": 0.42}
            """;

    private HttpServer server;
    private volatile int status = 200;
    private volatile String body = VALID;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(PATH, exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void returnsTheScoreOfTheModelService() {
        PredictionResponse response = predict();

        assertEquals(0.42, response.probability());
        assertEquals("medium", response.riskLabel());
    }

    @Test
    void logsOnlyTheStatusOfARejectedRequest(CapturedOutput output) {
        status = 422;
        body = "{\"detail\": [{\"input\": \"patient-value\"}]}";

        ApiException error = assertThrows(ApiException.class, this::predict);

        assertEquals("prediction_rejected", error.getCode());
        assertTrue(output.getAll().contains("HTTP 422"));
        assertFalse(output.getAll().contains("patient-value"));
    }

    @Test
    void serverErrorsAreUnavailableWithoutTheBody() {
        status = 503;
        body = "{\"detail\": \"patient-value\"}";

        var error = assertThrows(PredictionUnavailableException.class, this::predict);

        assertEquals("Model service answered HTTP 503", error.getMessage());
    }

    @Test
    void aStoppedServiceIsUnavailable() {
        server.stop(0);

        assertThrows(PredictionUnavailableException.class, this::predict);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "patient-value",
            "{\"prediction_id\": \"p-1\", \"model_name\": \"m\", \"model_version\": \"1\", \"risk_label\": \"low\"}",
            "{\"prediction_id\": \"p-1\", \"model_name\": \"m\", \"model_version\": \"1\", \"risk_label\": \"low\", \"probability\": 1.5}",
            "{\"prediction_id\": \"p-1\", \"model_name\": \"m\", \"model_version\": \"1\", \"risk_label\": \"other\", \"probability\": 0.5}"
    })
    void anIncompleteAnswerNeverBecomesAScore(String answer) {
        body = answer;

        var error = assertThrows(PredictionUnavailableException.class, this::predict);

        assertFalse(error.getMessage().contains("patient-value"));
    }

    private PredictionResponse predict() {
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        return new RemotePredictionClient(new MlProperties("remote", baseUrl, PATH, Duration.ofSeconds(2)))
                .predict(new PredictionRequest(43, "male", "university_degree", 178.0, 84.0, 95.0, 99.0,
                        "yes", "no", "no", 7.0, "no", null, 0, null, null, 5.6, 113.0));
    }
}
