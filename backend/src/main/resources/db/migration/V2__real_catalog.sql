-- Films now come from TMDB (see TmdbSyncService). Extra columns hold what the site shows: poster, backdrop, dates, runtime.
ALTER TABLE films ADD COLUMN tmdb_id BIGINT NULL;
ALTER TABLE films ADD COLUMN original_title VARCHAR(200) NULL;
ALTER TABLE films ADD COLUMN tagline VARCHAR(300) NULL;
ALTER TABLE films ADD COLUMN poster_path VARCHAR(120) NULL;
ALTER TABLE films ADD COLUMN backdrop_path VARCHAR(120) NULL;
ALTER TABLE films ADD COLUMN release_date DATE NULL;
ALTER TABLE films ADD COLUMN runtime INT NULL;
ALTER TABLE films ADD COLUMN tmdb_rating DECIMAL(3,1) NULL;
ALTER TABLE films ADD COLUMN tmdb_votes INT NULL;
ALTER TABLE films ADD COLUMN popularity DOUBLE NULL;
ALTER TABLE films ADD COLUMN trailer_key VARCHAR(30) NULL;
ALTER TABLE films ADD COLUMN synced_at DATETIME NULL;
ALTER TABLE films ADD CONSTRAINT uq_films_tmdb UNIQUE (tmdb_id);
-- Real catalogues contain remakes and same-year namesakes, so title+year can no longer be unique.
ALTER TABLE films DROP INDEX uq_film_title_year;
CREATE INDEX idx_films_release_date ON films (release_date);
CREATE INDEX idx_films_popularity ON films (popularity);
