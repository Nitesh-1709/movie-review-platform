-- ============================================================
-- Movie Review and Rating Platform - database script
-- Safe to run more than once (uses IF NOT EXISTS / INSERT IGNORE).
-- Requires MySQL 8.0.16+ (CHECK constraints are enforced from there).
-- Run:  mysql -u root -p < database.sql
-- ============================================================

CREATE DATABASE IF NOT EXISTS movie_review_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE movie_review_db;

-- ------------------------------------------------------------
-- Table 1: users  (both normal users and administrators)
-- password_hash holds "iterations:salt:hash" produced by PBKDF2.
-- security_question / security_answer_hash are used by "Forgot Password";
-- the answer is hashed the same way as the password.
-- failed_logins / locked_until lock an account for 5 minutes after 5 wrong tries.
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    user_id       INT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(100) NOT NULL,
    email         VARCHAR(100) NOT NULL UNIQUE,          -- no duplicate registrations
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(20)  NOT NULL DEFAULT 'USER',
    security_question    VARCHAR(200) NULL,
    security_answer_hash VARCHAR(255) NULL,
    failed_logins        INT NOT NULL DEFAULT 0,      -- wrong passwords/answers in a row
    locked_until         DATETIME NULL,               -- account locked until this time
    CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN'))
) ENGINE = InnoDB;

-- ------------------------------------------------------------
-- Table 2: movies
-- (title, release_year) is UNIQUE so the same film is not added twice,
-- while remakes with the same title but a different year are allowed.
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS movies (
    movie_id     INT AUTO_INCREMENT PRIMARY KEY,
    title        VARCHAR(150) NOT NULL,
    genre        VARCHAR(80),
    language     VARCHAR(50),
    release_year INT,
    director     VARCHAR(100),
    description  TEXT,
    CONSTRAINT uq_movie_title_year UNIQUE (title, release_year),
    INDEX idx_movies_title    (title),
    INDEX idx_movies_genre    (genre),
    INDEX idx_movies_language (language),
    INDEX idx_movies_year     (release_year)
) ENGINE = InnoDB;

