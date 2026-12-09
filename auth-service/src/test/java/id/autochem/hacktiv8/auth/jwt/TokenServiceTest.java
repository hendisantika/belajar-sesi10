package id.autochem.hacktiv8.auth.jwt;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import id.autochem.hacktiv8.auth.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
class TokenServiceTest {

    static final Instant NOW = Instant.parse("2026-12-10T01:00:00Z");

    final JwtProperties props = new JwtProperties("https://auth.autochem.id", "accounting-api",
            Duration.ofMinutes(15), "autochem-key-1");
    final UserProfileRepository profiles = mock(UserProfileRepository.class);
    final TokenService service = new TokenService(
            new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(new RSAKey.Builder(TestKeys.publicKey())
                    .privateKey(TestKeys.privateKey()).keyID("autochem-key-1").build()))),
            profiles, props, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void tokenBerisiClaimAkuntansiDanBerumur15Menit() {
        when(profiles.companyOf("budi")).thenReturn("AUTOCHEM-01");
        var auth = UsernamePasswordAuthenticationToken.authenticated("budi", null,
                AuthorityUtils.createAuthorityList("ROLE_ACCOUNTANT", "FACTOR_PASSWORD"));

        TokenResponse response = service.issue(auth);

        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(900);
        // decode TANPA validasi waktu (NOW fixed di masa lalu) - cukup verifikasi signature & isi claim
        var decoder = NimbusJwtDecoder.withPublicKey(TestKeys.publicKey()).build();
        decoder.setJwtValidator(jwt -> org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.success());
        Jwt jwt = decoder.decode(response.accessToken());
        assertThat(jwt.getIssuer()).hasToString("https://auth.autochem.id");
        assertThat(jwt.getSubject()).isEqualTo("budi");
        assertThat(jwt.getAudience()).containsExactly("accounting-api");
        assertThat(jwt.getIssuedAt()).isEqualTo(NOW);
        assertThat(jwt.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
        assertThat(jwt.getId()).isNotBlank();                                        // jti
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ACCOUNTANT");  // tanpa FACTOR_*
        assertThat(jwt.getClaimAsString("company_id")).isEqualTo("AUTOCHEM-01");
    }

    @Test
    void headerMemakaiRs256DanKid() {
        when(profiles.companyOf("rina")).thenReturn("AUTOCHEM-01");
        var auth = UsernamePasswordAuthenticationToken.authenticated("rina", null,
                AuthorityUtils.createAuthorityList("ROLE_APPROVER"));

        String header = service.issue(auth).accessToken().split("\\.")[0];

        assertThat(new String(Base64.getUrlDecoder().decode(header)))
                .contains("\"alg\":\"RS256\"").contains("\"kid\":\"autochem-key-1\"");
    }
}
