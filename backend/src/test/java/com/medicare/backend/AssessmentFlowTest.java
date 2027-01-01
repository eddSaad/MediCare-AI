package com.medicare.backend;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end journey through the API: register, profile, lab test, prefill, assessment, admin. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssessmentFlowTest {

    private static final String ASSESSMENT = """
            {
              "age": 43, "gender": "MALE", "educationLevel": "UNIVERSITY_DEGREE",
              "heightCm": 178, "weightKg": 84, "waistCm": 95, "hipCm": 99,
              "toldHighBloodPressure": true, "toldHighCholesterol": false, "takingCholesterolMedication": false,
              "sleepHours": 7.5, "everSmoked": true, "currentSmoking": "NOT_AT_ALL",
              "vigorousActivityFrequency": 3, "vigorousActivityUnit": "WEEK", "vigorousActivityMinutes": 45,
              "hba1c": 5.6, "fastingGlucose": 113
            }
            """;

    @Autowired
    private MockMvc mvc;

    @Test
    void userCanCompleteAnAssessmentJourney() throws Exception {
        String token = register("salma@test.ma");

        // Profile starts empty, then is completed
        mvc.perform(get("/api/profile").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completionPercent").value(0));
        mvc.perform(put("/api/profile").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName": "Salma", "lastName": "Benali", "birthDate": "1980-03-14",
                                 "gender": "FEMALE", "educationLevel": "BACCALAUREAT"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completionPercent").value(71));

        // Lab test out of range is rejected, a valid one is saved
        mvc.perform(post("/api/lab-tests").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\": \"HBA1C\", \"value\": 42, \"takenOn\": \"2026-01-10\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.code").value("validation_error"));
        mvc.perform(post("/api/lab-tests").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\": \"HBA1C\", \"value\": 5.9, \"takenOn\": \"2026-01-10\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unit").value("%"));

        // First prefill: personal data from the profile, HbA1c from the lab test
        mvc.perform(get("/api/assessments/prefill").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.values.gender").value("FEMALE"))
                .andExpect(jsonPath("$.values.hba1c").value(5.9))
                .andExpect(jsonPath("$.lastRecordAt").doesNotExist());

        // Smoker without current smoking status breaks the skip pattern
        mvc.perform(post("/api/assessments").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(ASSESSMENT.replace("\"currentSmoking\": \"NOT_AT_ALL\",", "")))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.details[0].field").value("currentSmoking"));

        // Valid assessment: static model answers 0.0 in preview mode
        mvc.perform(post("/api/assessments").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(ASSESSMENT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.probability").value(0.0))
                .andExpect(jsonPath("$.preview").value(true))
                .andExpect(jsonPath("$.diabetesRangeTests").isEmpty())
                .andExpect(jsonPath("$.healthRecord.weightKg").value(84.0));

        // History and next prefill use the saved record
        mvc.perform(get("/api/assessments").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/assessments/prefill").header("Authorization", token))
                .andExpect(jsonPath("$.values.weightKg").value(84.0))
                .andExpect(jsonPath("$.lastRecordAt").exists());

        // Regular users cannot reach admin endpoints
        mvc.perform(get("/api/admin/stats").header("Authorization", token))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource(value = {
            "6.4 | 125 | []",
            "6.5 | 125 | [HBA1C]",
            "6.4 | 126 | [FASTING_GLUCOSE]",
            "9.0 | 200 | [HBA1C, FASTING_GLUCOSE]"
    }, delimiter = '|')
    void labValuesInTheDiabetesRangeAreReported(String hba1c, String glucose, String expected) throws Exception {
        String token = register("range-%s-%s@test.ma".formatted(hba1c, glucose));

        String body = mvc.perform(post("/api/assessments").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content(ASSESSMENT.replace("\"hba1c\": 5.6", "\"hba1c\": " + hba1c)
                                .replace("\"fastingGlucose\": 113", "\"fastingGlucose\": " + glucose)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        List<String> tests = JsonPath.read(body, "$.diabetesRangeTests");
        assertEquals(expected, "[" + String.join(", ", tests) + "]");
    }

    @Test
    void adminCanManageUsers() throws Exception {
        register("karim@test.ma");
        String admin = login("admin@test.ma", "Admin12345");

        String page = mvc.perform(get("/api/admin/users").param("search", "karim").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andReturn().getResponse().getContentAsString();
        Integer userId = JsonPath.read(page, "$.content[0].id");

        mvc.perform(patch("/api/admin/users/" + userId + "/status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        // Disabled account can no longer sign in
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"karim@test.ma\", \"password\": \"Password1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("account_disabled"));
    }

    private String register(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"password\": \"Password1\"}".formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.token");
    }

    private String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.token");
    }
}
