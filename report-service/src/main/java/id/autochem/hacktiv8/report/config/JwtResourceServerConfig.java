package id.autochem.hacktiv8.report.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.security.interfaces.RSAPublicKey;
import java.util.List;

/**
 * Created by IntelliJ IDEA.
 * Project : report-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 10/12/26
 * Time: 05.12
 */
/**
 * Sesi 10: validasi token di report-service (sama dengan journal-service). Signature dicek dengan public key (private key hanya ada di
 * auth-service). Token dari issuer lain, untuk aplikasi lain (aud), atau kedaluwarsa -> 401 Unauthorized.
 */
@Configuration
public class JwtResourceServerConfig {

    @Bean
    public JwtDecoder jwtDecoder(@Value("${jwt.public-key}") RSAPublicKey publicKey,
                          @Value("${jwt.issuer}") String issuer,
                          @Value("${jwt.audience}") String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(publicKey).build();   // hanya RS256
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer),                        // iss, exp, nbf
                new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                        aud -> aud != null && aud.contains(audience))));               // aud
        return decoder;
    }
}
// Signature dicek dengan public key. Token dari issuer lain, untuk aplikasi
// lain, atau kedaluwarsa -> 401 Unauthorized
