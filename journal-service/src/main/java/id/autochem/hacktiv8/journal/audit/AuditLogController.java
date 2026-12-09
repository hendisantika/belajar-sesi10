package id.autochem.hacktiv8.journal.audit;

import id.autochem.hacktiv8.journal.audit.AuditLogRepository.AuditLogEntry;
import id.autochem.hacktiv8.journal.security.CurrentUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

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
 * Auditor (read-only) membaca audit trail. Aturan URL di SecurityConfig: hanya AUDITOR & ADMIN.
 */
@RestController
@Validated
@RequestMapping("/api/v1/audit-logs")
class AuditLogController {

    private final AuditLogRepository audit;
    private final CurrentUser currentUser;

    AuditLogController(AuditLogRepository audit, CurrentUser currentUser) {
        this.audit = audit;
        this.currentUser = currentUser;
    }

    @GetMapping
    List<AuditLogEntry> latest(@RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit,
                               Authentication auth) {
        return audit.latest(currentUser.companyId(auth), limit);
    }
}
