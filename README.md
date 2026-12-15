# Movie Review and Rating Platform (Java OOP + MySQL + JDBC)

A terminal-based movie review platform, a simplified IMDb/Letterboxd. Users register, browse and search movies, rate them out of 10, write reviews and explore top-rated movies. An administrator manages movies, users and reviews. Everything runs in the VS Code terminal, and all data is stored in MySQL.

Built with plain Java (no frameworks), MySQL 8 and JDBC to show how OOP design and DBMS concepts work together.

## Try it in your browser (no installation)
[![Open in GitHub Codespaces](https://github.com/codespaces/badge.svg)](https://codespaces.new/Nitesh-1709/movie-review-platform)

1. Click the button above (you need a free GitHub account) and then **Create codespace**.
2. Wait 1-2 minutes while it installs Java and the database and loads the sample movies, demo users and reviews.
3. In the terminal at the bottom, type `bash run.sh` and press Enter.
4. On the first start, create an administrator (any name, email and password). Then explore: browse movies, check the top-rated list, or log in as a demo user, for example `aarav@demo.example.com` / `Demo@123`.

Run the automated tests with `bash run.sh test`. The codespace has its own private database, so nothing you do there affects anyone else.

## Quick start in VS Code (on your own Windows computer)
1. Install a JDK (17+) and MySQL Server 8.0.16+.
2. `File > Open Folder...` and choose this folder. Install the recommended **Extension Pack for Java** if VS Code offers it.
3. Create the database (enter your MySQL password when asked):
   ```powershell
   cmd /c '"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -p < database.sql'
   ```
   Optional demo users and reviews: run the same command with `demo_seed.sql`.
4. Create `run.local.bat` and `test.local.bat` with your MySQL login (see [Installation and setup](#11-installation-and-setup-windows--vs-code)). They are git-ignored, so your password never reaches GitHub.
5. Press **Ctrl+Shift+B**. The default task *Start the application* compiles the project and starts the app in the VS Code terminal. Other tasks (`Terminal > Run Task...`): *Run automated tests*, *Compile*.

### Demo accounts (after running `demo_seed.sql`)
| Who | Email | Password |
|---|---|---|
| Administrator | created by you on the first start | your choice; never written in this file |
| 10 demo users | `aarav@`, `priya@`, `rahul@`, `sneha@`, `kabir@`, `meera@`, `arjun@`, `isha@`, `dev@`, `zoya@` + `demo.example.com` | `Demo@123` |

### Forgot Password
- **New users** pick a security question when they register and type an answer. The answer is hashed, never stored as plain text.
- **Main menu → 3. Forgot Password:** enter your email, answer your security question (3 attempts, capital letters and extra spaces are ignored), then type a new password twice.
- **Accounts created before this feature** have no security question. Ask the administrator to use **Admin dashboard → Reset a User's Password**, log in with the new password, then use **User dashboard → Set Security Question** so Forgot Password works next time.
- Admin accounts cannot use Forgot Password. If the administrator forgets their password, it has to be reset directly in MySQL.

## 1. Problem statement
People want honest opinions before watching a film, and movie data has to be stored reliably and queried in many ways (by title, genre, language, rating). A flat file cannot enforce "one review per user per movie" or compute fair rankings. This project builds a small review platform on a relational database to show how OOP design and DBMS concepts work together.

## 2. Objectives
- Model users, admins, movies and reviews with Java OOP.
- Store everything in a normalised MySQL database with keys, constraints and indexes.
- Connect Java and MySQL with JDBC and prepared statements.
- Demonstrate SQL aggregates (`AVG`, `COUNT`, `MIN`, `MAX`), `JOIN`, `GROUP BY`, `HAVING`, `ORDER BY`.
- Validate input and handle errors without crashing.

## 3. Features and modules
| Module | Features |
|---|---|
| Guest | Register (with a security question), **Forgot Password**, browse all movies, search by title / year, filter by genre / language, top-rated, most-reviewed |
| User | Login, movie details, add rating (1-10) and review, view reviews of a movie, update / delete **own** review, review history, change own password, set / change security question |
| Admin | Add / update / delete movies, search, view users (with review counts), view and delete any review, rating report per movie and per genre (multi-genre films counted under each genre), delete a movie together with its reviews, reset a user's password, change own password |

## 4. Technologies
Java (JDK 17+, tested on JDK 27), MySQL 8.0.16+, JDBC with MySQL Connector/J 9.7.0 (`lib/mysql-connector-j-9.7.0.jar`), VS Code terminal. No frameworks.

## 5. OOP concepts demonstrated
| Concept | Where | Why |
|---|---|---|
| **Classes and objects** | `User`, `Admin`, `Movie`, `Review`, DAOs, `Main` | each real-world thing is one class |
| **Encapsulation** | all entity fields are `private`; setters validate (`Review.setRating` rejects values outside 1-10, `Account.setEmail` checks the format, `Movie.setReleaseYear` checks the range) | bad data can never get into an object |
| **Inheritance** | `User` and `Admin` extend abstract `Account` | they share id/name/email and validation; no code duplication |
| **Abstraction** | `Account` is abstract with abstract methods `getRole()`, `getMenuOptions()`, `canManageReview()` | says *what* every account can do; subclasses decide *how* |
| **Polymorphism** (overriding) | `canManageReview(Review)`: `User` returns true only for own reviews, `Admin` for any. `canManageMovies()`, `getDashboardTitle()`, `getMenuOptions()` also differ. `Main.runDashboard` and `ReviewDAO` call these on an `Account` reference and get the right behaviour | one permission check works for both roles |
| **Exception handling** | `AppException` (business errors), `ReviewDAO.DuplicateReviewException`, `SQLException`, `IllegalArgumentException`, `NoSuchElementException`; `try-with-resources` everywhere | user sees a clear message, never a stack trace |
| **DAO pattern** | `UserDAO`, `MovieDAO`, `ReviewDAO` | all SQL lives in one layer; `Main` has no SQL |

## 6. Database design
Database `movie_review_db`, created by `database.sql`.

```mermaid
erDiagram
    USERS ||--o{ REVIEWS : writes
    MOVIES ||--o{ REVIEWS : receives
    USERS {
        int user_id PK
        varchar name
        varchar email UK
        varchar password_hash
        varchar role
        varchar security_question
        varchar security_answer_hash
    }
    MOVIES {
        int movie_id PK
        varchar title
        varchar genre
        varchar language
        int release_year
        varchar director
        text description
    }
    REVIEWS {
        int review_id PK
        int user_id FK
        int movie_id FK
        decimal rating
        text review_text
        timestamp review_date
    }
```

### Table descriptions
- **users** - one row per account. `email` is `UNIQUE` (no duplicate registrations). `password_hash` stores `iterations:salt:hash` (PBKDF2). `role` is `USER` or `ADMIN` (CHECK constraint). `security_question` and `security_answer_hash` (answer hashed with PBKDF2, like the password) are used by Forgot Password; `failed_logins` and `locked_until` lock the account for 5 minutes after 5 wrong passwords or security answers in a row. The app adds these four columns automatically to an older database.
- **movies** - catalogue. `UNIQUE(title, release_year)` prevents adding the same film twice. Indexes on title, genre, language and year speed up searching and filtering.
- **reviews** - ratings and reviews. `UNIQUE(user_id, movie_id)` = one review per user per movie. `CHECK(rating BETWEEN 1 AND 10)`. Both foreign keys use `ON DELETE RESTRICT`: a movie or user that still has reviews cannot be deleted by accident. The admin can still remove a movie *with* its reviews on purpose: the app asks for confirmation and deletes both inside one transaction (commit or rollback). `review_date` is set automatically and refreshed on update.

## 7. Java classes
| Class | Role |
|---|---|
| `Main` | terminal menus (main, user dashboard, admin dashboard) and screens |
| `DBConnection` | opens JDBC connections using `DB_URL`, `DB_USER`, `DB_PASSWORD` |
| `Account` (abstract), `User`, `Admin` | people who log in (inheritance + polymorphism) |
| `Movie`, `Review` | entity classes with validation |
| `UserDAO` | register, login, list users, create first admin, security questions and password resets |
| `MovieDAO` | movie CRUD, search/filter, top-rated, most-reviewed, reports |
| `ReviewDAO` | review CRUD with permission checks |
| `PasswordUtil` | PBKDF2 hashing with random salt |
| `InputHelper` | safe keyboard input (numbers, ratings, passwords) |
| `AppException` | user-friendly business errors |
| `TestRunner` | automated checks against the real database |

## 8. How JDBC works here
1. `DBConnection.getConnection()` calls `DriverManager.getConnection(url, user, password)`; Connector/J (in the classpath) talks to MySQL.
2. A DAO builds a **`PreparedStatement`** with `?` placeholders, binds values (`ps.setString(1, ...)`), then runs `executeQuery()` (SELECT) or `executeUpdate()` (INSERT/UPDATE/DELETE).
3. For SELECT, a `ResultSet` is read row by row and turned into `Movie` / `Review` objects.
4. `try-with-resources` closes the connection, statement and result set automatically.
5. MySQL errors become friendly messages: `SQLIntegrityConstraintViolationException` (duplicate email, duplicate review, restricted delete) is caught and converted to an `AppException`.

**CRUD summary:** Create = `INSERT` (`register`, `addMovie`, `addReview`); Read = `SELECT` (`login`, `getAll`, `getReviewsForMovie`); Update = `UPDATE` (`updateMovie`, `updateReview`); Delete = `DELETE` (`deleteMovie`, `deleteReview`).

## 9. SQL concepts demonstrated
Base movie query (`MovieDAO.STATS_SELECT`):
```sql
SELECT m.*, AVG(r.rating) AS avg_rating, COUNT(r.review_id) AS review_count
FROM movies m LEFT JOIN reviews r ON r.movie_id = m.movie_id
GROUP BY m.movie_id;
```
- **LEFT JOIN** keeps movies without reviews (`COUNT = 0`, `AVG = NULL`, shown as "No ratings yet"). An INNER JOIN would hide them.
- **INNER JOIN** (`ReviewDAO`) joins reviews with users and movies to show names and titles.
- **AVG / COUNT / MIN / MAX + GROUP BY** - ratings, review counts, per-movie and per-genre reports.
- **Top-rated (weighted, like IMDb's Top 250):** movies are ordered by `(SUM(rating) + m*C) / (COUNT + m)`, where `C` is the average of all reviews (a scalar subquery) and `m = 3`. A film with a single 10/10 vote is pulled towards the overall average, so it cannot beat a film with many reviews averaging 9.5. The displayed rating is still the plain average. `HAVING COUNT(r.review_id) >= ?` keeps unreviewed movies out, so no rating is invented.
- **Genre report:** SQL sums ratings per movie (`GROUP BY m.movie_id`), then Java splits multi-genre values such as `Crime, Drama` so each film counts under every genre it belongs to.
- **Transaction:** deleting a movie with its reviews runs both `DELETE`s with `setAutoCommit(false)`, then `commit()`, or `rollback()` on any error.
- **WHERE ... LIKE ?** for title/genre/language search, `WHERE release_year = ?` for year.
- **Prepared statements** for every user value. Only fixed SQL fragments written in the DAO are concatenated.
- **Constraints**: PRIMARY KEY, FOREIGN KEY, UNIQUE, NOT NULL, CHECK, DEFAULT; **indexes** on search columns.

## 10. Security (and simplifications)
- Passwords: PBKDF2-HMAC-SHA256, 120,000 iterations, 16-byte random salt per user, constant-time comparison. Plain passwords are never stored.
- SQL injection prevented with prepared statements.
- Login failure message is the same for "unknown email" and "wrong password".
- Role checks: `Account.canManageReview` / `canManageMovies` are checked inside the DAO/Main, not only in the menu.
- DB credentials come from environment variables only.
- Brute-force protection: 5 wrong passwords or security answers in a row lock the account for 5 minutes (the time is compared inside MySQL). A correct login, a Forgot Password reset or an admin reset unlocks it.
- New passwords are typed twice; changing your own password needs the current one.
- *Simplifications (educational project):* no email-based reset (security questions instead), no TLS configuration for the DB link, and the first administrator is created at the first start of the application on the local machine.

## 11. Installation and setup (Windows + VS Code)
1. Install a JDK (17+) and MySQL Server 8.0.16+. Check: `java -version`, `javac -version`.
2. The Connector/J JAR is already in `lib/` (`mysql-connector-j-9.7.0.jar`). If you use another version, change the filename in the commands below.
3. Create the database (enter your MySQL password when asked):
   ```powershell
   & "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -p < database.sql
   ```
   In PowerShell the `<` redirect is not supported; use this instead:
   ```powershell
   cmd /c '"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -p < database.sql'
   ```
   Check: `... -u root -p -e "SELECT COUNT(*) FROM movie_review_db.movies;"` should print 48.
4. Configure the connection in **PowerShell** (current window only, nothing saved in files):
   ```powershell
   $env:DB_USER = "root"
   $env:DB_PASSWORD = "your-mysql-password"
   # optional - this is the default:
   $env:DB_URL = "jdbc:mysql://localhost:3306/movie_review_db"
   ```
   To avoid retyping, create a file `run.local.bat` (ignored by git via `*.local.bat`; it works even when PowerShell blocks `.ps1` scripts):
   ```bat
   @echo off
   cd /d "%~dp0"
   set "DB_USER=root"
   set "DB_PASSWORD=your-mysql-password"
   java -cp "out;lib/mysql-connector-j-9.7.0.jar" Main
   ```
   Then start the app with `.\run.local.bat`. Never commit or share this file. For the automated tests, create `test.local.bat` the same way with `TestRunner` instead of `Main` on the last line.
5. Compile:
   ```powershell
   javac -cp ".;lib/mysql-connector-j-9.7.0.jar" -d out src/*.java
   ```
6. Run:
   ```powershell
   java -cp "out;lib/mysql-connector-j-9.7.0.jar" Main
   ```
   On the very first start the program asks you to create the administrator (name, email, password).

Expected start-up output:
```
[OK] Connected to MySQL.
============================================
   MOVIE REVIEW AND RATING PLATFORM
============================================
 1. Register User
 ...
```
If settings are missing you see `Database settings are missing...`; a wrong password gives `MySQL rejected the username/password`; a stopped server gives `Cannot reach the MySQL server`.

## 12. Sample terminal output
```
============= USER DASHBOARD =============
 1. Browse Movies
 ...
Enter choice: 4
Movie ID: 1
Movie: Vikram (2022)
Your rating (1-10): 9
Your review: Excellent screenplay, acting and action sequences.
[SUCCESS] Review submitted: Vikram - 9.0/10

ID   Title                        Genre       Language   Year  Rating         Reviews
------------------------------------------------------------------------------------
1    Vikram                       Action      Tamil      2022  9.0/10         1
2    RRR                          Action      Telugu     2022  No ratings yet 0
```

## 13. Testing
**Automated** (creates and removes its own `ZZTEST` data):
```powershell
java -cp "out;lib/mysql-connector-j-9.7.0.jar" TestRunner
```
It checks: registration, duplicate email, invalid email, correct/incorrect login, hashed password, Forgot Password (wrong/right security answer, old password stops working, only an admin can reset another user's password), account lock after 5 wrong passwords, change password, add movie, browse, search, genre/language/year filters, movie with no reviews, submit review, duplicate review, invalid ratings, average rating, top-rated threshold, update review, delete own review, blocked deletion/editing of another user's review, admin override, restricted movie deletion, deleting a movie together with its reviews, genre report splitting multi-genre films, invalid movie/user IDs, reports. Result: **51 checks**.

**Manual (persistence):** register a user and add a review, choose *Exit*, start the program again, log in and open *View My Review History*: the data is still there because it lives in MySQL.

**Manual (error handling):** type letters at a menu, rating `11`, an invalid email, movie ID `9999` - each shows an `[ERROR]` message and the program continues.

## 14. How to present this to your faculty
1. **One-line pitch:** "A terminal movie review platform where Java objects model users, movies and reviews, and MySQL stores and analyses the data through JDBC."
2. **Architecture (30 s):** `Main` (menus) -> DAO classes (SQL) -> `DBConnection` -> MySQL. Entities (`User`, `Movie`, `Review`) carry data between layers.
3. **OOP (2 min):** show `Account` -> `User`/`Admin`; run the same *delete review* on someone else's review as User (denied) and as Admin (allowed) - that is polymorphism through `canManageReview`.
4. **DBMS (2 min):** show the ER diagram, the `UNIQUE(user_id, movie_id)` and `CHECK` constraints, then demo what happens when you review the same movie twice.
5. **SQL (2 min):** open `MovieDAO` and explain `LEFT JOIN + AVG + COUNT + GROUP BY` and the `HAVING` threshold for fair top-rated ranking.
6. **Live demo:** register -> login -> review -> top-rated -> admin report -> restart to show persistence.
7. **Be ready for:** why prepared statements (SQL injection), why a salt (identical passwords get different hashes), why `ON DELETE RESTRICT`, why LEFT JOIN and not INNER JOIN for movie lists.
