package app.frameline.service;

import app.frameline.data.*;
import app.frameline.dto.Dto.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DiaryService {
    /** Words that usually give away a plot; reviews containing them are blurred for people who have not seen the film. */
    private static final Pattern SPOILER_WORDS = Pattern.compile(
            "\\b(spoiler|dies|died|death of|killed|kills|the killer|the twist|plot twist|twist is|turns out|"
                    + "the ending|ends with|final scene|the reveal|revealed that|betrays|betrayed|was dead|is dead|"
                    + "secretly (is|was))\\b", Pattern.CASE_INSENSITIVE);

    private final DiaryEntryRepository entries;
    private final FilmRepository films;
    private final FilmStatusRepository statuses;
    private final EntryLikeRepository likes;
    private final CommentRepository comments;
    private final NotificationRepository notifications;
    private final ReadModel rm;

    public DiaryService(DiaryEntryRepository entries, FilmRepository films, FilmStatusRepository statuses,
                        EntryLikeRepository likes, CommentRepository comments, NotificationRepository notifications,
                        ReadModel rm) {
        this.entries = entries;
        this.films = films;
        this.statuses = statuses;
        this.likes = likes;
        this.comments = comments;
        this.notifications = notifications;
        this.rm = rm;
    }

    public static boolean looksLikeSpoiler(String text) {
        return text != null && SPOILER_WORDS.matcher(text).find();
    }

    static BigDecimal toRating(Double r) {
        if (r == null) return null;
        double doubled = r * 2;
        if (r < 0.5 || r > 5 || Math.abs(doubled - Math.rint(doubled)) > 1e-9) {
            throw ApiException.bad("Rating must be between 0.5 and 5 in half-star steps");
        }
        return BigDecimal.valueOf(Math.rint(doubled) / 2).setScale(1);
    }

    @Transactional
    public EntryView log(long userId, DiaryReq r) {
        if (!films.existsById(r.filmId())) throw ApiException.notFound("Film");
        DiaryEntry e = new DiaryEntry();
        e.setUserId(userId);
        e.setFilmId(r.filmId());
        fill(e, r);
        entries.save(e);
        FilmStatus s = statuses.findByUserIdAndFilmId(userId, r.filmId()).orElseGet(() -> {
            FilmStatus n = new FilmStatus();
            n.setUserId(userId);
            n.setFilmId(r.filmId());
            return n;
        });
        s.setWatched(true);
        s.setWatchlist(false);
        if (r.liked() != null) s.setLiked(r.liked());
        statuses.save(s);
        return rm.entry(e.getId(), userId);
    }

    @Transactional
    public EntryView update(long userId, long entryId, DiaryReq r) {
        DiaryEntry e = entries.findById(entryId).orElseThrow(() -> ApiException.notFound("Entry"));
        if (e.getUserId() != userId) throw ApiException.forbidden("You can only edit your own diary entries");
        fill(e, r);
        entries.save(e);
        if (r.liked() != null) {
            statuses.findByUserIdAndFilmId(userId, e.getFilmId()).ifPresent(s -> {
                s.setLiked(r.liked());
                statuses.save(s);
            });
        }
        return rm.entry(entryId, userId);
    }

    private void fill(DiaryEntry e, DiaryReq r) {
        LocalDate date = r.watchedOn() == null ? LocalDate.now() : r.watchedOn();
        if (date.isAfter(LocalDate.now())) throw ApiException.bad("Watched date cannot be in the future");
        String review = r.review() == null || r.review().isBlank() ? null : r.review().trim();
        e.setRating(toRating(r.rating()));
        e.setReview(review);
        e.setWatchedOn(date);
        e.setRewatch(r.rewatch());
        e.setSpoiler(r.spoiler());
        e.setSpoilerAuto(looksLikeSpoiler(review));
        e.setUpdatedAt(LocalDateTime.now());
    }

    @Transactional
    public void delete(long userId, boolean admin, long entryId) {
        DiaryEntry e = entries.findById(entryId).orElseThrow(() -> ApiException.notFound("Entry"));
        if (e.getUserId() != userId && !admin) throw ApiException.forbidden("You can only delete your own entries");
        entries.delete(e);
    }

    public EntryView get(long entryId, long viewer) {
        return rm.entry(entryId, viewer);
    }

    public List<EntryView> forUser(long profileUserId, long viewer, Integer year, int limit) {
        if (year != null) {
            return rm.entries(viewer, "where e.user_id = ? and year(e.watched_on) = ? order by e.watched_on desc, e.id desc limit ?",
                    profileUserId, year, limit);
        }
        return rm.entries(viewer, "where e.user_id = ? order by e.watched_on desc, e.id desc limit ?", profileUserId, limit);
    }

    // ----- likes -----
    @Transactional
    public EntryView like(long userId, long entryId) {
        DiaryEntry e = entries.findById(entryId).orElseThrow(() -> ApiException.notFound("Entry"));
        if (likes.findByUserIdAndEntryId(userId, entryId).isEmpty()) {
            EntryLike l = new EntryLike();
            l.setUserId(userId);
            l.setEntryId(entryId);
            likes.save(l);
            notify(e.getUserId(), userId, "LIKE", entryId, true);
        }
        return rm.entry(entryId, userId);
    }

    @Transactional
    public EntryView unlike(long userId, long entryId) {
        likes.findByUserIdAndEntryId(userId, entryId).ifPresent(likes::delete);
        return rm.entry(entryId, userId);
    }

    // ----- comments -----
    public List<CommentView> comments(long entryId) {
        return rm.jdbc.query("""
                select c.id, c.entry_id, c.user_id, u.username, u.display_name, c.body, c.created_at
                from comments c join users u on u.id = c.user_id where c.entry_id = ? order by c.created_at, c.id""",
                (rs, i) -> new CommentView(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4), rs.getString(5),
                        rs.getString(6), rs.getTimestamp(7).toLocalDateTime()), entryId);
    }

    @Transactional
    public CommentView comment(long userId, long entryId, CommentReq r) {
        DiaryEntry e = entries.findById(entryId).orElseThrow(() -> ApiException.notFound("Entry"));
        Comment c = new Comment();
        c.setEntryId(entryId);
        c.setUserId(userId);
        c.setBody(r.body().trim());
        comments.save(c);
        notify(e.getUserId(), userId, "COMMENT", entryId, false);
        return comments(entryId).stream().filter(x -> x.id() == c.getId()).findFirst().orElseThrow();
    }

    @Transactional
    public void deleteComment(long userId, boolean admin, long commentId) {
        Comment c = comments.findById(commentId).orElseThrow(() -> ApiException.notFound("Comment"));
        DiaryEntry e = entries.findById(c.getEntryId()).orElse(null);
        boolean entryOwner = e != null && e.getUserId() == userId;
        if (c.getUserId() != userId && !entryOwner && !admin) throw ApiException.forbidden("Not allowed");
        comments.delete(c);
    }

    void notify(long recipient, long actor, String type, Long entryId, boolean dedupe) {
        if (recipient == actor) return;
        if (dedupe && notifications.existsByUserIdAndActorIdAndTypeAndEntryId(recipient, actor, type, entryId)) return;
        Notification n = new Notification();
        n.setUserId(recipient);
        n.setActorId(actor);
        n.setType(type);
        n.setEntryId(entryId);
        notifications.save(n);
    }
}
