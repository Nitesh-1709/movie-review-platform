package app.frameline.data;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ListItemRepository extends JpaRepository<ListItem, Long> {
    List<ListItem> findByListIdOrderBySortOrderAsc(Long listId);
    Optional<ListItem> findByListIdAndFilmId(Long listId, Long filmId);
    int countByListId(Long listId);
}
