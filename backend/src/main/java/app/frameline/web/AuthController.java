package app.frameline.web;

import app.frameline.config.SessionUser;
import app.frameline.dto.Dto;
import app.frameline.dto.Dto.*;
import app.frameline.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    public Me register(@Valid @RequestBody RegisterReq r, HttpServletRequest req, HttpServletResponse res) {
        return auth.register(r, req, res);
    }

    @PostMapping("/login")
    public Me login(@Valid @RequestBody LoginReq r, HttpServletRequest req, HttpServletResponse res) {
        return auth.login(r, req, res);
    }

    /** Public sign-in settings the login page needs (the Google client id is public by design). */
    @GetMapping("/config")
    public Map<String, Object> config() {
        return Map.of("googleClientId", auth.googleClientId());
    }

    @PostMapping("/google")
    public Me google(@Valid @RequestBody GoogleReq r, HttpServletRequest req, HttpServletResponse res) {
        return auth.google(r.credential(), req, res);
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest req) {
        auth.logout(req);
        return Dto.msg("Signed out");
    }

    /** Returns the signed-in user, or 204 with no body when nobody is signed in (also seeds the CSRF cookie). */
    @GetMapping("/me")
    public ResponseEntity<Me> me() {
        SessionUser u = SessionUser.current();
        return u == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(auth.me(u.id()));
    }

    @PostMapping("/forgot/request")
    public Map<String, Object> forgotRequest(@Valid @RequestBody ForgotRequestReq r) {
        auth.requestReset(r.email());
        return Dto.msg("If that email has an account, a verification code is on its way.");
    }

    @PostMapping("/forgot/verify")
    public Map<String, Object> forgotVerify(@Valid @RequestBody ForgotVerifyReq r) {
        return Map.of("token", auth.verifyCode(r.email(), r.code()));
    }

    @PostMapping("/forgot/reset")
    public Map<String, Object> reset(@Valid @RequestBody ForgotResetReq r) {
        auth.resetPassword(r);
        return Dto.msg("Password updated. You can sign in now.");
    }

    @PostMapping("/change-password")
    public Map<String, Object> change(@Valid @RequestBody ChangePasswordReq r) {
        auth.changePassword(SessionUser.require().id(), r);
        return Dto.msg("Password changed");
    }

    @PostMapping("/taste")
    public Me taste(@RequestBody TasteReq r) {
        return auth.saveTaste(SessionUser.require().id(), r);
    }
}
