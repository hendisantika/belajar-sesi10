package id.autochem.hacktiv8.auth.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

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
 * Step 2: properti JWT (config-repo/application.yml + auth-service.yml).
 * <pre>
 * jwt:
 *   issuer: https://auth.autochem.id
 *   audience: accounting-api
 *   access-token-ttl: 15m            # token akses berumur pendek
 *   key-id: autochem-key-1           # kid di header JWT, memudahkan rotasi kunci
 *   private-key: classpath:keys/private.pem   # produksi: dari secret manager
 *   public-key: classpath:keys/public.pem
 * </pre>
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String issuer, String audience, Duration accessTokenTtl, String keyId) {
}
