package app.frameline.config;

import app.frameline.data.*;
import app.frameline.dto.Dto.*;
import app.frameline.service.AuthService;
import app.frameline.service.DiaryService;
import app.frameline.service.ListService;
import app.frameline.service.SocialService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Creates demo accounts and a little activity on first run (when there are no users yet).
 * Demo passwords are documented in the README and are for local use only; switch this off in production
 * with FRAMELINE_SEED_DEMO=false.
 */
@Component
public class DemoDataSeeder implements ApplicationRunner {
    public static final String USER_PASSWORD = "Demo@1234";
    public static final String ADMIN_PASSWORD = "Admin@1234";
    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final boolean enabled;
    private final UserRepository users;
    private final AuthService auth;
    private final DiaryService diary;
    private final SocialService social;
    private final ListService lists;
    private final FavoriteRepository favorites;
    private final UserTasteRepository taste;
    private final JdbcTemplate jdbc;

    public DemoDataSeeder(@Value("${frameline.seed-demo:true}") boolean enabled, UserRepository users, AuthService auth,
                          DiaryService diary, SocialService social, ListService lists, FavoriteRepository favorites,
                          UserTasteRepository taste, JdbcTemplate jdbc) {
        this.enabled = enabled;
        this.users = users;
        this.auth = auth;
        this.diary = diary;
        this.social = social;
        this.lists = lists;
        this.favorites = favorites;
        this.taste = taste;
        this.jdbc = jdbc;
    }

    private long film(String title) {
        return jdbc.queryForObject("select id from films where title = ?", Long.class, title);
    }

    private long user(String username, String display, String bio, String role, String pw) {
        User u = auth.create(username, username + "@frameline.test", display, pw, "What was the name of your first school?", "frameline", role);
        u.setBio(bio);
        u.setTasteDone(true);
        return users.save(u).getId();
    }

    private void log(long uid, String title, Double rating, String review, int daysAgo, boolean rewatch, boolean liked) {
        diary.log(uid, new DiaryReq(film(title), rating, review, LocalDate.now().minusDays(daysAgo), rewatch, false, liked));
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled || users.count() > 0) return;
        long admin = user("admin", "Frameline Admin", "Keeps the projector running.", "ADMIN", ADMIN_PASSWORD);
        long meera = user("meera", "Meera Iyer", "Tamil cinema, slow burns and filter coffee.", "USER", USER_PASSWORD);
        long arjun = user("arjun", "Arjun Rao", "Action first, plot later.", "USER", USER_PASSWORD);
        long kavya = user("kavya", "Kavya Nair", "Malayalam new wave and world cinema.", "USER", USER_PASSWORD);
        long ravi = user("ravi", "Ravi Kumar", "Watches everything once. Rewatches Nolan.", "USER", USER_PASSWORD);

        for (long id : new long[]{meera, arjun, kavya, ravi}) {
            for (String g : List.of("Drama", "Thriller")) addTaste(id, "GENRE", g);
        }
        addTaste(meera, "LANGUAGE", "Tamil");
        addTaste(arjun, "GENRE", "Action");
        addTaste(kavya, "LANGUAGE", "Malayalam");

        log(meera, "Jai Bhim", 5.0, "Quietly devastating and angry in the right way. Sudha-level craft in every frame.", 3, false, true);
        log(meera, "Soorarai Pottru", 4.5, "Suriya carries it. The ending made me cry on a bus.", 11, false, true);
        log(meera, "Asuran", 4.0, "Raw and tense. Vetrimaaran does it again.", 20, false, false);
        log(meera, "Parasite", 5.0, "Perfect. The twist is that the stairs do the talking.", 33, false, true);
        log(meera, "Vikram", 3.5, "Great second half, loud first half.", 47, false, false);
        log(arjun, "RRR", 5.0, "Pure theatre. Every set piece tops the last.", 2, false, true);
        log(arjun, "KGF: Chapter 2", 3.5, "Style over story but what style.", 9, false, false);
        log(arjun, "Mad Max: Fury Road", 4.5, "Two hours of a single chase and not a wasted frame.", 15, true, true);
        log(arjun, "The Dark Knight", 5.0, "Joker steals every scene he is in.", 40, true, true);
        log(arjun, "Vikram", 4.0, "Lokesh's universe keeps getting better.", 60, false, false);
        log(kavya, "Drishyam", 4.5, "The way the family covers its tracks is so clever. Spoiler: the ending lands because Georgekutty was always ahead.", 4, false, true);
        log(kavya, "Premam", 4.0, "Nostalgic and sweet.", 14, false, false);
        log(kavya, "Pather Panchali", 5.0, "A whole world in a single rain scene.", 25, false, true);
        log(kavya, "Cinema Paradiso", 4.5, "The kissing montage destroyed me.", 50, false, true);
        log(ravi, "Inception", 4.5, "Third watch and I still find new details.", 1, true, true);
        log(ravi, "Interstellar", 4.0, "The docking scene is the best sequence of the decade.", 8, true, true);
        log(ravi, "Oppenheimer", 4.0, "Dense and loud and brilliant.", 17, false, false);
        log(ravi, "Parasite", 4.5, "Funniest thriller in years.", 30, false, true);
        log(ravi, "Joker", 2.5, "Great lead, thin script.", 45, false, false);
        log(admin, "The Shawshank Redemption", 5.0, "A comfort film.", 70, true, true);

