package app.frameline.service;

import app.frameline.data.Film;
import app.frameline.data.FilmRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Keeps the film catalogue real and current by importing from TMDB (themoviedb.org): trending, popular, in theatres,
 * upcoming, top rated, and the most popular films in several Indian and world languages. New releases appear on their
 * own because this runs on start-up and every few hours. Without a TMDB key the catalogue simply stays as it is.
 * This product uses the TMDB API but is not endorsed or certified by TMDB.
 */
@Service
public class TmdbSyncService {
    private static final Logger log = LoggerFactory.getLogger(TmdbSyncService.class);
    private static final String[] REGIONAL = {"ta", "te", "ml", "hi", "kn", "bn", "mr", "ko", "ja", "fr", "es", "it"};

    private final FilmRepository films;
    private final RestClient http;
    private final String token;
    private final long pauseMs;
    private final AtomicBoolean running = new AtomicBoolean();
    private final Map<String, Long> searched = new ConcurrentHashMap<>();
    private volatile Map<Integer, String> genreNames = Map.of();
    private volatile Instant lastRun;
    private volatile int lastAdded, lastRefreshed;
    private volatile String lastError;

    @Autowired
    public TmdbSyncService(FilmRepository films, @Value("${frameline.tmdb.token:}") String token,
                           @Value("${frameline.tmdb.base-url:https://api.themoviedb.org/3}") String baseUrl) {
        // HttpURLConnection-based factory: no NIO selector, so it also works on machines with the Java loopback problem.
        this(films, RestClient.builder().baseUrl(baseUrl).requestFactory(timeouts()).build(), token, 35);
    }

    private static org.springframework.http.client.SimpleClientHttpRequestFactory timeouts() {
        var f = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        f.setConnectTimeout(8000);
        f.setReadTimeout(15000);
        return f;
    }

    /** For tests: bring your own RestClient (bound to a mock server) and no pacing. */
    TmdbSyncService(FilmRepository films, RestClient http, String token, long pauseMs) {
        this.films = films;
        this.http = http;
        this.token = token == null ? "" : token.trim();
        this.pauseMs = pauseMs;
    }

    public boolean enabled() {
        return !token.isEmpty();
    }

    // ---------- scheduling ----------
    @EventListener(ApplicationReadyEvent.class)
    public void onStart() {
        if (enabled()) syncNowAsync();
    }

    @Scheduled(cron = "${frameline.tmdb.cron:0 20 */6 * * *}")
    public void scheduled() {
        if (enabled()) syncNowAsync();
    }

