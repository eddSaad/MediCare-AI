package com.medicare.backend;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Registration, login and its limit, tokens and admin routes. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class AuthFlowTest {

    @Autowired private MockMvc mvc;
    @Autowired private JwtEncoder jwtEncoder;

    @Test
    void registrationThenLogin() throws Exception {
        String email = email();
        send("/api/auth/register", email.toUpperCase(), "Password1")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.role").value("USER"))
                .andExpect(jsonPath("$.user.password").doesNotExist());
        send("/api/auth/register", email, "Password1")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("email_taken"));

        String body = send("/api/auth/login", email, "Password1").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/account").header("Authorization", "Bearer " + JsonPath.read(body, "$.token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @ParameterizedTest
    @CsvSource({"not-an-email, Password1, email", "a@example.test, Short1, password", "a@example.test, NoDigitHere, password"})
    void invalidRegistrationIsRefused(String email, String password, String field) throws Exception {
        send("/api/auth/register", email, password)
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.error.details[0].field").value(field));
    }

    @Test
    void aVisitorCannotChooseTheAdminRole() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password1\",\"role\":\"ADMIN\"}".formatted(email())))
                .andExpect(jsonPath("$.user.role").value("USER"));
    }

    @Test
    void theLoginLimitGivesTheSameAnswersForAnUnknownAccount() throws Exception {
        String known = email();
        String unknown = email();
        send("/api/auth/register", known, "Password1").andExpect(status().isCreated());

        for (int attempt = 1; attempt <= 6; attempt++) {
            var expected = attempt <= 5 ? status().isUnauthorized() : status().isTooManyRequests();
            String first = send("/api/auth/login", known, "Wrong1234").andExpect(expected)
                    .andReturn().getResponse().getContentAsString();
            send("/api/auth/login", unknown, "Wrong1234").andExpect(expected).andExpect(content().json(first));
        }
        // Blocked even with the right password or another spelling of the email, but not from another address
        send("/api/auth/login", " " + known.toUpperCase(), "Password1").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("too_many_logins"));
        mvc.perform(login(known, "Password1").with(request -> {
            request.setRemoteAddr("203.0.113.7");
            return request;
        })).andExpect(status().isOk());
    }

    @Test
    void aSuccessfulLoginClearsTheFailures() throws Exception {
        String email = email();
        send("/api/auth/register", email, "Password1").andExpect(status().isCreated());
        for (int round = 0; round < 2; round++) {
            for (int attempt = 0; attempt < 4; attempt++) {
                send("/api/auth/login", email, "Wrong1234").andExpect(status().isUnauthorized());
            }
            send("/api/auth/login", email, "Password1").andExpect(status().isOk());
        }
    }

    @Test
    void anExpiredTokenIsRefused() throws Exception {
        // More than the 60 s clock tolerance of the decoder
        callAccount(token(Instant.now().minusSeconds(120))).andExpect(status().isUnauthorized());
        // Same token, still valid in time: the signature and the format are the right ones
        callAccount(token(Instant.now().plusSeconds(120))).andExpect(status().isOk());
    }

    @Test
    void aModifiedOrUnsignedTokenIsRefused() throws Exception {
        String[] parts = token(Instant.now().plusSeconds(120)).split("\\.");
        String admin = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8).replace("USER", "ADMIN");
        String forged = encode(admin);

        callAccount(parts[0] + "." + forged + "." + parts[2]).andExpect(status().isUnauthorized());
        callAccount(encode("{\"alg\":\"none\"}") + "." + forged + ".").andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "a.b.c"})
    void aMalformedTokenIsRefused(String token) throws Exception {
        callAccount(token).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource({"GET, /users", "GET, /users/1", "GET, /stats", "PATCH, /users/1/status", "PATCH, /users/1/role"})
    void adminRoutesNeedTheAdminRole(String method, String path) throws Exception {
        String user = registerToken(email());
        String body = path.endsWith("role") ? "{\"role\":\"ADMIN\"}" : "{\"enabled\":false}";
        mvc.perform(request(HttpMethod.valueOf(method), "/api/admin" + path).header("Authorization", user)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(request(HttpMethod.valueOf(method), "/api/admin" + path)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
    }

    @Test
    void emailsAreNotLogged(CapturedOutput output) throws Exception {
        String email = email();
        send("/api/auth/register", email, "Password1").andExpect(status().isCreated());
        send("/api/auth/login", email, "Wrong1234").andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\"}".formatted(email))).andExpect(status().isAccepted());

        assertThat(output).contains("Password reset requested").doesNotContain(email);
    }

    private ResultActions callAccount(String token) throws Exception {
        return mvc.perform(get("/api/account").header("Authorization", "Bearer " + token));
    }

    /** Token signed by the application for a new user, with a chosen end. */
    private String token(Instant expiresAt) throws Exception {
        String body = send("/api/auth/register", email(), "Password1").andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(body, "$.user.id");
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("medicare-ai").issuedAt(expiresAt.minusSeconds(600))
                .expiresAt(expiresAt).subject(id.toString()).claim("role", "USER").build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private String registerToken(String email) throws Exception {
        String body = send("/api/auth/register", email, "Password1").andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.token");
    }

    private ResultActions send(String path, String email, String password) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json(email, password)));
    }

    private MockHttpServletRequestBuilder login(String email, String password) {
        return post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json(email, password));
    }

    private static String json(String email, String password) {
        return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
    }

    private static String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String email() {
        return "auth-" + UUID.randomUUID() + "@example.test";
    }
}
