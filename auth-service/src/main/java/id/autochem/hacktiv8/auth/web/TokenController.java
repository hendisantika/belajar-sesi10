package id.autochem.hacktiv8.auth.web;

import id.autochem.hacktiv8.auth.jwt.TokenResponse;
import id.autochem.hacktiv8.auth.jwt.TokenService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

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
 * Step 5: tukar kredensial (HTTP Basic) dengan JWT. Endpoint lain menerima token Bearer.
 */
@RestController
class TokenController {

    private final TokenService tokens;

    TokenController(TokenService tokens) {
        this.tokens = tokens;
    }

    @PostMapping("/api/v1/auth/token")             // tukar kredensial dengan JWT
    TokenResponse token(Authentication auth) {
        return tokens.issue(auth);
    }
}
// curl -s -u budi:secret -X POST http://localhost:8080/api/v1/auth/token | jq
//   {"accessToken":"eyJraWQiOiJhdXRvY2hlbS1rZXktMSIsImFsZyI6IlJTMjU2In0...","tokenType":"Bearer","expiresIn":900}
