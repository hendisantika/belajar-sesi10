package id.autochem.hacktiv8.journal.journal;

import id.autochem.hacktiv8.journal.common.PageResponse;
import id.autochem.hacktiv8.journal.idempotency.IdempotentResult;
import id.autochem.hacktiv8.journal.journal.JournalDtos.CreateJournalRequest;
import id.autochem.hacktiv8.journal.journal.JournalDtos.JournalResponse;
import id.autochem.hacktiv8.journal.journal.JournalDtos.JournalSummary;
import id.autochem.hacktiv8.journal.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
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
/**
 * Sesi 10: GET untuk semua peran akuntansi (aturan URL di SecurityConfig); aksi tulis dibatasi
 * {@code @PreAuthorize}. Identitas & perusahaan selalu dari JWT, bukan dari request.
 */
@RestController
@Validated
@RequestMapping("/api/v1/journals")
class JournalController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED = "Idempotent-Replayed";
    static final String KEY_PATTERN = "[A-Za-z0-9._:-]{1,100}";

    private final JournalService service;
    private final ApprovalService approvals;
    private final CurrentUser currentUser;

    JournalController(JournalService service, ApprovalService approvals, CurrentUser currentUser) {
        this.service = service;
        this.approvals = approvals;
        this.currentUser = currentUser;
    }

    @GetMapping
    PageResponse<JournalSummary> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                      Authentication auth) {
        return service.list(currentUser.companyId(auth), page, size);
    }

    @GetMapping("/{id}")
    JournalResponse get(@PathVariable Long id, Authentication auth) {
        return service.get(id, currentUser.companyId(auth));
    }

    /** Membuat jurnal DRAFT: hanya ACCOUNTANT. Header Idempotency-Key opsional. */
    @PostMapping
    @PreAuthorize("hasRole('ACCOUNTANT')")
    ResponseEntity<JournalResponse> create(
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) @Pattern(regexp = KEY_PATTERN) String key,
            @Valid @RequestBody CreateJournalRequest request, Authentication auth) {
        return respond(HttpStatus.CREATED, service.create(request, key,
                currentUser.username(auth), currentUser.companyId(auth)));
    }

    /** Step 9: menyetujui jurnal DRAFT. Role dari JWT; pembuat jurnal tidak boleh menyetujui (403). */
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('APPROVER')")                                   // role dari JWT
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(@PathVariable Long id, Authentication auth) {
        approvals.approve(id, currentUser.username(auth), currentUser.companyId(auth));
    }

    /**
     * Posting jurnal APPROVED ke general ledger: ACCOUNTANT atau APPROVER (matriks akses).
     * Dengan Idempotency-Key, request kedua mendapat respons yang sama (200 + Idempotent-Replayed: true).
     */
    @PostMapping("/{id}/post")
    @PreAuthorize("hasAnyRole('ACCOUNTANT', 'APPROVER')")
    ResponseEntity<JournalResponse> post(
            @PathVariable Long id,
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) @Pattern(regexp = KEY_PATTERN) String key,
            Authentication auth) {
        return respond(HttpStatus.OK, service.post(id, key, currentUser.username(auth), currentUser.companyId(auth)));
    }

    private static ResponseEntity<JournalResponse> respond(HttpStatus status, IdempotentResult<JournalResponse> result) {
        return ResponseEntity.status(status)
                .header(REPLAYED, String.valueOf(result.replayed()))
                .body(result.body());
    }
}
