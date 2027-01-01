package com.medicare.backend;

import com.jayway.jsonpath.JsonPath;
import com.medicare.backend.repository.HealthRecordRepository;
import com.medicare.backend.repository.LabTestRepository;
import com.medicare.backend.repository.RiskAssessmentRepository;
import com.medicare.backend.repository.UserProfileRepository;
import com.medicare.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lab tests, separation between users and account deletion. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserDataFlowTest {

    private static final String LAB_TEST = "{\"type\":\"HBA1C\",\"value\":5.9,\"takenOn\":\"2026-01-10\",\"note\":\"  \"}";
    private static final String ASSESSMENT = """
            {
              "age": 43, "gender": "MALE", "educationLevel": "UNIVERSITY_DEGREE",
              "heightCm": 178, "weightKg": 84, "waistCm": 95, "hipCm": 99,
              "toldHighBloodPressure": true, "toldHighCholesterol": false, "takingCholesterolMedication": false,
              "sleepHours": 7.5, "everSmoked": false, "vigorousActivityFrequency": 0,
              "hba1c": 5.6, "fastingGlucose": 113
            }
            """;

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private UserProfileRepository profiles;
    @Autowired private HealthRecordRepository records;
    @Autowired private LabTestRepository labTests;
    @Autowired private RiskAssessmentRepository assessments;

    @Test
    void labTestCanBeAddedChangedAndDeleted() throws Exception {
        String user = register(email());
        long id = create(user, "/api/lab-tests", LAB_TEST);

        call("PUT", "/api/lab-tests/" + id, user, "{\"type\":\"FASTING_GLUCOSE\",\"value\":130,\"takenOn\":\"2026-02-10\",\"note\":\" À jeun \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unit").value("mg/dL"))
                .andExpect(jsonPath("$.note").value("À jeun"));
        call("GET", "/api/lab-tests", user, null)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].value").value(130.0));
        call("DELETE", "/api/lab-tests/" + id, user, null).andExpect(status().is2xxSuccessful());
        call("GET", "/api/lab-tests", user, null).andExpect(jsonPath("$.length()").value(0));
    }

    @ParameterizedTest
    @CsvSource({"HBA1C, 2.9, 0, value", "HBA1C, 20.1, 0, value", "FASTING_GLUCOSE, 601, 0, value", "HBA1C, 6, 1, takenOn"})
    void invalidLabTestIsRefused(String type, double value, int daysFromNow, String field) throws Exception {
        String user = register(email());
        call("POST", "/api/lab-tests", user, "{\"type\":\"%s\",\"value\":%s,\"takenOn\":\"%s\"}"
                .formatted(type, value, LocalDate.now().plusDays(daysFromNow)))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.details[0].field").value(field));
        call("GET", "/api/lab-tests", user, null).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void theDataOfAnotherUserIsNeverFound() throws Exception {
        String owner = register(email());
        String stranger = register(email());
        long labTest = create(owner, "/api/lab-tests", LAB_TEST);
        long assessment = create(owner, "/api/assessments", ASSESSMENT);
        Integer record = JsonPath.read(call("GET", "/api/health-records", owner, null)
                .andReturn().getResponse().getContentAsString(), "$[0].id");

        call("GET", "/api/health-records/" + record, owner, null).andExpect(status().isOk());
        call("GET", "/api/health-records/" + record, stranger, null).andExpect(status().isNotFound());
        call("GET", "/api/assessments/" + assessment, stranger, null).andExpect(status().isNotFound());
        call("PUT", "/api/lab-tests/" + labTest, stranger, LAB_TEST.replace("5.9", "9")).andExpect(status().isNotFound());
        call("DELETE", "/api/lab-tests/" + labTest, stranger, null).andExpect(status().isNotFound());
        for (String list : new String[]{"/api/lab-tests", "/api/health-records", "/api/assessments"}) {
            call("GET", list, stranger, null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        }
        call("GET", "/api/lab-tests", owner, null).andExpect(jsonPath("$[0].value").value(5.9));
    }

    @Test
    void deletingAnAccountRemovesItsDataOnly() throws Exception {
        String email = email();
        String user = register(email);
        String other = register(email());
        long labTest = create(user, "/api/lab-tests", LAB_TEST);
        long assessment = create(user, "/api/assessments", ASSESSMENT);
        long kept = create(other, "/api/lab-tests", LAB_TEST);
        long userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();
        long recordId = assessments.findByIdAndUserId(assessment, userId).orElseThrow().getHealthRecord().getId();

        call("DELETE", "/api/account", user, null).andExpect(status().isNoContent());

        assertThat(users.findById(userId)).isEmpty();
        assertThat(profiles.findByUserId(userId)).isEmpty();
        assertThat(labTests.findById(labTest)).isEmpty();
        assertThat(assessments.findById(assessment)).isEmpty();
        assertThat(records.findById(recordId)).isEmpty();
        assertThat(labTests.findById(kept)).isPresent();
        // The token is still valid in time, but its account is gone
        call("GET", "/api/account", user, null).andExpect(status().isUnauthorized());
        call("POST", "/api/auth/login", null, "{\"email\":\"%s\",\"password\":\"Password1\"}".formatted(email))
                .andExpect(status().isUnauthorized());
    }

    private long create(String token, String path, String body) throws Exception {
        return JsonPath.<Number>read(call("POST", path, token, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id").longValue();
    }

    private ResultActions call(String method, String path, String token, String body) throws Exception {
        var request = request(HttpMethod.valueOf(method), path);
        if (token != null) request.header("Authorization", token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(request);
    }

    private String register(String email) throws Exception {
        String body = call("POST", "/api/auth/register", null, "{\"email\":\"%s\",\"password\":\"Password1\"}".formatted(email))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.token");
    }

    private static String email() {
        return "data-" + UUID.randomUUID() + "@example.test";
    }
}
