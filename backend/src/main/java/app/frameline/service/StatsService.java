package app.frameline.service;

import app.frameline.dto.Dto.*;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Year-in-review numbers for one user. */
@Service
public class StatsService {
    private final ReadModel rm;

    public StatsService(ReadModel rm) {
        this.rm = rm;
    }

    private record Row(long filmId, Double rating, LocalDate date, boolean rewatch, boolean hasReview, String genres,
                       String director, String language, Integer year) {}

    public YearStats year(String username, int year, long viewer) {
        long uid = rm.userIdByUsername(username);
        List<Integer> years = rm.jdbc.queryForList("select distinct year(watched_on) from diary_entries where user_id = ? order by 1 desc", Integer.class, uid);
        List<Row> rows = rm.jdbc.query("""
                select e.film_id, e.rating, e.watched_on, e.rewatch, e.review, f.genres, f.director, f.language, f.release_year
                from diary_entries e join films f on f.id = e.film_id
                where e.user_id = ? and year(e.watched_on) = ? order by e.watched_on, e.id""", (rs, i) -> {
            var r = rs.getBigDecimal(2);
            String review = rs.getString(5);
            return new Row(rs.getLong(1), r == null ? null : r.doubleValue(), rs.getDate(3).toLocalDate(), rs.getBoolean(4),
                    review != null && !review.isBlank(), rs.getString(6), rs.getString(7), rs.getString(8), (Integer) rs.getObject(9));
        }, uid, year);

        Set<Long> films = rows.stream().map(Row::filmId).collect(Collectors.toCollection(LinkedHashSet::new));
        List<Double> rated = rows.stream().map(Row::rating).filter(Objects::nonNull).toList();
        Double avg = rated.isEmpty() ? null : Math.round(rated.stream().mapToDouble(d -> d).average().orElse(0) * 100) / 100.0;
        Map<String, Integer> genres = new HashMap<>(), directors = new HashMap<>(), langs = new HashMap<>(), decades = new HashMap<>();
        Integer[] months = new Integer[12];
        Arrays.fill(months, 0);
        Set<LocalDate> days = new TreeSet<>();
        for (Row r : rows) {
            ReadModel.splitGenres(r.genres()).forEach(g -> genres.merge(g, 1, Integer::sum));
            if (r.director() != null) Arrays.stream(r.director().split(",")).map(String::trim).forEach(d -> directors.merge(d, 1, Integer::sum));
            if (r.language() != null) langs.merge(r.language(), 1, Integer::sum);
            if (r.year() != null) decades.merge((r.year() / 10 * 10) + "s", 1, Integer::sum);
            months[r.date().getMonthValue() - 1]++;
            days.add(r.date());
        }
        int best = 0;
        for (int i = 1; i < 12; i++) if (months[i] > months[best]) best = i;
        String busiest = rows.isEmpty() ? null : Month.of(best + 1).getDisplayName(TextStyle.FULL, Locale.ENGLISH);

        // Highest rated films of the year (latest rated entry per film).
        List<EntryView> all = rm.entries(viewer, "where e.user_id = ? and year(e.watched_on) = ? order by e.watched_on, e.id", uid, year);
        Map<Long, EntryView> latestRated = new LinkedHashMap<>();
        all.stream().filter(e -> e.rating() != null).forEach(e -> latestRated.put(e.filmId(), e));
        List<EntryView> top = latestRated.values().stream()
                .sorted(Comparator.comparingDouble((EntryView e) -> e.rating()).reversed().thenComparing(EntryView::watchedOn)).limit(5).toList();

        Long likes = rm.jdbc.queryForObject("""
                select count(*) from entry_likes l join diary_entries e on e.id = l.entry_id
                where e.user_id = ? and year(e.watched_on) = ?""", Long.class, uid, year);

        int streak = 0, run = 0;
        LocalDate prev = null;
        for (LocalDate d : days) {
            run = prev != null && prev.plusDays(1).equals(d) ? run + 1 : 1;
            streak = Math.max(streak, run);
            prev = d;
        }

        return new YearStats(year, years, rows.size(), films.size(), (int) rows.stream().filter(Row::rewatch).count(),
                (int) rows.stream().filter(Row::hasReview).count(), avg, ReadModel.histogram(rated), top(genres, 6),
                top(directors, 5), top(langs, 5), top(decades, 6), Arrays.asList(months), busiest, top,
                all.isEmpty() ? null : all.get(0), all.isEmpty() ? null : all.get(all.size() - 1),
                likes == null ? 0 : likes.intValue(), rows.isEmpty() ? null : streak);
    }

    private static List<NameCount> top(Map<String, Integer> m, int n) {
        return m.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(n).map(e -> new NameCount(e.getKey(), e.getValue())).toList();
    }
}
