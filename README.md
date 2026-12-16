# Frameline

![CI](../../actions/workflows/ci.yml/badge.svg)

A film diary and review platform: log what you watch, rate in half stars, write reviews, follow friends, build lists and look back on your year in film.

Frameline grew out of an earlier terminal-based *Movie Review and Rating Platform* (Java, JDBC, MySQL). It is now a real site: the film catalogue is **real and keeps itself current** (posters, backdrops, trailers, release dates and new releases come from [TMDB](https://www.themoviedb.org)), and every account belongs to a real person who registers. There is no demo data.

![Home page](docs/screenshots/home.png)

| Film page | Browse | Mobile |
|---|---|---|
| ![Film page](docs/screenshots/film.png) | ![Browse](docs/screenshots/browse.png) | <img src="docs/screenshots/mobile.png" width="200" alt="Mobile layout"> |

> Screenshots show a local preview run against a stub of the TMDB API; with a real key the catalogue holds a thousand or more current films.

| Layer | Tech |
|---|---|
| Backend | Spring Boot 3.5, Java 21, Spring Security (BCrypt, sessions, CSRF, account lockout), Spring Data JPA, Flyway |
| Database | MySQL 8 (H2 in MySQL mode for tests) |
| Frontend | React 18 + Vite, React Router (no UI framework; hand-written CSS) |

## Features

- **Accounts** - register, login, logout, forgot password (security question), change password, account locks after **5 wrong attempts** (15 minutes, or until an admin unlocks it).
- **Real films, always current** - a background sync imports trending, popular, in-theatre, upcoming and top-rated films plus the most popular films in Tamil, Telugu, Malayalam, Hindi, Kannada, Bengali, Marathi, Korean, Japanese, French, Spanish and Italian. It runs on start-up and every 6 hours, so new releases and "Coming soon" titles appear by themselves. Searching for a film that is not listed yet imports it from TMDB on the spot.
- **Films** - cinematic home page, shelves (In theatres, Coming soon, Trending, per language), browse and live search, filters (genre, decade, language, minimum rating, release window), trailers, film page with a **rating histogram**.
- **Diary** - log a film with half-star rating (0.5-5), review, watched date, rewatch and spoiler flags; watched / liked / watchlist states.
- **Social** - follow users, activity feed, like reviews, comment on reviews, notifications (likes, follows, comments).
- **Profiles** - top-four favourite films, stats, diary table, liked/watchlist/watched grids, lists.
- **Lists** - ranked or unranked, reorderable, likeable.
- **Year in review** - films, average rating, rewatches, streak, busiest month, top genres/directors/languages/decades, highest rated, first and latest film.
- **Extras** - automatic spoiler blurring (a review is blurred for people who have not watched the film when you tick "spoilers" **or** the text mentions endings, twists, deaths...), "why you'd like this" recommendations, first-run taste setup, mobile-friendly layout with a bottom navigation bar.
- **Admin** - catalogue sync status and a "Sync now" button, manage films, users (enable/disable, unlock, promote) and reviews.

## Quick start (Windows)

Prerequisites: **JDK 21 or newer**, **Maven 3.9+**, **Node 20+**, **MySQL 8** running locally, and a free **TMDB account**.

1. Get a TMDB key: sign up at themoviedb.org, then *Settings -> API* and copy the **API Read Access Token**. (It is free for personal projects and must be shown with the attribution in the footer, which Frameline already does.)
2. Copy `.env.example` to `.env` and fill it in (`.env` is git-ignored):
   ```
   DB_USER=root
   DB_PASSWORD=your-mysql-password
   TMDB_TOKEN=your-tmdb-read-access-token
   FRAMELINE_ADMIN_USER=yourname
   FRAMELINE_ADMIN_EMAIL=you@example.com
   FRAMELINE_ADMIN_PASSWORD=a-long-password
   ```
3. Start everything:
   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts\run.ps1
   ```
4. Open **http://localhost:5173**. The first import takes a minute or two; refresh and the films appear. Register to start your diary. The admin account from step 2 is created once, on first start-up; every other account is a real registration.

Without `TMDB_TOKEN` the app still runs but shows an empty catalogue with a "connect TMDB" message.

> **Upgrading from the earlier demo version?** Drop the old database first (`DROP DATABASE frameline;`) so Flyway can build the new schema. All that data was demo data.

### Running the two halves by hand

```powershell
# terminal 1 - API on :8080 (reads DB_*, TMDB_TOKEN and FRAMELINE_ADMIN_* from the environment)
cd backend
$env:DB_PASSWORD = "your-mysql-password"
$env:TMDB_TOKEN = "your-tmdb-read-access-token"
mvn spring-boot:run

# terminal 2 - React dev server on :5173 (proxies /api to :8080)
cd frontend
npm install
npm run dev
```

On macOS/Linux use `export ...` instead.

## Tests

```powershell
cd backend ; mvn test        # 30 integration tests (H2, no MySQL, no network)
cd frontend ; npm test       # unit tests for the front-end helpers
cd frontend ; npm run build  # production build into frontend/dist
```

The backend tests cover registration/login/logout, BCrypt storage, the 5-attempt lockout and admin unlock, forgot/change password, CSRF and auth guards, film search and filters, the rating histogram, half-star validation, spoiler detection, likes/comments/follow notifications, the feed, ownership rules, profiles and favourites, ranked lists, year-in-review numbers, recommendations and the admin area.

## Project layout

```
Frameline/
  backend/                     Spring Boot app
    src/main/java/app/frameline/
      config/                  security, session user, first-admin bootstrap
      data/                    JPA entities + Spring Data repositories
      dto/Dto.java             every request/response shape
      service/                 business rules (auth, diary, social, lists, stats, recommendations, admin, TMDB sync)
      web/                     REST controllers (/api/...)
    src/main/resources/db/migration/   V1__schema.sql, V2__real_catalog.sql (TMDB columns)
    src/test/                  integration tests (+ a small fixture catalogue, db/testdata)
  frontend/                    React + Vite app (src/pages, src/components)
  scripts/run.ps1              start API + UI together
  .devcontainer/               Codespaces / Dev Containers setup (Java 21, Node, MySQL)
```

### Main API endpoints

`/api/auth/*` (register, login, logout, me, forgot, change-password, taste) - `/api/films`, `/api/films/{id}`, `/api/facets` - `/api/diary` - `/api/entries/{id}` + comments - `/api/users/{name}` (+ diary, films, lists, year, follow) - `/api/feed` - `/api/notifications` - `/api/lists` - `/api/recommendations` - `/api/admin/*`.

## Security notes

- Passwords **and** security answers are stored as BCrypt hashes.
- Server-side sessions (`HttpOnly`, `SameSite=Lax` cookie; set `COOKIE_SECURE=true` behind HTTPS) and CSRF protection (cookie + `X-XSRF-TOKEN` header).
- After 5 consecutive wrong passwords (or wrong security answers) an account locks for 15 minutes; admins can unlock it. Disabled or locked accounts are signed out immediately.
- No secrets are committed: the database password and TMDB token come from the environment; `.env` is git-ignored. The only password in the repo is the throw-away one for the dev-container's own MySQL.

## Codespaces / Dev Containers

Open the repository in a Codespace. `.devcontainer/` starts Java 21, Node 20 and a MySQL 8 container, wires `DB_URL` / `DB_USER` / `DB_PASSWORD`, and forwards ports 5173 (app) and 8080 (API). Then run in two terminals:

```bash
cd backend && mvn spring-boot:run
cd frontend && npm run dev
```

## Notes and troubleshooting

- **Java version**: the project compiles for Java 21 (`--release 21`), so JDK 21 or any newer JDK works.
- **"Unable to establish loopback connection" on Windows**: some security software blocks the loopback socket Java's NIO selector needs, which stops Tomcat's default connector from starting. Frameline detects this at start-up and automatically switches Tomcat to its NIO2 connector (see `ServerCompat.java`), so no action is needed.
- **Port in use**: change `PORT` for the API (and `API_URL` for the Vite proxy) if 8080 is taken.
- **Reset everything**: drop the database (`DROP DATABASE frameline;`) and start the API again; the catalogue re-imports from TMDB.
- **Artwork**: posters and backdrops are loaded from TMDB's image CDN. A film without a poster (for example one an admin added by hand) gets a generated poster instead.
- **Attribution**: this product uses the TMDB API but is not endorsed or certified by TMDB.

## About the original terminal project

The original Java terminal application and its report live in `../MovieReviewPlatform` and were **not modified**.
