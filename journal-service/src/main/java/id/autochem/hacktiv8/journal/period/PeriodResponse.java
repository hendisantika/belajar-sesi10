package id.autochem.hacktiv8.journal.period;

import java.time.LocalDate;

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
public record PeriodResponse(String code, LocalDate startDate, LocalDate endDate, PeriodStatus status) {

    public static PeriodResponse from(Period p) {
        return new PeriodResponse(p.getCode(), p.getStartDate(), p.getEndDate(), p.getStatus());
    }
}
