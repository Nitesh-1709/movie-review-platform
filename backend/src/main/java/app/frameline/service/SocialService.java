package app.frameline.service;

import app.frameline.data.*;
import app.frameline.dto.Dto.*;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SocialService {
    private final FollowRepository follows;
    private final UserRepository users;
    private final NotificationRepository notifications;
    private final ReadModel rm;

    public SocialService(FollowRepository follows, UserRepository users, NotificationRepository notifications, ReadModel rm) {
        this.follows = follows;
        this.users = users;
        this.notifications = notifications;
        this.rm = rm;
    }

    @Transactional
    public void follow(long me, String username) {
        User target = users.findByUsernameIgnoreCase(username).orElseThrow(() -> ApiException.notFound("User"));
        if (target.getId() == me) throw ApiException.bad("You cannot follow yourself");
        if (follows.existsByFollowerIdAndFolloweeId(me, target.getId())) return;
        Follow f = new Follow();
        f.setFollowerId(me);
        f.setFolloweeId(target.getId());
        follows.save(f);
        Notification n = new Notification();
        n.setUserId(target.getId());
        n.setActorId(me);
        n.setType("FOLLOW");
        notifications.save(n);
    }

    @Transactional
    public void unfollow(long me, String username) {
        User target = users.findByUsernameIgnoreCase(username).orElseThrow(() -> ApiException.notFound("User"));
        follows.findByFollowerIdAndFolloweeId(me, target.getId()).ifPresent(follows::delete);
    }

    public Page<EntryView> feed(long me, int page, int size) {
        size = Math.max(1, Math.min(size, 50));
        page = Math.max(0, page);
        Long total = rm.jdbc.queryForObject("""
                select count(*) from diary_entries e where e.user_id = ?
                   or e.user_id in (select followee_id from follows where follower_id = ?)""", Long.class, me, me);
        List<EntryView> items = rm.entries(me, """
                where e.user_id = ? or e.user_id in (select followee_id from follows where follower_id = ?)
                order by e.created_at desc, e.id desc limit ? offset ?""", me, me, size, page * size);
        return new Page<>(items, total == null ? 0 : total, page, size);
    }

    public List<EntryView> reviews(long viewer, String sort, boolean lastWeek) {
        String where = "where e.review is not null and e.review <> ''" + (lastWeek ? " and e.created_at >= ?" : "");
        String order = "recent".equals(sort) ? " order by e.created_at desc" : " order by likes desc, e.created_at desc";
        Object[] args = lastWeek ? new Object[]{java.time.LocalDateTime.now().minusDays(7)} : new Object[]{};
        return rm.entries(viewer, where + order + " limit 40", args);
    }

    public List<UserBrief> followers(String username, boolean followers) {
        long id = rm.userIdByUsername(username);
        String sql = followers
                ? "select u.id, u.username, u.display_name from follows f join users u on u.id = f.follower_id where f.followee_id = ? order by f.created_at desc"
                : "select u.id, u.username, u.display_name from follows f join users u on u.id = f.followee_id where f.follower_id = ? order by f.created_at desc";
        return rm.jdbc.query(sql, (rs, i) -> new UserBrief(rs.getLong(1), rs.getString(2), rs.getString(3)), id);
    }

    public List<UserBrief> searchUsers(String q) {
        String like = "%" + (q == null ? "" : q.trim().toLowerCase()) + "%";
        return rm.jdbc.query("select id, username, display_name from users where enabled = true and (lower(username) like ? or lower(display_name) like ?) order by username limit 20",
                (rs, i) -> new UserBrief(rs.getLong(1), rs.getString(2), rs.getString(3)), like, like);
    }

    // ----- notifications -----
    public List<NotificationView> notifications(long me) {
        return rm.jdbc.query("""
                select n.id, n.type, n.entry_id, n.is_read, n.created_at, a.id, a.username, a.display_name, f.title
                from notifications n join users a on a.id = n.actor_id
                left join diary_entries e on e.id = n.entry_id left join films f on f.id = e.film_id
                where n.user_id = ? order by n.created_at desc, n.id desc limit 60""",
                (rs, i) -> new NotificationView(rs.getLong(1), rs.getString(2), new UserBrief(rs.getLong(6), rs.getString(7), rs.getString(8)),
                        (Long) rs.getObject(3), rs.getString(9), rs.getBoolean(4), rs.getTimestamp(5).toLocalDateTime()), me);
    }

    public long unread(long me) {
        Long c = rm.jdbc.queryForObject("select count(*) from notifications where user_id = ? and is_read = false", Long.class, me);
        return c == null ? 0 : c;
    }

    @Transactional
    public void markAllRead(long me) {
        rm.jdbc.update("update notifications set is_read = true where user_id = ?", me);
    }
}
