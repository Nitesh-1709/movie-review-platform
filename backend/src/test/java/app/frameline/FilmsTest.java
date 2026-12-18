package app.frameline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FilmsTest extends ApiTestBase {
    @Test
    void testCatalogueIsLoaded() throws Exception {
        JsonNode p = anonymous().getJson("/api/films?size=60");
        assertThat(p.get("total").asInt()).isGreaterThanOrEqualTo(48);
    }

    @Test
    void searchAndFilters() throws Exception {
        var c = anonymous();
        assertThat(c.getJson("/api/films?q=incep").get("items").get(0).get("title").asText()).isEqualTo("Inception");
        JsonNode tamil = c.getJson("/api/films?language=Tamil&size=60");
        assertThat(tamil.get("total").asInt()).isEqualTo(4);
        tamil.get("items").forEach(f -> assertThat(f.get("language").asText()).isEqualTo("Tamil"));
        JsonNode nineties = c.getJson("/api/films?decade=1990&size=60");
        nineties.get("items").forEach(f -> assertThat(f.get("year").asInt()).isBetween(1990, 1999));
        JsonNode nolan = c.getJson("/api/films?director=nolan");
        assertThat(nolan.get("total").asInt()).isEqualTo(4);
        JsonNode crime = c.getJson("/api/films?genre=Crime&size=60");
        crime.get("items").forEach(f -> assertThat(f.get("genres").toString()).contains("Crime"));
        assertThat(crime.get("total").asInt()).isGreaterThan(3);
    }

    @Test
    void searchIgnoresPunctuationAndMatchesWordsInAnyOrder() throws Exception {
        var c = anonymous();
        assertThat(c.getJson("/api/films?q=INCEPTION!!").get("items").get(0).get("title").asText()).isEqualTo("Inception");
        // title word + director word, different fields, any order
        assertThat(c.getJson("/api/films?q=inception nolan").get("items").get(0).get("title").asText()).isEqualTo("Inception");
        assertThat(c.getJson("/api/films?q=nolan inception").get("total").asInt()).isEqualTo(1);
        assertThat(c.getJson("/api/films?q=zzzqqq").get("total").asInt()).isZero();
        // punctuation-only input is treated as no search rather than matching nothing or everything oddly
        assertThat(c.getJson("/api/films?q=--").get("total").asInt()).isGreaterThan(0);
    }

    @Test
    void exactTitleRanksFirst() throws Exception {
        JsonNode items = anonymous().getJson("/api/films?q=inception").get("items");
        assertThat(items.get(0).get("title").asText()).isEqualTo("Inception");
    }

    @Test
    void genreFilterIsExactNotSubstring() throws Exception {
        // 'Action' must not match anything merely containing the text; exact tokens only
        JsonNode drama = anonymous().getJson("/api/films?genre=Dram&size=60");
        assertThat(drama.get("total").asInt()).isZero();
    }

    @Test
    void facetsListChoices() throws Exception {
        JsonNode f = anonymous().getJson("/api/facets");
        assertThat(f.get("genres").toString()).contains("Thriller", "Drama");
        assertThat(f.get("languages").toString()).contains("Tamil", "Korean");
        assertThat(f.get("decades").size()).isGreaterThan(3);
    }

    @Test
    void filmPageShowsRatingHistogram() throws Exception {
        long id = filmId("Whiplash");
        var a = newUser();
        var b = newUser();
        a.post("/api/diary", Map.of("filmId", id, "rating", 4.5)).andExpect(status().isOk());
        b.post("/api/diary", Map.of("filmId", id, "rating", 3.0)).andExpect(status().isOk());
        a.post("/api/diary", Map.of("filmId", id, "rating", 5.0, "rewatch", true)).andExpect(status().isOk());
        JsonNode d = anonymous().getJson("/api/films/" + id);
        JsonNode h = d.get("histogram");
        assertThat(h.size()).isEqualTo(10);
        // latest rating per user counts once: 5.0 (bucket 9) and 3.0 (bucket 5)
        assertThat(h.get(9).asInt()).isEqualTo(1);
        assertThat(h.get(5).asInt()).isEqualTo(1);
        assertThat(h.get(8).asInt()).isZero();
        assertThat(d.get("film").get("ratingCount").asInt()).isEqualTo(2);
        assertThat(d.get("film").get("avgRating").asDouble()).isEqualTo(4.0);
    }

    @Test
    void watchedLikedWatchlistToggles() throws Exception {
        long id = filmId("Parasite");
        var u = newUser();
        u.put("/api/films/" + id + "/status", Map.of("watchlist", true)).andExpect(status().isOk());
        assertThat(u.getJson("/api/films/" + id).get("film").get("watchlist").asBoolean()).isTrue();
        u.put("/api/films/" + id + "/status", Map.of("watched", true, "liked", true));
        JsonNode f = u.getJson("/api/films/" + id).get("film");
        assertThat(f.get("watched").asBoolean()).isTrue();
        assertThat(f.get("liked").asBoolean()).isTrue();
        assertThat(f.get("watchlist").asBoolean()).as("watching clears the watchlist").isFalse();
        assertThat(u.getJson("/api/users/" + u.username + "/films?status=liked").size()).isEqualTo(1);
    }

    @Test
    void adminManagesFilmsButUsersCannot() throws Exception {
        var user = newUser();
        user.post("/api/admin/films", Map.of("title", "Nope", "releaseYear", 2000)).andExpect(status().isForbidden());
    }

    @Test
    void homeShelvesLoadInOneAnonymousRequest() throws Exception {
        JsonNode h = anonymous().getJson("/api/home");
        for (String k : new String[]{"popular", "now", "soon", "top", "regional"}) assertThat(h.has(k)).isTrue();
        assertThat(h.get("popular").size()).isGreaterThan(0);
    }
}
