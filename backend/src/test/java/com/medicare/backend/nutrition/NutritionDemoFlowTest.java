package com.medicare.backend.nutrition;

import com.jayway.jsonpath.JsonPath;
import com.medicare.backend.repository.UserRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NutritionDemoFlowTest {

    private static final String PATH = "/api/nutrition/demo/recommend";
    private static final String ASSESSMENT = """
            {
              "age":43, "gender":"MALE", "educationLevel":"UNIVERSITY_DEGREE",
              "heightCm":178, "weightKg":84, "waistCm":95, "hipCm":99,
              "toldHighBloodPressure":true, "toldHighCholesterol":false, "takingCholesterolMedication":false,
              "sleepHours":7.5, "everSmoked":true, "currentSmoking":"NOT_AT_ALL",
              "vigorousActivityFrequency":3, "vigorousActivityUnit":"WEEK", "vigorousActivityMinutes":45,
              "hba1c":5.6, "fastingGlucose":113
            }
            """;
    private static final AtomicReference<String> UPSTREAM_REQUEST = new AtomicReference<>();
    private static final AtomicInteger UPSTREAM_STATUS = new AtomicInteger(200);
    private static final HttpServer UPSTREAM = startUpstream();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository users;

    @DynamicPropertySource
    static void enableDemo(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url",
                () -> "jdbc:h2:mem:nutrition-demo-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE");
        properties.add("nutrition.enabled", () -> true);
        properties.add("nutrition.base-url", () -> "http://127.0.0.1:" + UPSTREAM.getAddress().getPort());
    }

    @BeforeEach
    void resetUpstream() {
        UPSTREAM_REQUEST.set(null);
        UPSTREAM_STATUS.set(200);
    }

    @AfterAll
    static void stopUpstream() {
        UPSTREAM.stop(0);
    }

    @Test
    void ownerReceivesAnUnsavedDemoFromASyntheticUpstreamPayload() throws Exception {
        String owner = register();
        long id = assess(owner);
        String responseBody = mvc.perform(post(PATH).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(body(id)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.status").value("VALID"))
                .andExpect(jsonPath("$.syntheticDemo").value(true))
                .andExpect(jsonPath("$.saved").value(false))
                .andExpect(jsonPath("$.provider").value("mock"))
                .andExpect(jsonPath("$.planType").value("daily"))
                .andExpect(jsonPath("$.days[0].meals.length()").value(3))
                .andExpect(jsonPath("$.days[0].meals[0].ingredients[0].foodId").value("F001"))
                .andReturn().getResponse().getContentAsString();

        var outbound = JsonPath.parse(UPSTREAM_REQUEST.get());
        assertThat(outbound.<String>read("$.data_mode")).isEqualTo("synthetic");
        assertThat(outbound.<String>read("$.assessment.source")).isEqualTo("synthetic");
        assertThat(outbound.<Boolean>read("$.assessment.preview")).isFalse();
        assertThat(outbound.<Integer>read("$.patient.age")).isEqualTo(42);
        assertThat(outbound.<Number>read("$.patient.weight_kg").doubleValue()).isEqualTo(85.0);
        assertThat(outbound.<Map<String, Object>>read("$.patient"))
                .doesNotContainKeys("hba1c_percent", "fasting_glucose_mg_dl");
        assertThat(outbound.<Map<String, Object>>read("$")).doesNotContainKeys(
                "assessmentId", "assessment_id", "profileVersion", "user_id", "email", "token"
        );
        String requestId = outbound.read("$.request_id");
        assertThat(UUID.fromString(requestId).version()).isEqualTo(4);
        assertThat(JsonPath.<String>read(responseBody, "$.requestId")).isEqualTo(requestId);
    }

    @Test
    void foreignAssessmentReturnsNotFoundWithoutCallingNutrition() throws Exception {
        long id = assess(register());
        mvc.perform(post(PATH).header("Authorization", register()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(id)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("not_found"));
        assertThat(UPSTREAM_REQUEST.get()).isNull();
    }

    @Test
    void missingAssessmentReturnsTheSameNotFoundError() throws Exception {
        mvc.perform(post(PATH).header("Authorization", register()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Long.MAX_VALUE)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("not_found"));
        assertThat(UPSTREAM_REQUEST.get()).isNull();
    }

    @Test
    void guestIsRejectedBeforeAnyUpstreamCall() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body(1)))
                .andExpect(status().isUnauthorized());
        assertThat(UPSTREAM_REQUEST.get()).isNull();
    }

    @Test
    void invalidAssessmentIdIsRejectedBeforeAnyUpstreamCall() throws Exception {
        mvc.perform(post(PATH).header("Authorization", register()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(0)))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.details[0].field").value("assessmentId"));
        assertThat(UPSTREAM_REQUEST.get()).isNull();
    }

    @Test
    void aPreviouslyIssuedTokenCannotBeUsedAfterAccountDeactivation() throws Exception {
        String email = "nutrition-disabled@example.test";
        String owner = register(email);
        long id = assess(owner);
        var user = users.findByEmailIgnoreCase(email).orElseThrow();
        user.setEnabled(false);
        users.save(user);

        mvc.perform(post(PATH).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content(body(id)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("account_disabled"));
        assertThat(UPSTREAM_REQUEST.get()).isNull();
    }

    @Test
    void upstreamErrorUsesTheExistingSanitizedApiEnvelope() throws Exception {
        UPSTREAM_STATUS.set(503);
        String owner = register();
        mvc.perform(post(PATH).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content(body(assess(owner))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("nutrition_unavailable"))
                .andExpect(jsonPath("$.error.message").value("The Nutrition service is unavailable."));
        assertThat(UPSTREAM_REQUEST.get()).isNotNull();
    }

    private String register() throws Exception {
        return register("nutrition-" + UUID.randomUUID() + "@example.test");
    }

    private String register(String email) throws Exception {
        String response = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password1"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(response, "$.token");
    }

    private long assess(String token) throws Exception {
        String response = mvc.perform(post("/api/assessments").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(ASSESSMENT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.preview").value(true))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(response, "$.id").longValue();
    }

    private String body(long assessmentId) {
        return """
                {"assessmentId":%d,"planType":"daily"}
                """.formatted(assessmentId);
    }

    private static HttpServer startUpstream() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            String fixture = new ClassPathResource("nutrition/daily-response.json")
                    .getContentAsString(StandardCharsets.UTF_8);
            server.createContext("/api/v1/nutrition/recommend", exchange -> reply(exchange, fixture));
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to start the Nutrition HTTP test service", exception);
        }
    }

    private static void reply(HttpExchange exchange, String fixture) throws IOException {
        try (exchange) {
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            UPSTREAM_REQUEST.set(request);
            int status = UPSTREAM_STATUS.get();
            String body;
            if (status == 200) {
                String requestId = JsonPath.read(request, "$.request_id");
                body = fixture.replace("demo-001", requestId);
            } else {
                body = "{\"message\":\"private upstream details\"}";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }
}
