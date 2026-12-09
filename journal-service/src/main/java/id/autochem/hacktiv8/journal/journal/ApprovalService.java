package id.autochem.hacktiv8.journal.journal;

import id.autochem.hacktiv8.journal.audit.AuditEvent;
import id.autochem.hacktiv8.journal.common.SegregationOfDutiesException;
import id.autochem.hacktiv8.journal.journal.JournalDtos.JournalResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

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
 * Step 9: use case approve jurnal. Role APPROVER sudah dicek {@code @PreAuthorize} di controller;
 * di sini aturan berbasis data: jurnal milik perusahaan user (anti-BOLA) dan pembuat != penyetuju
 * (segregation of duties).
 */
@Service
public class ApprovalService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);

    private final JournalService journals;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ApprovalService(JournalService journals, ApplicationEventPublisher events, Clock clock) {
        this.journals = journals;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public JournalResponse approve(Long id, String approver, String companyId) {
        JournalEntry entry = journals.find(id, companyId);                  // anti-BOLA: 404 bila beda perusahaan
        if (entry.getCreatedBy().equals(approver)) {                         // segregation
            throw new SegregationOfDutiesException(                          // of duties
                    "Pembuat jurnal tidak boleh menyetujui jurnalnya sendiri");
        }
        entry.approve(approver, clock.instant());
        events.publishEvent(new AuditEvent("JOURNAL_APPROVED", entry.getEntryNo(), approver, companyId));
        log.info("Jurnal {} disetujui oleh {} (dibuat oleh {})", entry.getEntryNo(), approver, entry.getCreatedBy());
        return JournalResponse.from(entry);
    }
}
