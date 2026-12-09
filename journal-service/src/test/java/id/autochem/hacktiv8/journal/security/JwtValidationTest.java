package id.autochem.hacktiv8.journal.security;

import id.autochem.hacktiv8.journal.config.JwtResourceServerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import java.time.Instant;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Created by IntelliJ IDEA.
 * Project : journal-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 10/12/26
 * Time: 05.15
 */
/**
 * Slide "Validasi JWT: Issuer, Audience, Expiry" & "Kesalahan Umum JWT": decoder journal-service menolak
 * token yang signature-nya salah, alg none, issuer lain, audience lain, dan kedaluwarsa. Semua penolakan
 * ini berujung 401 di filter chain.
 */
class JwtValidationTest {

    final JwtDecoder decoder = new JwtResourceServerConfig()
            .jwtDecoder(TestTokens.publicKey(), TestTokens.ISSUER, TestTokens.AUDIENCE);

    @Test
    void tokenSahDiterima() {
        Jwt jwt = decoder.decode(TestTokens.token("budi", "ACCOUNTANT"));

        assertThat(jwt.getSubject()).isEqualTo("budi");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ACCOUNTANT");
        assertThat(jwt.getClaimAsString("company_id")).isEqualTo("AUTOCHEM-01");
    }

    @Test
    void signatureDariKunciLainDitolak() {
        assertThatThrownBy(() -> decoder.decode(TestTokens.signedByAttacker("budi", "ADMIN")))
                .isInstanceOf(BadJwtException.class);
    }

    @Test
    void payloadDiubahDitolak() {
        String[] parts = TestTokens.token("budi", "ACCOUNTANT").split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                new String(Base64.getUrlDecoder().decode(parts[1])).replace("ACCOUNTANT", "ADMIN").getBytes());

        assertThatThrownBy(() -> decoder.decode(parts[0] + "." + forgedPayload + "." + parts[2]))
                .isInstanceOf(BadJwtException.class);
    }

    @Test
    void algNoneDitolak() {
        String header = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes());
        String payload = TestTokens.token("budi", "ADMIN").split("\\.")[1];

        assertThatThrownBy(() -> decoder.decode(header + "." + payload + "."))
                .isInstanceOf(BadJwtException.class);
    }

    @Test
    void issuerLainDitolak() {
        String token = TestTokens.custom("budi", c -> c.issuer("https://evil.example.com")
                .claim("roles", List.of("ACCOUNTANT")).claim("company_id", "AUTOCHEM-01"));

        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtValidationException.class).hasMessageContaining("iss");
    }

    @Test
    void audienceAplikasiLainDitolak() {
        String token = TestTokens.custom("budi", c -> c.audience(List.of("payroll-api"))
                .claim("roles", List.of("ACCOUNTANT")).claim("company_id", "AUTOCHEM-01"));

        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtValidationException.class).hasMessageContaining("aud");
    }

    @Test
    void tokenKedaluwarsaDitolak() {
        Instant past = Instant.now().minusSeconds(3600);
        String token = TestTokens.custom("budi", c -> c.issuedAt(past.minusSeconds(900)).notBefore(past.minusSeconds(900))
                .expiresAt(past).claim("roles", List.of("ACCOUNTANT")).claim("company_id", "AUTOCHEM-01"));

        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtValidationException.class).hasMessageContaining("expired");
    }

    @Test
    void tokenBelumBerlakuDitolak() {
        Instant future = Instant.now().plusSeconds(3600);
        String token = TestTokens.custom("budi", c -> c.notBefore(future).expiresAt(future.plusSeconds(900))
                .claim("roles", List.of("ACCOUNTANT")).claim("company_id", "AUTOCHEM-01"));

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }
}
