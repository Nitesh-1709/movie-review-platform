# Frameline

![CI](../../actions/workflows/ci.yml/badge.svg)

A film diary and review platform: log what you watch, rate in half stars, write reviews, follow friends, build lists and look back on your year in film.

Frameline grew out of an earlier terminal-based *Movie Review and Rating Platform* (Java, JDBC, MySQL). It reuses that project's 48 films as seed data and has its own name, logo and design.

![Home page](docs/screenshots/home.png)

| Film page with rating histogram and spoiler-blurred review | Mobile layout |
|---|---|
| ![Film page](docs/screenshots/film.png) | <img src="docs/screenshots/mobile.png" width="260" alt="Mobile layout"> |

| Layer | Tech |
|---|---|
| Backend | Spring Boot 3.5, Java 21, Spring Security (BCrypt, sessions, CSRF, account lockout), Spring Data JPA, Flyway |
| Database | MySQL 8 (H2 in MySQL mode for tests) |
| Frontend | React 18 + Vite, React Router (no UI framework; hand-written CSS) |

## Features

- **Accounts** - register, login, logout, forgot password (security question), change password, account locks after **5 wrong attempts** (15 minutes, or until an admin unlocks it).
- **Films** - browse, live search, filters (genre, decade, language, director, minimum rating), sorting, film page with a **rating histogram**.
- **Diary** - log a film with half-star rating (0.5-5), review, watched date, rewatch and spoiler flags; watched / liked / watchlist states.
- **Social** - follow users, activity feed, like reviews, comment on reviews, notifications (likes, follows, comments).
- **Profiles** - top-four favourite films, stats, diary table, liked/watchlist/watched grids, lists.
- **Lists** - ranked or unranked, reorderable, likeable.
- **Year in review** - films, average rating, rewatches, streak, busiest month, top genres/directors/languages/decades, highest rated, first and latest film.
- **Extras** - automatic spoiler blurring (a review is blurred for people who have not watched the film when you tick "spoilers" **or** the text mentions endings, twists, deaths...), "why you'd like this" recommendations, first-run taste setup, mobile-friendly layout with a bottom navigation bar.
- **Admin** - manage films, users (enable/disable, unlock, promote) and reviews.

## Quick start (Windows)

Prerequisites: **JDK 21 or newer**, **Maven 3.9+**, **Node 20+**, and **MySQL 8** running locally.

1. Copy `.env.example` to `.env` and set your MySQL password (`.env` is git-ignored):
   ```
   DB_USER=root
   DB_PASSWORD=your-mysql-password
   ```
2. Start everything:
   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts\run.ps1
   ```
3. Open **http://localhost:5173**.

The database `frameline` is created automatically, Flyway builds the schema and loads the 48 films, and on first start the demo users below are created.

### Running the two halves by hand

```powershell
# terminal 1 - API on :8080 (reads DB_USER / DB_PASSWORD from the environment)
cd backend
$env:DB_PASSWORD = "your-mysql-password"
mvn spring-boot:run

# terminal 2 - React dev server on :5173 (proxies /api to :8080)
cd frontend
npm install
npm run dev
```

On macOS/Linux use `export DB_PASSWORD=...` instead.

## Demo logins

| Username | Password | Role |
|---|---|---|
| `admin` | `Admin@1234` | Admin |
| `meera` | `Demo@1234` | User (Tamil cinema, has a ranked list, favourites, watchlist) |
| `arjun` | `Demo@1234` | User (action fan) |
| `kavya` | `Demo@1234` | User (Malayalam / world cinema) |
| `ravi` | `Demo@1234` | User (Nolan rewatcher) |

Security-question answer for every demo user: `frameline`.
These accounts exist for local use only. Set `FRAMELINE_SEED_DEMO=false` to skip creating them (e.g. on a public server).

## Tests

```powershell
cd backend ; mvn test        # 27 integration tests (H2, no MySQL needed)
cd frontend ; npm test       # unit tests for the front-end helpers
cd frontend ; npm run build  # production build into frontend/dist
```

The backend tests cover registration/login/logout, BCrypt storage, the 5-attempt lockout and admin unlock, forgot/change password, CSRF and auth guards, film search and filters, the rating histogram, half-star validation, spoiler detection, likes/comments/follow notifications, the feed, ownership rules, profiles and favourites, ranked lists, year-in-review numbers, recommendations and the admin area.

## Project layout

```
Frameline/
  backend/                     Spring Boot app
    src/main/java/app/frameline/
      config/                  security, session user, demo-data seeder
      data/                    JPA entities + Spring Data repositories
      dto/Dto.java             every request/response shape
      service/                 business rules (auth, diary, social, lists, stats, recommendations, admin)
      web/                     REST controllers (/api/...)
    src/main/resources/db/migration/   V1__schema.sql, V2__seed_films.sql (the 48 films)
    src/test/                  integration tests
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
- No secrets are committed: the database password comes from `DB_PASSWORD`; `.env` is git-ignored. The only password in the repo is the throw-away one for the dev-container's own MySQL.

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
- **Reset the demo data**: drop the database (`DROP DATABASE frameline;`) and start the API again.
- Posters are generated from each title (colour + film-strip frame) because the dataset has no artwork.

## About the original terminal project

The original Java terminal application and its report live in `../MovieReviewPlatform` and were **not modified**. Only its film data (`database.sql`) was reused, as `V2__seed_films.sql`.
