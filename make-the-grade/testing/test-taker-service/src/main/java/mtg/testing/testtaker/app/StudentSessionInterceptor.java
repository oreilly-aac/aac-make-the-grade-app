package mtg.testing.testtaker.app;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Web configuration: verifies the token Student Sign-in issued and exposes its claims as request
 * attributes (student_id, school_id, teacher_id, grade_level, sid) to the components.
 */
@Configuration
public class StudentSessionInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    private static final TypeReference<Map<String, Object>> CLAIMS = new TypeReference<>() { };

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final SecretKeySpec signingKey;

    public StudentSessionInterceptor(@Value("${mtg.student-token.secret}") String secret) {
        signingKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/next", "/answer");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        Map<String, Object> claims = claimsOf(request.getHeader("Authorization"));
        if (claims == null) {
            response.sendError(401, "sign in as a student first");
            return false;
        }
        claims.forEach(request::setAttribute);
        return true;
    }

    Map<String, Object> claimsOf(String authorization) throws NoSuchAlgorithmException, InvalidKeyException {
        String[] token = authorization == null ? new String[0] : authorization.replaceFirst("^Bearer ", "").split("\\.");
        if (token.length != 2) {
            return null;
        }
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(signingKey);
        byte[] signature = mac.doFinal(token[0].getBytes(StandardCharsets.UTF_8));
        if (!MessageDigest.isEqual(signature, Base64.getUrlDecoder().decode(token[1]))) {
            return null;
        }
        Map<String, Object> claims = mapper.readValue(Base64.getUrlDecoder().decode(token[0]), CLAIMS);
        long expiry = ((Number) claims.getOrDefault("exp", 0)).longValue();
        return expiry > Instant.now().getEpochSecond() ? claims : null;
    }
}
