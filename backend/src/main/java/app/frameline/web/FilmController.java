package app.frameline.web;

import app.frameline.config.SessionUser;
import app.frameline.dto.Dto.*;
import app.frameline.service.FilmService;
import app.frameline.service.RecommendationService;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class FilmController {
    private final FilmService films;
    private final RecommendationService recs;

    public FilmController(FilmService films, RecommendationService recs) {
        this.films = films;
        this.recs = recs;
    }

    @GetMapping("/films")
    public Page<FilmView> browse(@RequestParam(required = false) String q, @RequestParam(required = false) String genre,
                                 @RequestParam(required = false) Integer decade, @RequestParam(required = false) String language,
                                 @RequestParam(required = false) String director, @RequestParam(required = false) Double minRating,
                                 @RequestParam(required = false) String sort, @RequestParam(required = false) String window,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "24") int size) {
        return films.browse(SessionUser.idOrAnon(), q, genre, decade, language, director, minRating, sort, window, page, size);
    }

    @GetMapping("/facets")
    public Facets facets() {
        return films.facets();
    }

    @GetMapping("/films/{id}")
    public FilmDetail detail(@PathVariable long id) {
        return films.detail(id, SessionUser.idOrAnon());
    }

    /** Diary entries for this film from people the viewer follows. */
    @GetMapping("/films/{id}/friends")
    public List<EntryView> friends(@PathVariable long id) {
        return films.friends(id, SessionUser.idOrAnon());
    }

    @GetMapping("/films/{id}/reviews")
    public List<EntryView> reviews(@PathVariable long id, @RequestParam(defaultValue = "popular") String sort) {
        return films.reviews(id, SessionUser.idOrAnon(), sort);
    }

    @PutMapping("/films/{id}/status")
    public FilmView status(@PathVariable long id, @RequestBody StatusReq r) {
        return films.setStatus(SessionUser.require().id(), id, r);
    }

    @GetMapping("/recommendations")
    public List<Recommendation> recommendations(@RequestParam(defaultValue = "8") int limit) {
        return recs.forUser(SessionUser.require().id(), Math.min(limit, 24));
    }
}
