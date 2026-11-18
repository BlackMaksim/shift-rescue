# ShiftRescue

When a volunteer cancels just before an event, filling the vacant slot can require moving people from other roles. ShiftRescue finds a valid roster with the fewest changes it can prove under the search limits. The Student Maker Fair demo starts with six slots and eight volunteers.

## 90–120 second demo

1. Open the roster and point out the six covered slots. Alex is assigned to Help desk from 10:00 to 11:00.
2. Select **Alex** under **Who cancelled?** and choose **Update scenario**. Help desk becomes **Uncovered** and coverage drops to five out of six.
3. Under **Try a direct replacement**, choose **Dev** for Help desk. Dev is missing the support skill. Try **Bea** to see why her Registration assignment overlaps with Help desk.
4. Choose **Find repair**. The verified minimum is three changes. Bea moves to Help desk, Chen moves to Registration, and Dev covers AV. The original and proposed assignments are shown side by side.
5. Tick **Registration** and choose **Find repair** again. The search proves there is no valid repair with that lock, because Bea must stay on Registration.
6. Choose **Reset demo** to restore all six original assignments. If time permits, cancel Farah, try Hana for Floor support, and find the one-change repair.

## Run locally

Use a Java 21 JDK. The Maven Wrapper downloads the pinned Maven distribution and build dependencies on the first run. After those downloads, builds and the demo can run offline.

On Windows PowerShell, if Java 21 is missing from PATH, point the current terminal to your installed JDK. The following uses the local Temurin installation.

```powershell
$shiftRescueJdk = Join-Path $env:USERPROFILE '.jdks\temurin-21.0.9'
$env:JAVA_HOME = $shiftRescueJdk
$env:Path = (Join-Path $shiftRescueJdk 'bin') + ';' + $env:Path
java -version
```

From the repository root, build and run the packaged app. Once the dependencies are cached, the build can be repeated with `-o`.

```powershell
.\mvnw.cmd verify
java -jar target/shift-rescue-0.1.0.jar
```

On macOS or Linux with Java 21 on PATH, use the Unix wrapper.

```sh
./mvnw verify
java -jar target/shift-rescue-0.1.0.jar
```

