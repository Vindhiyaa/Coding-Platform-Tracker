CREATE DATABASE IF NOT EXISTS coding_platform_tracker
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE coding_platform_tracker;

CREATE TABLE IF NOT EXISTS users (
    id INT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(190) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS problems (
    id INT PRIMARY KEY AUTO_INCREMENT,
    user_id INT NOT NULL,
    title VARCHAR(255) NOT NULL,
    platform VARCHAR(50) NOT NULL,
    difficulty ENUM('Easy','Medium','Hard') NOT NULL,
    topic VARCHAR(100),
    status ENUM('Solved','Pending') NOT NULL DEFAULT 'Pending',
    problem_url VARCHAR(1000),
    notes TEXT,
    solved_date DATE NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_problems_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS bookmarks (
    id INT PRIMARY KEY AUTO_INCREMENT,
    user_id INT NOT NULL,
    problem_id INT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_bookmarks_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE,
    CONSTRAINT fk_bookmarks_problem
        FOREIGN KEY (problem_id) REFERENCES problems(id)
        ON DELETE CASCADE,
    CONSTRAINT uq_bookmark UNIQUE (user_id, problem_id)
);

-- Additional tables required by Practice Planner and Revision & Bookmarks.
CREATE TABLE IF NOT EXISTS practice_goals (
 id INT PRIMARY KEY AUTO_INCREMENT, user_id INT NOT NULL, period_type ENUM('Daily','Weekly') NOT NULL,
 target_problems INT NOT NULL DEFAULT 3, available_minutes INT NOT NULL DEFAULT 60, weak_topics VARCHAR(500),
 goal_date DATE NOT NULL, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 UNIQUE KEY uq_goal_user_period_date(user_id,period_type,goal_date),
 CONSTRAINT fk_goal_user FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE);

CREATE TABLE IF NOT EXISTS revisions (
 id INT PRIMARY KEY AUTO_INCREMENT, user_id INT NOT NULL, problem_id INT NOT NULL,
 solution_notes TEXT, next_revision DATE, last_revised DATE, revision_count INT NOT NULL DEFAULT 0,
 status ENUM('Pending','Completed') NOT NULL DEFAULT 'Pending', created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 UNIQUE KEY uq_revision_user_problem(user_id,problem_id),
 CONSTRAINT fk_revision_user FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE,
 CONSTRAINT fk_revision_problem FOREIGN KEY(problem_id) REFERENCES problems(id) ON DELETE CASCADE);

CREATE TABLE IF NOT EXISTS revision_history (
 id INT PRIMARY KEY AUTO_INCREMENT, revision_id INT NOT NULL, revised_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 notes TEXT, CONSTRAINT fk_history_revision FOREIGN KEY(revision_id) REFERENCES revisions(id) ON DELETE CASCADE);


-- Saved items for each user's daily or weekly practice plan.
CREATE TABLE IF NOT EXISTS practice_plan_items (
 id INT PRIMARY KEY AUTO_INCREMENT,
 user_id INT NOT NULL,
 period_type ENUM('Daily','Weekly') NOT NULL,
 plan_date DATE NOT NULL,
 problem_id INT NOT NULL,
 position_no INT NOT NULL DEFAULT 1,
 item_status ENUM('Planned','Completed') NOT NULL DEFAULT 'Planned',
 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 UNIQUE KEY uq_plan_problem (user_id,period_type,plan_date,problem_id),
 KEY idx_plan_day (user_id,period_type,plan_date),
 CONSTRAINT fk_plan_item_user FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE,
 CONSTRAINT fk_plan_item_problem FOREIGN KEY(problem_id) REFERENCES problems(id) ON DELETE CASCADE
);


-- Advanced learning features: bookmark notes/collections, attempts, focus sessions,
-- revision recall history, and metadata for planner tasks.
CREATE TABLE IF NOT EXISTS bookmark_details (
    user_id INT NOT NULL,
    problem_id INT NOT NULL,
    collection_name VARCHAR(100) NOT NULL DEFAULT 'Unsorted',
    priority ENUM('Low','Normal','High') NOT NULL DEFAULT 'Normal',
    key_insight TEXT,
    algorithm_pattern VARCHAR(150),
    time_complexity VARCHAR(80),
    space_complexity VARCHAR(80),
    mistake_notes TEXT,
    hint_notes TEXT,
    learning_notes TEXT,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, problem_id),
    CONSTRAINT fk_bookmark_details_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_bookmark_details_problem FOREIGN KEY (problem_id) REFERENCES problems(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS problem_attempts (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id INT NOT NULL,
    problem_id INT NOT NULL,
    attempt_result ENUM('Failed','Solved','HintUsed','ViewedSolution','Practiced') NOT NULL,
    time_spent_minutes SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    approach_notes TEXT,
    mistake_notes TEXT,
    attempted_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    KEY idx_attempt_user_problem_date (user_id, problem_id, attempted_at),
    KEY idx_attempt_user_result (user_id, attempt_result),
    CONSTRAINT fk_attempt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_attempt_problem FOREIGN KEY (problem_id) REFERENCES problems(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS revision_sessions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id INT NOT NULL,
    revision_id INT NOT NULL,
    review_mode ENUM('Recall','Re-solve','Complexity review','Similar problem') NOT NULL DEFAULT 'Recall',
    recall_rating ENUM('Again','Hard','Good','Easy') NOT NULL DEFAULT 'Good',
    success BOOLEAN NOT NULL DEFAULT FALSE,
    minutes_spent SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    notes TEXT,
    reviewed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    KEY idx_revision_session_user_date (user_id, reviewed_at),
    CONSTRAINT fk_revision_session_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_revision_session_revision FOREIGN KEY (revision_id) REFERENCES revisions(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS coding_sessions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id INT NOT NULL,
    problem_id INT NULL,
    duration_minutes SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    focus_method ENUM('Pomodoro','Deep work','Quick practice') NOT NULL DEFAULT 'Pomodoro',
    outcome ENUM('None','Solved','Failed','HintUsed','ViewedSolution') NOT NULL DEFAULT 'None',
    reflection TEXT,
    started_at DATETIME NULL,
    completed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    KEY idx_coding_session_user_date (user_id, completed_at),
    CONSTRAINT fk_coding_session_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_coding_session_problem FOREIGN KEY (problem_id) REFERENCES problems(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS planner_preferences (
    user_id INT NOT NULL,
    period_type ENUM('Daily','Weekly') NOT NULL,
    goal_date DATE NOT NULL,
    difficulty_focus ENUM('Any','Mixed','Easy','Medium','Hard') NOT NULL DEFAULT 'Mixed',
    include_revisions BOOLEAN NOT NULL DEFAULT TRUE,
    include_bookmarks BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, period_type, goal_date),
    CONSTRAINT fk_planner_preferences_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS practice_plan_item_meta (
    item_id INT PRIMARY KEY,
    task_type ENUM('Practice','Revision','Bookmark','WeakArea') NOT NULL DEFAULT 'Practice',
    rationale VARCHAR(255) NOT NULL DEFAULT 'Selected from your pending problems',
    estimated_minutes SMALLINT UNSIGNED NOT NULL DEFAULT 20,
    task_date DATE NOT NULL,
    rescheduled_from DATE NULL,
    priority_score INT NOT NULL DEFAULT 0,
    CONSTRAINT fk_plan_meta_item FOREIGN KEY (item_id) REFERENCES practice_plan_items(id) ON DELETE CASCADE
);
