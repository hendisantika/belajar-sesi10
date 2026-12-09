package id.autochem.hacktiv8.report.snapshot;

import id.autochem.hacktiv8.report.client.JournalTrialBalance;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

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
 * Read model di report_db. Upsert idempoten per (company_id, asOf): menyimpan ulang data yang sama aman.
 * Sesi 10: setiap query memakai company_id dari JWT, snapshot perusahaan lain tidak pernah terbaca.
 */
@Repository
public class TrialBalanceSnapshotRepository {

    private final JdbcClient jdbc;

    public TrialBalanceSnapshotRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void save(String companyId, JournalTrialBalance tb, Instant fetchedAt) {
        jdbc.sql("""
                        INSERT INTO trial_balance_snapshot
                            (company_id, as_of, source_generated_at, fetched_at, total_debit, total_credit, balanced)
                        VALUES (:companyId, :asOf, :generatedAt, :fetchedAt, :debit, :credit, :balanced)
                        ON CONFLICT (company_id, as_of) DO UPDATE SET
                            source_generated_at = EXCLUDED.source_generated_at,
                            fetched_at = EXCLUDED.fetched_at,
                            total_debit = EXCLUDED.total_debit,
                            total_credit = EXCLUDED.total_credit,
                            balanced = EXCLUDED.balanced
                        """)
                .param("companyId", companyId)
                .param("asOf", tb.asOf())
                .param("generatedAt", Timestamp.from(tb.generatedAt()))
                .param("fetchedAt", Timestamp.from(fetchedAt))
                .param("debit", tb.totalDebit())
                .param("credit", tb.totalCredit())
                .param("balanced", tb.balanced())
                .update();
        jdbc.sql("DELETE FROM trial_balance_snapshot_line WHERE company_id = :companyId AND as_of = :asOf")
                .param("companyId", companyId).param("asOf", tb.asOf()).update();
        for (var line : tb.lines()) {
            jdbc.sql("""
                            INSERT INTO trial_balance_snapshot_line
                                (company_id, as_of, account_code, account_name, account_type, debit, credit)
                            VALUES (:companyId, :asOf, :code, :name, :type, :debit, :credit)
                            """)
                    .param("companyId", companyId)
                    .param("asOf", tb.asOf())
                    .param("code", line.accountCode())
                    .param("name", line.accountName())
                    .param("type", line.accountType())
                    .param("debit", line.debit())
                    .param("credit", line.credit())
                    .update();
        }
    }

    @Transactional(readOnly = true)
    public Optional<JournalTrialBalance> find(String companyId, LocalDate asOf) {
        List<JournalTrialBalance.Line> lines = jdbc.sql("""
                        SELECT account_code, account_name, account_type, debit, credit
                        FROM trial_balance_snapshot_line WHERE company_id = :companyId AND as_of = :asOf
                        ORDER BY account_code
                        """)
                .param("companyId", companyId)
                .param("asOf", asOf)
                .query((rs, n) -> new JournalTrialBalance.Line(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getBigDecimal(4), rs.getBigDecimal(5)))
                .list();
        return jdbc.sql("""
                        SELECT source_generated_at, total_debit, total_credit, balanced
                        FROM trial_balance_snapshot WHERE company_id = :companyId AND as_of = :asOf
                        """)
                .param("companyId", companyId)
                .param("asOf", asOf)
                .query((rs, n) -> new JournalTrialBalance(asOf, rs.getTimestamp(1).toInstant(), lines,
                        rs.getBigDecimal(2), rs.getBigDecimal(3), rs.getBoolean(4)))
                .optional();
    }
}
