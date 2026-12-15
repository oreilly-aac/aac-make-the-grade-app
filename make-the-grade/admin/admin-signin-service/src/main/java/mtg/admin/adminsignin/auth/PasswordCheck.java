package mtg.admin.adminsignin.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Salted SHA-256, enough for two seeded administrators in a teaching exercise. */
public final class PasswordCheck {

    private PasswordCheck() {
    }

    public static String hash(String salt, String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((salt + ":" + password).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean matches(Administrator admin, String password) {
        byte[] expected = admin.getPasswordHash().getBytes(StandardCharsets.UTF_8);
        byte[] actual = hash(admin.getSalt(), password).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }
}
