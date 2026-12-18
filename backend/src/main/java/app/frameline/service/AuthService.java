package app.frameline.service;

import app.frameline.config.SecurityConfig;
import app.frameline.config.SessionUser;
import app.frameline.data.*;
import app.frameline.dto.Dto.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private static final Pattern LETTER = Pattern.compile("[A-Za-z]");
    private static final Pattern DIGIT = Pattern.compile("\\d");

    private final UserRepository users;
    private final UserTasteRepository taste;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;
    private final int maxFailed;
    private final int lockMinutes;
    private final String googleClientId;
    private final Mailer mailer;

    public AuthService(UserRepository users, UserTasteRepository taste, PasswordEncoder encoder, JdbcTemplate jdbc,
                       @Value("${frameline.max-failed-logins:5}") int maxFailed,
                       @Value("${frameline.lock-minutes:15}") int lockMinutes,
                       @Value("${frameline.google.client-id:}") String googleClientId,
                       Mailer mailer) {
        this.mailer = mailer;
        this.googleClientId = googleClientId == null ? "" : googleClientId.trim();
        this.users = users;
        this.taste = taste;
        this.encoder = encoder;
        this.jdbc = jdbc;
        this.maxFailed = maxFailed;
        this.lockMinutes = lockMinutes;
    }

    static void checkPasswordStrength(String pw) {
        if (pw.length() < 8 || !LETTER.matcher(pw).find() || !DIGIT.matcher(pw).find()) {
            throw ApiException.bad("Password must be at least 8 characters and contain a letter and a digit");
        }
    }

    static String normalizeAnswer(String a) {
        return a.trim().toLowerCase();
    }

    @Transactional
    public Me register(RegisterReq r, HttpServletRequest req, HttpServletResponse res) {
        checkPasswordStrength(r.password());
        if (users.existsByUsernameIgnoreCase(r.username())) throw new ApiException(HttpStatus.CONFLICT, "Username is taken");
        if (users.existsByEmailIgnoreCase(r.email())) throw new ApiException(HttpStatus.CONFLICT, "Email is already registered");
        User u = create(r.username(), r.email(), r.displayName(), r.password(), null, null, "USER");
        establishSession(u, req, res);
        return me(u);
    }

    public User create(String username, String email, String display, String password, String question,
                       String answer, String role) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email.trim().toLowerCase());
        u.setDisplayName(display.trim());
        u.setPasswordHash(encoder.encode(password));
        u.setSecurityQuestion(question);
        u.setSecurityAnswerHash(answer == null ? null : encoder.encode(normalizeAnswer(answer)));
        u.setRole(role);
        return users.save(u);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Me login(LoginReq r, HttpServletRequest req, HttpServletResponse res) {
        String who = r.username().trim();
        // Members can sign in with their username or their email address.
        User u = (who.contains("@") ? users.findByEmailIgnoreCase(who) : users.findByUsernameIgnoreCase(who)).orElse(null);
        if (u == null) {
            encoder.matches(r.password(), "$2a$10$7EqJtq98hPqEX7fNZaFWoOa5Yv8hZ6Q3Zq0Q8nq3b3x6xk3f0m1uK"); // timing equaliser
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        if (!u.isEnabled()) throw new ApiException(HttpStatus.FORBIDDEN, "This account has been disabled");
        if (u.isLocked()) throw lockedEx(u);
        if (!encoder.matches(r.password(), u.getPasswordHash())) {
            registerFailure(u);
            if (u.isLocked()) throw lockedEx(u);
            int left = maxFailed - u.getFailedAttempts();
            throw new ApiException(HttpStatus.UNAUTHORIZED,
                    "Invalid username or password. " + left + (left == 1 ? " attempt" : " attempts") + " left before the account is locked");
        }
        u.setFailedAttempts(0);
        u.setLockedUntil(null);
        users.save(u);
        // Two sign-in doors: members and administrators each use their own. Checked only after the password is right.
        boolean admin = "ADMIN".equals(u.getRole());
        if ("ADMIN".equalsIgnoreCase(r.portal()) && !admin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This account is not an administrator. Use the Member sign-in.");
        }
        if ("USER".equalsIgnoreCase(r.portal()) && admin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Administrators sign in from the Admin sign-in tab.");
        }
        establishSession(u, req, res);
        return me(u);
    }

    /**
     * Signs in (or signs up) with a Google ID token. The token is checked with Google, must be issued for this app's
     * client id and carry a verified email. An existing account with that email is signed in; otherwise one is created.
     */
    @Transactional
    public Me google(String credential, HttpServletRequest req, HttpServletResponse res) {
        if (googleClientId.isBlank()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not set up yet");
        java.util.Map<?, ?> info;
        try {
            info = org.springframework.web.client.RestClient.create().get()
                    .uri("https://oauth2.googleapis.com/tokeninfo?id_token={t}", credential).retrieve().body(java.util.Map.class);
        } catch (RuntimeException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Google could not verify that sign-in. Try again.");
        }
        if (info == null || !googleClientId.equals(String.valueOf(info.get("aud"))) || !"true".equals(String.valueOf(info.get("email_verified")))
                || info.get("email") == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Google could not verify that sign-in. Try again.");
        }
        String email = String.valueOf(info.get("email")).trim().toLowerCase();
        User u = users.findByEmailIgnoreCase(email).orElse(null);
        if (u == null) {
            String base = email.substring(0, email.indexOf('@')).replaceAll("[^A-Za-z0-9_]", "_");
            if (base.length() < 3) base = base + "_user";
            if (base.length() > 16) base = base.substring(0, 16);
            String name = base;
            int n = 1;
            while (users.existsByUsernameIgnoreCase(name)) name = base + (++n);
            String display = info.get("name") == null ? base : String.valueOf(info.get("name"));
            if (display.length() > 60) display = display.substring(0, 60);
            // Google accounts have no password of their own: store an unguessable one.
            u = create(name, email, display, java.util.UUID.randomUUID() + "-Aa1", null, null, "USER");
        }
        if (!u.isEnabled()) throw new ApiException(HttpStatus.FORBIDDEN, "This account has been disabled");
        if (u.isLocked()) throw lockedEx(u);
        establishSession(u, req, res);
        return me(u);
    }

    public String googleClientId() {
        return googleClientId;
    }

    /** Counts a wrong credential and locks the account on the configured threshold. */
    private void registerFailure(User u) {
        u.setFailedAttempts(u.getFailedAttempts() + 1);
        if (u.getFailedAttempts() >= maxFailed) {
            u.setLockedUntil(LocalDateTime.now().plusMinutes(lockMinutes));
            u.setFailedAttempts(0);
        }
        users.save(u);
    }

    private ApiException lockedEx(User u) {
        return new ApiException(HttpStatus.LOCKED, "Account locked after too many wrong attempts. Try again after "
                + u.getLockedUntil().format(DateTimeFormatter.ofPattern("HH:mm")) + " or ask an admin to unlock it.");
    }

    private void establishSession(User u, HttpServletRequest req, HttpServletResponse res) {
        if (req.getSession(false) != null) req.changeSessionId();
        SessionUser su = new SessionUser(u.getId(), u.getUsername(), u.getRole());
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(SecurityConfig.authFor(su));
        SecurityContextHolder.setContext(ctx);
        new HttpSessionSecurityContextRepository().saveContext(ctx, req, res);
    }

    public void logout(HttpServletRequest req) {
        var s = req.getSession(false);
        if (s != null) s.invalidate();
        SecurityContextHolder.clearContext();
    }

    public Me me(User u) {
        Long unread = jdbc.queryForObject("select count(*) from notifications where user_id=? and is_read=false", Long.class, u.getId());
        return new Me(u.getId(), u.getUsername(), u.getDisplayName(), u.getEmail(), u.getRole(), u.isTasteDone(), unread == null ? 0 : unread);
    }

    public Me me(long userId) {
        return me(users.findById(userId).orElseThrow(() -> ApiException.notFound("User")));
    }

    // ---------- forgot password: emailed one-time code ----------
    private static final java.security.SecureRandom RNG = new java.security.SecureRandom();

    private static String sha256(String v) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(v.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Emails a 6-digit code. Always answers the same way, so the form cannot be used to find out who has an account. */
    @Transactional
    public void requestReset(String email) {
        User u = users.findByEmailIgnoreCase(email.trim()).orElse(null);
        if (u == null || !u.isEnabled()) return;
        java.sql.Timestamp now = java.sql.Timestamp.valueOf(java.time.LocalDateTime.now());
        // One request a minute per account.
        Integer recent = jdbc.queryForObject("select count(*) from password_resets where user_id = ? and requested_at > ?", Integer.class,
                u.getId(), java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().minusSeconds(60)));
        if (recent != null && recent > 0) return;
        String code = String.format("%06d", RNG.nextInt(1_000_000));
        jdbc.update("delete from password_resets where user_id = ?", u.getId());
        jdbc.update("insert into password_resets (user_id, code_hash, code_expires_at, attempts, requested_at) values (?, ?, ?, 0, ?)",
                u.getId(), encoder.encode(code), java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().plusMinutes(10)), now);
        mailer.send(u.getEmail(), "Your Frameline verification code",
                "Hi " + u.getDisplayName() + ",\n\nYour Frameline verification code is " + code + ".\n"
                + "It works for 10 minutes. If you did not ask to reset your password, you can ignore this email.\n\n- Frameline");
    }

    /** Checks the emailed code and hands back a short-lived token that lets the browser open the new-password page. */
    @Transactional(noRollbackFor = ApiException.class)
    public String verifyCode(String email, String code) {
        ApiException bad = new ApiException(HttpStatus.BAD_REQUEST, "That code is not right or has expired. Ask for a new one.");
        User u = users.findByEmailIgnoreCase(email.trim()).orElse(null);
        if (u == null) throw bad;
        var rows = jdbc.queryForList("select code_hash, code_expires_at, attempts from password_resets where user_id = ?", u.getId());
        if (rows.isEmpty() || rows.get(0).get("code_hash") == null) throw bad;
        var row = rows.get(0);
        java.sql.Timestamp exp = (java.sql.Timestamp) row.get("code_expires_at");
        int attempts = ((Number) row.get("attempts")).intValue();
        if (exp.before(new java.sql.Timestamp(System.currentTimeMillis())) || attempts >= 5) {
            jdbc.update("delete from password_resets where user_id = ?", u.getId());
            throw bad;
        }
        if (!encoder.matches(code.trim(), (String) row.get("code_hash"))) {
            jdbc.update("update password_resets set attempts = attempts + 1 where user_id = ?", u.getId());
            throw bad;
        }
        byte[] raw = new byte[32];
        RNG.nextBytes(raw);
        String token = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        jdbc.update("update password_resets set code_hash = null, token_hash = ?, token_expires_at = ? where user_id = ?",
                sha256(token), java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().plusMinutes(15)), u.getId());
        return token;
    }

    @Transactional
    public void resetPassword(ForgotResetReq r) {
        checkPasswordStrength(r.newPassword());
        var rows = jdbc.queryForList("select user_id, token_expires_at from password_resets where token_hash = ?", sha256(r.token().trim()));
        if (rows.isEmpty() || ((java.sql.Timestamp) rows.get(0).get("token_expires_at")).before(new java.sql.Timestamp(System.currentTimeMillis()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This reset link has expired. Start again from Forgot password.");
        }
        long userId = ((Number) rows.get(0).get("user_id")).longValue();
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        u.setPasswordHash(encoder.encode(r.newPassword()));
        u.setFailedAttempts(0);
        u.setLockedUntil(null);
        users.save(u);
        jdbc.update("delete from password_resets where user_id = ?", userId);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void changePassword(long userId, ChangePasswordReq r) {
        checkPasswordStrength(r.newPassword());
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (!encoder.matches(r.currentPassword(), u.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        u.setPasswordHash(encoder.encode(r.newPassword()));
        users.save(u);
    }

    @Transactional
    public Me saveTaste(long userId, TasteReq r) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        taste.deleteByUserId(userId);
        taste.flush();
        add(userId, "GENRE", r.genres());
        add(userId, "LANGUAGE", r.languages());
        u.setTasteDone(true);
        users.save(u);
        return me(u);
    }

    private void add(long userId, String kind, List<String> vals) {
        if (vals == null) return;
        vals.stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().limit(30).forEach(v -> {
            UserTaste t = new UserTaste();
            t.setUserId(userId);
            t.setKind(kind);
            t.setValue(v);
            taste.save(t);
        });
    }
}
