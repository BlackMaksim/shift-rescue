# ShiftRescue

A Java and Spring Boot app that repairs event shift schedules by finding the fewest valid reassignments after a cancellation.

The current build serves the ShiftRescue home page. Java tests exercise the demo roster, complete assignment validation, and direct replacement checks. The browser workflow is planned for a later batch.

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
