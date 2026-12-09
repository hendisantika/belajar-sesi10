package id.autochem.hacktiv8.journal.period;

import id.autochem.hacktiv8.journal.audit.AuditEvent;
import id.autochem.hacktiv8.journal.common.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
@Service
public class PeriodService {

    private static final Logger log = LoggerFactory.getLogger(PeriodService.class);

    private final PeriodRepository periods;
    private final ApplicationEventPublisher events;

    public PeriodService(PeriodRepository periods, ApplicationEventPublisher events) {
        this.periods = periods;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PeriodResponse get(String code) {
        return PeriodResponse.from(find(code));
    }

    /** Tutup buku periode. Memanggil ulang untuk periode yang sudah CLOSED aman (idempoten, tanpa audit ganda). */
    @Transactional
    public PeriodResponse lock(String code, String lockedBy, String companyId) {
        Period period = find(code);
        if (period.isOpen()) {
            period.lock();
            events.publishEvent(new AuditEvent("PERIOD_LOCKED", code, lockedBy, companyId));
            log.info("Periode {} dikunci oleh {}", code, lockedBy);
        }
        return PeriodResponse.from(period);
    }

    private Period find(String code) {
        return periods.findByCode(code)
                .orElseThrow(() -> new NotFoundException("Periode " + code + " tidak ditemukan"));
    }
}
