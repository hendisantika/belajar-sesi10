package id.autochem.hacktiv8.auth.jwt;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.List;

/**
 * Created by IntelliJ IDEA.
 * Project : auth-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 10/12/26
 * Time: 05.03
 */
/**
 * Step 3: JwtEncoder menandatangani dengan private key, JwtDecoder memverifikasi dengan public key.
 * Spring Security mengonversi PEM (classpath:/file:/isi PEM) menjadi objek RSA lewat
 * {@code RsaKeyConversionServicePostProcessor}.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtKeyConfig {

    @Value("${jwt.public-key}")
    RSAPublicKey publicKey;                         // PEM -> RSA key

    @Value("${jwt.private-key}")
    RSAPrivateKey privateKey;                       // RAHASIA: hanya ada di auth-service

    @Bean
    JwtEncoder jwtEncoder(JwtProperties props) {    // menandatangani
        JWK jwk = new RSAKey.Builder(publicKey).privateKey(privateKey)
                .keyID(props.keyId()).build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(jwk)));
    }

    /**
     * Dipakai untuk GET /api/v1/auth/me dengan Bearer token. Validasi sama dengan resource server lain:
     * signature (public key), iss, exp/nbf, dan aud.
     */
    @Bean
    JwtDecoder jwtDecoder(JwtProperties props) {    // memverifikasi
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(publicKey).build();
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                aud -> aud != null && aud.contains(props.audience()));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(props.issuer()), audience));
        return decoder;
    }
}
