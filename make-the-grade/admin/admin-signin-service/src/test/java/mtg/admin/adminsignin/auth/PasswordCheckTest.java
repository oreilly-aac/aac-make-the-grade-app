package mtg.admin.adminsignin.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PasswordCheckTest {

    @Test
    void theSeededPasswordMatchesItsHash() {
        Administrator admin = new Administrator("admin", "mtg-admin-salt",
                PasswordCheck.hash("mtg-admin-salt", "make-the-grade"));
        assertThat(PasswordCheck.matches(admin, "make-the-grade")).isTrue();
        assertThat(PasswordCheck.matches(admin, "wrong")).isFalse();
    }

    @Test
    void issuedTokensHaveClaimsAndSignature() {
        String token = new AdminTokenIssuer("secret", java.time.Duration.ofHours(1)).issue("admin");
        assertThat(token.split("\\.")).hasSize(2);
    }
}
