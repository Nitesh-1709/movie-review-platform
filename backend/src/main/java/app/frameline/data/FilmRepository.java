package app.frameline.data;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface FilmRepository extends JpaRepository<Film, Long> {
    boolean existsByTitleIgnoreCaseAndReleaseYear(String title, Integer year);

    Optional<Film> findByTmdbId(Long tmdbId);

    @Query("select f.tmdbId from Film f where f.tmdbId is not null")
    List<Long> allTmdbIds();
}
