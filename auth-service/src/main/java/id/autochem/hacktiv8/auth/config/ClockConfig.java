package id.autochem.hacktiv8.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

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
@Configuration
class ClockConfig {

    /** iat/exp token memakai Clock agar bisa dikendalikan di test (token kedaluwarsa). */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
