package com.medicare.backend.nutrition;

import com.jayway.jsonpath.JsonPath;
import com.medicare.backend.repository.NutritionProfileRepository;
import com.medicare.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NutritionProfileFlowTest {

    private static final String PATH = "/api/nutrition/profile";
    private static final String PROFILE = """
            {
              "objectives":["BALANCED","PREVENTION"], "allergyStatus":"DECLARED", "allergies":["PEANUT"],
              "dietaryRestrictions":["HALAL"], "dislikedFoods":[], "budgetLevel":"LOW", "budgetMad":35.5,
              "cuisine":"moroccan", "cookingTimeMinutes":30, "mealsPerDay":3,
              "screening":{
                "diagnosedDiabetes":"no", "pregnancy":"unknown", "kidneyDisease":"no", "eatingDisorder":"no",
                "hypoglycemiaRiskMedication":"no", "concerningSymptoms":"no", "otherMedicalCondition":"no"
              }
            }
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private NutritionProfileRepository profiles;

    @Autowired
    private UserRepository users;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void configureReadUpdateAndRejectAnOutdatedVersion() throws Exception {
        String email = newEmail();
        String token = register(email);
        mvc.perform(get(PATH).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.configured").value(false))
                .andExpect(jsonPath("$.version").value(0));

        mvc.perform(put(PATH).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(0, PROFILE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.updatedAt").exists());
        String storedJson = jdbc.queryForObject("""
                SELECT CAST(p.profile_data AS VARCHAR)
                FROM nutrition_profiles p JOIN users u ON u.id = p.user_id
                WHERE u.email = ?
                """, String.class, email);
        assertThat(storedJson).startsWith("{");
        assertThat(JsonPath.<String>read(storedJson, "$.screening.pregnancy")).isEqualTo("unknown");

        mvc.perform(get(PATH).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.budgetMad").value(35.5))
                .andExpect(jsonPath("$.profile.language").value("fr"))
                .andExpect(jsonPath("$.profile.screening.pregnancy").value("unknown"))
                .andExpect(jsonPath("$.profile.allergies[0]").value("PEANUT"));

        mvc.perform(put(PATH).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, PROFILE.replace("\"mealsPerDay\":3", "\"mealsPerDay\":4"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.profile.mealsPerDay").value(4));

        mvc.perform(put(PATH).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(1, PROFILE)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("nutrition_profile_version_conflict"));

        mvc.perform(get(PATH).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.profile.mealsPerDay").value(4));
    }

    @Test
    void profileReadsAndWritesAreScopedToTheAuthenticatedAccount() throws Exception {
        String first = register(newEmail());
        String second = register(newEmail());

        mvc.perform(put(PATH).header("Authorization", first).contentType(MediaType.APPLICATION_JSON)
                        .content(body(0, PROFILE))).andExpect(status().isOk());
        mvc.perform(get(PATH).header("Authorization", second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false));

        mvc.perform(put(PATH).header("Authorization", second).contentType(MediaType.APPLICATION_JSON)
                        .content(body(0, PROFILE.replace("PEANUT", "SOY"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.allergies[0]").value("SOY"));

        mvc.perform(get(PATH).header("Authorization", first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.allergies[0]").value("PEANUT"));
    }

    @Test
    void invalidProfileIsNotSaved() throws Exception {
        String token = register(newEmail());
        mvc.perform(put(PATH).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(0, PROFILE.replace("\"mealsPerDay\":3", "\"mealsPerDay\":2"))))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.details[0].field").value("profile.mealsPerDay"));

        mvc.perform(put(PATH).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(0, PROFILE.replace("\"budgetMad\":35.5", "\"budgetMad\":100000000"))))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.details[0].field").value("profile.budgetMad"));

        mvc.perform(get(PATH).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false));
    }

    @Test
    void incompatibleObjectivesHaveAFieldError() throws Exception {
        String token = register(newEmail());
        String incompatible = PROFILE.replace("\"BALANCED\",\"PREVENTION\"", "\"WEIGHT_MAINTENANCE\",\"WEIGHT_LOSS\"");
        mvc.perform(put(PATH).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(0, incompatible)))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.details[0].field").value("profile.objectives"))
                .andExpect(jsonPath("$.error.details[0].rule").value("incompatible_objectives"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"declared_empty", "none_with_allergy"})
    void inconsistentAllergyDeclarationIsRejected(String scenario) throws Exception {
        String token = register(newEmail());
        String invalid = "declared_empty".equals(scenario)
                ? PROFILE.replace("[\"PEANUT\"]", "[]") : PROFILE.replace("\"DECLARED\"", "\"NONE\"");
        mvc.perform(put(PATH).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(0, invalid)))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.details[0].field").value("profile.allergies"));
    }

    @Test
    void unauthenticatedRequestsCannotAccessProfiles() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(put(PATH).contentType(MediaType.APPLICATION_JSON).content(body(0, PROFILE)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aDisabledAccountCannotUseAnExistingTokenToAccessTheProfile() throws Exception {
        String email = newEmail();
        String token = register(email);
        var user = users.findByEmailIgnoreCase(email).orElseThrow();
        user.setEnabled(false);
        users.save(user);

        mvc.perform(get(PATH).header("Authorization", token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("account_disabled"));
        mvc.perform(put(PATH).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(0, PROFILE)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("account_disabled"));
        assertThat(profiles.findByUserId(user.getId())).isEmpty();
    }

    @Test
    void deletingTheAccountRemovesTheStoredProfile() throws Exception {
        String email = newEmail();
        String token = register(email);
        long userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();
        mvc.perform(put(PATH).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(0, PROFILE))).andExpect(status().isOk());
        assertThat(profiles.findByUserId(userId)).isPresent();

        mvc.perform(delete("/api/account").header("Authorization", token))
                .andExpect(status().isNoContent());
        assertThat(profiles.findByUserId(userId)).isEmpty();
    }

    @Test
    void concurrentInitialWritesYieldOneSuccessAndOneVersionConflict() throws Exception {
        String email = newEmail();
        String token = register(email);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> putAfterStart(start, token, PROFILE));
            var second = pool.submit(() -> putAfterStart(start, token, PROFILE.replace("PEANUT", "SOY")));
            start.countDown();
            assertThat(new int[]{first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(200, 409);
        }
        mvc.perform(get(PATH).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
    }

    private int putAfterStart(CountDownLatch start, String token, String profile) throws Exception {
        start.await();
        return mvc.perform(put(PATH).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(body(0, profile))).andReturn().getResponse().getStatus();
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

    private String newEmail() {
        return "nutrition-profile-" + UUID.randomUUID() + "@example.test";
    }

    private String body(long version, String profile) {
        return """
                {"version":%d,"profile":%s}
                """.formatted(version, profile);
    }
}
