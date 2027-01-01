package com.medicare.backend.nutrition;

import com.jayway.jsonpath.JsonPath;
import com.medicare.backend.entity.enums.RiskLabel;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.nutrition.NutritionRequest.PlanType;
import com.medicare.backend.nutrition.NutritionResponse.Status;
import com.medicare.backend.prediction.PredictionClient;
import com.medicare.backend.prediction.PredictionResponse;
import com.medicare.backend.repository.DietPlanRepository;
import com.medicare.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "nutrition.enabled=true",
        "spring.datasource.url=${NUTRITION_PLAN_TEST_DB_URL:jdbc:h2:mem:nutrition-plan-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE}"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NutritionPlanFlowTest {

    private static final String PATH = "/api/nutrition/plans";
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
    private static final String PROFILE = """
            {
              "objectives":["BALANCED"],"allergyStatus":"DECLARED","allergies":["SOY"],
              "dietaryRestrictions":[],"dislikedFoods":[],"budgetLevel":"MEDIUM","mealsPerDay":3,
              "screening":{
                "diagnosedDiabetes":"no","pregnancy":"unknown","kidneyDisease":"no","eatingDisorder":"no",
                "hypoglycemiaRiskMedication":"no","concerningSymptoms":"no","otherMedicalCondition":"no"
              }
            }
            """;

    @Autowired private MockMvc mvc;
    @Autowired private DietPlanRepository plans;
    @Autowired private UserRepository users;
    @Autowired private JsonMapper mapper;
    @MockitoBean private NutritionClient client;
    @MockitoSpyBean private PredictionClient predictions;

    @Test
    void ownerCanCreateReadPageAndDeleteSavedPrograms() throws Exception {
        var owner = register();
        long assessmentId = setUp(owner);
        var fixture = fixture();
        when(client.recommend(any())).thenAnswer(call -> {
            var request = call.<NutritionRequest>getArgument(0);
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(request.dataMode()).isEqualTo(NutritionRequest.DataMode.REAL);
            assertThat(request.nutritionProfile().allergies()).containsExactly("SOY");
            assertThat(request.nutritionProfile().screening().pregnancy()).isEqualTo(NutritionRequest.Answer.UNKNOWN);
            assertThat(request.patient().age()).isEqualTo(43);
            assertThat(request.patient().weightKg()).isEqualTo(84.0);
            assertThat(request.patient().hba1cPercent()).isEqualTo(5.6);
            // The static placeholder is never presented as a real result
            assertThat(request.assessment().source()).isEqualTo(NutritionRequest.AssessmentSource.STATIC);
            assertThat(request.assessment().preview()).isTrue();
            return validResponse(fixture, request);
        });

        long first = saveDaily(owner, assessmentId);
        var created = generate(owner, assessmentId, "weekly", 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.recommendation.days.length()").value(7))
                .andReturn().getResponse();
        long second = id(created.getContentAsString());
        assertThat(created.getHeader("Location")).isEqualTo(PATH + "/" + second);
        assertThat(plans.findById(second).orElseThrow().getResultData()).startsWith("{");

        mvc.perform(get(PATH).header("Authorization", owner.token()).param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items[0].id").value(second))
                .andExpect(jsonPath("$.items[0].stale").value(false));
        mvc.perform(get(PATH).header("Authorization", owner.token()).param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(first));

        mvc.perform(get(PATH + "/" + second).header("Authorization", owner.token()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.plan.assessmentId").value(assessmentId))
                .andExpect(jsonPath("$.provenance.rulesVersion").value(fixture.metadata().rulesVersion()))
                .andExpect(jsonPath("$.recommendation.saved").value(true));

        mvc.perform(delete(PATH + "/" + second).header("Authorization", owner.token()))
                .andExpect(status().isNoContent());
        mvc.perform(get(PATH + "/" + second).header("Authorization", owner.token()))
                .andExpect(status().isNotFound());
        mvc.perform(delete(PATH + "/" + second).header("Authorization", owner.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void eachRequestUsesTheChosenAssessmentOfTheSignedInUser() throws Exception {
        var first = register();
        long firstAssessment = setUp(first);
        var second = register();
        putProfile(second, 0, PROFILE.replace("SOY", "MILK"));
        when(predictions.predict(any())).thenReturn(
                new PredictionResponse("p-1", "diabetes_risk_model", "1.0.0", "medium", 0.42));
        long older = assess(second, ASSESSMENT.replace("\"weightKg\":84", "\"weightKg\":91"));
        assess(second);
        when(client.recommend(any())).thenReturn(fixture());

        saveDaily(second, older);
        var request = ArgumentCaptor.forClass(NutritionRequest.class);
        verify(client).recommend(request.capture());
        assertThat(request.getValue().patient().weightKg()).isEqualTo(91.0);
        assertThat(request.getValue().nutritionProfile().allergies()).containsExactly("MILK");
        assertThat(request.getValue().assessment().source()).isEqualTo(NutritionRequest.AssessmentSource.REMOTE);
        assertThat(request.getValue().assessment().riskLabel()).isEqualTo(RiskLabel.MEDIUM);
        assertThat(request.getValue().assessment().probability()).isEqualTo(0.42);

        generate(second, firstAssessment, "daily", 1).andExpect(status().isNotFound());
        verify(client, times(1)).recommend(any());
    }

    @ParameterizedTest
    @CsvSource({"REAL, gemini, false, true", "REAL, mock, true, true", "SYNTHETIC, gemini, true, false", ", gemini, true, false"})
    void onlyRealPlansFromTheModelLoseTheDemoLabel(
            NutritionRequest.DataMode mode, String provider, boolean demo, boolean profileUsed) throws Exception {
        var owner = register();
        long assessmentId = setUp(owner);
        var fixture = fixture();
        var m = fixture.metadata();
        when(client.recommend(any())).thenReturn(new NutritionResponse(
                fixture.schemaVersion(), fixture.requestId(), Status.VALID, fixture.planType(), fixture.language(),
                fixture.recommendations(), fixture.days(), fixture.warnings(), fixture.sourceIds(),
                fixture.reasonCodes(), fixture.message(),
                new NutritionResponse.Metadata(provider, m.model(), m.engineVersion(), m.rulesVersion(),
                        m.promptVersion(), m.knowledgeVersion(), m.catalogVersion(), m.generatedAt(), mode)
        ));

        generate(owner, assessmentId, "daily", 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plan.syntheticDemo").value(demo))
                .andExpect(jsonPath("$.recommendation.syntheticDemo").value(demo))
                .andExpect(jsonPath("$.recommendation.profileUsed").value(profileUsed));
        mvc.perform(get(PATH).header("Authorization", owner.token()))
                .andExpect(jsonPath("$.items[0].syntheticDemo").value(demo));
    }

    @Test
    void foreignAssessmentAndForeignPlansAreInvisible() throws Exception {
        var owner = register();
        long assessmentId = setUp(owner);
        var stranger = register();
        putProfile(stranger, 0, PROFILE);
        generate(stranger, assessmentId, "daily", 1).andExpect(status().isNotFound());
        verifyNoInteractions(client);

        when(client.recommend(any())).thenReturn(fixture());
        long id = saveDaily(owner, assessmentId);
        mvc.perform(get(PATH).header("Authorization", stranger.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(get(PATH + "/" + id).header("Authorization", stranger.token()))
                .andExpect(status().isNotFound());
        mvc.perform(delete(PATH + "/" + id).header("Authorization", stranger.token()))
                .andExpect(status().isNotFound());
        assertThat(plans.findById(id)).isPresent();
    }

    @Test
    void adviceAndReferralAreNeverSaved() throws Exception {
        var owner = register();
        long assessmentId = setUp(owner);
        var fixture = fixture();
        when(client.recommend(any())).thenAnswer(call -> {
            var request = call.<NutritionRequest>getArgument(0);
            var status = request.planType() == PlanType.ADVICE ? Status.GENERAL_ONLY : Status.REFERRED;
            return new NutritionResponse(
                    request.schemaVersion(), request.requestId(), status, request.planType(), request.language(),
                    status == Status.GENERAL_ONLY ? List.of("Conseil de démonstration") : List.of(),
                    List.of(), List.of(), List.of(), List.of("SCENARIO_TEST"), null, fixture.metadata()
            );
        });
        generate(owner, assessmentId, "advice", 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation.status").value("GENERAL_ONLY"))
                .andExpect(jsonPath("$.recommendation.saved").value(false))
                .andExpect(jsonPath("$.plan").doesNotExist());
        generate(owner, assessmentId, "daily", 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation.status").value("REFERRED"))
                .andExpect(jsonPath("$.recommendation.saved").value(false));
        mvc.perform(get(PATH).header("Authorization", owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void staleProfileConflictsAndOlderPlanIsMarkedStale() throws Exception {
        var owner = register();
        long assessmentId = assess(owner);
        generate(owner, assessmentId, "daily", 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("nutrition_profile_required"));
        verifyNoInteractions(client);

        putProfile(owner, 0, PROFILE);
        when(client.recommend(any())).thenReturn(fixture());
        long id = saveDaily(owner, assessmentId);
        putProfile(owner, 1, PROFILE.replace("SOY", "PEANUT"));
        generate(owner, assessmentId, "daily", 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("nutrition_profile_version_conflict"));
        mvc.perform(get(PATH + "/" + id).header("Authorization", owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan.profileVersion").value(1))
                .andExpect(jsonPath("$.plan.stale").value(true));
    }

    @Test
    void profileChangeDuringHttpCallPreventsSavingAnOutdatedResult() throws Exception {
        var owner = register();
        long assessmentId = setUp(owner);
        var fixture = fixture();
        when(client.recommend(any())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            try (var executor = Executors.newSingleThreadExecutor()) {
                executor.submit(() -> {
                    putProfile(owner, 1, PROFILE.replace("SOY", "PEANUT"));
                    return null;
                }).get(15, TimeUnit.SECONDS);
            }
            return fixture;
        });
        generate(owner, assessmentId, "daily", 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("nutrition_profile_version_conflict"));
        mvc.perform(get(PATH).header("Authorization", owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void accountDeletionCascadesToPlans() throws Exception {
        var owner = register();
        long assessmentId = setUp(owner);
        when(client.recommend(any())).thenReturn(fixture());
        long id = saveDaily(owner, assessmentId);
        var user = users.findByEmailIgnoreCase(owner.email()).orElseThrow();
        mvc.perform(delete("/api/account").header("Authorization", owner.token()))
                .andExpect(status().isNoContent());
        assertThat(users.findById(user.getId())).isEmpty();
        assertThat(plans.findById(id)).isEmpty();
    }

    @Test
    void providerFailureIsPropagatedAndSavesNothing() throws Exception {
        var owner = register();
        long assessmentId = setUp(owner);
        when(client.recommend(any())).thenThrow(new ApiException(
                HttpStatus.GATEWAY_TIMEOUT, "nutrition_timeout", "The Nutrition request timed out."));
        generate(owner, assessmentId, "daily", 1)
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.error.code").value("nutrition_timeout"));
        mvc.perform(get(PATH).header("Authorization", owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void historyRequiresAuthenticationAndChecksPagination() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH).header("Authorization", register().token()).param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("invalid_parameter"));
        verifyNoInteractions(client);
    }

    private NutritionResponse fixture() throws Exception {
        return mapper.readValue(new ClassPathResource("nutrition/daily-response.json")
                .getContentAsString(StandardCharsets.UTF_8), NutritionResponse.class);
    }

    private NutritionResponse validResponse(NutritionResponse fixture, NutritionRequest request) {
        List<NutritionResponse.Day> days = request.planType() == PlanType.WEEKLY
                ? IntStream.rangeClosed(1, 7)
                        .mapToObj(day -> new NutritionResponse.Day(day, fixture.days().getFirst().meals()))
                        .toList()
                : fixture.days();
        return new NutritionResponse(
                request.schemaVersion(), request.requestId(), Status.VALID, request.planType(), request.language(),
                fixture.recommendations(), days, fixture.warnings(), fixture.sourceIds(),
                fixture.reasonCodes(), fixture.message(), fixture.metadata()
        );
    }

    private long setUp(Account owner) throws Exception {
        putProfile(owner, 0, PROFILE);
        return assess(owner);
    }

    private long saveDaily(Account owner, long assessmentId) throws Exception {
        return id(generate(owner, assessmentId, "daily", 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plan.syntheticDemo").value(true))
                .andExpect(jsonPath("$.recommendation.saved").value(true))
                .andReturn().getResponse().getContentAsString());
    }

    private long id(String json) {
        return JsonPath.<Number>read(json, "$.plan.id").longValue();
    }

    private ResultActions generate(Account account, long assessmentId, String planType, long version) throws Exception {
        return mvc.perform(post(PATH).header("Authorization", account.token()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"assessmentId":%d,"planType":"%s","profileVersion":%d}
                        """.formatted(assessmentId, planType, version)));
    }

    private void putProfile(Account account, long version, String profile) throws Exception {
        mvc.perform(put("/api/nutrition/profile").header("Authorization", account.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version":%d,"profile":%s}
                                """.formatted(version, profile)))
                .andExpect(status().isOk());
    }

    private long assess(Account owner) throws Exception {
        return assess(owner, ASSESSMENT);
    }

    private long assess(Account owner, String assessment) throws Exception {
        String response = mvc.perform(post("/api/assessments").header("Authorization", owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(assessment))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(response, "$.id").longValue();
    }

    private Account register() throws Exception {
        String email = "nutrition-plan-" + UUID.randomUUID() + "@example.test";
        String response = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password1"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Account(email, "Bearer " + JsonPath.read(response, "$.token"));
    }

    private record Account(String email, String token) {}
}
