package app.frameline.web;

import app.frameline.config.SessionUser;
import app.frameline.dto.Dto;
import app.frameline.dto.Dto.*;
import app.frameline.service.*;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService admin;
    private final FilmService films;
    private final DiaryService diary;
    private final TmdbSyncService tmdb;

    public AdminController(AdminService admin, FilmService films, DiaryService diary, TmdbSyncService tmdb) {
        this.tmdb = tmdb;
        this.admin = admin;
        this.films = films;
        this.diary = diary;
    }

    /** Pulls the latest popular, in-theatre, upcoming and regional films from TMDB right now (runs in the background). */
    @PostMapping("/sync")
    public Map<String, Object> sync() {
        return tmdb.syncNowAsync();
    }

    @GetMapping("/sync")
    public Map<String, Object> syncStatus() {
        return tmdb.status();
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return admin.stats();
    }

    @PostMapping("/films")
    public FilmView createFilm(@Valid @RequestBody FilmReq r) {
        return films.create(r);
    }

    @PutMapping("/films/{id}")
    public FilmView updateFilm(@PathVariable long id, @Valid @RequestBody FilmReq r) {
        return films.update(id, r);
    }

    @DeleteMapping("/films/{id}")
    public Map<String, Object> deleteFilm(@PathVariable long id) {
        films.delete(id);
        return Dto.msg("Film deleted");
    }

    @GetMapping("/users")
    public List<AdminUser> users(@RequestParam(required = false) String q) {
        return admin.users(q);
    }

    @PutMapping("/users/{id}")
    public AdminUser updateUser(@PathVariable long id, @RequestBody AdminUserReq r) {
        return admin.update(SessionUser.require().id(), id, r);
    }

    @GetMapping("/reviews")
    public List<EntryView> reviews(@RequestParam(required = false) String q) {
        return admin.reviews(q);
    }

    @DeleteMapping("/reviews/{id}")
    public Map<String, Object> deleteReview(@PathVariable long id) {
        diary.delete(SessionUser.require().id(), true, id);
        return Dto.msg("Entry deleted");
    }
}
