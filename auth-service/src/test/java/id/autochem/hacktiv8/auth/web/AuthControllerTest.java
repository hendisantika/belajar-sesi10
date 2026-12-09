package id.autochem.hacktiv8.auth.web;

import id.autochem.hacktiv8.auth.TestKeys;
import id.autochem.hacktiv8.auth.config.AuthSecurityConfig;
import id.autochem.hacktiv8.auth.jwt.JwtKeyConfig;
import id.autochem.hacktiv8.auth.jwt.TokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.provisioning.UserDetailsManager;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Created by IntelliJ IDEA.
 * Project : auth-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 10/12/26
 * Time: 05.04
 */
@WebMvcTest({AuthController.class, TokenController.class})
@Import({AuthSecurityConfig.class, JwtKeyConfig.class})
@ActiveProfiles("test")
class AuthControllerTest {

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    UserDetailsManager users;   // ganti JdbcUserDetailsManager: slice test tanpa database

    @MockitoBean
    TokenService tokens;

    @Test
    void meDenganJwtMengembalikanUsernameDanRole() throws Exception {
        mvc.perform(get("/api/v1/auth/me")
                        .with(jwt().jwt(j -> j.subject("budi"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ACCOUNTANT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("budi"))
                .andExpect(jsonPath("$.roles[0]").value("ROLE_ACCOUNTANT"));
    }

    @Test
    void meTanpaToken401() throws Exception {
        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meDenganHttpBasicDitolak401() throws Exception {
        // HTTP Basic hanya untuk menukar kredensial di /api/v1/auth/token
        mvc.perform(get("/api/v1/auth/me").with(httpBasic("budi", "secret")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenEndpointTanpaKredensial401() throws Exception {
        mvc.perform(post("/api/v1/auth/token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenEndpointTidakMenerimaBearer401() throws Exception {
        // token (curian) tidak bisa dipakai untuk menerbitkan token baru: chain /token hanya HTTP Basic.
        // (post-processor jwt() melewati filter, jadi di sini dikirim header Authorization sungguhan)
        mvc.perform(post("/api/v1/auth/token").header("Authorization", "Bearer eyJhbGciOiJSUzI1NiJ9.e30.c2ln"))
                .andExpect(status().isUnauthorized());
    }
}
