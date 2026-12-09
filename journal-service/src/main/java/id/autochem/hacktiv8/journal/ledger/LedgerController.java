package id.autochem.hacktiv8.journal.ledger;

import id.autochem.hacktiv8.journal.security.CurrentUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * Created by IntelliJ IDEA.
 * Project : journal-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 08/12/26
 * Time: 04.10
 */
@RestController
@RequestMapping("/api/v1/ledger")
class LedgerController {

    private final LedgerService service;
    private final CurrentUser currentUser;

    LedgerController(LedgerService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** Dipanggil report-service lewat nama logis: http://journal-service/api/v1/ledger/trial-balance */
    @GetMapping("/trial-balance")
    TrialBalance trialBalance(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
                              Authentication auth) {
        return service.trialBalance(asOf, currentUser.companyId(auth));
    }

    /** Buku besar per akun. Dipanggil report-service: http://journal-service/api/v1/ledger/1102?asOf=... */
    @GetMapping("/{accountCode}")
    List<AccountLedgerEntry> accountLedger(@PathVariable String accountCode,
                                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
                                           Authentication auth) {
        return service.accountLedger(accountCode, asOf, currentUser.companyId(auth));
    }
}