Open [ShiftRescue](http://127.0.0.1:8080/). Stop the app with Ctrl+C in the terminal that started it. If port 8080 is in use, pass `--server.port=8081` after the JAR filename and open [port 8081](http://127.0.0.1:8081/).

### Maven Central certificate error on Windows

If Maven reports `PKIX path building failed` in a Windows environment whose trusted issuer is already in Windows Root, use that trust store for the current terminal and retry the build. Certificate verification remains enabled.

```powershell
$env:MAVEN_OPTS = ($env:MAVEN_OPTS + ' -Djavax.net.ssl.trustStore=NONE -Djavax.net.ssl.trustStoreType=Windows-ROOT').Trim()
.\mvnw.cmd -U verify
```

## Search and verification

The solver filters candidates by skills, availability, cancellation and locks. It then explores assignments depth first, taking the slot with the fewest viable candidates first. It tries the original volunteer first where possible to find a low-cost proposal early. Because each changed slot adds one to the cost relative to the original roster, a branch whose cost already matches the best proposal can be skipped.

The default search budget is 50,000 nodes and 250 ms. A completed search can prove the minimum or establish that no valid repair exists. A search that reaches a limit may return a verified proposal whose minimum remains unproven, or report that it stopped before finding a valid proposal. Every candidate the coordinator sees passes a separate validation of coverage, eligibility, locks and overlaps. The validator recomputes the change count from the original roster to catch assignment or counting bugs in the solver.

The app runs on loopback. The repair screen uses a fixed demo roster. Select any number of cancellations and run one search across the whole roster. Forms and results work with server-rendered HTML.

## Check a CSV roster

Open **Import a roster**, enter an event name and time zone, and choose the three CSV files. **Check files** validates the roster and renders a preview with assignment counts. In demo mode, choose **Try this roster** to run the repair tools on the uploaded data for up to 15 minutes in the same browser. **Reset scenario** clears the selected cancellations and locks for that roster. The PostgreSQL profile offers **Save event** for versioned rosters, confirmation and export.

Download the example files from the import page and use America/Chicago. Each file must be UTF-8 and at most 128 KiB. Keep the column order shown in the examples. Use stable IDs in place of row numbers and separate multiple skills with a pipe character.

| File | Columns |
| --- | --- |
| [volunteers.csv](src/main/resources/static/import-examples/volunteers.csv) | volunteer_id, display_name, skills |
| [shifts.csv](src/main/resources/static/import-examples/shifts.csv) | shift_id, role, start_at, end_at, required_skills, assigned_volunteer_id |
| [availability.csv](src/main/resources/static/import-examples/availability.csv) | volunteer_id, shift_id |

The preview accepts at most 100 volunteers and 100 shifts for one local date and one UTC offset. Enter each timestamp to the minute with an offset, for example 2026-11-18T10:00-06:00. The offset must match the event time zone at that timestamp. List each permitted volunteer–shift pair in availability.csv, including the original assignees. Each shift starts with one eligible assignee. An error identifies the file, CSV record and field where applicable.

## Save events locally with PostgreSQL

Start a local PostgreSQL instance and create a dedicated database with a role that can create tables in its schema. The application runs Flyway migrations on startup. Use this unauthenticated profile for local development. The pilot profile adds sign-in and event ownership.

In PowerShell, set the connection in the same terminal. The database and role names below are examples. Use the credentials for your local database.

```powershell
$env:SHIFTRESCUE_DB_URL = 'jdbc:postgresql://127.0.0.1:5432/shiftrescue'
$env:SHIFTRESCUE_DB_USER = 'shiftrescue'
$env:SHIFTRESCUE_DB_PASSWORD = (Get-Credential -UserName $env:SHIFTRESCUE_DB_USER -Message 'Local PostgreSQL').GetNetworkCredential().Password
java -jar target/shift-rescue-0.1.0.jar --spring.profiles.active=postgres --server.port=8081
```

Open [local import on port 8081](http://127.0.0.1:8081/import). Check the files and review the assignments, then choose **Save event** within 15 minutes in the same browser session. The validated roster is saved as a new version-1 event. Open **Saved events** to return to it after restarting the app. Its repair screen previews proposals against that event's saved assignments.

### Apply a reviewed repair

1. Open a saved event, select cancellations and choose **Find repair**. Review the saved and proposed assignments and the search status.
2. Choose **Apply repair** within 15 minutes in the browser session that generated the proposal. When a valid proposal is available, this saves its assignments and cancellations together. Previously confirmed cancellations remain selected for future searches.
3. Use **Change history** to see the revision, time, cancellation and assignment changes. In the local postgres profile the actor is shown as Local session. **Download current roster CSV** exports the official saved assignments and their version.
4. If the roster changed after the proposal was generated, the page asks you to run the search again. Repeat submissions leave the saved revision intact.

The default profile supports the demo and request-scoped CSV preview without a database. To run integration tests against PostgreSQL, point the same variables at a **disposable test database**, set SHIFTRESCUE_DB_TEST to 1, and run Maven verify. Those tests create synthetic events and exercise rollback.

## Run the private pilot profile

Configure the same PostgreSQL connection as above. Set at least one named account in the launch environment. Index additional accounts from zero upward. Use stable lowercase usernames and a password of at least 12 characters that fits in 72 UTF-8 bytes. Accounts work on separate sets of events.

```powershell
$env:SHIFTRESCUE_PILOT_ACCOUNTS_0_USERNAME = 'coordinator'
$env:SHIFTRESCUE_PILOT_ACCOUNTS_0_PASSWORD = (Get-Credential -UserName 'coordinator' -Message 'Pilot account').GetNetworkCredential().Password
java -jar target/shift-rescue-0.1.0.jar --spring.profiles.active=pilot --server.port=8081
```

Open the [pilot sign-in](http://127.0.0.1:8081/login). Each event and its history, export and repair actions are scoped to the account that imported it. Old unowned events remain available in the local postgres profile. Search allows up to ten requests per account in a rolling 30-second window. GET /health returns HTTP 204 while the database is reachable. Read the [pilot runbook](docs/PILOT_RUNBOOK.md) for the HTTPS launch and recovery rehearsal.

## Code map

| Area | Entry point |
| --- | --- |
| Saved events and initial schema | [EventRosterStore](src/main/java/com/shiftrescue/event/EventRosterStore.java) and [Flyway migration](src/main/resources/db/migration/V1__create_event_rosters.sql) |
| CSV upload and validation | [RosterImportController](src/main/java/com/shiftrescue/web/RosterImportController.java) and [RosterCsvImport](src/main/java/com/shiftrescue/rosterimport/RosterCsvImport.java) |
| Sample event and assignments | [DemoRosterFactory](src/main/java/com/shiftrescue/demo/DemoRosterFactory.java) |
| Requests and form validation | [HomeController](src/main/java/com/shiftrescue/web/HomeController.java) and [ScenarioForm](src/main/java/com/shiftrescue/web/ScenarioForm.java) |
| Current roster and cancellation | [Scenario](src/main/java/com/shiftrescue/domain/Scenario.java) |
| Search and results | [RepairSolver](src/main/java/com/shiftrescue/repair/RepairSolver.java), [RepairService](src/main/java/com/shiftrescue/repair/RepairService.java) and [RepairResult](src/main/java/com/shiftrescue/repair/RepairResult.java) |
| Independent checks | [AssignmentValidator](src/main/java/com/shiftrescue/domain/AssignmentValidator.java) |
| Browser view | [index.html](src/main/resources/templates/index.html) and [shift-rescue.css](src/main/resources/static/shift-rescue.css) |
| Tests | [Domain, solver and web tests](src/test/java/com/shiftrescue) |

## Для Максима

Маршрут `POST /scenario` збирає сценарій із форми, запускає пошук, перевіряє пропозицію й передає результат у шаблон. Почни з трьох місць у коді.

1. `HomeController.scenario()` показує, як поля форми перетворюються на сценарій і як обирається дія.
2. `RepairSolver.explore()` показує вибір наступного слоту, перебір волонтерів і відсікання дорожчих гілок.
3. `AssignmentValidator.validateComplete()` показує перевірки, які `RepairService` виконує перед відображенням пропозиції.

## Multiple cancellations

Select Alex and Farah to uncover Help desk and Floor support. A verified repair changes four assignments. Select Alex and Bea to see that Help desk has no eligible replacement.

See the [implementation plan](docs/IMPLEMENTATION_PLAN.md) and [progress checkpoint](docs/PROGRESS.md).
