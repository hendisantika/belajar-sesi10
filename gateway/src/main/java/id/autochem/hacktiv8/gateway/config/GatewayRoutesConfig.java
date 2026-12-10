package id.autochem.hacktiv8.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.factory.RetryGatewayFilterFactory.RetryConfig;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.GatewayFilterSpec;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.cors.reactive.CorsUtils;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.util.unit.DataSize;

/**
 * Created by IntelliJ IDEA.
 * Project : gateway
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 08/12/26
 * Time: 04.10
 */
/**
 * Step 1 & 4: route ditulis sebagai kode (Java DSL), alternatif dari YAML.
 * Setiap route bisnis punya circuit breaker sendiri + fallback; retry HANYA untuk GET (operasi aman/idempotent).
 * Urutan filter: CircuitBreaker(Retry(panggilan)). CB di luar sehingga satu request = satu hitungan di circuit,
 * dan respons 503 dari fallback tidak ikut di-retry (respons fallback sudah ter-commit).
 * POST (mis. posting jurnal) tidak pernah diulang gateway: duplikasi dicegah lewat header Idempotency-Key.
 */
@Configuration
public class GatewayRoutesConfig {

    public static final String GATEWAY_HEADER = "X-Gateway";

    @Bean
    RouteLocator accountingRoutes(RouteLocatorBuilder routes,
                                  @Value("${gateway.legacy-uri:http://localhost:8000}") String legacyUri) {
        return routes.routes()
                .route("auth", r -> r.path("/api/v1/auth/**")
                        .filters(f -> edge(f)
                                .circuitBreaker(c -> c.setName("authCB").setFallbackUri("forward:/fallback/auth"))
                                .retry(GatewayRoutesConfig::retryGetOnly))
                        .uri("lb://auth-service"))
                .route("journal", r -> r.path("/api/v1/journals/**", "/api/v1/accounts/**", "/api/v1/ledger/**",
                                "/api/v1/periods/**", "/api/v1/audit-logs/**")
                        .filters(f -> edge(f)
                                .circuitBreaker(c -> c.setName("journalCB").setFallbackUri("forward:/fallback/journal"))
                                .retry(GatewayRoutesConfig::retryGetOnly))
                        .uri("lb://journal-service"))
                .route("report", r -> r.path("/api/v1/reports/**")
                        .and().predicate(GatewayRoutesConfig::isGetOrGetPreflight)      // hanya GET (+ preflight-nya)
                        .filters(f -> edge(f)
                                .circuitBreaker(c -> c.setName("reportCB").setFallbackUri("forward:/fallback/report"))
                                .retry(GatewayRoutesConfig::retryGetOnly))
                        .uri("lb://report-service"))
                .route("legacy", r -> r.path("/legacy/**")                              // strangler fig
                        .filters(f -> edge(f).rewritePath("/legacy/(?<rest>.*)", "/${rest}"))
                        .uri(legacyUri))
                .build();
    }

    /**
     * Step 6 untuk route Java DSL. {@code default-filters} di YAML HANYA berlaku untuk route yang didefinisikan
     * lewat properti (RouteDefinition), bukan route dari RouteLocatorBuilder, jadi dipasang eksplisit di sini.
     */
    static GatewayFilterSpec edge(GatewayFilterSpec f) {
        return f.secureHeaders()                                                      // X-Frame-Options, HSTS, nosniff
                // service tujuan juga mengembalikan X-Correlation-Id -> cukup satu di respons ke client
                .dedupeResponseHeader("Access-Control-Allow-Origin Access-Control-Allow-Credentials X-Correlation-Id",
                        "RETAIN_FIRST")
                .setRequestSize(DataSize.ofMegabytes(2))                              // payload > 2MB -> 413
                .addRequestHeader(GATEWAY_HEADER, "autochem");
    }

    /**
     * Route report hanya menerima GET. Preflight CORS dari browser memakai method OPTIONS: tanpa ini tidak ada
     * route yang cocok, globalcors tidak dijalankan, dan browser memblokir GET lintas origin (issue #11).
     * Preflight dijawab gateway sendiri (tidak diteruskan ke report-service); POST/PUT tetap tidak ter-route.
     */
    static boolean isGetOrGetPreflight(ServerWebExchange exchange) {
        ServerHttpRequest request = exchange.getRequest();
        if (HttpMethod.GET.equals(request.getMethod())) {
            return true;
        }
        return CorsUtils.isPreFlightRequest(request)
                && HttpMethod.GET.equals(request.getHeaders().getAccessControlRequestMethod());
    }

    /**
     * Retry maksimal 2x, hanya GET, hanya saat koneksi gagal (IOException/timeout) atau 502.
     * 503 dari service TIDAK di-retry: service tujuan sudah punya retry/circuit breaker sendiri, me-retry lagi
     * di gateway = retry amplification (3 x 3 = 9 panggilan ke journal-service untuk satu request client).
     */
    static void retryGetOnly(RetryConfig retry) {
        retry.setRetries(2);
        retry.setMethods(HttpMethod.GET);
        retry.setSeries();                                                             // jangan retry semua 5xx
        retry.setStatuses(HttpStatus.BAD_GATEWAY);
    }
}
// Java DSL = alternatif YAML; cocok bila route butuh logika atau tipe yang dicek compiler
