package id.autochem.hacktiv8.journal.security;

import id.autochem.hacktiv8.journal.account.AccountDtos.AccountResponse;
import id.autochem.hacktiv8.journal.account.AccountService;
import id.autochem.hacktiv8.journal.account.AccountType;
import id.autochem.hacktiv8.journal.account.NormalBalance;
import id.autochem.hacktiv8.journal.audit.AuditLogRepository;
import id.autochem.hacktiv8.journal.common.PageResponse;
import id.autochem.hacktiv8.journal.config.JwtResourceServerConfig;
import id.autochem.hacktiv8.journal.config.SecurityConfig;
import id.autochem.hacktiv8.journal.idempotency.IdempotentResult;
import id.autochem.hacktiv8.journal.journal.ApprovalService;
import id.autochem.hacktiv8.journal.journal.JournalDtos.JournalResponse;
import id.autochem.hacktiv8.journal.journal.JournalService;
import id.autochem.hacktiv8.journal.journal.JournalStatus;
import id.autochem.hacktiv8.journal.ledger.LedgerService;
import id.autochem.hacktiv8.journal.ledger.TrialBalance;
import id.autochem.hacktiv8.journal.period.PeriodResponse;
import id.autochem.hacktiv8.journal.period.PeriodService;
import id.autochem.hacktiv8.journal.period.PeriodStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Created by IntelliJ IDEA.
 * Project : journal-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 10/12/26
 * Time: 05.15
 */
/**
 * Bukti 401/403 (slide "Matriks Akses Role"): satu test per sel matriks, memakai {@code jwt()} dari
 * spring-security-test tanpa IdP sungguhan. Service di-mock: yang diuji hanya aturan akses
 * (SecurityFilterChain + {@code @PreAuthorize}). Matriks lengkap: docs/access-matrix.md.
 */
@WebMvcTest
@Import({SecurityConfig.class, JwtResourceServerConfig.class, ProblemSecurityHandlers.class, CurrentUser.class})
@ActiveProfiles("test")
class AccessMatrixTest {

    static final String ACCOUNT_JSON = """
            {"code":"1103","name":"Kas Kecil","type":"ASSET"}""";
    static final String JOURNAL_JSON = """
            {"entryDate":"2026-12-01","description":"Sewa","lines":[
              {"accountCode":"6201","debit":100},{"accountCode":"1102","credit":100}]}""";

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestTokens.register(registry);
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountService accounts;
    @MockitoBean
    JournalService journals;
    @MockitoBean
    ApprovalService approvals;
    @MockitoBean
    PeriodService periods;
    @MockitoBean
    LedgerService ledger;
    @MockitoBean
    AuditLogRepository auditLog;

