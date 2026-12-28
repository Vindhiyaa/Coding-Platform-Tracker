# Coding Platform Tracker (CodeFlow)

Java 17 web application built with Maven, Jakarta Servlets/JSP, MySQL, and Apache Tomcat 10.1.

## Revision, Bookmarks, and Practice Planner

- Revision center uses a problem-title dropdown; the application passes the hidden database key automatically.
- Spaced revision intervals, review modes, notes, and review history.
- Bookmark collections, priorities, patterns, complexity notes, mistakes, hints, and personal insights.
- Practice Planner supports daily/weekly goals, topic and difficulty preferences, auto recommendations, manual title-based problem selection, replacement, completion, rescheduling, calendar distribution, focus timer, session reflection, and local rule-based coach insights.
- A shared activity history feeds weak-area and revision recommendations.

The coach is rule-based and local. No third-party AI provider is configured in this project.

## Requirements

- JDK 17 or newer
- Maven 3.8 or newer
- MySQL 8.x
- Apache Tomcat 10.1

## Existing installation: safe database update

1. In MySQL Workbench, back up `coding_platform_tracker` first (`Server > Data Export`).
2. Open `database_update.sql` from this project folder and execute the entire script against the `coding_platform_tracker` schema. It only uses additive `CREATE TABLE IF NOT EXISTS` statements and does not drop user/problem data.
3. Optional: run `database_verify.sql`. It lists the tables/columns expected by Revision and Practice Planner.
4. Do not run `database.sql` over an existing database as a repair technique. Use it only for a new installation.

## Configure your database password

Open `src/main/java/com/codingtracker/util/DBConnection.java` and either set the `PASSWORD` fallback locally to your own MySQL password, or define `CPT_DB_PASSWORD` in the environment inherited by Tomcat. The ZIP intentionally does not contain a real password. Do not share passwords or commit them to a public repository.

## Build and deploy

1. Open the `CodingPlatformTracker` folder (the one containing `pom.xml`) in VS Code.
2. Stop Tomcat.
3. In VS Code Terminal, run:

   ```bash
   mvn clean package
   ```

4. Confirm Maven reports `BUILD SUCCESS` and the file `target/CodingPlatformTracker.war` exists.
5. In Tomcat's `webapps` folder, remove the old generated `CodingPlatformTracker` application folder while Tomcat is stopped. Replace the old WAR with the newly built `target/CodingPlatformTracker.war`.
6. Start Tomcat and open `http://localhost:8080/CodingPlatformTracker/`.
7. If any page still shows a load warning, check the Tomcat console/logs. The updated planner/revision servlets log the underlying exception there while showing a friendlier page message.

## Main paths

- `src/main/java/com/codingtracker/dao/PlannerDAO.java`
- `src/main/java/com/codingtracker/dao/RevisionDAO.java`
- `src/main/java/com/codingtracker/servlet/PlannerServlet.java`
- `src/main/java/com/codingtracker/servlet/RevisionServlet.java`
- `src/main/webapp/planner.jsp`
- `src/main/webapp/revisions.jsp`
- `database_update.sql`
- `database_verify.sql`
