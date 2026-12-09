package id.autochem.hacktiv8.journal.journal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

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
public interface JournalEntryRepository extends JpaRepository<JournalEntry, Long> {

    /**
     * Sesi 10 (anti-BOLA): ambil berdasarkan id DAN perusahaan user. Jurnal perusahaan lain tidak pernah
     * terbaca, sehingga service mengembalikan 404 (bukan 403) dan penyerang tidak bisa menebak id mana yang ada.
     * Pengganti {@code findWithLinesById(id)} yang rentan Broken Object Level Authorization.
     */
    @EntityGraph(attributePaths = {"lines", "lines.account"})
    Optional<JournalEntry> findWithLinesByIdAndCompanyId(Long id, String companyId);

    Page<JournalEntry> findByCompanyId(String companyId, Pageable pageable);

    @Query(value = "select nextval('journal_entry_no_seq')", nativeQuery = true)
    long nextEntrySequence();
}
