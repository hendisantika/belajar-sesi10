package id.autochem.hacktiv8.report.common;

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
 * journal-service menolak akses (403 dari downstream) -> HTTP 403. Bukan gangguan layanan: tidak di-retry
 * dan tidak membuka circuit breaker.
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
