package mtg.admin.adminsignin.auth;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Issues the session token the Admin UI carries on every call: base64url(claims).base64url(HMAC-SHA256).
 * Test Administration and Reporting verify it with the same Administration Quantum secret, so no
 * service calls Admin Sign-in synchronously.
 */
@Component
public class AdminTokenIssuer {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

    private final byte[] secret;
    private final Duration ttl;
    private final Clock clock;

    public AdminTokenIssuer(@Value("${mtg.admin-token.secret}") String secret,
                            @Value("${mtg.admin-token.ttl:PT8H}") Duration ttl) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.ttl = ttl;
        this.clock = Clock.systemUTC();
    }

    public String issue(String userid) {
        long expires = clock.instant().plus(ttl).getEpochSecond();
        String claims = "{\"sub\":\"" + userid + "\",\"role\":\"admin\",\"exp\":" + expires + "}";
        String body = B64.encodeToString(claims.getBytes(StandardCharsets.UTF_8));
        return body + "." + B64.encodeToString(sign(body));
    }

    private byte[] sign(String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("cannot sign the admin token", e);
        }
    }
}
