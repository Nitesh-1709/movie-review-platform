package app.frameline.data;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface EntryLikeRepository extends JpaRepository<EntryLike, Long> {
    Optional<EntryLike> findByUserIdAndEntryId(Long userId, Long entryId);
}
