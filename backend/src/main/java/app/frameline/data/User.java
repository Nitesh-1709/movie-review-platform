package app.frameline.data;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String username;
    private String email;
    private String passwordHash;
    private String displayName;
    private String bio;
    private String role = "USER";
    private String securityQuestion;
    private String securityAnswerHash;
    private int failedAttempts;
    private LocalDateTime lockedUntil;
    private boolean enabled = true;
    private boolean tasteDone;
    private LocalDateTime createdAt = LocalDateTime.now();

    public boolean isLocked() {
        return lockedUntil != null && lockedUntil.isAfter(LocalDateTime.now());
    }

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }
}
