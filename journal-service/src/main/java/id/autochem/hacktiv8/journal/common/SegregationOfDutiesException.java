package id.autochem.hacktiv8.journal.common;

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
 * Pelanggaran segregation of duties (mis. pembuat jurnal menyetujui jurnalnya sendiri) -> HTTP 403.
 * Berbeda dengan 403 karena role: role-nya benar, tetapi aturan berbasis data menolak.
 */
public class SegregationOfDutiesException extends RuntimeException {

    public SegregationOfDutiesException(String message) {
        super(message);
    }
}
