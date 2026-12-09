package id.autochem.hacktiv8.journal.config;

import id.autochem.hacktiv8.journal.security.ProblemSecurityHandlers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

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
 * Sesi 10: SecurityFilterChain = daftar aturan akses API.
 * <ul>
 *   <li>Stateless: tanpa session, setiap request membawa JWT (CSRF boleh dimatikan karena berbasis header).</li>
 *   <li>Publik: health & kontrak OpenAPI. Semua GET /api/v1/** untuk peran akuntansi (baca).</li>
 *   <li>Aksi tulis diatur per endpoint dengan {@code @PreAuthorize} ({@link EnableMethodSecurity}),
 *       lihat matriks akses di docs/access-matrix.md.</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /** Step 8: claim "roles": ["ACCOUNTANT"] -> authority ROLE_ACCOUNTANT. */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");             // claim "roles": ["ACCOUNTANT"]
        roles.setAuthorityPrefix("ROLE_");                  // -> ROLE_ACCOUNTANT
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    @Bean
    SecurityFilterChain api(HttpSecurity http, ProblemSecurityHandlers problems) throws Exception {
        return http.csrf(c -> c.disable())                                          // API stateless
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/openapi.yml", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/audit-logs/**").hasAnyRole("AUDITOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/**")
                            .hasAnyRole("ACCOUNTANT", "APPROVER", "AUDITOR", "ADMIN")
                        .anyRequest().authenticated())                              // aksi tulis: @PreAuthorize
                .oauth2ResourceServer(o -> o.jwt(j -> { })
                        .authenticationEntryPoint(problems))                        // 401 + ProblemDetail
                .exceptionHandling(e -> e.authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems))                             // 403 + ProblemDetail
                .build();
    }
}
