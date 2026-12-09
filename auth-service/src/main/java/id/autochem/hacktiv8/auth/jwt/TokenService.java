package id.autochem.hacktiv8.auth.jwt;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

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
 * Step 4: membuat JWT. Claims akuntansi: sub (user), roles, company_id, jti, serta iss/aud/exp untuk validasi.
 * JANGAN menaruh data rahasia di payload: hanya di-encode Base64URL, bukan dienkripsi.
 */
@Service
public class TokenService {

    static final String ROLE_PREFIX = "ROLE_";

    private final JwtEncoder encoder;
    private final UserProfileRepository profiles;   // user -> perusahaan
    private final JwtProperties props;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, UserProfileRepository profiles, JwtProperties props, Clock clock) {
        this.encoder = encoder;
        this.profiles = profiles;
        this.props = props;
        this.clock = clock;
    }

    public TokenResponse issue(Authentication auth) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.issuer()).subject(auth.getName())
                .audience(List.of(props.audience()))
                .issuedAt(now).notBefore(now).expiresAt(now.plus(props.accessTokenTtl()))
                .id(UUID.randomUUID().toString())                       // jti
                .claim("roles", roles(auth))                            // ["ACCOUNTANT"]
                .claim("company_id", profiles.companyOf(auth.getName()))
                .build();
        var header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(props.keyId()).build();
        String jwt = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new TokenResponse(jwt, "Bearer", props.accessTokenTtl().toSeconds());
    }

    /** ROLE_ACCOUNTANT -> ACCOUNTANT. Authority non-role (mis. FACTOR_PASSWORD Spring Security 7) dibuang. */
    private static List<String> roles(Authentication auth) {
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith(ROLE_PREFIX))
                .map(a -> a.substring(ROLE_PREFIX.length()))
                .sorted()
                .toList();
    }
}
