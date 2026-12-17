# Deploying Frameline

One Docker image runs everything: the Spring Boot API and the built React app (same origin, so sessions and CSRF just work).
It needs a MySQL 8 database. Flyway creates the tables on first start.

## Recommended free setup
- **Web service:** Render (free plan) using `render.yaml` in this repo. It sleeps after ~15 min idle, and the first visit then takes ~30-60 s.
- **Database:** Aiven for MySQL (free plan) or any MySQL 8 host.
- **Code:** GitHub repo `Nitesh-1709/frameline`.

## Steps
1. Push the repo to GitHub.
2. Create the MySQL database and copy its host, port, user and password.
3. In Render: **New > Blueprint**, pick the repo. Fill in the environment variables:

| Variable | Value |
|---|---|
| `DB_URL` | `jdbc:mysql://HOST:PORT/DBNAME?sslMode=REQUIRED&useUnicode=true&characterEncoding=utf8&serverTimezone=UTC` |
| `DB_USER`, `DB_PASSWORD` | from the database host |
| `TMDB_TOKEN` | your TMDB API Read Access Token (from `.env`) |
| `FRAMELINE_ADMIN_USER`, `FRAMELINE_ADMIN_EMAIL`, `FRAMELINE_ADMIN_PASSWORD` | the first admin (created once) |

4. Deploy. The first TMDB import takes about 20-30 minutes after start; films appear as it runs.

`COOKIE_SECURE=true` is already set in the image, so log-in cookies are HTTPS-only.
