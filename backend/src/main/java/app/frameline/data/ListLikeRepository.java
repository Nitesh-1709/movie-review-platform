package app.frameline.data;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ListLikeRepository extends JpaRepository<ListLike, Long> {
    Optional<ListLike> findByUserIdAndListId(Long userId, Long listId);
}
