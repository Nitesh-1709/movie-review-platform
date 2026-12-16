package app.frameline.data;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "film_lists")
@Getter
@Setter
@NoArgsConstructor
public class FilmList {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private String title;
    private String description;
    private boolean ranked;
    private LocalDateTime createdAt = LocalDateTime.now();
}
