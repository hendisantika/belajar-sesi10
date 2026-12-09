package id.autochem.hacktiv8.journal.period;

import id.autochem.hacktiv8.journal.security.CurrentUser;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
 * Kunci periode akuntansi (tutup buku): hanya ADMIN. ACCOUNTANT & AUDITOR -> 403 (matriks akses).
 */
@RestController
@Validated
@RequestMapping("/api/v1/periods")
class PeriodController {

    static final String PERIOD_CODE = "\\d{4}-(0[1-9]|1[0-2])";

    private final PeriodService service;
    private final CurrentUser currentUser;

    PeriodController(PeriodService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping("/{code}")
    PeriodResponse get(@PathVariable @Pattern(regexp = PERIOD_CODE) String code) {
        return service.get(code);
    }

    @PostMapping("/{code}/lock")
    @PreAuthorize("hasRole('ADMIN')")
    PeriodResponse lock(@PathVariable @Pattern(regexp = PERIOD_CODE) String code, Authentication auth) {
        return service.lock(code, currentUser.username(auth), currentUser.companyId(auth));
    }
}
