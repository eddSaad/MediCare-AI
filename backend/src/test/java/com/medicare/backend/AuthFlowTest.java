package com.medicare.backend;

import com.jayway.jsonpath.JsonPath;
import com.medicare.backend.entity.User;
import com.medicare.backend.entity.enums.Role;
import com.medicare.backend.repository.UserRepository;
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
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Registration, login and its limit, tokens, account changes and admin routes. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class AuthFlowTest {

    private static final List<String> PRIVATE_LISTS = List.of(
            "/api/account", "/api/profile", "/api/assessments", "/api/health-records", "/api/lab-tests", "/api/nutrition/plans");

    @Autowired private MockMvc mvc;
    @Autowired private JwtEncoder jwtEncoder;
    @Autowired private JwtDecoder jwtDecoder;
    @Autowired private UserRepository users;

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
    void aPasswordIsLimitedTo72Bytes() throws Exception {
        String email = email();
        // "é" takes two bytes: 37 characters, 73 bytes
        for (String tooLong : List.of("1" + "a".repeat(72), "1" + "é".repeat(36))) {
            send("/api/auth/register", email, tooLong).andExpect(status().is(422))
                    .andExpect(jsonPath("$.error.details[0].field").value("password"))
                    .andExpect(jsonPath("$.error.details[0].rule").value("max_bytes"));
        }
        String longest = "12" + "é".repeat(35);
        send("/api/auth/register", email, longest).andExpect(status().isCreated());
        String body = send("/api/auth/login", email, longest).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        call("PUT", "/api/account/password", "Bearer " + JsonPath.read(body, "$.token"), passwords(longest, "1" + "a".repeat(72)))
                .andExpect(status().is(422)).andExpect(jsonPath("$.error.details[0].field").value("newPassword"));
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
    void aDisabledAdminLosesAccessAtOnce() throws Exception {
        String email = email();
        String admin = adminToken(email);
        call("GET", "/api/admin/users", admin, null).andExpect(status().isOk());

        change(email, user -> user.setEnabled(false));
        call("GET", "/api/admin/users", admin, null).andExpect(status().isUnauthorized());
        call("GET", "/api/account", admin, null).andExpect(status().isUnauthorized());
    }

    @Test
    void aDemotedAdminBecomesANormalUserAtOnce() throws Exception {
        String email = email();
        String admin = adminToken(email);

        change(email, user -> user.setRole(Role.USER));
        call("GET", "/api/admin/users", admin, null).andExpect(status().isForbidden());
        call("GET", "/api/account", admin, null).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void aPromotedUserDoesNotNeedANewToken() throws Exception {
        String email = email();
        String user = registerToken(email);
        call("GET", "/api/admin/users", user, null).andExpect(status().isForbidden());

        change(email, account -> account.setRole(Role.ADMIN));
        call("GET", "/api/admin/users", user, null).andExpect(status().isOk());
    }

    @Test
    void aDisabledUserLosesAccessUntilEnabledAgain() throws Exception {
        String email = email();
        String user = registerToken(email);

        change(email, account -> account.setEnabled(false));
        for (String path : PRIVATE_LISTS) {
            call("GET", path, user, null).andExpect(status().isUnauthorized());
        }
        change(email, account -> account.setEnabled(true));
        call("GET", "/api/assessments", user, null).andExpect(status().isOk());
    }

    @Test
    void aDeletedUserLosesAccess() throws Exception {
        String user = registerToken(email());
        call("DELETE", "/api/account", user, null).andExpect(status().isNoContent());
        for (String path : PRIVATE_LISTS) {
            call("GET", path, user, null).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void anAdminCannotChangeTheirOwnRoleOrStatus() throws Exception {
        String email = email();
        String admin = adminToken(email);
        String own = "/api/admin/users/" + users.findByEmailIgnoreCase(email).orElseThrow().getId();

        call("PATCH", own + "/role", admin, "{\"role\":\"USER\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("self_change"));
        call("PATCH", own + "/status", admin, "{\"enabled\":false}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("self_change"));
        User unchanged = users.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(unchanged.getRole()).isEqualTo(Role.ADMIN);
        assertThat(unchanged.isEnabled()).isTrue();
    }

    @Test
    void thePasswordCanBeChanged() throws Exception {
        String email = email();
        String user = registerToken(email);

        call("PUT", "/api/account/password", user, passwords("Wrong1234", "Password2")).andExpect(status().is(422))
                .andExpect(jsonPath("$.error.details[0].field").value("currentPassword"));
        call("PUT", "/api/account/password", user, passwords("Password1", "short")).andExpect(status().is(422))
                .andExpect(jsonPath("$.error.details[0].field").value("newPassword"));
        send("/api/auth/login", email, "Password1").andExpect(status().isOk());

        call("PUT", "/api/account/password", user, passwords("Password1", "Password2")).andExpect(status().isOk());
        send("/api/auth/login", email, "Password1").andExpect(status().isUnauthorized());
        send("/api/auth/login", email, "Password2").andExpect(status().isOk());
    }

    @Test
    void aPasswordChangeEndsTheOtherSessions() throws Exception {
        String email = email();
        String changer = registerToken(email);
        String body = send("/api/auth/login", email, "Password1").andReturn().getResponse().getContentAsString();
        String otherDevice = "Bearer " + JsonPath.read(body, "$.token");

        body = call("PUT", "/api/account/password", changer, passwords("Password1", "Password2")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String renewed = "Bearer " + JsonPath.read(body, "$.token");

        call("GET", "/api/account", changer, null).andExpect(status().isUnauthorized());
        call("GET", "/api/account", otherDevice, null).andExpect(status().isUnauthorized());
        call("GET", "/api/account", renewed, null).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));

        // A second change refuses the renewed token in turn
        call("PUT", "/api/account/password", renewed, passwords("Password2", "Password3")).andExpect(status().isOk());
        call("GET", "/api/account", renewed, null).andExpect(status().isUnauthorized());
    }

    @Test
    void tokensOfTheSameSecondAsAPasswordChangeAreToldApart() throws Exception {
        String email = email();
        String user = registerToken(email);
        String body = call("PUT", "/api/account/password", user, passwords("Password1", "Password2"))
                .andReturn().getResponse().getContentAsString();
        String renewed = JsonPath.read(body, "$.token");
        Instant changedAt = jwtDecoder.decode(renewed).getIssuedAt();
        Long id = users.findByEmailIgnoreCase(email).orElseThrow().getId();

        // Exactly the date of the new token, with the previous version or without one (token of an older release)
        callAccount(signed(id, changedAt, 0)).andExpect(status().isUnauthorized());
        callAccount(signed(id, changedAt, null)).andExpect(status().isUnauthorized());
        callAccount(signed(id, changedAt, 1)).andExpect(status().isOk());
        callAccount(renewed).andExpect(status().isOk());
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

    /** Token issued while the user was an admin. */
    private String adminToken(String email) throws Exception {
        registerToken(email);
        change(email, user -> user.setRole(Role.ADMIN));
        String body = send("/api/auth/login", email, "Password1").andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.token");
    }

    private void change(String email, Consumer<User> change) {
        User user = users.findByEmailIgnoreCase(email).orElseThrow();
        change.accept(user);
        users.save(user);
    }

    private ResultActions call(String method, String path, String token, String body) throws Exception {
        var request = request(HttpMethod.valueOf(method), path).header("Authorization", token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(request);
    }

    private static String passwords(String current, String next) {
        return "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next);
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

    /** Token signed by the application, with a chosen creation second and version. */
    private String signed(Long id, Instant issuedAt, Integer version) {
        var claims = JwtClaimsSet.builder().issuer("medicare-ai").issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(600)).subject(id.toString()).claim("role", "USER");
        if (version != null) claims.claim("ver", version);
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build())).getTokenValue();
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
