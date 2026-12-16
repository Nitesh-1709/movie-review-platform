package app.frameline.web;

import app.frameline.config.SessionUser;
import app.frameline.dto.Dto;
import app.frameline.dto.Dto.*;
import app.frameline.service.DiaryService;
import app.frameline.service.SocialService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Diary entries, likes, comments, follows, feed and notifications. */
@RestController
@RequestMapping("/api")
public class SocialController {
    private final DiaryService diary;
    private final SocialService social;

    public SocialController(DiaryService diary, SocialService social) {
        this.diary = diary;
        this.social = social;
    }

    // diary
    @PostMapping("/diary")
    public EntryView log(@Valid @RequestBody DiaryReq r) {
        return diary.log(SessionUser.require().id(), r);
    }

    @PutMapping("/diary/{id}")
    public EntryView update(@PathVariable long id, @Valid @RequestBody DiaryReq r) {
        return diary.update(SessionUser.require().id(), id, r);
    }

    @DeleteMapping("/diary/{id}")
    public Map<String, Object> delete(@PathVariable long id) {
        SessionUser u = SessionUser.require();
        diary.delete(u.id(), "ADMIN".equals(u.role()), id);
        return Dto.msg("Deleted");
    }

    @GetMapping("/entries/{id}")
    public EntryView entry(@PathVariable long id) {
        return diary.get(id, SessionUser.idOrAnon());
    }

    @GetMapping("/entries/{id}/comments")
    public List<CommentView> comments(@PathVariable long id) {
        return diary.comments(id);
    }

    @PostMapping("/diary/{id}/comments")
    public CommentView comment(@PathVariable long id, @Valid @RequestBody CommentReq r) {
        return diary.comment(SessionUser.require().id(), id, r);
    }

    @DeleteMapping("/comments/{id}")
    public Map<String, Object> deleteComment(@PathVariable long id) {
        SessionUser u = SessionUser.require();
        diary.deleteComment(u.id(), "ADMIN".equals(u.role()), id);
        return Dto.msg("Deleted");
    }

    @PostMapping("/diary/{id}/like")
    public EntryView like(@PathVariable long id) {
        return diary.like(SessionUser.require().id(), id);
    }

    @DeleteMapping("/diary/{id}/like")
    public EntryView unlike(@PathVariable long id) {
        return diary.unlike(SessionUser.require().id(), id);
    }

    // social graph
    @PostMapping("/users/{username}/follow")
    public Map<String, Object> follow(@PathVariable String username) {
        social.follow(SessionUser.require().id(), username);
        return Dto.msg("Following");
    }

    @DeleteMapping("/users/{username}/follow")
    public Map<String, Object> unfollow(@PathVariable String username) {
        social.unfollow(SessionUser.require().id(), username);
        return Dto.msg("Unfollowed");
    }

    @GetMapping("/users/{username}/followers")
    public List<UserBrief> followers(@PathVariable String username) {
        return social.followers(username, true);
    }

    @GetMapping("/users/{username}/following")
    public List<UserBrief> following(@PathVariable String username) {
        return social.followers(username, false);
    }

    /** Reviews across the site: period=week limits to the last 7 days. */
    @GetMapping("/reviews")
    public List<EntryView> reviews(@RequestParam(defaultValue = "popular") String sort, @RequestParam(required = false) String period) {
        return social.reviews(SessionUser.idOrAnon(), sort, "week".equals(period));
    }

    @GetMapping("/feed")
    public Page<EntryView> feed(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return social.feed(SessionUser.require().id(), page, size);
    }

    @GetMapping("/notifications")
    public List<NotificationView> notifications() {
        return social.notifications(SessionUser.require().id());
    }

    @GetMapping("/notifications/unread-count")
    public Map<String, Object> unread() {
        return Map.of("count", social.unread(SessionUser.require().id()));
    }

    @PostMapping("/notifications/read")
    public Map<String, Object> read() {
        social.markAllRead(SessionUser.require().id());
        return Dto.msg("Marked as read");
    }
}
