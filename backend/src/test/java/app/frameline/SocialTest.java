package app.frameline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.frameline.service.DiaryService;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SocialTest extends ApiTestBase {
    private Map<String, Object> entry(long film, Double rating, String review) {
        Map<String, Object> m = new HashMap<>();
        m.put("filmId", film);
        m.put("rating", rating);
        m.put("review", review);
        return m;
    }

    @Test
    void halfStarRatingsOnly() throws Exception {
        var u = newUser();
        long f = filmId("Inception");
        for (double ok : new double[]{0.5, 1.0, 2.5, 4.5, 5.0}) u.post("/api/diary", entry(f, ok, null)).andExpect(status().isOk());
        for (double bad : new double[]{0.0, 0.3, 4.25, 5.5, -1}) u.post("/api/diary", entry(f, bad, null)).andExpect(status().isBadRequest());
        // rating is optional (just logging a watch)
        u.post("/api/diary", entry(f, null, null)).andExpect(status().isOk());
    }

    @Test
    void loggingMarksWatchedAndKeepsDiaryDetails() throws Exception {
        var u = newUser();
        long f = filmId("Interstellar");
        Map<String, Object> req = entry(f, 4.0, "Big ideas.");
        req.put("watchedOn", "2024-03-09");
        req.put("rewatch", true);
        req.put("liked", true);
        JsonNode e = u.body(u.post("/api/diary", req));
        assertThat(e.get("watchedOn").asText()).isEqualTo("2024-03-09");
        assertThat(e.get("rewatch").asBoolean()).isTrue();
        assertThat(u.getJson("/api/films/" + f).get("film").get("watched").asBoolean()).isTrue();
        assertThat(u.getJson("/api/films/" + f).get("film").get("liked").asBoolean()).isTrue();
        req.put("watchedOn", "2999-01-01");
        u.post("/api/diary", req).andExpect(status().isBadRequest());
        JsonNode diary = u.getJson("/api/users/" + u.username + "/diary?year=2024");
        assertThat(diary.size()).isEqualTo(1);
    }

    @Test
    void spoilersAreDetectedAutomaticallyAndCanBeFlagged() throws Exception {
        assertThat(DiaryService.looksLikeSpoiler("Honestly the twist is that he dies at the end")).isTrue();
        assertThat(DiaryService.looksLikeSpoiler("A warm, funny, beautifully shot film.")).isFalse();
        var u = newUser();
        long f = filmId("The Godfather");
        assertThat(u.body(u.post("/api/diary", entry(f, 5.0, "The ending is perfect, and Michael turns out to be ruthless."))).get("spoiler").asBoolean()).isTrue();
        assertThat(u.body(u.post("/api/diary", entry(f, 5.0, "Lovely."))).get("spoiler").asBoolean()).isFalse();
        Map<String, Object> flagged = entry(f, 5.0, "Lovely.");
        flagged.put("spoiler", true);
        assertThat(u.body(u.post("/api/diary", flagged)).get("spoiler").asBoolean()).isTrue();
    }

    @Test
    void likesCommentsAndFollowsCreateNotifications() throws Exception {
        var author = newUser();
        var fan = newUser();
        long f = filmId("Oldboy");
        long entryId = author.body(author.post("/api/diary", entry(f, 4.5, "Brutal."))).get("id").asLong();

        fan.post("/api/users/" + author.username + "/follow", null).andExpect(status().isOk());
        fan.post("/api/diary/" + entryId + "/like", null).andExpect(status().isOk());
        fan.post("/api/diary/" + entryId + "/like", null).andExpect(status().isOk()); // idempotent
        JsonNode liked = fan.getJson("/api/entries/" + entryId);
        assertThat(liked.get("likes").asInt()).isEqualTo(1);
        assertThat(liked.get("likedByMe").asBoolean()).isTrue();
        fan.post("/api/diary/" + entryId + "/comments", Map.of("body", "Great take")).andExpect(status().isOk());
        assertThat(fan.getJson("/api/entries/" + entryId + "/comments").size()).isEqualTo(1);

        assertThat(author.getJson("/api/notifications/unread-count").get("count").asInt()).isEqualTo(3);
        JsonNode n = author.getJson("/api/notifications");
        List<String> types = n.findValuesAsText("type");
        assertThat(types).containsExactlyInAnyOrder("FOLLOW", "LIKE", "COMMENT");
        author.post("/api/notifications/read", null).andExpect(status().isOk());
        assertThat(author.getJson("/api/notifications/unread-count").get("count").asInt()).isZero();

        // liking your own entry notifies nobody
        author.post("/api/diary/" + entryId + "/like", null);
        assertThat(author.getJson("/api/notifications/unread-count").get("count").asInt()).isZero();
        fan.delete("/api/diary/" + entryId + "/like").andExpect(status().isOk());
        assertThat(fan.getJson("/api/entries/" + entryId).get("likes").asInt()).isEqualTo(1); // only the author's like remains
    }

    @Test
    void feedShowsFollowedUsersAndOwnActivity() throws Exception {
        var a = newUser();
        var b = newUser();
        var c = newUser();
        long f = filmId("Amelie");
        b.post("/api/diary", entry(f, 4.0, "Charming from b"));
        c.post("/api/diary", entry(f, 2.0, "Not for me from c"));
        a.post("/api/users/" + b.username + "/follow", null);
        JsonNode feed = a.getJson("/api/feed");
        assertThat(feed.get("items").findValuesAsText("username")).contains(b.username).doesNotContain(c.username);
        a.delete("/api/users/" + b.username + "/follow").andExpect(status().isOk());
        assertThat(a.getJson("/api/feed").get("total").asInt()).isZero();
        a.post("/api/users/" + a.username + "/follow", null).andExpect(status().isBadRequest());
    }

    @Test
    void onlyTheOwnerCanEditAndDeleteAnEntry() throws Exception {
        var a = newUser();
        var b = newUser();
        long id = a.body(a.post("/api/diary", entry(filmId("Lagaan"), 4.0, "Good"))).get("id").asLong();
        b.put("/api/diary/" + id, entry(filmId("Lagaan"), 1.0, "Hijack")).andExpect(status().isForbidden());
        b.delete("/api/diary/" + id).andExpect(status().isForbidden());
        a.put("/api/diary/" + id, entry(filmId("Lagaan"), 4.5, "Better on rewatch")).andExpect(status().isOk());
        a.delete("/api/diary/" + id).andExpect(status().isOk());
        anonymous().get("/api/entries/" + id).andExpect(status().isNotFound());
    }

    @Test
    void profileShowsStatsAndTopFourFavourites() throws Exception {
        var u = newUser();
        u.post("/api/diary", entry(filmId("Whiplash"), 5.0, null));
        u.post("/api/diary", entry(filmId("Get Out"), 4.0, "Sharp"));
        List<Long> favs = List.of(filmId("Whiplash"), filmId("Get Out"), filmId("Joker"), filmId("Oldboy"));
        u.put("/api/me/favorites", Map.of("filmIds", favs)).andExpect(status().isOk());
        u.put("/api/me/favorites", Map.of("filmIds", List.of(1, 2, 3, 4, 5))).andExpect(status().isBadRequest());
        JsonNode p = anonymous().getJson("/api/users/" + u.username);
        assertThat(p.get("filmsWatched").asInt()).isEqualTo(2);
        assertThat(p.get("avgRating").asDouble()).isEqualTo(4.5);
        assertThat(p.get("favorites").size()).isEqualTo(4);
        assertThat(p.get("favorites").get(0).get("title").asText()).isEqualTo("Whiplash");
        assertThat(p.get("reviews").asInt()).isEqualTo(1);
    }

    @Test
    void popularReviewsAndFriendsOnFilm() throws Exception {
        var a = newUser();
        var b = newUser();
        long f = filmId("Spirited Away");
        long id = b.body(b.post("/api/diary", entry(f, 5.0, "Pure magic, unique review text"))).get("id").asLong();
        a.post("/api/diary/" + id + "/like", null);
        assertThat(anonymous().getJson("/api/reviews?sort=popular").findValuesAsText("review")).contains("Pure magic, unique review text");
        assertThat(anonymous().getJson("/api/reviews?period=week&sort=recent").size()).isGreaterThan(0);
        assertThat(a.getJson("/api/films/" + f + "/friends").size()).isZero();
        a.post("/api/users/" + b.username + "/follow", null);
        assertThat(a.getJson("/api/films/" + f + "/friends").get(0).get("username").asText()).isEqualTo(b.username);
        assertThat(anonymous().getJson("/api/films/" + f + "/friends").size()).isZero();
    }
}
