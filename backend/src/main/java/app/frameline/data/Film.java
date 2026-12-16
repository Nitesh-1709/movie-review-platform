package app.frameline.data;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "films")
@Getter
@Setter
@NoArgsConstructor
public class Film {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;
    private String genres;
    private String language;
    private Integer releaseYear;
    private String director;
    @Column(columnDefinition = "TEXT")
    private String description;
    private Long tmdbId;
    private String originalTitle;
    private String tagline;
    private String posterPath;
    private String backdropPath;
    private LocalDate releaseDate;
    private Integer runtime;
    private BigDecimal tmdbRating;
    private Integer tmdbVotes;
    private Double popularity;
    private String trailerKey;
    private LocalDateTime syncedAt;
    private LocalDateTime createdAt = LocalDateTime.now();
}
