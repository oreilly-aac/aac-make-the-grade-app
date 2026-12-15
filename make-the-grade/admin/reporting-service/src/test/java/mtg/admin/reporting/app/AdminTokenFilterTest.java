package mtg.admin.reporting.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class AdminTokenFilterTest {

    private final AdminTokenFilter filter = new AdminTokenFilter("secret");

    @Test
    void acceptsAValidUnexpiredToken() throws Exception {
        assertThat(filter.isAdmin(token("secret", Instant.now().getEpochSecond() + 60))).isTrue();
    }

    @Test
    void rejectsAForgedOrExpiredToken() throws Exception {
        assertThat(filter.isAdmin(token("other", Instant.now().getEpochSecond() + 60))).isFalse();
        assertThat(filter.isAdmin(token("secret", Instant.now().getEpochSecond() - 60))).isFalse();
        assertThat(filter.isAdmin("garbage")).isFalse();
    }

    private static String token(String key, long exp) throws Exception {
        Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        String body = b64.encodeToString(("{\"sub\":\"admin\",\"exp\":" + exp + "}").getBytes(StandardCharsets.UTF_8));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return body + "." + b64.encodeToString(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }
}
