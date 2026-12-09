package id.autochem.hacktiv8.report.client;

import id.autochem.hacktiv8.report.common.BadRequestException;
import id.autochem.hacktiv8.report.common.BusinessConflictException;
import id.autochem.hacktiv8.report.common.ForbiddenException;
import id.autochem.hacktiv8.report.common.NotFoundException;

import java.util.Optional;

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
 * Satu tempat pemetaan status error journal-service -> exception domain report-service.
 * Dipakai oleh {@link JournalErrorDecoder} (OpenFeign) dan status handler {@link LedgerClient} (RestClient).
 */
final class JournalErrors {

    private JournalErrors() {
    }

    static Optional<RuntimeException> toDomainException(int status) {
        return Optional.ofNullable(switch (status) {
            case 400 -> new BadRequestException("Permintaan ke journal-service tidak valid");
            case 403 -> new ForbiddenException("journal-service menolak akses untuk peran Anda");
            case 404 -> new NotFoundException("Data tidak ditemukan di journal-service");
            case 409, 422 -> new BusinessConflictException("Konflik data di journal-service");
            default -> null;                    // 5xx, 401 (kunci/issuer tidak cocok = salah konfigurasi), dll.: gangguan
        });
    }
}
