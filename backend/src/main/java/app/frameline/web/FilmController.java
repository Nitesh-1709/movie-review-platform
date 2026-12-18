package app.frameline.web;

import app.frameline.config.SessionUser;
import app.frameline.dto.Dto.*;
import app.frameline.service.FilmService;
import app.frameline.service.RecommendationService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    /** Everything the home page shelves need, in one round trip. */
    @GetMapping("/home")
    public Map<String, Object> home() {
        long v = SessionUser.idOrAnon();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("popular", films.browse(v, null, null, null, null, null, null, "popular", null, 0, 24).items());
        m.put("now", films.browse(v, null, null, null, null, null, null, null, "now", 0, 20).items());
        m.put("soon", films.browse(v, null, null, null, null, null, null, null, "soon", 0, 20).items());
        m.put("top", films.browse(v, null, null, null, null, null, null, "rating", null, 0, 18).items());
        List<Map<String, Object>> regional = new ArrayList<>();
        for (String lang : films.facets().languages().stream().filter(l -> !"English".equals(l)).limit(4).toList()) {
            regional.add(Map.of("language", lang, "films", films.browse(v, null, null, null, lang, null, null, "popular", null, 0, 18).items()));
        }
        m.put("regional", regional);
        return m;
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
