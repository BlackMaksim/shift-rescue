# ShiftRescue

A Java and Spring Boot app that repairs event shift schedules by finding the fewest valid reassignments after a cancellation.

Open the Student Maker Fair roster, select Alex and choose **Update scenario**. Try Dev at Help desk to see the missing skill. Choose **Find repair** to preview three changed assignments. Lock Registration and run the search again to see the infeasible result. **Reset demo** restores the original six covered slots.

## Finding a minimum repair

The Java repair service accepts a roster, cancellation and locks. It filters candidates by skills, slot availability, cancellation and locks, then explores complete assignments depth first. At each step it picks the slot with the fewest legal candidates, breaking ties by slot ID. It tries the original volunteer first and uses volunteer ID order for the others.

Each reassignment adds one to the number of changes from the original roster. That count can only increase, so a branch that already costs as much as the best solution can be skipped. Finishing all remaining branches proves optimality or infeasibility. Zero changes also proves optimality. An empty candidate list before search, or a locked slot whose original assignee cancelled, proves infeasibility directly.

The default limits are 50,000 admitted nodes and 250 ms of monotonic elapsed time. If work is cut short, a complete candidate yields FEASIBLE_UNPROVEN and an interrupted search without a candidate yields UNFINISHED. Before returning any proposal, the service checks the complete assignment and recomputes its change count against the original roster.

## Run locally

Use a Java 21 JDK. The Maven Wrapper downloads the pinned Maven distribution and build dependencies on the first run.

On Windows PowerShell, if Java 21 is missing from PATH, point the current terminal to your installed JDK. The following uses the local Temurin installation.

```powershell
$shiftRescueJdk = Join-Path $env:USERPROFILE '.jdks\temurin-21.0.9'
$env:JAVA_HOME = $shiftRescueJdk
$env:Path = (Join-Path $shiftRescueJdk 'bin') + ';' + $env:Path
java -version
```

Run these commands from the repository root.

```powershell
.\mvnw.cmd test
.\mvnw.cmd verify
java -jar target/shift-rescue-0.1.0.jar
```

On macOS or Linux with Java 21 on PATH, use the Unix wrapper.

```sh
./mvnw test
./mvnw verify
java -jar target/shift-rescue-0.1.0.jar
```

Open [ShiftRescue](http://127.0.0.1:8080/). Stop the app with Ctrl+C in the terminal that started it. If port 8080 is in use, pass `--server.port=8081` after the jar filename and open [port 8081](http://127.0.0.1:8081/).

### Maven Central certificate error on Windows

If Maven reports `PKIX path building failed` in a Windows environment whose trusted issuer is already in Windows Root, use that trust store for the current terminal and retry the build. Certificate verification remains enabled.

```powershell
$env:MAVEN_OPTS = ($env:MAVEN_OPTS + ' -Djavax.net.ssl.trustStore=NONE -Djavax.net.ssl.trustStoreType=Windows-ROOT').Trim()
.\mvnw.cmd -U verify
```

See the [implementation plan](docs/IMPLEMENTATION_PLAN.md) and [progress checkpoint](docs/PROGRESS.md).
