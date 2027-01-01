package com.medicare.backend.nutrition;

import com.medicare.backend.exception.ApiException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class NutritionClientTest {

    private final JsonMapper mapper = JsonMapper.builder().build();
    private HttpServer server;
    private volatile String requestMethod;
    private volatile String requestContentType;
    private volatile String requestUpgrade;
    private volatile String receivedBody;
    private volatile String responseBody;
    private volatile int responseStatus;
    private volatile long responseDelayMillis;

    @BeforeEach
    void startServer() throws IOException {
        try (var stream = getClass().getResourceAsStream("/nutrition/daily-response.json")) {
            responseBody = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        responseStatus = 200;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/nutrition/recommend", this::reply);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void roundTripsTheSharedRequestAndThePythonGeneratedResponse() throws IOException {
        NutritionResponse response = client(Duration.ofSeconds(2)).recommend(dailyRequest());

        assertEquals("POST", requestMethod);
        assertEquals("application/json", requestContentType);
        JsonNode sent = mapper.readTree(receivedBody);
        assertEquals("1.0", sent.path("schema_version").asString());
        assertEquals("synthetic", sent.path("data_mode").asString());
        assertEquals("daily", sent.path("plan_type").asString());
        assertEquals("2026-12-07T00:00:00Z", sent.at("/assessment/assessed_at").asString());
        assertEquals("no", sent.at("/nutrition_profile/screening/kidney_disease").asString());
        assertTrue(sent.at("/nutrition_profile/budget_mad").isMissingNode());

        assertEquals(NutritionResponse.Status.VALID, response.status());
        assertEquals("demo-001", response.requestId());
        assertEquals(1, response.days().size());
        assertEquals(3, response.days().getFirst().meals().size());
        var estimate = response.days().getFirst().meals().getFirst().nutrients();
        assertEquals(2, estimate.documentedIngredients());
        assertEquals(730.0, estimate.totals().energyKcal());
        assertEquals(173756, estimate.sources().getFirst().fdcId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"GENERAL_ONLY", "REFERRED"})
    void acceptsNonPlanResponses(String status) throws IOException {
        ObjectNode body = (ObjectNode) mapper.readTree(responseBody);
        body.put("status", status);
        body.putArray("days");
        if (status.equals("GENERAL_ONLY")) {
            body.putArray("recommendations").add("Conseil synthétique de test");
        } else {
            body.putArray("reason_codes").add("CONCERNING_SYMPTOMS");
        }
        responseBody = mapper.writeValueAsString(body);

        NutritionResponse response = client(Duration.ofSeconds(2)).recommend(dailyRequest());

        assertEquals(status, response.status().name());
        assertTrue(response.days().isEmpty());
    }

    @ParameterizedTest
    @CsvSource({
        "422, 422, validation_error",
        "502, 502, nutrition_invalid_output",
        "503, 503, nutrition_unavailable",
        "504, 504, nutrition_timeout"
    })
    void mapsHttpFailuresWithoutReturningUpstreamText(int upstream, int status, String code) {
        responseStatus = upstream;
        responseBody = """
                {"error":{"code":"ignored","message":"private upstream detail"}}
                """;

        ApiException error = assertThrows(
                ApiException.class, () -> client(Duration.ofSeconds(2)).recommend(dailyRequest())
        );

        assertEquals(status, error.getStatus().value());
        assertEquals(code, error.getCode());
        assertFalse(error.getMessage().contains("private upstream detail"));
    }

    @Test
    void rejectsUncorrelatedResponse() {
        ObjectNode body = (ObjectNode) mapper.readTree(responseBody);
        body.put("request_id", "wrong-request");
        responseBody = mapper.writeValueAsString(body);

        assertInvalidOutput();
    }

    @Test
    void rejectsIncompletePlan() {
        ObjectNode body = (ObjectNode) mapper.readTree(responseBody);
        ((ObjectNode) body.path("days").get(0)).putArray("meals");

        responseBody = mapper.writeValueAsString(body);

        assertInvalidOutput();
    }

    @Test
    void rejectsUnexpectedSuccessStatus() {
        responseStatus = 201;

        assertInvalidOutput();
    }

    @Test
    void rejectsUnsupportedIngredientUnit() {
        ObjectNode body = (ObjectNode) mapper.readTree(responseBody);
        ((ObjectNode) body.at("/days/0/meals/0/ingredients/0")).put("unit", "kg");
        responseBody = mapper.writeValueAsString(body);

        assertInvalidOutput();
    }

    @Test
    void rejectsMalformedResponse() {
        responseBody = "not JSON";

        assertInvalidOutput();
    }

    @Test
    void reportsReadTimeout() {
        responseDelayMillis = 500;
        ApiException error = assertThrows(
                ApiException.class, () -> client(Duration.ofMillis(75)).recommend(dailyRequest())
        );

        assertEquals(HttpStatus.GATEWAY_TIMEOUT, error.getStatus());
        assertEquals("nutrition_timeout", error.getCode());
    }

    @Test
    void refusesAFictionalAssessmentInRealModeBeforeMakingAnHttpCall() throws IOException {
        ObjectNode payload = sharedFixture();
        payload.put("data_mode", "real");

        assertRejectedBeforeHttp(payload);
    }

    @Test
    void acceptsARealAssessmentInRealMode() throws IOException {
        setResponseDataMode("real");

        assertEquals(NutritionResponse.Status.VALID, client(Duration.ofSeconds(2)).recommend(realRequest()).status());
        assertEquals("real", mapper.readTree(receivedBody).path("data_mode").asString());
        assertNull(requestUpgrade);
    }

    @Test
    void refusesAFictionalAnswerToARealRequest() {
        setResponseDataMode("synthetic");

        ApiException error = assertThrows(
                ApiException.class, () -> client(Duration.ofSeconds(2)).recommend(realRequest())
        );

        assertEquals("nutrition_invalid_output", error.getCode());
    }

    @ParameterizedTest
    @CsvSource({
        "ALLERGY_STATUS_UNKNOWN, nutrition_allergy_status_unknown",
        "SCREENING_INCOMPLETE, nutrition_screening_incomplete",
        "private-value, validation_error"
    })
    void passesOnOnlyKnownProfileRules(String rule, String code) {
        responseStatus = 422;
        responseBody = """
                {"error":{"code":"validation_error","message":"private","details":[
                  {"field":"nutrition_profile","rule":"%s","message":"private"}]}}
                """.formatted(rule);

        ApiException error = assertThrows(
                ApiException.class, () -> client(Duration.ofSeconds(2)).recommend(dailyRequest())
        );

        assertEquals(code, error.getCode());
        assertFalse(error.getMessage().contains("private"));
    }

    @Test
    void refusesRemoteAssessmentInSyntheticModeBeforeMakingAnHttpCall() throws IOException {
        ObjectNode payload = sharedFixture();
        ((ObjectNode) payload.path("assessment")).put("source", "remote");

        assertRejectedBeforeHttp(payload);
    }

    private void assertRejectedBeforeHttp(ObjectNode payload) {
        NutritionRequest request = mapper.treeToValue(payload, NutritionRequest.class);
        ApiException error = assertThrows(
                ApiException.class, () -> client(Duration.ofSeconds(2)).recommend(request)
        );

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, error.getStatus());
        assertEquals("validation_error", error.getCode());
        assertNull(requestMethod);
    }

    private void assertInvalidOutput() {
        ApiException error = assertThrows(
                ApiException.class, () -> client(Duration.ofSeconds(2)).recommend(dailyRequest())
        );

        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatus());
        assertEquals("nutrition_invalid_output", error.getCode());
    }

    private NutritionClient client(Duration readTimeout) {
        var uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        return new NutritionClient(new NutritionProperties(true, uri, Duration.ofSeconds(2), readTimeout));
    }

    private NutritionRequest dailyRequest() throws IOException {
        ObjectNode payload = sharedFixture();
        payload.put("plan_type", "daily");
        return mapper.treeToValue(payload, NutritionRequest.class);
    }

    private NutritionRequest realRequest() throws IOException {
        ObjectNode payload = sharedFixture();
        payload.put("plan_type", "daily").put("data_mode", "real");
        ((ObjectNode) payload.path("assessment")).put("source", "remote");
        return mapper.treeToValue(payload, NutritionRequest.class);
    }

    private void setResponseDataMode(String mode) {
        ObjectNode body = (ObjectNode) mapper.readTree(responseBody);
        ((ObjectNode) body.path("metadata")).put("data_mode", mode);
        responseBody = mapper.writeValueAsString(body);
    }

    private ObjectNode sharedFixture() throws IOException {
        var path = Path.of("..", "nutrition", "tests", "fixtures", "recommendation_request.json");
        return (ObjectNode) mapper.readTree(Files.readString(path));
    }

    private void reply(HttpExchange exchange) throws IOException {
        try (exchange) {
            requestMethod = exchange.getRequestMethod();
            requestContentType = exchange.getRequestHeaders().getFirst("Content-Type");
            requestUpgrade = exchange.getRequestHeaders().getFirst("Upgrade");
            receivedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (responseDelayMillis > 0) {
                try {
                    Thread.sleep(responseDelayMillis);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus, body.length);
            exchange.getResponseBody().write(body);
        }
    }
}
