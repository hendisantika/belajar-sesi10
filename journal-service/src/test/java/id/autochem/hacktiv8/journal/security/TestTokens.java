package id.autochem.hacktiv8.journal.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Created by IntelliJ IDEA.
 * Project : journal-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 10/12/26
 * Time: 05.06
 */
/**
 * Pengganti auth-service di test: kunci RSA dibuat saat runtime (tidak ada private key yang di-commit),
 * public key-nya dipasang ke journal-service lewat {@link #register(DynamicPropertyRegistry)}, lalu
 * token sungguhan (RS256) dibuat dengan claim yang sama seperti TokenService di auth-service.
 */
public final class TestTokens {

    public static final String ISSUER = "https://auth.autochem.id";
    public static final String AUDIENCE = "accounting-api";
    public static final String COMPANY = "AUTOCHEM-01";
    public static final String OTHER_COMPANY = "AUTOCHEM-02";

    private static final KeyPair PAIR = generate();
    private static final KeyPair ATTACKER_PAIR = generate();     // kunci lain: signature tidak cocok

    private TestTokens() {
    }

    public static RSAPublicKey publicKey() {
        return (RSAPublicKey) PAIR.getPublic();
    }

    public static void register(DynamicPropertyRegistry registry) {
        registry.add("jwt.public-key", () -> "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(PAIR.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----\n");
        registry.add("jwt.issuer", () -> ISSUER);
        registry.add("jwt.audience", () -> AUDIENCE);
    }

    /** Token valid 15 menit untuk user di AUTOCHEM-01. */
    public static String token(String username, String... roles) {
        return tokenFor(username, COMPANY, roles);
    }

    public static String tokenFor(String username, String companyId, String... roles) {
        return custom(username, c -> c.claim("company_id", companyId).claim("roles", List.of(roles)));
    }

    /** Token dengan claim yang bisa diubah (issuer/audience/exp salah, tanpa company_id, dsb.). */
    public static String custom(String username, Consumer<JwtClaimsSet.Builder> customizer) {
        return sign(PAIR, username, customizer);
    }

    /** Token dengan isi benar tetapi ditandatangani kunci lain (penyerang). */
    public static String signedByAttacker(String username, String... roles) {
        return sign(ATTACKER_PAIR, username,
                c -> c.claim("company_id", COMPANY).claim("roles", List.of(roles)));
    }

    private static String sign(KeyPair pair, String username, Consumer<JwtClaimsSet.Builder> customizer) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(ISSUER).subject(username).audience(List.of(AUDIENCE))
                .issuedAt(now).notBefore(now).expiresAt(now.plus(Duration.ofMinutes(15)))
                .id(UUID.randomUUID().toString());
        customizer.accept(claims);
        var jwk = new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                .privateKey((RSAPrivateKey) pair.getPrivate()).keyID("autochem-key-1").build();
        var encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(jwk)));
        var header = JwsHeader.with(SignatureAlgorithm.RS256).keyId("autochem-key-1").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    private static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
