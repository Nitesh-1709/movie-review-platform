package app.frameline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ListsStatsAdminTest extends ApiTestBase {
    @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    private void log(Client u, String title, double rating, String date) throws Exception {
        Map<String, Object> m = new HashMap<>();
        m.put("filmId", filmId(title));
        m.put("rating", rating);
        m.put("watchedOn", date);
        u.post("/api/diary", m).andExpect(status().isOk());
    }

    @Test
    void rankedListKeepsOrderAndSupportsReorderAndLikes() throws Exception {
        var u = newUser();
        long a = filmId("Whiplash"), b = filmId("Joker"), c = filmId("Oldboy");
        JsonNode created = u.body(u.post("/api/lists", Map.of("title", "My top", "ranked", true, "filmIds", List.of(a, b, c))));
        long id = created.get("summary").get("id").asLong();
        assertThat(created.get("items").findValuesAsText("position")).containsExactly("1", "2", "3");
        assertThat(created.get("items").get(0).get("film").get("title").asText()).isEqualTo("Whiplash");

        JsonNode re = u.body(u.put("/api/lists/" + id + "/order", Map.of("filmIds", List.of(c, a, b))));
        assertThat(re.get("items").get(0).get("film").get("title").asText()).isEqualTo("Oldboy");
        JsonNode removed = u.body(u.delete("/api/lists/" + id + "/items/" + a));
        assertThat(removed.get("items").size()).isEqualTo(2);
        JsonNode added = u.body(u.post("/api/lists/" + id + "/items", Map.of("filmId", filmId("Parasite"), "note", "Classic")));
        assertThat(added.get("items").size()).isEqualTo(3);
        assertThat(added.get("items").get(2).get("note").asText()).isEqualTo("Classic");

        var fan = newUser();
        JsonNode liked = fan.body(fan.post("/api/lists/" + id + "/like", null));
        assertThat(liked.get("summary").get("likes").asInt()).isEqualTo(1);
        assertThat(liked.get("summary").get("likedByMe").asBoolean()).isTrue();
        fan.post("/api/lists/" + id + "/items", Map.of("filmId", a)).andExpect(status().isForbidden());
        fan.delete("/api/lists/" + id).andExpect(status().isForbidden());
        u.delete("/api/lists/" + id).andExpect(status().isOk());
    }

    @Test
    void yearInReviewSummarisesTheYear() throws Exception {
        var u = newUser();
        log(u, "Whiplash", 5.0, "2023-01-10");
        log(u, "Whiplash", 4.5, "2023-01-11");
        log(u, "Inception", 4.0, "2023-01-12");
        log(u, "Joker", 2.0, "2023-06-01");
        log(u, "Oldboy", 4.5, "2022-12-31");
        JsonNode s = u.getJson("/api/users/" + u.username + "/year/2023");
        assertThat(s.get("logs").asInt()).isEqualTo(4);
        assertThat(s.get("films").asInt()).isEqualTo(3);
        assertThat(s.get("avgRating").asDouble()).isEqualTo(3.88);
        assertThat(s.get("perMonth").get(0).asInt()).isEqualTo(3);
        assertThat(s.get("busiestMonth").asText()).isEqualTo("January");
        assertThat(s.get("longestStreak").asInt()).isEqualTo(3);
        assertThat(s.get("topDirectors").get(0).get("name").asText()).isNotBlank();
        assertThat(s.get("highestRated").get(0).get("filmTitle").asText()).isEqualTo("Whiplash");
        assertThat(s.get("highestRated").get(0).get("rating").asDouble()).isEqualTo(4.5);
        assertThat(s.get("years").findValuesAsText("").size()).isGreaterThanOrEqualTo(0);
        assertThat(s.get("years").toString()).contains("2023", "2022");
    }

    @Test
    void recommendationsExplainWhy() throws Exception {
        var u = newUser();
        u.post("/api/auth/taste", Map.of("genres", List.of("Thriller"), "languages", List.of("Tamil"))).andExpect(status().isOk());
        log(u, "Inception", 5.0, LocalDate.now().minusDays(2).toString());
        // Recommendations only cover films airing now, so put the other Nolan films in theatres for this test.
        jdbc.update("update films set release_date = ? where director like '%Nolan%' and title <> 'Inception'", java.sql.Date.valueOf(LocalDate.now().minusDays(10)));
        JsonNode recs;
        try {
            recs = u.getJson("/api/recommendations?limit=12");
        } finally {
            jdbc.update("update films set release_date = null where director like '%Nolan%' and title <> 'Inception'");
        }
        assertThat(recs.size()).isGreaterThan(0);
        for (JsonNode r : recs) assertThat(r.get("film").get("releaseDate").asText()).isNotEqualTo("null");
        List<String> titles = recs.findValuesAsText("title");
        assertThat(titles).doesNotContain("Inception");
        // other Nolan film should be recommended because the user loved Inception
        boolean nolanReason = false;
        for (JsonNode r : recs) for (JsonNode why : r.get("reasons")) if (why.asText().contains("Christopher Nolan")) nolanReason = true;
        assertThat(nolanReason).isTrue();
        for (JsonNode r : recs) assertThat(r.get("reasons").size()).isGreaterThan(0);
    }

    @Test
    void tasteSetupMarksFirstRunDone() throws Exception {
        var u = newUser();
        assertThat(u.getJson("/api/auth/me").get("tasteDone").asBoolean()).isFalse();
        u.post("/api/auth/taste", Map.of("genres", List.of("Drama"), "languages", List.of())).andExpect(status().isOk());
        assertThat(u.getJson("/api/auth/me").get("tasteDone").asBoolean()).isTrue();
    }

    @Test
    void adminCanManageFilmsUsersAndReviews() throws Exception {
        var admin = admin();
        JsonNode f = admin.body(admin.post("/api/admin/films", Map.of("title", "Test Film", "genres", "Drama", "language", "Tamil",
                "releaseYear", 2024, "director", "Jane Doe", "description", "x")));
        long id = f.get("id").asLong();
        admin.post("/api/admin/films", Map.of("title", "Test Film", "releaseYear", 2024)).andExpect(status().isConflict());
        admin.put("/api/admin/films/" + id, Map.of("title", "Test Film 2", "releaseYear", 2024)).andExpect(status().isOk());
        assertThat(anonymous().getJson("/api/films/" + id).get("film").get("title").asText()).isEqualTo("Test Film 2");

        var user = newUser();
        long entryId = user.body(user.post("/api/diary", Map.of("filmId", id, "rating", 3.0, "review", "A review to moderate"))).get("id").asLong();
        assertThat(admin.getJson("/api/admin/reviews?q=moderate").size()).isEqualTo(1);
        admin.delete("/api/admin/reviews/" + entryId).andExpect(status().isOk());

        JsonNode users = admin.getJson("/api/admin/users?q=" + user.username);
        long uid = users.get(0).get("id").asLong();
        admin.put("/api/admin/users/" + uid, Map.of("enabled", false)).andExpect(status().isOk());
        user.get("/api/auth/me").andExpect(status().isNoContent()); // disabled accounts are signed out
        login(user.username, PW).get("/api/auth/me").andExpect(status().isNoContent());

        long adminId = admin.getJson("/api/auth/me").get("id").asLong();
        admin.put("/api/admin/users/" + adminId, Map.of("enabled", false)).andExpect(status().isBadRequest());
        admin.delete("/api/admin/films/" + id).andExpect(status().isOk());
        anonymous().get("/api/films/" + id).andExpect(status().isNotFound());
    }

    @Test
    void adminOverviewStatsAreAdminOnly() throws Exception {
        newUser();
        var a = admin();
        var st = a.getJson("/api/admin/stats");
        org.assertj.core.api.Assertions.assertThat(st.get("users").asInt()).isGreaterThanOrEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(st.get("films").asInt()).isGreaterThan(0);
        org.assertj.core.api.Assertions.assertThat(st.get("activity").size()).isEqualTo(14);
        newUser().get("/api/admin/stats").andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        anonymous().get("/api/admin/stats").andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
    }
}
