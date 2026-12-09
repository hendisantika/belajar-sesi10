package id.autochem.hacktiv8.journal.account;

import id.autochem.hacktiv8.journal.account.AccountDtos.AccountResponse;
import id.autochem.hacktiv8.journal.account.AccountDtos.CreateAccountRequest;
import id.autochem.hacktiv8.journal.common.PageResponse;
import id.autochem.hacktiv8.journal.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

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
@Validated
@RequestMapping("/api/v1/accounts")
class AccountController {

    private final AccountService service;
    private final CurrentUser currentUser;

    AccountController(AccountService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping
    PageResponse<AccountResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                       @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(page, size);
    }

    @GetMapping("/{code}")
    AccountResponse get(@PathVariable String code) {
        return service.get(code);
    }

    /** Master data COA: ACCOUNTANT & ADMIN (AUDITOR read-only -> 403). */
    @PostMapping
    @PreAuthorize("hasAnyRole('ACCOUNTANT', 'ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    AccountResponse create(@Valid @RequestBody CreateAccountRequest request, Authentication auth) {
        return service.create(request, currentUser.username(auth), currentUser.companyId(auth));
    }
}
