package id.autochem.hacktiv8.auth;

import org.springframework.test.context.DynamicPropertyRegistry;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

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
/**
 * Pasangan kunci RSA khusus test, dibuat saat runtime: tidak ada private key yang di-commit dan test
 * tidak bergantung pada ./generate-keys.sh (mis. di CI).
 */
public final class TestKeys {

    public static final KeyPair PAIR = generate();
    public static final KeyPair OTHER_PAIR = generate();     // kunci "penyerang" untuk uji signature salah

    private TestKeys() {
    }

    public static RSAPublicKey publicKey() {
        return (RSAPublicKey) PAIR.getPublic();
    }

    public static RSAPrivateKey privateKey() {
        return (RSAPrivateKey) PAIR.getPrivate();
    }

    /** Isi PEM langsung sebagai nilai properti (RsaKeyConversionServicePostProcessor menerima "-----BEGIN ..."). */
    public static void register(DynamicPropertyRegistry registry) {
        registry.add("jwt.public-key", () -> pem("PUBLIC KEY", PAIR.getPublic().getEncoded()));
        registry.add("jwt.private-key", () -> pem("PRIVATE KEY", PAIR.getPrivate().getEncoded()));
    }

    private static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der)
                + "\n-----END " + type + "-----\n";
    }

    private static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