    public Map<String, Object> syncNowAsync() {
        if (!enabled()) return Map.of("started", false, "message", "TMDB_TOKEN is not set, so there is nothing to sync.");
        if (running.get()) return Map.of("started", false, "message", "A sync is already running.");
        Thread t = new Thread(this::sync, "tmdb-sync");
        t.setDaemon(true);
        t.start();
        return Map.of("started", true, "message", "Sync started. New films appear as they are imported.");
    }

    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("enabled", enabled());
        m.put("running", running.get());
        m.put("lastRun", lastRun == null ? null : lastRun.toString());
        m.put("lastAdded", lastAdded);
        m.put("lastRefreshed", lastRefreshed);
        m.put("lastError", lastError);
        m.put("tmdbFilms", films.allTmdbIds().size());
        return m;
    }

    // ---------- the sync ----------
    public void sync() {
        if (!enabled() || !running.compareAndSet(false, true)) return;
        int added = 0, refreshed = 0;
        try {
            lastError = null;
            loadGenres();
            Map<Long, JsonNode> wanted = new LinkedHashMap<>();
            collect(wanted, "/trending/movie/week", Map.of(), 3);
            collect(wanted, "/movie/now_playing", Map.of("region", "IN"), 2);
            collect(wanted, "/movie/now_playing", Map.of(), 3);
            collect(wanted, "/movie/upcoming", Map.of("region", "IN"), 2);
            collect(wanted, "/movie/upcoming", Map.of(), 3);
            collect(wanted, "/movie/popular", Map.of(), 5);
            collect(wanted, "/movie/top_rated", Map.of(), 8);
            for (String lang : REGIONAL) {
                Map<String, String> q = new LinkedHashMap<>();
                q.put("with_original_language", lang);
                q.put("sort_by", "popularity.desc");
                q.put("vote_count.gte", "20");
                collect(wanted, "/discover/movie", q, "ta,te,ml,hi,kn".contains(lang) ? 4 : 2);
            }
            LocalDate today = LocalDate.now();
            for (Map.Entry<Long, JsonNode> e : wanted.entrySet()) {
                try {
                    Optional<Film> existing = films.findByTmdbId(e.getKey());
                    JsonNode item = e.getValue();
                    if (existing.isEmpty()) {
                        if (usable(item)) {
                            save(new Film(), details(e.getKey()));
                            added++;
                        }
                    } else {
                        Film f = existing.get();
                        boolean stale = f.getSyncedAt() == null || f.getSyncedAt().isBefore(LocalDateTime.now().minusDays(3));
                        boolean moving = f.getReleaseDate() == null || f.getReleaseDate().isAfter(today.minusDays(45));
                        if (stale && moving) {
                            save(f, details(e.getKey()));
                            refreshed++;
                        } else {
                            touch(f, item);
                        }
                    }
                } catch (RuntimeException ex) {
                    log.warn("TMDB film {} skipped: {}", e.getKey(), ex.getMessage());
                }
            }
            log.info("TMDB sync finished: {} added, {} refreshed", added, refreshed);
        } catch (RuntimeException ex) {
            lastError = ex.getMessage();
            log.warn("TMDB sync failed: {}", ex.getMessage());
        } finally {
            lastAdded = added;
            lastRefreshed = refreshed;
            lastRun = Instant.now();
            running.set(false);
        }
    }

    /** Called when someone searches for a film we do not have yet. Imports the best few matches and returns how many were new. */
    public int importFromSearch(String query) {
        if (!enabled()) return 0;
        String key = query.toLowerCase(Locale.ROOT);
        Long last = searched.get(key);
        if (last != null && System.currentTimeMillis() - last < Duration.ofMinutes(30).toMillis()) return 0;
        if (searched.size() > 500) searched.clear();
        int added = 0;
        try {
            if (genreNames.isEmpty()) loadGenres();
            JsonNode res = get("/search/movie", Map.of("query", query, "include_adult", "false"));
            int seen = 0;
            for (JsonNode item : res.path("results")) {
                if (seen++ >= 6) break;
                long id = item.path("id").asLong();
                if (!usable(item) || films.findByTmdbId(id).isPresent()) continue;
                save(new Film(), details(id));
                added++;
            }
            // Only remember searches that reached TMDB, so a network hiccup does not block a retry for 30 minutes.
            searched.put(key, System.currentTimeMillis());
        } catch (RuntimeException ex) {
            log.warn("TMDB search import failed: {}", ex.getMessage());
        }
        return added;
    }

    // ---------- helpers ----------
    private static boolean usable(JsonNode item) {
        return item.hasNonNull("poster_path") && !item.path("title").asText("").isBlank()
                && !item.path("adult").asBoolean(false);
    }

    private void collect(Map<Long, JsonNode> into, String path, Map<String, String> params, int pages) {
        for (int p = 1; p <= pages; p++) {
            Map<String, String> q = new LinkedHashMap<>(params);
            q.put("page", String.valueOf(p));
            q.putIfAbsent("include_adult", "false");
            JsonNode res;
            try {
                res = get(path, q);
            } catch (RuntimeException ex) {
                log.warn("TMDB {} page {} failed: {}", path, p, ex.getMessage());
                return;
            }
            for (JsonNode r : res.path("results")) into.putIfAbsent(r.path("id").asLong(), r);
            if (p >= res.path("total_pages").asInt(1)) return;
        }
    }

    private void loadGenres() {
        Map<Integer, String> m = new HashMap<>();
        for (JsonNode g : get("/genre/movie/list", Map.of()).path("genres")) m.put(g.path("id").asInt(), g.path("name").asText());
        genreNames = m;
    }

    private JsonNode details(long id) {
        return get("/movie/" + id, Map.of("append_to_response", "credits,videos"));
    }

    private JsonNode get(String path, Map<String, String> params) {
        boolean bearer = token.startsWith("eyJ");
        for (int attempt = 0; ; attempt++) {
            try {
                JsonNode n = http.get().uri(u -> {
                    u.path(path);
                    params.forEach(u::queryParam);
                    if (!bearer) u.queryParam("api_key", token);
                    return u.build();
                }).headers(h -> {
                    if (bearer) h.setBearerAuth(token);
                    h.set("Connection", "close"); // some networks reset reused keep-alive connections to TMDB
                }).retrieve().body(JsonNode.class);
                pause();
                return n == null ? com.fasterxml.jackson.databind.node.MissingNode.getInstance() : n;
            } catch (HttpClientErrorException.TooManyRequests ex) {
                if (attempt >= 2) throw ex;
                sleep(2000L * (attempt + 1));
            } catch (org.springframework.web.client.ResourceAccessException ex) {
                // Dropped connection or timeout: retry a few times before giving up on this request.
                if (attempt >= 3) throw ex;
                sleep(500L * (attempt + 1));
            }
        }
    }

    private void pause() {
        if (pauseMs > 0) sleep(pauseMs);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    /** Cheap refresh from a list result (no extra request): keeps popularity, votes and artwork current. */
    private void touch(Film f, JsonNode item) {
        f.setPopularity(item.path("popularity").asDouble(0));
        if (item.hasNonNull("vote_average")) f.setTmdbRating(BigDecimal.valueOf(item.path("vote_average").asDouble()).setScale(1, java.math.RoundingMode.HALF_UP));
        f.setTmdbVotes(item.path("vote_count").asInt(0));
        if (item.hasNonNull("poster_path")) f.setPosterPath(item.path("poster_path").asText());
        if (item.hasNonNull("backdrop_path")) f.setBackdropPath(item.path("backdrop_path").asText());
        films.save(f);
    }

    void save(Film f, JsonNode d) {
        f.setTmdbId(d.path("id").asLong());
        f.setTitle(cut(d.path("title").asText(), 150));
        f.setOriginalTitle(cut(d.path("original_title").asText(null), 200));
        f.setTagline(cut(blankToNull(d.path("tagline").asText(null)), 300));
        f.setDescription(blankToNull(d.path("overview").asText(null)));
        f.setPosterPath(d.path("poster_path").asText(null));
        f.setBackdropPath(d.path("backdrop_path").asText(null));
        String date = d.path("release_date").asText("");
        LocalDate rd = null;
        try {
            if (!date.isBlank()) rd = LocalDate.parse(date);
        } catch (RuntimeException ignored) { }
        f.setReleaseDate(rd);
        f.setReleaseYear(rd == null ? null : rd.getYear());
        f.setRuntime(d.hasNonNull("runtime") && d.path("runtime").asInt() > 0 ? d.path("runtime").asInt() : null);
        f.setTmdbRating(d.hasNonNull("vote_average") ? BigDecimal.valueOf(d.path("vote_average").asDouble()).setScale(1, java.math.RoundingMode.HALF_UP) : null);
        f.setTmdbVotes(d.path("vote_count").asInt(0));
        f.setPopularity(d.path("popularity").asDouble(0));
        f.setLanguage(languageName(d.path("original_language").asText("")));
        List<String> g = new ArrayList<>();
        for (JsonNode x : d.path("genres")) g.add(x.path("name").asText());
        if (g.isEmpty()) for (JsonNode x : d.path("genre_ids")) if (genreNames.containsKey(x.asInt())) g.add(genreNames.get(x.asInt()));
        f.setGenres(g.isEmpty() ? null : cut(String.join(", ", g), 120));
        List<String> dirs = new ArrayList<>();
        for (JsonNode c : d.path("credits").path("crew")) if ("Director".equals(c.path("job").asText()) && dirs.size() < 3) dirs.add(c.path("name").asText());
        f.setDirector(dirs.isEmpty() ? null : cut(String.join(", ", dirs), 150));
        f.setTrailerKey(null);
        for (JsonNode v : d.path("videos").path("results")) {
            if ("YouTube".equals(v.path("site").asText()) && "Trailer".equals(v.path("type").asText())) {
                f.setTrailerKey(cut(v.path("key").asText(), 30));
                break;
            }
        }
        f.setSyncedAt(LocalDateTime.now());
        films.save(f);
    }

    static String languageName(String code) {
        if (code.isBlank() || code.equals("xx") || code.equals("cn")) return code.equals("cn") ? "Cantonese" : null;
        String n = Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH);
        return n == null || n.isBlank() ? code : n;
    }

    private static String cut(String s, int max) {
        return s == null ? null : s.length() <= max ? s : s.substring(0, max);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
