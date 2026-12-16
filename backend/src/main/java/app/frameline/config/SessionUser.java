package app.frameline.config;

import java.io.Serializable;
import java.security.Principal;
import org.springframework.security.core.context.SecurityContextHolder;

/** Minimal identity kept in the HTTP session. */
public record SessionUser(long id, String username, String role) implements Serializable, Principal {
    @Override
    public String getName() {
        return username;
    }

    public static SessionUser current() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof SessionUser u ? u : null;
    }

    /** Id of the signed-in user, or -1 for anonymous visitors. */
    public static long idOrAnon() {
        SessionUser u = current();
        return u == null ? -1 : u.id();
    }

    public static SessionUser require() {
        SessionUser u = current();
        if (u == null) throw new org.springframework.security.access.AccessDeniedException("Sign in required");
        return u;
    }
}
