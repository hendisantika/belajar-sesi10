package id.autochem.hacktiv8.report.report;

import id.autochem.hacktiv8.report.client.JournalClient;
import id.autochem.hacktiv8.report.common.ServiceUnavailableException;
import id.autochem.hacktiv8.report.report.ReportTrialBalance.Source;
import id.autochem.hacktiv8.report.snapshot.TrialBalanceSnapshotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;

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
 * Neraca saldo untuk laporan. Sumber kebenaran: journal-service. report-service menyimpan salinan
 * (read model) supaya laporan tetap bisa dibaca saat journal-service sedang tidak tersedia.
 * Sesi 9: pemanggilan lewat OpenFeign {@link JournalClient} (circuit breaker + fallbackFactory).
 */
@Service
public class TrialBalanceService {

    private static final Logger log = LoggerFactory.getLogger(TrialBalanceService.class);

    private final JournalClient journal;
    private final TrialBalanceSnapshotRepository snapshots;
    private final Clock clock;

    public TrialBalanceService(JournalClient journal, TrialBalanceSnapshotRepository snapshots, Clock clock) {
        this.journal = journal;
        this.snapshots = snapshots;
        this.clock = clock;
    }

    /**
     * @param companyId perusahaan user (claim JWT company_id). journal-service memfilter dengan token yang sama
     *                  (token relay); di sini dipakai agar snapshot tidak tercampur antar perusahaan.
     */
    public ReportTrialBalance asOf(LocalDate date, String companyId) {
        try {
            log.info("Ambil neraca saldo {} per {} dari journal-service (OpenFeign)", companyId, date);
            var live = journal.trialBalance(date);
            snapshots.save(companyId, live, clock.instant());
            return ReportTrialBalance.of(live, Source.LIVE);
        } catch (ServiceUnavailableException e) {
            // dari JournalClientFallback: koneksi gagal, timeout, 5xx, tidak ada instance di Eureka, atau circuit OPEN.
            // Error 4xx (mis. 400 tanggal tidak valid) tidak ditangkap: diteruskan ke client apa adanya.
            log.warn("{}; memakai snapshot report_db untuk {} per {}", e.getMessage(), companyId, date);
            return snapshots.find(companyId, date)
                    .map(s -> ReportTrialBalance.of(s, Source.SNAPSHOT))
                    .orElseThrow(() -> new ServiceUnavailableException(
                            "Neraca saldo " + date + " sementara tidak tersedia: journal-service tidak dapat dihubungi"
                                    + " dan belum ada snapshot"));
        }
    }
}