-- ------------------------------------------------------------
-- Table 3: reviews
--  * UNIQUE (user_id, movie_id)  -> one review per user per movie
--  * CHECK rating BETWEEN 1 AND 10
--  * ON DELETE RESTRICT          -> a movie or user that still has reviews
--                                   cannot be deleted by accident
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS reviews (
    review_id   INT AUTO_INCREMENT PRIMARY KEY,
    user_id     INT           NOT NULL,
    movie_id    INT           NOT NULL,
    rating      DECIMAL(3,1)  NOT NULL,
    review_text TEXT,
    review_date TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
                              ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_one_review_per_user_movie UNIQUE (user_id, movie_id),
    CONSTRAINT chk_rating_range CHECK (rating BETWEEN 1 AND 10),
    INDEX idx_reviews_movie (movie_id),
    CONSTRAINT fk_reviews_user  FOREIGN KEY (user_id)
        REFERENCES users (user_id)   ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_reviews_movie FOREIGN KEY (movie_id)
        REFERENCES movies (movie_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB;

-- ------------------------------------------------------------
-- Sample movies (Indian and international). INSERT IGNORE skips rows
-- that already exist because of the (title, release_year) UNIQUE key.
-- No sample reviews are inserted: ratings come only from real users.
-- ------------------------------------------------------------
INSERT IGNORE INTO movies (title, genre, language, release_year, director, description) VALUES
('Vikram', 'Action', 'Tamil', 2022, 'Lokesh Kanagaraj',
 'A special agent investigates a series of masked killings that lead to a powerful drug syndicate.'),
('RRR', 'Action', 'Telugu', 2022, 'S. S. Rajamouli',
 'Two revolutionaries form an unlikely friendship while fighting British rule in 1920s India.'),
('KGF: Chapter 2', 'Action', 'Kannada', 2022, 'Prashanth Neel',
 'Rocky tightens his grip on the Kolar Gold Fields while powerful enemies close in.'),
('Drishyam', 'Thriller', 'Malayalam', 2013, 'Jeethu Joseph',
 'A cable operator protects his family after an incident puts them under police suspicion.'),
('3 Idiots', 'Comedy', 'Hindi', 2009, 'Rajkumar Hirani',
 'Three engineering students challenge the pressure of rote learning and chase real passion.'),
('Dangal', 'Biography', 'Hindi', 2016, 'Nitesh Tiwari',
 'Mahavir Singh Phogat trains his daughters to become world-class wrestlers.'),
('Baahubali: The Beginning', 'Fantasy', 'Telugu', 2015, 'S. S. Rajamouli',
 'A young man discovers his royal heritage and a kingdom torn apart by betrayal.'),
('Pather Panchali', 'Drama', 'Bengali', 1955, 'Satyajit Ray',
 'A poor family in rural Bengal faces hardship through the eyes of a young boy and his sister.'),
('Parasite', 'Thriller', 'Korean', 2019, 'Bong Joon-ho',
 'A poor family schemes its way into the household of a wealthy one with unexpected consequences.'),
('Inception', 'Sci-Fi', 'English', 2010, 'Christopher Nolan',
 'A thief who steals secrets through dreams is given the task of planting an idea in a target''s mind.'),
('The Dark Knight', 'Action', 'English', 2008, 'Christopher Nolan',
 'Batman faces the Joker, a criminal mastermind who pushes Gotham into chaos.'),
('Interstellar', 'Sci-Fi', 'English', 2014, 'Christopher Nolan',
 'Explorers travel through a wormhole in search of a new home for humanity.'),
('Spirited Away', 'Animation', 'Japanese', 2001, 'Hayao Miyazaki',
 'A girl wanders into a world of spirits and must work to free her parents.'),
('Amelie', 'Romance', 'French', 2001, 'Jean-Pierre Jeunet',
 'A shy Parisian waitress secretly improves the lives of the people around her.'),
('Lagaan', 'Drama', 'Hindi', 2001, 'Ashutosh Gowariker',
 'Villagers accept a cricket challenge from British officers to escape a crushing tax.');


-- ------------------------------------------------------------
-- More films (multi-genre values are comma separated, e.g. 'Crime, Drama').
-- ------------------------------------------------------------
INSERT IGNORE INTO movies (title, genre, language, release_year, director, description) VALUES
('The Godfather', 'Crime, Drama', 'English', 1972, 'Francis Ford Coppola',
 'The aging patriarch of a crime dynasty hands control of his empire to his reluctant son.'),
('Pulp Fiction', 'Crime, Thriller', 'English', 1994, 'Quentin Tarantino',
 'Intertwined stories of hitmen, a boxer and a gangster''s wife in Los Angeles.'),
('Fight Club', 'Drama, Thriller', 'English', 1999, 'David Fincher',
 'An insomniac office worker and a soap salesman start an underground fight club.'),
('Forrest Gump', 'Drama, Romance', 'English', 1994, 'Robert Zemeckis',
 'A kind-hearted man unwittingly drifts through the defining events of American history.'),
('The Shawshank Redemption', 'Drama', 'English', 1994, 'Frank Darabont',
 'Two imprisoned men bond over years, finding solace and eventual redemption.'),
('Whiplash', 'Drama, Music', 'English', 2014, 'Damien Chazelle',
 'A young drummer is pushed to his limits by an abusive conservatory instructor.'),
('Get Out', 'Horror, Thriller', 'English', 2017, 'Jordan Peele',
 'A young man visits his girlfriend''s family estate and uncovers a disturbing secret.'),
('La La Land', 'Romance, Music', 'English', 2016, 'Damien Chazelle',
 'A jazz pianist and an aspiring actress chase their dreams in Los Angeles.'),
('Mad Max: Fury Road', 'Action, Sci-Fi', 'English', 2015, 'George Miller',
 'In a desert wasteland, a drifter helps a rebel commander flee a warlord.'),
('Everything Everywhere All at Once', 'Sci-Fi, Comedy', 'English', 2022, 'Daniel Kwan, Daniel Scheinert',
 'A laundromat owner is thrown into a multiverse adventure to save everything.'),
('Oppenheimer', 'Biography, Drama', 'English', 2023, 'Christopher Nolan',
 'The story of J. Robert Oppenheimer and the creation of the atomic bomb.'),
('Joker', 'Crime, Drama', 'English', 2019, 'Todd Phillips',
 'A failed comedian is pushed over the edge in a decaying Gotham City.'),
('Oldboy', 'Thriller, Mystery', 'Korean', 2003, 'Park Chan-wook',
 'A man imprisoned for 15 years without explanation is suddenly released and seeks answers.'),
('City of God', 'Crime, Drama', 'Portuguese', 2002, 'Fernando Meirelles',
 'Two boys take different paths growing up in a violent Rio de Janeiro favela.'),
('Cinema Paradiso', 'Drama, Romance', 'Italian', 1988, 'Giuseppe Tornatore',
 'A filmmaker recalls his childhood friendship with a cinema projectionist.'),
('Seven Samurai', 'Action, Drama', 'Japanese', 1954, 'Akira Kurosawa',
 'A poor village hires seven masterless samurai to defend it from bandits.'),
('Your Name', 'Animation, Romance', 'Japanese', 2016, 'Makoto Shinkai',
 'Two strangers mysteriously swap bodies and try to find each other.'),
('Pan''s Labyrinth', 'Fantasy, Drama', 'Spanish', 2006, 'Guillermo del Toro',
 'In 1944 Spain, a girl escapes the brutality around her into a dark fairy-tale world.'),
('Train to Busan', 'Horror, Action', 'Korean', 2016, 'Yeon Sang-ho',
 'Passengers on a speeding train fight to survive a zombie outbreak.'),
('Life Is Beautiful', 'Comedy, Drama', 'Italian', 1997, 'Roberto Benigni',
 'A father uses humour and imagination to shield his son from the horrors of a camp.'),
('The Intouchables', 'Comedy, Drama', 'French', 2011, 'Olivier Nakache, Eric Toledano',
 'A wealthy quadriplegic hires an unlikely caregiver and they form a life-changing bond.'),
('Baahubali 2: The Conclusion', 'Action, Fantasy', 'Telugu', 2017, 'S. S. Rajamouli',
 'Shivudu learns why Kattappa killed Baahubali as the epic saga reaches its climax.'),
('Pushpa: The Rise', 'Action, Crime', 'Telugu', 2021, 'Sukumar',
 'A labourer rises through the ranks of a red sandalwood smuggling syndicate.'),
('Kantara', 'Action, Thriller', 'Kannada', 2022, 'Rishab Shetty',
 'A conflict between a forest community and authorities is bound up with local folklore.'),
('Jai Bhim', 'Drama, Crime', 'Tamil', 2021, 'T. J. Gnanavel',
 'A lawyer fights for justice for a tribal woman whose husband disappears in police custody.'),
('Soorarai Pottru', 'Drama', 'Tamil', 2020, 'Sudha Kongara',
 'A man from a small village dreams of launching a low-cost airline.'),
('Tumbbad', 'Horror, Fantasy', 'Hindi', 2018, 'Rahi Anil Barve',
 'A family''s obsession with a forgotten god''s hidden treasure leads to ruin.'),
('Gangs of Wasseypur', 'Crime, Drama', 'Hindi', 2012, 'Anurag Kashyap',
 'A decades-long feud between coal-mining families in Dhanbad.'),
('Andhadhun', 'Thriller, Comedy', 'Hindi', 2018, 'Sriram Raghavan',
 'A pianist who pretends to be blind becomes entangled in a murder.'),
('Sholay', 'Action, Adventure', 'Hindi', 1975, 'Ramesh Sippy',
 'Two petty criminals are hired to capture the dreaded dacoit Gabbar Singh.'),
('Zindagi Na Milegi Dobara', 'Comedy, Drama', 'Hindi', 2011, 'Zoya Akhtar',
 'Three friends on a bachelor trip across Spain face their fears and each other.'),
('Premam', 'Romance, Drama', 'Malayalam', 2015, 'Alphonse Puthren',
 'A man''s romantic journey through three stages of his life.'),
('Asuran', 'Action, Drama', 'Tamil', 2019, 'Vetrimaaran',
 'A farmer from a marginalised community does everything to protect his family from a powerful landlord.');

