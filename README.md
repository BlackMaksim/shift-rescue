# ShiftRescue

When a volunteer cancels just before an event, filling the vacant slot can require moving people from other roles. ShiftRescue finds a valid roster with the fewest changes it can prove under the search limits. The Student Maker Fair demo starts with six slots and eight volunteers.

## 90–120 second demo

1. Open the roster and point out the six covered slots. Alex is assigned to Help desk from 10:00 to 11:00.
2. Select **Alex** under **Volunteer who cancelled** and choose **Update scenario**. Help desk becomes **Uncovered** and coverage drops to five out of six.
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

The app runs on loopback with a fixed demo roster and one cancellation per scenario. Forms and results work with server-rendered HTML.

## Code map

| Area | Entry point |
| --- | --- |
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

## Follow-up idea

Support multiple cancellations by replacing the optional volunteer ID in `Scenario` with a validated set of IDs and adding one checkbox per volunteer. Search and validation already go through `isCancelled(id)`, which would check membership in that set. Run one search across all open slots so candidates shared by overlapping slots are assigned consistently. The fixture gives two useful acceptance cases. Alex and Farah together should require four changes, while Alex and Bea together should leave Help desk without an eligible candidate.

See the [implementation plan](docs/IMPLEMENTATION_PLAN.md) and [progress checkpoint](docs/PROGRESS.md).
