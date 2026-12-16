package app.frameline.data;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface FollowRepository extends JpaRepository<Follow, Long> {
    Optional<Follow> findByFollowerIdAndFolloweeId(Long a, Long b);
    boolean existsByFollowerIdAndFolloweeId(Long a, Long b);
    long countByFolloweeId(Long id);
    long countByFollowerId(Long id);
}
