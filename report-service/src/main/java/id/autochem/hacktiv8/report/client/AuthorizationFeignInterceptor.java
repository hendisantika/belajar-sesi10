package id.autochem.hacktiv8.report.client;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/**
 * Created by IntelliJ IDEA.
 * Project : report-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 08/12/26
 * Time: 04.10
 */
/**
 * Sesi 10 token relay (OpenFeign): kirim {@code Authorization: Bearer <JWT user>} ke journal-service.
 * Token diambil dari SecurityContext lewat {@link BearerTokenRelay}, butuh panggilan di thread request yang
 * sama ({@code spring.cloud.circuitbreaker.resilience4j.disable-thread-pool=true}).
 */
@Component
class AuthorizationFeignInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        if (!template.headers().containsKey(HttpHeaders.AUTHORIZATION)) {
            BearerTokenRelay.currentToken()
                    .ifPresent(token -> template.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
        }
    }
}
