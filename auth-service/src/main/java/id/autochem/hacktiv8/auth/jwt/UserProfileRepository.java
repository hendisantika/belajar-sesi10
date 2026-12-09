package id.autochem.hacktiv8.auth.jwt;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Created by IntelliJ IDEA.
 * Project : auth-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 10/12/26
 * Time: 05.03
 */
/**
 * user -> perusahaan (tabel user_profile). company_id masuk ke claim JWT dan dipakai service lain
 * untuk memfilter data per perusahaan (anti-BOLA).
 */
@Repository
public class UserProfileRepository {

    private final JdbcClient jdbc;

    public UserProfileRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public String companyOf(String username) {
        return jdbc.sql("SELECT company_id FROM user_profile WHERE username = :username")
                .param("username", username)
                .query(String.class)
                .optional()
                .orElseThrow(() -> new IllegalStateException("User " + username + " belum punya user_profile"));
    }
}
