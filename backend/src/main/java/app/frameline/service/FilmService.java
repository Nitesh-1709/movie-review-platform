package app.frameline.service;

import app.frameline.data.*;
import app.frameline.dto.Dto.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FilmService {
    private final ReadModel rm;
    private final FilmRepository films;
    private final FilmStatusRepository statuses;

    private final TmdbSyncService tmdb;

    public FilmService(ReadModel rm, FilmRepository films, FilmStatusRepository statuses, TmdbSyncService tmdb) {
        this.rm = rm;
        this.films = films;
        this.statuses = statuses;
        this.tmdb = tmdb;
    }

    private record Cached(long at, Page<FilmView> page) {}

    private static final long TTL_MS = 300_000;
    private final Map<String, Cached> cache = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile long facetsAt;
    private volatile Facets facetsCache;

    /** Fill the cache for the home page right after start-up so the first visitor is not the one who waits on the database. */
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void warmUp() {
        Thread t = new Thread(() -> {
            try {
                browse(-1, null, null, null, null, null, null, "popular", null, 0, 24);
                browse(-1, null, null, null, null, null, null, null, "now", 0, 20);
                browse(-1, null, null, null, null, null, null, null, "soon", 0, 20);
                browse(-1, null, null, null, null, null, null, "rating", null, 0, 18);
                facets();
            } catch (RuntimeException ignored) { /* the first real request will simply load it */ }
        }, "film-cache-warmup");
        t.setDaemon(true);
        t.start();
    }

    /** Forget cached lists, e.g. after an admin edits the catalogue. */
    public void clearCache() {
        cache.clear();
        facetsCache = null;
    }

    /**
     * Film lists are the same for everyone apart from the viewer's own watched/liked/watchlist marks, so the list is
     * computed once for an anonymous viewer, kept for a minute, and the viewer's marks are laid over it.
     */
    public Page<FilmView> browse(long viewer, String q, String genre, Integer decade, String language, String director,
                                 Double minRating, String sort, String window, int page, int size) {
        size = Math.max(1, Math.min(size, 60));
        page = Math.max(0, page);
        String key = String.join("|", String.valueOf(q), String.valueOf(genre), String.valueOf(decade), String.valueOf(language),
                String.valueOf(director), String.valueOf(minRating), String.valueOf(sort), String.valueOf(window),
                String.valueOf(page), String.valueOf(size));
        Cached c = cache.get(key);
        Page<FilmView> base;
        if (c != null && System.currentTimeMillis() - c.at() < TTL_MS) {
            base = c.page();
        } else {
            base = browseFresh(q, genre, decade, language, director, minRating, sort, window, page, size);
            if (cache.size() > 400) cache.clear();
            cache.put(key, new Cached(System.currentTimeMillis(), base));
        }
        return viewer > 0 ? withViewerMarks(base, viewer) : base;
    }

    private Page<FilmView> withViewerMarks(Page<FilmView> base, long viewer) {
        if (base.items().isEmpty()) return base;
        String in = String.join(",", Collections.nCopies(base.items().size(), "?"));
        Object[] args = new Object[base.items().size() + 1];
        args[0] = viewer;
        for (int i = 0; i < base.items().size(); i++) args[i + 1] = base.items().get(i).id();
        Map<Long, boolean[]> marks = new HashMap<>();
        rm.jdbc.query("select film_id, watched, liked, watchlist from film_status where user_id = ? and film_id in (" + in + ")", rs -> {
            marks.put(rs.getLong(1), new boolean[]{rs.getBoolean(2), rs.getBoolean(3), rs.getBoolean(4)});
        }, args);
        List<FilmView> out = new ArrayList<>(base.items().size());
        for (FilmView f : base.items()) {
            boolean[] m = marks.get(f.id());
            out.add(m == null ? f : new FilmView(f.id(), f.title(), f.year(), f.genres(), f.language(), f.director(), f.description(),
                    f.avgRating(), f.ratingCount(), m[0], m[1], m[2], f.posterPath(), f.backdropPath(), f.releaseDate(), f.runtime(),
                    f.tagline(), f.tmdbRating(), f.trailerKey()));
        }
        return new Page<>(out, base.total(), base.page(), base.size());
    }

    private Page<FilmView> browseFresh(String q, String genre, Integer decade, String language, String director,
                                       Double minRating, String sort, String window, int page, int size) {
        long viewer = -1;
        Page<FilmView> first = query(viewer, q, genre, decade, language, director, minRating, sort, window, page, size);
        // Searching for something we have not imported yet: ask TMDB, import the best matches, and look again.
        if (page == 0 && genre == null && decade == null && language == null && director == null
                && q != null && q.trim().length() >= 2 && first.total() < 6 && tmdb.importFromSearch(q.trim()) > 0) {
            return query(viewer, q, genre, decade, language, director, minRating, sort, window, page, size);
        }
        return first;
    }

    private Page<FilmView> query(long viewer, String q, String genre, Integer decade, String language, String director,
                                 Double minRating, String sort, String window, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        List<Object> relArgs = new ArrayList<>();
        List<String> terms = searchTerms(q);
        // Every word must match somewhere (title, original title, tagline, director, genre or language), in any order,
        // so "avengers doomsday" finds "Avengers: Doomsday" and "nolan sci-fi" finds Nolan's science fiction.
        for (String t : terms) {
            String like = "%" + t + "%";
            where.append(" and (lower(f.title) like ? or lower(f.original_title) like ? or lower(f.tagline) like ?"
                    + " or lower(f.director) like ? or lower(f.genres) like ? or lower(f.language) like ?)");
            args.addAll(List.of(like, like, like, like, like, like));
        }
        if (genre != null && !genre.isBlank()) {
            where.append(" and concat(', ', f.genres, ',') like ?");
            args.add("%, " + genre.trim() + ",%");
        }
        if (decade != null) {
            where.append(" and f.release_year >= ? and f.release_year < ?");
            args.add(decade);
            args.add(decade + 10);
        }
        if (language != null && !language.isBlank()) {
            where.append(" and f.language = ?");
            args.add(language.trim());
        }
        if (director != null && !director.isBlank()) {
            where.append(" and lower(f.director) like ?");
            args.add("%" + director.trim().toLowerCase() + "%");
        }
        if (minRating != null && minRating > 0) {
            where.append(" and coalesce(r.a, 0) >= ?");
            args.add(minRating);
        }
        String today = java.time.LocalDate.now().toString();
        boolean searching = !terms.isEmpty();
        if ("soon".equals(window)) {
            where.append(" and f.release_date > ?");
            args.add(java.sql.Date.valueOf(today));
            sort = "soonest";
        } else if ("now".equals(window)) {
            where.append(" and f.release_date <= ? and f.release_date >= ?");
            args.add(java.sql.Date.valueOf(today));
            args.add(java.sql.Date.valueOf(java.time.LocalDate.now().minusDays(60)));
            sort = "trending";
        } else if (!"newest".equals(sort) && !"oldest".equals(sort) && !"title".equals(sort)) {
            // Unreleased films only show up under "Coming soon" unless someone is searching for one.
            if (!searching) {
                where.append(" and (f.release_date is null or f.release_date <= ?)");
                args.add(java.sql.Date.valueOf(today));
            }
        }
        // A search with no explicit sort ranks by how well the title matches: exact, then starts-with, then contains.
        String relevance = "";
        if (searching && (sort == null || sort.isBlank() || "popular".equals(sort))) {
            String phrase = String.join(" ", terms);
            relevance = "case when lower(f.title) = ? then 0 when lower(f.title) like ? then 1 when lower(f.title) like ? then 2 else 3 end, ";
            relArgs.addAll(List.of(phrase, phrase + "%", "%" + phrase + "%"));
        }
        String order = relevance + switch (sort == null ? "popular" : sort) {
            case "rating" -> "coalesce(r.a, 0) desc, coalesce(r.c, 0) desc, coalesce(f.tmdb_rating, 0) desc, f.title";
            case "newest" -> "coalesce(f.release_date, '1800-01-01') desc, f.title";
            case "oldest" -> "coalesce(f.release_date, '2999-01-01') asc, f.title";
            case "title" -> "f.title asc";
            case "soonest" -> "f.release_date asc, f.popularity desc";
            case "trending" -> "coalesce(f.popularity, 0) desc, f.title";
            default -> "coalesce(r.c, 0) desc, coalesce(f.popularity, 0) desc, f.title";
        };
        Long total = rm.jdbc.queryForObject("select count(*) " + ReadModel.FILM_FROM + where, Long.class,
                prepend(viewer, args));
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.addAll(relArgs);
        pageArgs.add(size);
        pageArgs.add(page * size);
        List<FilmView> items = rm.jdbc.query("select " + ReadModel.FILM_COLS + " " + ReadModel.FILM_FROM + where
                + " order by " + order + " limit ? offset ?", ReadModel.FILM, prepend(viewer, pageArgs));
        return new Page<>(items, total == null ? 0 : total, page, size);
    }

    /** Lower-cased words of a search, punctuation removed ("Avengers: Doomsday" -> avengers, doomsday). At most 6. */
    static List<String> searchTerms(String q) {
        if (q == null) return List.of();
        String cleaned = q.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        if (cleaned.isEmpty()) return List.of();
        return Arrays.stream(cleaned.split(" ")).limit(6).toList();
    }

    private static Object[] prepend(long viewer, List<Object> args) {
        Object[] a = new Object[args.size() + 1];
        a[0] = viewer;
        for (int i = 0; i < args.size(); i++) a[i + 1] = args.get(i);
        return a;
    }

    public Facets facets() {
        Facets cached = facetsCache;
        if (cached != null && System.currentTimeMillis() - facetsAt < 600_000) return cached;
        Facets f = loadFacets();
        facetsCache = f;
        facetsAt = System.currentTimeMillis();
        return f;
    }

    private Facets loadFacets() {
        Set<String> genres = new TreeSet<>();
        rm.jdbc.queryForList("select genres from films", String.class).forEach(g -> genres.addAll(ReadModel.splitGenres(g)));
        List<String> languages = rm.jdbc.queryForList("select language from films where language is not null group by language order by count(*) desc limit 14", String.class);
        List<Integer> decades = rm.jdbc.queryForList("select distinct release_year from films where release_year is not null", Integer.class)
                .stream().map(y -> y / 10 * 10).distinct().sorted(Comparator.reverseOrder()).toList();
        return new Facets(new ArrayList<>(genres), languages, List.of(), decades);
    }

    public FilmDetail detail(long id, long viewer) {
        FilmView f = rm.film(id, viewer);
        List<Double> ratings = rm.jdbc.query("select rating from current_ratings where film_id = ?",
                (rs, i) -> rs.getBigDecimal(1).doubleValue(), id);
        Map<String, Object> counts = rm.jdbc.queryForMap("""
                select coalesce(sum(case when watched then 1 else 0 end),0) w, coalesce(sum(case when liked then 1 else 0 end),0) l,
                       coalesce(sum(case when watchlist then 1 else 0 end),0) wl from film_status where film_id = ?""", id);
        Double mine = null;
        if (viewer > 0) {
            List<Double> m = rm.jdbc.query("select rating from current_ratings where film_id = ? and user_id = ?",
                    (rs, i) -> rs.getBigDecimal(1).doubleValue(), id, viewer);
            if (!m.isEmpty()) mine = m.get(0);
        }
        return new FilmDetail(f, ReadModel.histogram(ratings), ((Number) counts.get("w")).intValue(),
                ((Number) counts.get("l")).intValue(), ((Number) counts.get("wl")).intValue(), mine);
    }

    public List<EntryView> reviews(long filmId, long viewer, String sort) {
        String order = "popular".equals(sort) ? "order by likes desc, e.created_at desc" : "order by e.created_at desc";
        return rm.entries(viewer, "where e.film_id = ? and e.review is not null and e.review <> '' " + order + " limit 50", filmId);
    }

    public List<EntryView> friends(long filmId, long viewer) {
        if (viewer < 0) return List.of();
        return rm.entries(viewer, "where e.film_id = ? and e.user_id in (select followee_id from follows where follower_id = ?) order by e.created_at desc limit 30", filmId, viewer);
    }

    @Transactional
    public FilmView setStatus(long userId, long filmId, StatusReq r) {
        if (!films.existsById(filmId)) throw ApiException.notFound("Film");
        FilmStatus s = statuses.findByUserIdAndFilmId(userId, filmId).orElseGet(() -> {
            FilmStatus n = new FilmStatus();
            n.setUserId(userId);
            n.setFilmId(filmId);
            return n;
        });
        if (r.watched() != null) s.setWatched(r.watched());
        if (r.liked() != null) s.setLiked(r.liked());
        if (r.watchlist() != null) s.setWatchlist(r.watchlist());
        if (s.isWatched()) s.setWatchlist(false);
        statuses.save(s);
        return rm.film(filmId, userId);
    }

    // ----- admin -----
    @Transactional
    public FilmView create(FilmReq r) {
        if (films.existsByTitleIgnoreCaseAndReleaseYear(r.title().trim(), r.releaseYear())) {
            throw new ApiException(HttpStatus.CONFLICT, "That film already exists");
        }
        Film f = new Film();
        apply(f, r);
        long id = films.save(f).getId();
        clearCache();
        return rm.film(id, -1);
    }

    @Transactional
    public FilmView update(long id, FilmReq r) {
        Film f = films.findById(id).orElseThrow(() -> ApiException.notFound("Film"));
        apply(f, r);
        films.save(f);
        clearCache();
        return rm.film(id, -1);
    }

    @Transactional
    public void delete(long id) {
        if (!films.existsById(id)) throw ApiException.notFound("Film");
        films.deleteById(id);
        clearCache();
    }

    private static void apply(Film f, FilmReq r) {
        f.setTitle(r.title().trim());
        f.setGenres(blankToNull(r.genres()));
        f.setLanguage(blankToNull(r.language()));
        f.setReleaseYear(r.releaseYear());
        f.setDirector(blankToNull(r.director()));
        f.setDescription(blankToNull(r.description()));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
