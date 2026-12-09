package id.autochem.hacktiv8.auth.jwt;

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
 * Respons {@code POST /api/v1/auth/token}: {"accessToken": "...", "tokenType": "Bearer", "expiresIn": 900}.
 */
public record TokenResponse(String accessToken, String tokenType, long expiresIn) {
}
