package mtg.admin.reporting.app;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.OncePerRequestFilter;

/** Security configuration: a report is only for a signed-in administrator. */
@Configuration(proxyBeanMethods = false)
public class AdminTokenFilter extends OncePerRequestFilter {

    private final byte[] secret;

    public AdminTokenFilter(@Value("${mtg.admin-token.secret}") String secret) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/reports");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String auth = String.valueOf(request.getHeader("Authorization"));
        if (auth.startsWith("Bearer ") && isAdmin(auth.substring("Bearer ".length()))) {
            chain.doFilter(request, response);
        } else {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "sign in as an administrator");
        }
    }

    boolean isAdmin(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 2) {
            return false;
        }
        try {
            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] expected = hmac.doFinal(parts[0].getBytes(StandardCharsets.UTF_8));
            String claims = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            return MessageDigest.isEqual(expected, Base64.getUrlDecoder().decode(parts[1]))
                    && notExpired(claims);
        } catch (java.security.GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean notExpired(String claims) {
        String tail = claims.substring(claims.indexOf("\"exp\":") + 6).replaceAll("\\D.*$", "");
        return !tail.isEmpty() && Long.parseLong(tail) > Instant.now().getEpochSecond();
    }
}
