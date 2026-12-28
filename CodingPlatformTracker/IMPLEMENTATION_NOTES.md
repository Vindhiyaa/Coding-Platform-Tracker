# CodeFlow Planner / Revision / Bookmark Feature Update

## Implemented in this revision

### Revision center
- Spaced revision intervals adapt to user recall: `Again` schedules 1 day, `Hard` uses a shortened interval, `Good` grows through 3/7/14/30 days, and `Easy` advances more quickly through the longer intervals.
- Review modes include recall without notes, re-solving, algorithm/complexity review, and trying a similar problem.
- Review sessions store mode, recall rating, success, duration, and reflection notes.
- Revision cards show the latest recorded attempt and blocker, topic-aware recall cues, due dates, review counts, and saved solution notes.
- The due revision queue serves as the forgotten-problems queue. Due dates, review count, and recent failure/hint/solution-view history influence recommendations.

### Bookmark library
- One-click bookmarks remain available from the Problems page; manual problem entry also remains available.
- Bookmark records support custom collection names, priority, key insight, algorithm/pattern, time and space complexity, mistake notes, hint notes, and personal learning notes.
- The library supports search and filtering by platform, difficulty, status, collection, revision due/not scheduled, and bookmark age (last 7 days, last 30 days, older).
- Quick actions open the original problem, schedule a revision, discover related tracked problems, add it to the planner, or remove the bookmark.
- Related-problem discovery matches the user's tracked problems by topic and difficulty. It does not scrape or automatically import a coding platform.

### Practice Planner
- Daily and weekly plans are stored, and existing choices/completion states are preserved during refresh.
- Goal settings include task target, available minutes, focus topics, difficulty focus, and whether due revisions/bookmarks should be prioritized.
- Candidate ranking uses topic matching, due revisions, logged failures/hints/solution views, bookmark status, and difficulty preference. Each planned item shows its task type, estimated time, and a rationale.
- Unfinished daily work is carried forward (when eligible) and the Reschedule Unfinished action moves open plan items to upcoming dates.
- The planner supports replacements, completion, and a weekly schedule view. Completing pending practice marks the problem solved; completing a due revision records the review and moves its next date forward.
- Focus mode includes a stopwatch, focus-method selection, optional problem association, session outcome, duration, and reflection. Sessions and attempt signals are stored in MySQL.
- Progress summaries include planned/completed tasks, focus minutes/sessions, revision sessions, topic coverage, attempts, failures, hint use, and solution views.

### Smart Coach
- Local coach cues and suggestions are generated from saved topics, statuses, due revisions, recorded attempts, and focus sessions. Topic-aware review cues are included without calling an external AI API.
- This build intentionally does not claim to connect to a third-party LLM. External AI-generated hints/summaries would require choosing and configuring an AI provider/API key.

## Database setup / migration

For an existing database:
1. Back up `coding_platform_tracker` first in MySQL Workbench (`Server > Data Export`).
2. Open `database_update.sql` and execute the whole script. The script uses additive `CREATE TABLE IF NOT EXISTS` statements and does not drop user/problem/bookmark data.
3. Visit the Practice Planner once. It backfills metadata for existing saved plan items.

For a brand-new installation, execute `database.sql`.

New tables: `bookmark_details`, `problem_attempts`, `revision_sessions`, `coding_sessions`, `planner_preferences`, and `practice_plan_item_meta`.

## Build and deployment

Requirements: JDK 17+, Maven 3.8+, MySQL 8+, and Apache Tomcat 10.1+.

1. Configure the MySQL credentials in `DBConnection.java` or set `CPT_DB_USER` and `CPT_DB_PASSWORD` in the environment Tomcat inherits. This source archive intentionally uses `CHANGE_ME` instead of containing a real password.
2. From the folder containing `pom.xml`, run `mvn clean package`.
3. Copy `target/CodingPlatformTracker.war` to Tomcat 10.1 `webapps` and start Tomcat.
4. Open `http://localhost:8080/CodingPlatformTracker/`.

## Verification status

The model, DAO, and utility Java sources were compiled locally with `javac --release 17` after this update. A full Maven WAR build and live JSP/MySQL/Tomcat integration test could not be performed in this environment because Maven and a running MySQL/Tomcat server are unavailable here. Test the migration on a backup first and complete a local Maven build before replacing your working deployment.