    @BeforeEach
    void stubServices() {
        var journal = new JournalResponse(1L, "JV-2026-0006", LocalDate.of(2026, 12, 1), "Sewa", JournalStatus.DRAFT,
                "budi", null, null, null, BigDecimal.TEN, BigDecimal.TEN, List.of());
        var account = new AccountResponse("1103", "Kas Kecil", AccountType.ASSET, NormalBalance.DEBIT, true);
        when(accounts.list(anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(account), 0, 20, 1, 1));
        when(accounts.create(any(), anyString(), anyString())).thenReturn(account);
        when(journals.create(any(), isNull(), anyString(), anyString())).thenReturn(new IdempotentResult<>(journal, false));
        when(journals.post(anyLong(), isNull(), anyString(), anyString())).thenReturn(new IdempotentResult<>(journal, false));
        when(approvals.approve(anyLong(), anyString(), anyString())).thenReturn(journal);
        when(periods.lock(anyString(), anyString(), anyString())).thenReturn(new PeriodResponse("2026-11",
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), PeriodStatus.CLOSED));
        when(ledger.trialBalance(any(), anyString()))
                .thenReturn(TrialBalance.of(LocalDate.of(2026, 11, 30), Instant.now(), List.of()));
        when(auditLog.latest(anyString(), anyInt())).thenReturn(List.of());
    }

    // ---- 3 test dari slide "Bukti 401/403 dengan Test" ----

    @Test
    void tanpa_token_401() throws Exception {
        mvc.perform(post("/api/v1/journals/1/post"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", startsWith("Bearer")))   // + resource_metadata (RFC 9728)
                .andExpect(jsonPath("$.title").value("Unauthorized"));
    }

    @Test
    void auditor_tidak_boleh_posting_403() throws Exception {
        mvc.perform(post("/api/v1/journals/1/post")
                        .with(jwt().jwt(j -> j.subject("sari").claim("company_id", "AUTOCHEM-01"))
                                .authorities(new SimpleGrantedAuthority("ROLE_AUDITOR"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));
    }

    @Test
    void accountant_boleh_posting() throws Exception {
        mvc.perform(post("/api/v1/journals/1/post")
                        .with(jwt().jwt(j -> j.subject("budi").claim("company_id", "AUTOCHEM-01"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ACCOUNTANT"))))
                .andExpect(status().isOk());
    }

    // ---- Matriks lengkap: endpoint x role ----

    @ParameterizedTest(name = "{0} {1} sebagai {2} -> {3}")
    @CsvSource({
            // endpoint                                  role         status
            "GET,  /api/v1/accounts,                     ACCOUNTANT,  200",
            "GET,  /api/v1/accounts,                     APPROVER,    200",
            "GET,  /api/v1/accounts,                     AUDITOR,     200",
            "GET,  /api/v1/accounts,                     ADMIN,       200",
            "GET,  /api/v1/accounts,                     NONE,        401",
            "POST, /api/v1/accounts,                     ACCOUNTANT,  201",
            "POST, /api/v1/accounts,                     APPROVER,    403",
            "POST, /api/v1/accounts,                     AUDITOR,     403",
            "POST, /api/v1/accounts,                     ADMIN,       201",
            "POST, /api/v1/accounts,                     NONE,        401",
            "POST, /api/v1/journals,                     ACCOUNTANT,  201",
            "POST, /api/v1/journals,                     APPROVER,    403",
            "POST, /api/v1/journals,                     AUDITOR,     403",
            "POST, /api/v1/journals,                     ADMIN,       403",
            "POST, /api/v1/journals,                     NONE,        401",
            "POST, /api/v1/journals/1/approve,           ACCOUNTANT,  403",
            "POST, /api/v1/journals/1/approve,           APPROVER,    204",
            "POST, /api/v1/journals/1/approve,           AUDITOR,     403",
            "POST, /api/v1/journals/1/approve,           ADMIN,       403",
            "POST, /api/v1/journals/1/approve,           NONE,        401",
            "POST, /api/v1/journals/1/post,              ACCOUNTANT,  200",
            "POST, /api/v1/journals/1/post,              APPROVER,    200",
            "POST, /api/v1/journals/1/post,              AUDITOR,     403",
            "POST, /api/v1/journals/1/post,              ADMIN,       403",
            "POST, /api/v1/journals/1/post,              NONE,        401",
            "GET,  /api/v1/ledger/trial-balance,         ACCOUNTANT,  200",
            "GET,  /api/v1/ledger/trial-balance,         APPROVER,    200",
            "GET,  /api/v1/ledger/trial-balance,         AUDITOR,     200",
            "GET,  /api/v1/ledger/trial-balance,         ADMIN,       200",
            "GET,  /api/v1/ledger/trial-balance,         NONE,        401",
            "POST, /api/v1/periods/2026-11/lock,         ACCOUNTANT,  403",
            "POST, /api/v1/periods/2026-11/lock,         APPROVER,    403",
            "POST, /api/v1/periods/2026-11/lock,         AUDITOR,     403",
            "POST, /api/v1/periods/2026-11/lock,         ADMIN,       200",
            "POST, /api/v1/periods/2026-11/lock,         NONE,        401",
            "GET,  /api/v1/audit-logs,                   ACCOUNTANT,  403",
            "GET,  /api/v1/audit-logs,                   APPROVER,    403",
            "GET,  /api/v1/audit-logs,                   AUDITOR,     200",
            "GET,  /api/v1/audit-logs,                   ADMIN,       200",
            "GET,  /api/v1/audit-logs,                   NONE,        401",
            "GET,  /api/v1/accounts,                     GUEST,       403",   // token sah, bukan peran akuntansi
    })
    void matriksAkses(String method, String path, String role, int expected) throws Exception {
        MockHttpServletRequestBuilder request = request(HttpMethod.valueOf(method), path);
        if (path.endsWith("/trial-balance")) {
            request.param("asOf", "2026-11-30");
        }
        if (path.equals("/api/v1/accounts") && method.equals("POST")) {
            request.contentType(MediaType.APPLICATION_JSON).content(ACCOUNT_JSON);
        }
        if (path.equals("/api/v1/journals")) {
            request.contentType(MediaType.APPLICATION_JSON).content(JOURNAL_JSON);
        }
        if (!role.equals("NONE")) {
            request.with(jwt().jwt(j -> j.subject("user-" + role.toLowerCase()).claim("company_id", "AUTOCHEM-01"))
                    .authorities(new SimpleGrantedAuthority("ROLE_" + role)));
        }
        mvc.perform(request).andExpect(status().is(expected));
    }

    @Test
    void tokenTanpaCompanyIdDitolak403() throws Exception {
        // token sah & role benar, tetapi tidak membawa company_id: data tidak bisa difilter -> tolak
        mvc.perform(request(HttpMethod.GET, "/api/v1/journals")
                        .with(jwt().jwt(j -> j.subject("budi"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ACCOUNTANT"))))
                .andExpect(status().isForbidden());
    }
}
