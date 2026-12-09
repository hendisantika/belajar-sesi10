package id.autochem.hacktiv8.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatusCode;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Created by IntelliJ IDEA.
 * Project : auth-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 10/12/26
 * Time: 05.04
 */
/**
 * Integration test end-to-end: Flyway (users, authorities, user_profile) + HTTP Basic -> JWT -> Bearer.
 * Dilewati otomatis bila Docker tidak tersedia.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class AuthServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:19-alpine3.24");

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
    }

    @Value("${local.server.port}")
    int port;

    RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }

    @SuppressWarnings("unchecked")
    Map<String, Object> token(String username) {
        return client().post().uri("/api/v1/auth/token")
                .headers(h -> h.setBasicAuth(username, "secret"))
                .retrieve().body(Map.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void tokenBerisiRoleDanCompanyId() {
        Map<String, Object> response = token("budi");
        assertThat(response).containsEntry("tokenType", "Bearer").containsEntry("expiresIn", 900);

        String payload = new String(Base64.getUrlDecoder().decode(
                response.get("accessToken").toString().split("\\.")[1]));
        Map<String, Object> claims = JsonMapper.builder().build().readValue(payload, Map.class);
        assertThat(claims).containsEntry("iss", "https://auth.autochem.id")
                .containsEntry("sub", "budi")
                .containsEntry("aud", "accounting-api")        // satu audience diserialisasi sebagai string
                .containsEntry("company_id", "AUTOCHEM-01")
                .containsKeys("exp", "iat", "nbf", "jti");
        assertThat((Iterable<String>) claims.get("roles")).containsExactly("ACCOUNTANT");
    }

    @Test
    void companyIdMengikutiUserProfile() {
        String payload = new String(Base64.getUrlDecoder().decode(
                token("andi").get("accessToken").toString().split("\\.")[1]));
        assertThat(payload).contains("\"company_id\":\"AUTOCHEM-02\"");
    }

    @Test
    @SuppressWarnings("unchecked")
    void bearerTokenDipakaiUntukMe() {
        String accessToken = token("rina").get("accessToken").toString();

        Map<String, Object> me = client().get().uri("/api/v1/auth/me")
                .headers(h -> h.setBearerAuth(accessToken))
                .retrieve().body(Map.class);

        assertThat(me).containsEntry("username", "rina");
        assertThat((Iterable<String>) me.get("roles")).containsExactly("ROLE_APPROVER");
    }

    @Test
    void tokenDiubahSatuKarakter401() {
        String accessToken = token("sari").get("accessToken").toString();
        char last = accessToken.charAt(accessToken.length() - 2);
        String tampered = accessToken.substring(0, accessToken.length() - 2) + (last == 'A' ? 'B' : 'A')
                + accessToken.charAt(accessToken.length() - 1);

        assertThat(status("/api/v1/auth/me", tampered)).isEqualTo(401);
    }

    @Test
    void bearerTokenTidakBisaMenerbitkanTokenBaru401() {
        String accessToken = token("budi").get("accessToken").toString();

        int status = client().post().uri("/api/v1/auth/token")
                .headers(h -> h.setBearerAuth(accessToken))
                .exchange((req, res) -> res.getStatusCode().value());

        assertThat(status).isEqualTo(401);
    }

    @Test
    void passwordSalah401() {
        HttpStatusCode status = client().post().uri("/api/v1/auth/token")
                .headers(h -> h.setBasicAuth("sari", "salah"))
                .exchange((req, res) -> res.getStatusCode());

        assertThat(status.value()).isEqualTo(401);
    }

    @Test
    void healthDanKontrakPublik() {
        assertThat(client().get().uri("/actuator/health").retrieve().toBodilessEntity()
                .getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(client().get().uri("/openapi.yml").retrieve().body(String.class))
                .contains("/api/v1/auth/token");
    }

    private int status(String path, String bearer) {
        return client().get().uri(path)
                .headers(h -> h.setBearerAuth(bearer))
                .exchange((req, res) -> res.getStatusCode().value());
    }
}