        social.follow(meera, "arjun");
        social.follow(meera, "kavya");
        social.follow(arjun, "ravi");
        social.follow(arjun, "meera");
        social.follow(kavya, "meera");
        social.follow(ravi, "meera");
        social.follow(ravi, "arjun");

        // Activity so notifications and the feed have something in them.
        long jaiBhim = jdbc.queryForObject("select e.id from diary_entries e where e.user_id = ? and e.film_id = ?", Long.class, meera, film("Jai Bhim"));
        long rrr = jdbc.queryForObject("select e.id from diary_entries e where e.user_id = ? and e.film_id = ?", Long.class, arjun, film("RRR"));
        long drishyam = jdbc.queryForObject("select e.id from diary_entries e where e.user_id = ? and e.film_id = ?", Long.class, kavya, film("Drishyam"));
        diary.like(arjun, jaiBhim);
        diary.like(kavya, jaiBhim);
        diary.like(ravi, jaiBhim);
        diary.comment(kavya, jaiBhim, new CommentReq("Completely agree. The courtroom scenes are unforgettable."));
        diary.like(meera, rrr);
        diary.comment(meera, rrr, new CommentReq("Naatu Naatu in a theatre is an experience."));
        diary.like(meera, drishyam);

        favorites.save(fav(meera, film("Jai Bhim"), 1));
        favorites.save(fav(meera, film("Parasite"), 2));
        favorites.save(fav(meera, film("Soorarai Pottru"), 3));
        favorites.save(fav(meera, film("Pather Panchali"), 4));
        favorites.save(fav(arjun, film("RRR"), 1));
        favorites.save(fav(arjun, film("The Dark Knight"), 2));

        lists.create(meera, new ListReq("Tamil films that hit hard", "Stories that stay with you.", true,
                List.of(film("Jai Bhim"), film("Asuran"), film("Soorarai Pottru"), film("Vikram"))));
        lists.create(arjun, new ListReq("Best action set pieces", "Unranked adrenaline.", false,
                List.of(film("RRR"), film("Mad Max: Fury Road"), film("The Dark Knight"), film("KGF: Chapter 2"))));
        lists.create(kavya, new ListReq("Films to cry at", "Bring tissues.", false,
                List.of(film("Cinema Paradiso"), film("Pather Panchali"), film("Life Is Beautiful"))));

        jdbc.update("insert into film_status (user_id, film_id, watched, liked, watchlist) values (?, ?, false, false, true)", meera, film("Tumbbad"));
        jdbc.update("insert into film_status (user_id, film_id, watched, liked, watchlist) values (?, ?, false, false, true)", meera, film("Andhadhun"));
        log.info("Seeded demo data: users admin, meera, arjun, kavya, ravi");
    }

    private void addTaste(long uid, String kind, String value) {
        UserTaste t = new UserTaste();
        t.setUserId(uid);
        t.setKind(kind);
        t.setValue(value);
        taste.save(t);
    }

    private Favorite fav(long uid, long filmId, int pos) {
        Favorite f = new Favorite();
        f.setUserId(uid);
        f.setFilmId(filmId);
        f.setSortOrder(pos);
        return f;
    }
}
