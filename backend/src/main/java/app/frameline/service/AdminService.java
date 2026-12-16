package app.frameline.service;

import app.frameline.data.*;
import app.frameline.dto.Dto.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminService {
    private final UserRepository users;
    private final ReadModel rm;

    public AdminService(UserRepository users, ReadModel rm) {
        this.users = users;
        this.rm = rm;
    }

    public List<AdminUser> users(String q) {
        String needle = q == null ? "" : q.trim().toLowerCase();
        return users.findAll().stream()
                .filter(u -> u.getUsername().toLowerCase().contains(needle) || u.getEmail().toLowerCase().contains(needle) || u.getDisplayName().toLowerCase().contains(needle))
                .sorted(Comparator.comparing(User::getId))
                .map(u -> new AdminUser(u.getId(), u.getUsername(), u.getDisplayName(), u.getEmail(), u.getRole(), u.isEnabled(),
                        u.isLocked(), u.getFailedAttempts(), u.getCreatedAt()))
                .toList();
    }

    @Transactional
    public AdminUser update(long adminId, long id, AdminUserReq r) {
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
        if (u.getId() == adminId && ((r.enabled() != null && !r.enabled()) || (r.role() != null && !r.role().equals("ADMIN")))) {
            throw ApiException.bad("You cannot disable or demote your own account");
        }
        if (r.role() != null) {
            if (!r.role().equals("USER") && !r.role().equals("ADMIN")) throw ApiException.bad("Role must be USER or ADMIN");
            u.setRole(r.role());
        }
        if (r.enabled() != null) u.setEnabled(r.enabled());
        if (Boolean.TRUE.equals(r.unlock())) {
            u.setLockedUntil(null);
            u.setFailedAttempts(0);
        }
        users.save(u);
        return new AdminUser(u.getId(), u.getUsername(), u.getDisplayName(), u.getEmail(), u.getRole(), u.isEnabled(),
                u.isLocked(), u.getFailedAttempts(), u.getCreatedAt());
    }

    public List<EntryView> reviews(String q) {
        String like = "%" + (q == null ? "" : q.trim().toLowerCase()) + "%";
        return rm.entries(-1, "where e.review is not null and (lower(e.review) like ? or lower(f.title) like ? or lower(u.username) like ?) "
                + "order by e.created_at desc limit 100", like, like, like);
    }
}
