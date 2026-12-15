package mtg.testing.studentsignin.auth;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Session tokens for the Student UI, verified by the Test Taker with the Testing Quantum's secret.
 * Every sign-in carries a fresh session id (sid): the Test Taker starts the student test over when
 * it sees a new one, and within one sign-in the student test is forward only.
 */
@Component
public class StudentTokens {

    private final SecretKeySpec key;
    private final Duration lifetime;

    public StudentTokens(@Value("${mtg.student-token.secret}") String secret,
                         @Value("${mtg.student-token.ttl:PT4H}") Duration lifetime) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.lifetime = lifetime;
    }

    public String issue(Roster.Student student) {
        String claims = String.format(
                "{\"student_id\":\"%s\",\"school_id\":\"%s\",\"teacher_id\":\"%s\",\"grade_level\":%d,"
                        + "\"sid\":\"%s\",\"exp\":%d}",
                student.studentId(), student.schoolId(), student.teacherId(), student.gradeLevel(),
                UUID.randomUUID(), Instant.now().plus(lifetime).getEpochSecond());
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        String payload = enc.encodeToString(claims.getBytes(StandardCharsets.UTF_8));
        return payload + "." + enc.encodeToString(mac(payload));
    }

    private byte[] mac(String payload) {
        try {
            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(key);
            return hmac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
