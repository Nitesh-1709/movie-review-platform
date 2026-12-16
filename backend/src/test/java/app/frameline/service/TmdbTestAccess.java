package app.frameline.service;

import app.frameline.data.FilmRepository;
import org.springframework.web.client.RestClient;

/** Lives in the service package so tests can use the package-private constructor (no pacing, fake key). */
public final class TmdbTestAccess {
    private TmdbTestAccess() { }

    public static TmdbSyncService create(FilmRepository films, RestClient client) {
        return new TmdbSyncService(films, client, "test-key", 0);
    }
}
