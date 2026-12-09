package id.autochem.hacktiv8.journal.audit;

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
 * Aksi sensitif yang wajib dicatat ke audit trail (OWASP A09), mis. JOURNAL_APPROVED.
 *
 * @param action    JOURNAL_CREATED, JOURNAL_APPROVED, JOURNAL_POSTED, ACCOUNT_CREATED, PERIOD_LOCKED
 * @param reference nomor jurnal / kode akun / kode periode
 * @param actor     username dari claim sub
 * @param companyId perusahaan dari claim company_id
 */
public record AuditEvent(String action, String reference, String actor, String companyId) {
}
