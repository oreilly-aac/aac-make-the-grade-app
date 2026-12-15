package mtg.admin.adminsignin.auth;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** POST /sign-in with {userid, password}; answers {token, userid} or 401. */
@RestController
public class SignInController {

    public record SignIn(String userid, String password) {
    }

    private final AdministratorRepository administrators;
    private final AdminTokenIssuer tokens;

    public SignInController(AdministratorRepository administrators, AdminTokenIssuer tokens) {
        this.administrators = administrators;
        this.tokens = tokens;
    }

    @PostMapping("/sign-in")
    public ResponseEntity<Map<String, String>> signIn(@RequestBody SignIn request) {
        if (request.userid() == null || request.password() == null) {
            return unauthorized();
        }
        return administrators.findById(request.userid())
                .filter(admin -> PasswordCheck.matches(admin, request.password()))
                .map(admin -> ResponseEntity.ok(Map.of("token", tokens.issue(admin.getUserid()),
                        "userid", admin.getUserid())))
                .orElseGet(SignInController::unauthorized);
    }

    private static ResponseEntity<Map<String, String>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "unknown userid or wrong password"));
    }
}
