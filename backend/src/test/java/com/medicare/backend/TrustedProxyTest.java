package com.medicare.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Production profile on a real server: the login limit uses the forwarded address only when the proxy sends it.
 * 127.0.0.1 plays Caddy, 127.0.0.2 another machine (the whole 127.0.0.0/8 block is local on Linux).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "TRUSTED_PROXY=127.0.0.1",
        "CORS_ORIGINS=https://example.test",
        "app.admin.password=Long-password-1",
        "spring.datasource.url=jdbc:h2:mem:proxy-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.password=test-only"
})
@ActiveProfiles({"prod", "test"})
class TrustedProxyTest {

    private static final String PROXY = "127.0.0.1";
    private static final String STRANGER = "127.0.0.2";

    @LocalServerPort private int port;

    @Test
    void usersBehindTheProxyAreCountedSeparately() throws Exception {
        String email = email();
        for (int i = 0; i < 5; i++) {
            assertThat(login(PROXY, email, "203.0.113.1")).isEqualTo(401);
        }
        assertThat(login(PROXY, email, "203.0.113.1")).isEqualTo(429);
        assertThat(login(PROXY, email, "203.0.113.2")).isEqualTo(401);
        // An address that the user added in front of the one written by the proxy changes nothing
        assertThat(login(PROXY, email, "198.51.100.9, 203.0.113.1")).isEqualTo(429);
    }

    @Test
    void aForwardedAddressFromAnotherMachineIsIgnored() throws Exception {
        String email = email();
        for (int i = 0; i < 5; i++) {
            assertThat(login(STRANGER, email, "203.0.113." + i)).isEqualTo(401);
        }
        assertThat(login(STRANGER, email, "203.0.113.99")).isEqualTo(429);
    }

    private int login(String from, String email, String forwardedFor) throws Exception {
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .localAddress(InetAddress.getByName(from)).build()) {
            return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/auth/login"))
                    .header("Content-Type", "application/json")
                    .header("X-Forwarded-For", forwardedFor)
                    .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"%s\",\"password\":\"Wrong1234\"}".formatted(email)))
                    .build(), HttpResponse.BodyHandlers.discarding()).statusCode();
        }
    }

    private static String email() {
        return "proxy-" + UUID.randomUUID() + "@example.test";
    }
}
