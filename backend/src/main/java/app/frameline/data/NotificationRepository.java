package app.frameline.data;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    boolean existsByUserIdAndActorIdAndTypeAndEntryId(Long u, Long a, String t, Long e);
}
