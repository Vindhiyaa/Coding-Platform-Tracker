# Apply the Revision + Practice Planner repair

These steps are for an existing installation. They do not delete your saved problems or user account.

## 1. Back up your database

In MySQL Workbench, use **Server → Data Export** and export the `coding_platform_tracker` schema before making changes.

## 2. Update the schema

1. Open `database_update.sql` in MySQL Workbench.
2. Confirm the first statement is `USE coding_platform_tracker;`.
3. Execute the entire script (the lightning bolt with no partial query selection).
4. Check Action Output and resolve any SQL errors before continuing.
5. Optionally open and run `database_verify.sql`. It lists the expected tables and their important columns.

Do not drop/recreate the database and do not delete anything in MySQL's `Data` directory.

## 3. Configure the new source

1. Extract `CodingPlatformTracker-Feature-Complete-Repaired.zip` into a new folder.
2. Open the extracted `CodingPlatformTracker` folder in VS Code (the folder containing `pom.xml`).
3. Open `src/main/java/com/codingtracker/util/DBConnection.java`.
4. Configure your own new MySQL password locally, either in the `PASSWORD` constant or using `CPT_DB_PASSWORD`. The archive intentionally contains no real password. Do not send or commit the password.

## 4. Build a fresh WAR

1. Stop Tomcat.
2. In VS Code, choose **Terminal → New Terminal**.
3. Confirm the terminal is in the folder containing `pom.xml`.
4. Run `mvn clean package`.
5. Continue only after Maven says `BUILD SUCCESS` and creates `target/CodingPlatformTracker.war`.

## 5. Replace the old Tomcat deployment completely

1. Keep Tomcat stopped.
2. Open Tomcat's `webapps` directory.
3. Back up the old `CodingPlatformTracker.war` if desired.
4. Delete the old `CodingPlatformTracker` exploded application folder (this is Tomcat-generated web files, not your source code or MySQL database).
5. Copy the newly built `target/CodingPlatformTracker.war` into `webapps`, keeping the filename exactly `CodingPlatformTracker.war`.
6. Start Tomcat and wait for deployment.

Replacing the whole WAR and its old exploded folder is important. Editing a source file alone does not change classes already deployed by Tomcat.

## 6. Test these exact flows

- Problems: add one problem and confirm it appears in the list.
- Revision & Bookmarks: under “Schedule a problem,” select its title from the dropdown and click “Add to revision queue.” No ID should be typed or shown.
- Practice Planner: select a title under “Add a problem by title” and click “Add selected problem.” The new task should appear in the plan.
- Mark a normal Practice task complete; it should mark a pending problem solved.
- Mark a Revision task reviewed; it should save a revision session and schedule its next review instead of changing the problem's solved status.

If the page shows an in-app load warning, read `database_update.sql` / `database_verify.sql` first, then check the Tomcat logs for the underlying SQL error.

## Latest null-notice fix (2026-10-23)
The Planner and Revision servlets now handle a missing `notice` query parameter safely. Previously, `Set.of(...).contains(null)` caused a `NullPointerException` when opening `/planner` or `/revisions` directly. Rebuild the complete WAR from this project version and replace the full deployed application, rather than copying only individual `.java` files.

The source compilation was checked with Java 17 against Servlet API stubs. A full Maven build and live MySQL/Tomcat integration test still need to be run on the target machine.
