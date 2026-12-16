package app.frameline.web;

import app.frameline.config.SessionUser;
import app.frameline.dto.Dto;
import app.frameline.dto.Dto.*;
import app.frameline.service.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Profiles, favourites, user film lists, diary views, film lists and year-in-review. */
@RestController
@RequestMapping("/api")
public class ProfileController {
    private final ProfileService profiles;
    private final DiaryService diary;
    private final ListService lists;
    private final StatsService stats;
    private final SocialService social;
    private final ReadModel rm;

    public ProfileController(ProfileService profiles, DiaryService diary, ListService lists, StatsService stats,
                             SocialService social, ReadModel rm) {
        this.profiles = profiles;
        this.diary = diary;
        this.lists = lists;
        this.stats = stats;
        this.social = social;
        this.rm = rm;
    }

    @GetMapping("/users")
    public List<UserBrief> search(@RequestParam(required = false) String q) {
        return social.searchUsers(q);
    }

    @GetMapping("/users/{username}")
    public ProfileView profile(@PathVariable String username) {
        return profiles.profile(username, SessionUser.idOrAnon());
    }

    @GetMapping("/users/{username}/diary")
    public List<EntryView> diary(@PathVariable String username, @RequestParam(required = false) Integer year,
                                 @RequestParam(defaultValue = "200") int limit) {
        return diary.forUser(rm.userIdByUsername(username), SessionUser.idOrAnon(), year, Math.min(limit, 500));
    }

    @GetMapping("/users/{username}/films")
    public List<FilmView> films(@PathVariable String username, @RequestParam String status) {
        return profiles.filmsByStatus(username, status, SessionUser.idOrAnon());
    }

    @GetMapping("/users/{username}/lists")
    public List<ListSummary> userLists(@PathVariable String username) {
        return lists.forUser(username, SessionUser.idOrAnon());
    }

    @GetMapping("/users/{username}/year/{year}")
    public YearStats year(@PathVariable String username, @PathVariable int year) {
        return stats.year(username, year, SessionUser.idOrAnon());
    }

    @GetMapping("/users/{username}/year")
    public YearStats currentYear(@PathVariable String username) {
        return stats.year(username, LocalDate.now().getYear(), SessionUser.idOrAnon());
    }

    @PutMapping("/me/profile")
    public Map<String, Object> updateProfile(@Valid @RequestBody ProfileReq r) {
        profiles.updateProfile(SessionUser.require().id(), r);
        return Dto.msg("Profile updated");
    }

    @PutMapping("/me/favorites")
    public List<FilmView> favorites(@Valid @RequestBody FavoritesReq r) {
        return profiles.setFavorites(SessionUser.require().id(), r);
    }

    // ----- lists -----
    @GetMapping("/lists")
    public List<ListSummary> popularLists() {
        return lists.popular(SessionUser.idOrAnon());
    }

    @GetMapping("/lists/{id}")
    public ListDetail list(@PathVariable long id) {
        return lists.detail(id, SessionUser.idOrAnon());
    }

    @PostMapping("/lists")
    public ListDetail createList(@Valid @RequestBody ListReq r) {
        return lists.create(SessionUser.require().id(), r);
    }

    @PutMapping("/lists/{id}")
    public ListDetail updateList(@PathVariable long id, @Valid @RequestBody ListReq r) {
        return lists.update(SessionUser.require().id(), id, r);
    }

    @DeleteMapping("/lists/{id}")
    public Map<String, Object> deleteList(@PathVariable long id) {
        SessionUser u = SessionUser.require();
        lists.delete(u.id(), "ADMIN".equals(u.role()), id);
        return Dto.msg("Deleted");
    }

    @PostMapping("/lists/{id}/items")
    public ListDetail addItem(@PathVariable long id, @Valid @RequestBody ListItemReq r) {
        return lists.add(SessionUser.require().id(), id, r);
    }

    @DeleteMapping("/lists/{id}/items/{filmId}")
    public ListDetail removeItem(@PathVariable long id, @PathVariable long filmId) {
        return lists.remove(SessionUser.require().id(), id, filmId);
    }

    @PutMapping("/lists/{id}/order")
    public ListDetail reorder(@PathVariable long id, @Valid @RequestBody ReorderReq r) {
        return lists.reorder(SessionUser.require().id(), id, r);
    }

    @PostMapping("/lists/{id}/like")
    public ListDetail like(@PathVariable long id) {
        return lists.like(SessionUser.require().id(), id, true);
    }

    @DeleteMapping("/lists/{id}/like")
    public ListDetail unlike(@PathVariable long id) {
        return lists.like(SessionUser.require().id(), id, false);
    }
}
