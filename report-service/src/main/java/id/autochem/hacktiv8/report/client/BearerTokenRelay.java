package id.autochem.hacktiv8.report.client;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Optional;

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
 * Token relay: access token JWT milik user yang sedang dilayani diteruskan ke journal-service, sehingga
 * journal-service memakai role & company_id user yang SAMA (bukan identitas report-service).
 * Diambil dari SecurityContext (token yang sudah diverifikasi), bukan menyalin header mentah.
 * Butuh panggilan di thread request yang sama ({@code disable-thread-pool=true}).
 */
final class BearerTokenRelay {

    private BearerTokenRelay() {
    }

    static Optional<String> currentToken() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
            return Optional.of(jwt.getToken().getTokenValue());
        }
        return Optional.empty();
    }
}
