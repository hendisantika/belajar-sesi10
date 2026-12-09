package id.autochem.hacktiv8.journal.audit;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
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
 * Audit trail di tabel audit_log. Listener sinkron: insert ikut transaksi aksi bisnisnya, sehingga
 * aksi yang di-rollback tidak meninggalkan jejak palsu dan aksi yang commit pasti tercatat.
 */
@Repository
public class AuditLogRepository {

    private final JdbcClient jdbc;
    private final Clock clock;

    public AuditLogRepository(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @EventListener
    public void on(AuditEvent event) {
        jdbc.sql("""
                        INSERT INTO audit_log (action, reference, actor, company_id, occurred_at)
                        VALUES (:action, :reference, :actor, :companyId, :at)
                        """)
                .param("action", event.action())
                .param("reference", event.reference())
                .param("actor", event.actor())
                .param("companyId", event.companyId())
                .param("at", Timestamp.from(clock.instant()))
                .update();
    }

    /** Audit trail milik satu perusahaan saja (anti-BOLA), terbaru dulu. */
    public List<AuditLogEntry> latest(String companyId, int limit) {
        return jdbc.sql("""
                        SELECT action, reference, actor, occurred_at FROM audit_log
                        WHERE company_id = :companyId ORDER BY occurred_at DESC, id DESC LIMIT :limit
                        """)
                .param("companyId", companyId)
                .param("limit", limit)
                .query((rs, n) -> new AuditLogEntry(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getTimestamp(4).toInstant()))
                .list();
    }

    public record AuditLogEntry(String action, String reference, String actor, Instant occurredAt) {
    }
}
