package app.frameline.config;

import app.frameline.data.UserRepository;
import app.frameline.service.AuthService;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the first administrator from environment variables when there is none yet. This is the only account the
 * app ever creates by itself: every other user is a real person who registers.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
    private final UserRepository users;
    private final AuthService auth;
    private final String username, email, password;

    public AdminBootstrap(UserRepository users, AuthService auth, @Value("${frameline.admin.username:}") String username,
                          @Value("${frameline.admin.email:}") String email, @Value("${frameline.admin.password:}") String password) {
        this.users = users;
        this.auth = auth;
        this.username = username;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (username.isBlank() || email.isBlank() || password.length() < 8) return;
        if (users.existsByUsernameIgnoreCase(username) || users.existsByEmailIgnoreCase(email)) return;
        // The security answer is random: the admin resets the password from the admin tools if it is ever forgotten.
        auth.create(username.trim(), email, username.trim(), password, "Set at first start-up", UUID.randomUUID().toString(), "ADMIN");
        log.info("Created administrator '{}'", username);
    }
}
