package id.autochem.hacktiv8.journal.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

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
 * Identitas user saat ini dari JWT: sub (username) & company_id (perusahaan).
 * company_id SELALU diambil dari token yang sudah diverifikasi, tidak pernah dari parameter/body request
 * (client tidak bisa memilih perusahaan sendiri).
 */
@Component
public class CurrentUser {

    public static final String COMPANY_CLAIM = "company_id";

    public String username(Authentication auth) {
        return auth.getName();                              // claim sub
    }

    public String companyId(Authentication auth) {
        if (auth instanceof JwtAuthenticationToken token) {
            String companyId = token.getToken().getClaimAsString(COMPANY_CLAIM);
            if (companyId != null && !companyId.isBlank()) {
                return companyId;
            }
        }
        throw new AccessDeniedException("Token tidak memiliki claim " + COMPANY_CLAIM);
    }
}
