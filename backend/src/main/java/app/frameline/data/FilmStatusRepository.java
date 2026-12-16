package app.frameline.data;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface FilmStatusRepository extends JpaRepository<FilmStatus, Long> {
    Optional<FilmStatus> findByUserIdAndFilmId(Long userId, Long filmId);
}
