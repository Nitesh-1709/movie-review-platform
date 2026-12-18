package app.frameline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.frameline.data.User;
import app.frameline.data.UserRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthTest extends ApiTestBase {
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;

    @Test
    void registerLoginLogoutAndMe() throws Exception {
        Client c = newUser();
        assertThat(c.getJson("/api/auth/me").get("username").asText()).isEqualTo(c.username);
        c.post("/api/auth/logout", null).andExpect(status().isOk());
        anonymous().get("/api/auth/me").andExpect(status().isNoContent());
        Client again = login(c.username, PW);
        assertThat(again.getJson("/api/auth/me").get("role").asText()).isEqualTo("USER");
    }

    @Test
    void passwordsAreStoredWithBcrypt() throws Exception {
        Client c = newUser();
        User u = users.findByUsernameIgnoreCase(c.username).orElseThrow();
        assertThat(u.getPasswordHash()).startsWith("$2").isNotEqualTo(PW);
        assertThat(encoder.matches(PW, u.getPasswordHash())).isTrue();
    }

    @Test
    void duplicateAndWeakRegistrationAreRejected() throws Exception {
        Client c = newUser();
        anonymous().post("/api/auth/register", Map.of("username", c.username, "email", "other@example.com", "displayName", "X",
                "password", PW, "securityQuestion", "q", "securityAnswer", "a")).andExpect(status().isConflict());
        anonymous().post("/api/auth/register", Map.of("username", "weakling", "email", "weak@example.com", "displayName", "X",
                "password", "password", "securityQuestion", "q", "securityAnswer", "a")).andExpect(status().isBadRequest());
    }

    @Test
    void accountLocksAfterFiveWrongAttemptsAndAdminCanUnlock() throws Exception {
        Client c = newUser();
        for (int i = 1; i <= 4; i++) {
            anonymous().post("/api/auth/login", Map.of("username", c.username, "password", "wrong-" + i)).andExpect(status().isUnauthorized());
        }
        anonymous().post("/api/auth/login", Map.of("username", c.username, "password", "wrong-5")).andExpect(status().isLocked());
        // even the right password is refused while locked
        anonymous().post("/api/auth/login", Map.of("username", c.username, "password", PW)).andExpect(status().isLocked());

        User admin = new User();
        admin.setUsername("lockadmin");
        admin.setEmail("lockadmin@example.com");
        admin.setDisplayName("Admin");
        admin.setPasswordHash(encoder.encode(PW));
        admin.setSecurityQuestion("q");
        admin.setSecurityAnswerHash(encoder.encode("a"));
        admin.setRole("ADMIN");
        if (users.findByUsernameIgnoreCase("lockadmin").isEmpty()) users.save(admin);
        Client a = login("lockadmin", PW);
        long id = users.findByUsernameIgnoreCase(c.username).orElseThrow().getId();
        a.put("/api/admin/users/" + id, Map.of("unlock", true)).andExpect(status().isOk());
        login(c.username, PW).get("/api/auth/me").andExpect(status().isOk());
    }

    @Test
    void successfulLoginResetsFailureCounter() throws Exception {
        Client c = newUser();
        for (int i = 0; i < 3; i++) anonymous().post("/api/auth/login", Map.of("username", c.username, "password", "nope")).andExpect(status().isUnauthorized());
        login(c.username, PW);
        for (int i = 0; i < 4; i++) anonymous().post("/api/auth/login", Map.of("username", c.username, "password", "nope")).andExpect(status().isUnauthorized());
        login(c.username, PW).get("/api/auth/me").andExpect(status().isOk());
    }

    @Autowired RecordingMailer mailer;

    @Test
    void forgotPasswordEmailsACodeThenOpensANewPasswordStep() throws Exception {
        var c = newUser();
        String email = c.username + "@example.com";
        // Unknown email: same answer, nothing sent.
        anonymous().post("/api/auth/forgot/request", Map.of("email", "nobody@example.com")).andExpect(status().isOk());
        assertThat(mailer.lastCodeFor("nobody@example.com")).isNull();

        anonymous().post("/api/auth/forgot/request", Map.of("email", email)).andExpect(status().isOk());
        String code = mailer.lastCodeFor(email);
        assertThat(code).hasSize(6);

        // Wrong code is refused, the right one gives a token.
        String wrong = code.equals("000000") ? "111111" : "000000";
        anonymous().post("/api/auth/forgot/verify", Map.of("email", email, "code", wrong)).andExpect(status().isBadRequest());
        String token = anonymous().body(anonymous().post("/api/auth/forgot/verify", Map.of("email", email, "code", code))).get("token").asText();

        // A bad token or a weak password changes nothing; a good one does, once.
        anonymous().post("/api/auth/forgot/reset", Map.of("token", "nope", "newPassword", "Newpass123")).andExpect(status().isBadRequest());
        anonymous().post("/api/auth/forgot/reset", Map.of("token", token, "newPassword", "password")).andExpect(status().isBadRequest());
        anonymous().post("/api/auth/forgot/reset", Map.of("token", token, "newPassword", "Newpass123")).andExpect(status().isOk());
        anonymous().post("/api/auth/forgot/reset", Map.of("token", token, "newPassword", "Another123")).andExpect(status().isBadRequest());
        anonymous().post("/api/auth/login", Map.of("username", c.username, "password", "Newpass123")).andExpect(status().isOk());
        anonymous().post("/api/auth/login", Map.of("username", c.username, "password", PW)).andExpect(status().isUnauthorized());
    }

    @Test
    void changePasswordNeedsCurrentPassword() throws Exception {
        Client c = newUser();
        c.post("/api/auth/change-password", Map.of("currentPassword", "bad", "newPassword", "Another123")).andExpect(status().isBadRequest());
        c.post("/api/auth/change-password", Map.of("currentPassword", PW, "newPassword", "Another123")).andExpect(status().isOk());
        login(c.username, "Another123").get("/api/auth/me").andExpect(status().isOk());
    }

    @Test
    void protectedEndpointsRequireSignInAndCsrf() throws Exception {
        anonymous().get("/api/feed").andExpect(status().isUnauthorized());
        anonymous().post("/api/diary", Map.of("filmId", 1)).andExpect(status().isUnauthorized());
        // no CSRF token -> forbidden
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
                .contentType("application/json").content("{\"username\":\"a\",\"password\":\"b\"}")).andExpect(status().isForbidden());
        newUser().get("/api/admin/users").andExpect(status().isForbidden());
    }

    @Test
    void membersCanSignInWithEmailAndGoogleIsOffWithoutClientId() throws Exception {
        var u = newUser();
        Client byEmail = login(u.username + "@EXAMPLE.com", PW);
        assertThat(byEmail.session).isNotNull();
        assertThat(anonymous().getJson("/api/auth/config").get("googleClientId").asText()).isEmpty();
        anonymous().post("/api/auth/google", Map.of("credential", "x")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void signInDoorsKeepMembersAndAdminsApart() throws Exception {
        Client member = newUser();
        admin(); // makes sure testadmin exists
        // A member cannot use the admin door, and an admin cannot use the member door.
        anonymous().post("/api/auth/login", Map.of("username", member.username, "password", PW, "portal", "ADMIN")).andExpect(status().isForbidden());
        anonymous().post("/api/auth/login", Map.of("username", "testadmin", "password", PW, "portal", "USER")).andExpect(status().isForbidden());
        // Each uses their own door.
        anonymous().post("/api/auth/login", Map.of("username", member.username, "password", PW, "portal", "USER")).andExpect(status().isOk());
        anonymous().post("/api/auth/login", Map.of("username", "testadmin", "password", PW, "portal", "ADMIN")).andExpect(status().isOk());
        // A wrong password never reveals which door is right.
        anonymous().post("/api/auth/login", Map.of("username", member.username, "password", "nope-nope1", "portal", "ADMIN")).andExpect(status().isUnauthorized());
    }
}
