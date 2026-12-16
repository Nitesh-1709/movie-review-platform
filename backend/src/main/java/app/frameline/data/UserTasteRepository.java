package app.frameline.data;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UserTasteRepository extends JpaRepository<UserTaste, Long> {
    List<UserTaste> findByUserId(Long userId);
    @Transactional
    void deleteByUserId(Long userId);
}
