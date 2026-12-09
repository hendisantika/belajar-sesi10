package id.autochem.hacktiv8.journal;

import id.autochem.hacktiv8.journal.security.TestTokens;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Created by IntelliJ IDEA.
 * Project : journal-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 10/12/26
 * Time: 05.17
 */
/**
 * Skenario keamanan end-to-end dengan token RS256 sungguhan (bukan post-processor jwt()) dan PostgreSQL asli:
 * konversi claim roles, BOLA (OWASP API1) & regresinya, segregation of duties, audit trail, kunci periode,
 * serta token kedaluwarsa. Dilewati bila Docker tidak tersedia.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class SecurityScenarioIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:19-alpine3.24");

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-12-03T03:00:00Z"), ZoneId.of("Asia/Jakarta"));
        }
    }

    @DynamicPropertySource
    static void jwt(DynamicPropertyRegistry registry) {
        TestTokens.register(registry);
    }

    static final String BUDI = TestTokens.token("budi", "ACCOUNTANT");
    static final String RINA = TestTokens.token("rina", "APPROVER");
    static final String SARI = TestTokens.token("sari", "AUDITOR");
    static final String ADMIN = TestTokens.token("admin", "ADMIN");
    static final String DEDI = TestTokens.token("dedi", "ACCOUNTANT", "APPROVER");
    static final String ANDI = TestTokens.tokenFor("andi", TestTokens.OTHER_COMPANY, "ACCOUNTANT");
    static final String AUDITOR_02 = TestTokens.tokenFor("tono", TestTokens.OTHER_COMPANY, "AUDITOR");

    static final Map<String, Object> DRAFT = Map.of(
            "entryDate", "2026-12-02",
            "description", "Biaya sewa forklift",
            "lines", List.of(Map.of("accountCode", "6201", "debit", 2500000),
                    Map.of("accountCode", "1101", "credit", 2500000)));

    @Value("${local.server.port}")
    int port;

    @SuppressWarnings("unchecked")
    ResponseEntity<Object> call(String method, String uri, String token, Object body, Map<String, String> headers) {
        RestClient.RequestBodySpec spec = RestClient.create("http://localhost:" + port)
                .method(org.springframework.http.HttpMethod.valueOf(method)).uri(uri)
                .headers(h -> {
                    if (token != null) {
                        h.setBearerAuth(token);
                    }
                    headers.forEach(h::set);
                });
        if (body != null) {
            spec.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        return spec.exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).headers(res.getHeaders())
                .body(res.getHeaders().getContentLength() == 0 ? null : res.bodyTo(Object.class)));
    }

    ResponseEntity<Object> get(String uri, String token) {
        return call("GET", uri, token, null, Map.of());
    }

    ResponseEntity<Object> post(String uri, String token, Object body) {
        return call("POST", uri, token, body, Map.of());
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> json(ResponseEntity<Object> res) {
        return (Map<String, Object>) res.getBody();
    }

    @SuppressWarnings("unchecked")
    Number idOfOtherCompanyJournal() {
        var page = json(get("/api/v1/journals", ANDI));
        return (Number) ((List<Map<String, Object>>) page.get("content")).getFirst().get("id");
    }

    // ---- Token & role dari claim ----

    @Test
    void tanpaToken401DenganErrorContract() {
        var res = call("GET", "/api/v1/journals", null, null, Map.of("X-Correlation-Id", "trace-401"));

        assertThat(res.getStatusCode().value()).isEqualTo(401);
        assertThat(res.getHeaders().getFirst("WWW-Authenticate")).startsWith("Bearer");
        assertThat(json(res)).containsEntry("title", "Unauthorized").containsEntry("correlationId", "trace-401");
    }

    @Test
    void tokenKedaluwarsa401() {
        Instant past = Instant.now().minusSeconds(3600);
        String expired = TestTokens.custom("budi", c -> c.issuedAt(past.minusSeconds(900))
                .notBefore(past.minusSeconds(900)).expiresAt(past)
                .claim("roles", List.of("ACCOUNTANT")).claim("company_id", TestTokens.COMPANY));

        var res = get("/api/v1/journals", expired);

        assertThat(res.getStatusCode().value()).isEqualTo(401);
        assertThat(res.getHeaders().getFirst("WWW-Authenticate")).contains("invalid_token");
    }

    @Test
    void claimRolesDipetakanKeRole() {
        assertThat(get("/api/v1/journals", SARI).getStatusCode().value()).isEqualTo(200);   // AUDITOR boleh baca
        var res = post("/api/v1/journals", SARI, DRAFT);                                     // ...tapi tidak menulis
        assertThat(res.getStatusCode().value()).isEqualTo(403);
        assertThat(json(res)).containsEntry("title", "Forbidden");
    }

    // ---- BOLA (OWASP API1) ----

    @Test
    @SuppressWarnings("unchecked")
    void bola_idJurnalPerusahaanLainDitebak_404BukanData() {
        Number foreignId = idOfOtherCompanyJournal();

        var guessed = get("/api/v1/journals/" + foreignId, BUDI);
        assertThat(guessed.getStatusCode().value()).isEqualTo(404);                   // bukan 403: id tidak terkonfirmasi
        assertThat(json(guessed).get("detail").toString()).doesNotContain("AUTOCHEM-02");

        var own = get("/api/v1/journals/" + foreignId, ANDI);
        assertThat(own.getStatusCode().value()).isEqualTo(200);

        var list = (List<Map<String, Object>>) json(get("/api/v1/journals?size=100", BUDI)).get("content");
        assertThat(list).extracting(m -> ((Number) m.get("id")).longValue()).doesNotContain(foreignId.longValue());

        assertThat(post("/api/v1/journals/" + foreignId + "/approve", RINA, null).getStatusCode().value()).isEqualTo(404);
        assertThat(post("/api/v1/journals/" + foreignId + "/post", BUDI, null).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void bola_idempotencyKeySamaDariPerusahaanLainTidakMereplayJurnal() {
        var key = Map.of("Idempotency-Key", "create-forklift-001");
        var mine = call("POST", "/api/v1/journals", BUDI, DRAFT, key);
        var theirs = call("POST", "/api/v1/journals", ANDI, DRAFT, key);

        assertThat(mine.getStatusCode().value()).isEqualTo(201);
        assertThat(theirs.getStatusCode().value()).isEqualTo(409);                    // bukan jurnal milik budi
    }

    @Test
    void neracaSaldoHanyaDataPerusahaanSendiri() {
        var other = json(get("/api/v1/ledger/trial-balance?asOf=2026-11-30", ANDI));
        assertThat((List<?>) other.get("lines")).isEmpty();                          // AUTOCHEM-02 belum posting apa pun
        var mine = json(get("/api/v1/ledger/trial-balance?asOf=2026-11-30", BUDI));
        assertThat((List<?>) mine.get("lines")).hasSize(8);
    }

    // ---- Segregation of duties ----

    @Test
    void pembuatJurnalTidakBolehMenyetujuiJurnalnyaSendiri() {
        var created = post("/api/v1/journals", DEDI, DRAFT);                         // dedi: ACCOUNTANT + APPROVER
        assertThat(created.getStatusCode().value()).isEqualTo(201);
        Object id = json(created).get("id");

        var self = post("/api/v1/journals/" + id + "/approve", DEDI, null);
        assertThat(self.getStatusCode().value()).isEqualTo(403);
        assertThat(json(self)).containsEntry("title", "Segregation of Duties");

        assertThat(post("/api/v1/journals/" + id + "/approve", BUDI, null).getStatusCode().value())
                .isEqualTo(403);                                                     // role salah
        assertThat(post("/api/v1/journals/" + id + "/approve", RINA, null).getStatusCode().value())
                .isEqualTo(204);                                                     // approver lain
        assertThat(post("/api/v1/journals/" + id + "/approve", RINA, null).getStatusCode().value())
                .isEqualTo(422);                                                     // sudah APPROVED

        var posted = post("/api/v1/journals/" + id + "/post", DEDI, null);
        assertThat(posted.getStatusCode().value()).isEqualTo(200);
        assertThat(json(posted)).containsEntry("status", "POSTED")
                .containsEntry("createdBy", "dedi").containsEntry("approvedBy", "rina");
    }

    // ---- Audit trail & kunci periode ----

    @Test
    @SuppressWarnings("unchecked")
    void aksiSensitifTercatatDiAuditTrailPerPerusahaan() {
        Object id = json(post("/api/v1/journals", BUDI, DRAFT)).get("id");
        post("/api/v1/journals/" + id + "/approve", RINA, null);

        var logs = (List<Map<String, Object>>) get("/api/v1/audit-logs", SARI).getBody();
        assertThat(logs).anySatisfy(l -> assertThat(l).containsEntry("action", "JOURNAL_APPROVED")
                .containsEntry("actor", "rina"));

        var otherCompany = (List<Map<String, Object>>) get("/api/v1/audit-logs", AUDITOR_02).getBody();
        assertThat(otherCompany).noneSatisfy(l -> assertThat(l).containsEntry("actor", "rina"));

        assertThat(get("/api/v1/audit-logs", BUDI).getStatusCode().value()).isEqualTo(403);
    }

    @Test
    void hanyaAdminBolehMengunciPeriode() {
        assertThat(post("/api/v1/periods/2026-01/lock", BUDI, null).getStatusCode().value()).isEqualTo(403);
        assertThat(post("/api/v1/periods/2026-01/lock", SARI, null).getStatusCode().value()).isEqualTo(403);

        var locked = post("/api/v1/periods/2026-01/lock", ADMIN, null);
        assertThat(locked.getStatusCode().value()).isEqualTo(200);
        assertThat(json(locked)).containsEntry("status", "CLOSED");
        assertThat(post("/api/v1/periods/2026-01/lock", ADMIN, null).getStatusCode().value()).isEqualTo(200);

        assertThat(post("/api/v1/periods/2026-13/lock", ADMIN, null).getStatusCode().value()).isEqualTo(400);
    }
}
