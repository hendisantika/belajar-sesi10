package id.autochem.hacktiv8.journal.journal;

import id.autochem.hacktiv8.journal.account.AccountService;
import id.autochem.hacktiv8.journal.audit.AuditEvent;
import id.autochem.hacktiv8.journal.common.NotFoundException;
import id.autochem.hacktiv8.journal.common.PageResponse;
import id.autochem.hacktiv8.journal.idempotency.IdempotencyService;
import id.autochem.hacktiv8.journal.idempotency.IdempotentResult;
import id.autochem.hacktiv8.journal.journal.JournalDtos.CreateJournalRequest;
import id.autochem.hacktiv8.journal.journal.JournalDtos.JournalResponse;
import id.autochem.hacktiv8.journal.journal.JournalDtos.JournalSummary;
import id.autochem.hacktiv8.journal.ledger.LedgerEntry;
import id.autochem.hacktiv8.journal.ledger.LedgerEntryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
 * Sesi 10: setiap operasi menerima {@code companyId} dari JWT dan hanya menyentuh jurnal milik perusahaan itu.
 */
@Service
@Transactional(readOnly = true)
public class JournalService {

    private static final Logger log = LoggerFactory.getLogger(JournalService.class);

    private final JournalEntryRepository journals;
    private final LedgerEntryRepository ledger;
    private final AccountService accounts;
    private final PostingPolicy policy;
    private final IdempotencyService idempotency;
    private final ApplicationEventPublisher events;

    public JournalService(JournalEntryRepository journals, LedgerEntryRepository ledger, AccountService accounts,
                          PostingPolicy policy, IdempotencyService idempotency, ApplicationEventPublisher events) {
        this.journals = journals;
        this.ledger = ledger;
        this.accounts = accounts;
        this.policy = policy;
        this.idempotency = idempotency;
        this.events = events;
    }

    public PageResponse<JournalSummary> list(String companyId, int page, int size) {
        var sort = Sort.by(Sort.Order.desc("entryDate"), Sort.Order.desc("id"));
        return PageResponse.of(journals.findByCompanyId(companyId, PageRequest.of(page, size, sort))
                .map(JournalSummary::from));
    }

    // [X] Broken Object Level Authorization: id ditebak -> data perusahaan lain bocor
    //     public JournalResponse get(Long id) { return JournalResponse.from(journals.findById(id).orElseThrow()); }
    // [OK] Ambil berdasarkan id DAN kepemilikan user saat ini (company_id dari JWT)
    public JournalResponse get(Long id, String companyId) {
        return JournalResponse.from(find(id, companyId));
    }

    /** Membuat jurnal DRAFT. Belum memengaruhi ledger sampai disetujui & diposting. */
    @Transactional
    public JournalResponse create(CreateJournalRequest request, String createdBy, String companyId) {
        policy.check(request.entryDate());
        String entryNo = "JV-%d-%04d".formatted(request.entryDate().getYear(), journals.nextEntrySequence());
        var entry = new JournalEntry(entryNo, request.entryDate(), request.description(), companyId, createdBy);
        request.lines().forEach(l -> entry.addLine(accounts.findByCode(l.accountCode()), l.debit(), l.credit(), l.memo()));
        entry.assertBalanced();
        var saved = journals.save(entry);
        events.publishEvent(new AuditEvent("JOURNAL_CREATED", entryNo, createdBy, companyId));
        return JournalResponse.from(saved);
    }

    /**
     * Pembuatan jurnal dengan Idempotency-Key: request yang sama dua kali tetap membuat SATU jurnal.
     * Scope menyertakan perusahaan: key yang sama dari perusahaan lain tidak pernah me-replay jurnal kita (409).
     */
    @Transactional
    public IdempotentResult<JournalResponse> create(CreateJournalRequest request, String idempotencyKey,
                                                    String createdBy, String companyId) {
        return idempotency.execute(idempotencyKey, companyId + " POST /api/v1/journals", request, 201,
                JournalResponse.class, () -> create(request, createdBy, companyId));
    }

    /**
     * Posting dengan Idempotency-Key: posting ganda (retry client, klik dua kali, timeout di gateway)
     * mengembalikan respons yang sama dan ledger tetap SATU mutasi.
     */
    @Transactional
    public IdempotentResult<JournalResponse> post(Long id, String idempotencyKey, String postedBy, String companyId) {
        return idempotency.execute(idempotencyKey, companyId + " POST /api/v1/journals/" + id + "/post", null, 200,
                JournalResponse.class, () -> post(id, postedBy, companyId));
    }

    /**
     * Posting: status POSTED + tulis ledger_entry dalam SATU transaksi lokal (ACID di dalam service).
     * Sesi 10: hanya jurnal APPROVED yang boleh diposting.
     */
    @Transactional
    public JournalResponse post(Long id, String postedBy, String companyId) {
        var entry = find(id, companyId);
        policy.check(entry.getEntryDate());
        entry.markPosted();
        entry.getLines().forEach(line -> ledger.save(LedgerEntry.from(line)));
        events.publishEvent(new AuditEvent("JOURNAL_POSTED", entry.getEntryNo(), postedBy, companyId));
        log.info("Jurnal {} diposting oleh {}: {} baris ledger", entry.getEntryNo(), postedBy, entry.getLines().size());
        return JournalResponse.from(entry);
    }

    JournalEntry find(Long id, String companyId) {
        return journals.findWithLinesByIdAndCompanyId(id, companyId)
                .orElseThrow(() -> new NotFoundException("Jurnal " + id + " tidak ditemukan"));   // 404, bukan 403
    }
}
