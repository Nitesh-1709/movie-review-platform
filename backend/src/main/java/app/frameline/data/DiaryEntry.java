package app.frameline.data;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "diary_entries")
@Getter
@Setter
@NoArgsConstructor
public class DiaryEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private Long filmId;
    @Column(precision = 2, scale = 1)
    private BigDecimal rating;
    @Column(columnDefinition = "TEXT")
    private String review;
    private LocalDate watchedOn;
    private boolean rewatch;
    private boolean spoiler;
    private boolean spoilerAuto;
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();
}
