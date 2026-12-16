package app.frameline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import app.frameline.data.FilmRepository;
import app.frameline.service.TmdbSyncService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@SpringBootTest
@ActiveProfiles("test")
class TmdbSyncTest {
    @Autowired FilmRepository films;

    private static final String LIST = """
            {"page":1,"total_pages":1,"results":[
              {"id":900001,"title":"Test Premiere","poster_path":"/p1.jpg","backdrop_path":"/b1.jpg","popularity":88.5,"vote_average":7.84,"vote_count":120,"adult":false},
              {"id":900002,"title":"No Poster Film","poster_path":null,"adult":false}]}""";
    private static final String DETAIL = """
            {"id":900001,"title":"Test Premiere","original_title":"Test Premiere","tagline":"Opening night","overview":"A real-looking overview.",
             "poster_path":"/p1.jpg","backdrop_path":"/b1.jpg","release_date":"2031-03-14","runtime":128,"vote_average":7.84,"vote_count":120,
             "popularity":88.5,"original_language":"ta","genres":[{"id":18,"name":"Drama"},{"id":53,"name":"Thriller"}],
             "credits":{"crew":[{"job":"Producer","name":"Someone"},{"job":"Director","name":"A. Director"}]},
             "videos":{"results":[{"site":"YouTube","type":"Trailer","key":"abc123"}]}}""";

    @Test
    void importsNewFilmsOnceAndSkipsOnesWithoutPosters() {
        RestClient.Builder b = RestClient.builder().baseUrl("https://tmdb.test/3");
        MockRestServiceServer server = MockRestServiceServer.bindTo(b).ignoreExpectOrder(true).build();
        server.expect(ExpectedCount.manyTimes(), requestTo(org.hamcrest.Matchers.containsString("/genre/movie/list")))
                .andRespond(withSuccess("{\"genres\":[{\"id\":18,\"name\":\"Drama\"}]}", MediaType.APPLICATION_JSON));
        server.expect(ExpectedCount.manyTimes(), requestTo(org.hamcrest.Matchers.containsString("/movie/900001")))
                .andRespond(withSuccess(DETAIL, MediaType.APPLICATION_JSON));
        server.expect(ExpectedCount.manyTimes(), requestTo(org.hamcrest.Matchers.matchesPattern(".*/(trending|movie|discover)/.*(?<!900001)$|.*\\?.*")))
                .andRespond(withSuccess(LIST, MediaType.APPLICATION_JSON));

        TmdbSyncService svc = newService(b.build());
        svc.sync();
        svc.sync(); // second run must not duplicate

        var film = films.findByTmdbId(900001L).orElseThrow();
        assertThat(film.getTitle()).isEqualTo("Test Premiere");
        assertThat(film.getLanguage()).isEqualTo("Tamil");
        assertThat(film.getGenres()).isEqualTo("Drama, Thriller");
        assertThat(film.getDirector()).isEqualTo("A. Director");
        assertThat(film.getRuntime()).isEqualTo(128);
        assertThat(film.getReleaseYear()).isEqualTo(2031);
        assertThat(film.getTrailerKey()).isEqualTo("abc123");
        assertThat(films.findByTmdbId(900002L)).isEmpty();
        assertThat(films.allTmdbIds().stream().filter(i -> i == 900001L).count()).isEqualTo(1);
    }

    @Test
    void doesNothingWithoutAKey() {
        TmdbSyncService off = new TmdbSyncService(films, "", "https://tmdb.test/3");
        assertThat(off.enabled()).isFalse();
        assertThat(off.importFromSearch("anything")).isZero();
        off.sync();
        assertThat(off.status()).containsEntry("running", false);
    }

    // The package-private test constructor is reached through this small factory in the service's package.
    private TmdbSyncService newService(RestClient client) {
        return app.frameline.service.TmdbTestAccess.create(films, client);
    }
}
