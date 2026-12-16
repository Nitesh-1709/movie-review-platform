CREATE TABLE users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(30) NOT NULL,
  email VARCHAR(120) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  display_name VARCHAR(60) NOT NULL,
  bio VARCHAR(400),
  role VARCHAR(10) NOT NULL DEFAULT 'USER',
  security_question VARCHAR(150) NOT NULL,
  security_answer_hash VARCHAR(100) NOT NULL,
  failed_attempts INT NOT NULL DEFAULT 0,
  locked_until DATETIME NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  taste_done BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME NOT NULL,
  CONSTRAINT uq_users_username UNIQUE (username),
  CONSTRAINT uq_users_email UNIQUE (email)
);

CREATE TABLE films (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(150) NOT NULL,
  genres VARCHAR(120),
  language VARCHAR(50),
  release_year INT,
  director VARCHAR(150),
  description TEXT,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uq_film_title_year UNIQUE (title, release_year)
);
CREATE INDEX idx_films_language ON films (language);
CREATE INDEX idx_films_year ON films (release_year);

CREATE TABLE diary_entries (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  film_id BIGINT NOT NULL,
  rating DECIMAL(2,1) NULL,
  review TEXT,
  watched_on DATE NOT NULL,
  rewatch BOOLEAN NOT NULL DEFAULT FALSE,
  spoiler BOOLEAN NOT NULL DEFAULT FALSE,
  spoiler_auto BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  CONSTRAINT chk_entry_rating CHECK (rating IS NULL OR (rating >= 0.5 AND rating <= 5)),
  CONSTRAINT fk_entry_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_entry_film FOREIGN KEY (film_id) REFERENCES films (id) ON DELETE CASCADE
);
CREATE INDEX idx_entry_user ON diary_entries (user_id, watched_on);
CREATE INDEX idx_entry_film ON diary_entries (film_id);

-- A user's most recent rating per film; used for averages, histograms and recommendations.
CREATE VIEW current_ratings AS
  SELECT e.user_id, e.film_id, e.rating
  FROM diary_entries e
  WHERE e.rating IS NOT NULL
    AND e.id = (SELECT MAX(e2.id) FROM diary_entries e2
                WHERE e2.user_id = e.user_id AND e2.film_id = e.film_id AND e2.rating IS NOT NULL);

CREATE TABLE film_status (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  film_id BIGINT NOT NULL,
  watched BOOLEAN NOT NULL DEFAULT FALSE,
  liked BOOLEAN NOT NULL DEFAULT FALSE,
  watchlist BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT uq_status UNIQUE (user_id, film_id),
  CONSTRAINT fk_status_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_status_film FOREIGN KEY (film_id) REFERENCES films (id) ON DELETE CASCADE
);

CREATE TABLE follows (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  follower_id BIGINT NOT NULL,
  followee_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL,
  CONSTRAINT uq_follow UNIQUE (follower_id, followee_id),
  CONSTRAINT fk_follow_a FOREIGN KEY (follower_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_follow_b FOREIGN KEY (followee_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE entry_likes (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  entry_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL,
  CONSTRAINT uq_entry_like UNIQUE (user_id, entry_id),
  CONSTRAINT fk_elike_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_elike_entry FOREIGN KEY (entry_id) REFERENCES diary_entries (id) ON DELETE CASCADE
);

CREATE TABLE comments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  entry_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  body VARCHAR(1000) NOT NULL,
  created_at DATETIME NOT NULL,
  CONSTRAINT fk_comment_entry FOREIGN KEY (entry_id) REFERENCES diary_entries (id) ON DELETE CASCADE,
  CONSTRAINT fk_comment_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE film_lists (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  title VARCHAR(120) NOT NULL,
  description VARCHAR(1000),
  ranked BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME NOT NULL,
  CONSTRAINT fk_list_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE list_items (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  list_id BIGINT NOT NULL,
  film_id BIGINT NOT NULL,
  sort_order INT NOT NULL,
  note VARCHAR(300),
  CONSTRAINT uq_list_film UNIQUE (list_id, film_id),
  CONSTRAINT fk_item_list FOREIGN KEY (list_id) REFERENCES film_lists (id) ON DELETE CASCADE,
  CONSTRAINT fk_item_film FOREIGN KEY (film_id) REFERENCES films (id) ON DELETE CASCADE
);

CREATE TABLE list_likes (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  list_id BIGINT NOT NULL,
  CONSTRAINT uq_list_like UNIQUE (user_id, list_id),
  CONSTRAINT fk_llike_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_llike_list FOREIGN KEY (list_id) REFERENCES film_lists (id) ON DELETE CASCADE
);

CREATE TABLE favorites (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  film_id BIGINT NOT NULL,
  sort_order INT NOT NULL,
  CONSTRAINT uq_fav_film UNIQUE (user_id, film_id),
  CONSTRAINT uq_fav_pos UNIQUE (user_id, sort_order),
  CONSTRAINT fk_fav_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_fav_film FOREIGN KEY (film_id) REFERENCES films (id) ON DELETE CASCADE
);

CREATE TABLE user_taste (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  kind VARCHAR(10) NOT NULL,
  val VARCHAR(60) NOT NULL,
  CONSTRAINT uq_taste UNIQUE (user_id, kind, val),
  CONSTRAINT fk_taste_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE TABLE notifications (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  actor_id BIGINT NOT NULL,
  type VARCHAR(10) NOT NULL,
  entry_id BIGINT NULL,
  is_read BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME NOT NULL,
  CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_notif_actor FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_notif_entry FOREIGN KEY (entry_id) REFERENCES diary_entries (id) ON DELETE CASCADE
);
CREATE INDEX idx_notif_user ON notifications (user_id, is_read);
