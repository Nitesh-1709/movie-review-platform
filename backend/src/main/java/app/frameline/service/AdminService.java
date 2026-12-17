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

    /** Numbers for the admin overview: people, catalogue, activity, plus a few "latest" lists. */
    public Map<String, Object> stats() {
        var j = rm.jdbc;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("users", count("select count(*) from users where role = 'USER'"));
        m.put("admins", count("select count(*) from users where role = 'ADMIN'"));
        m.put("newUsers7d", count("select count(*) from users where role = 'USER' and created_at >= ?", java.time.LocalDateTime.now().minusDays(7)));
        m.put("disabled", count("select count(*) from users where enabled = false"));
        m.put("locked", count("select count(*) from users where locked_until is not null and locked_until > ?", java.time.LocalDateTime.now()));
        m.put("films", count("select count(*) from films"));
        java.sql.Date today = java.sql.Date.valueOf(java.time.LocalDate.now());
        m.put("inTheatres", count("select count(*) from films where release_date <= ? and release_date >= ?", today,
                java.sql.Date.valueOf(java.time.LocalDate.now().minusDays(60))));
        m.put("comingSoon", count("select count(*) from films where release_date > ?", today));
        m.put("entries", count("select count(*) from diary_entries"));
        m.put("reviews", count("select count(*) from diary_entries where review is not null and review <> ''"));
        m.put("lists", count("select count(*) from film_lists"));
        m.put("comments", count("select count(*) from comments"));
        m.put("entries7d", count("select count(*) from diary_entries where created_at >= ?", java.time.LocalDateTime.now().minusDays(7)));
        // Logs per day for the last 14 days (oldest first), zero-filled.
        Map<java.time.LocalDate, Integer> perDay = new TreeMap<>();
        for (int i = 13; i >= 0; i--) perDay.put(java.time.LocalDate.now().minusDays(i), 0);
        j.query("select date(created_at) d, count(*) c from diary_entries where created_at >= ? group by date(created_at)", rs -> {
            java.time.LocalDate day = rs.getDate(1).toLocalDate();
            int n = rs.getInt(2);
            if (perDay.containsKey(day)) perDay.put(day, n);
        }, java.time.LocalDateTime.now().minusDays(14).toLocalDate().atStartOfDay());
        m.put("activity", perDay.entrySet().stream().map(e -> Map.of("day", e.getKey().toString(), "count", e.getValue())).toList());
        m.put("topFilms", j.query("""
                select f.id, f.title, f.release_year, count(*) c from diary_entries e join films f on f.id = e.film_id
                group by f.id, f.title, f.release_year order by c desc, f.title limit 5""",
                (rs, i) -> Map.of("id", rs.getLong(1), "title", rs.getString(2), "year", rs.getObject(3) == null ? "" : rs.getObject(3), "logs", rs.getInt(4))));
        m.put("latestUsers", j.query("select id, username, display_name, created_at from users where role = 'USER' order by id desc limit 6",
                (rs, i) -> Map.of("id", rs.getLong(1), "username", rs.getString(2), "displayName", rs.getString(3), "createdAt", rs.getTimestamp(4).toLocalDateTime().toString())));
        return m;
    }

    private long count(String sql, Object... args) {
        Long n = rm.jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    public List<EntryView> reviews(String q) {
        String like = "%" + (q == null ? "" : q.trim().toLowerCase()) + "%";
        return rm.entries(-1, "where e.review is not null and (lower(e.review) like ? or lower(f.title) like ? or lower(u.username) like ?) "
                + "order by e.created_at desc limit 100", like, like, like);
    }
}
