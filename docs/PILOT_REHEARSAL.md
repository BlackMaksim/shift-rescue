# Pilot rehearsal

Local rehearsal on November 18, 2026 with Java 21.0.9, PostgreSQL 17.12 and the packaged `pilot` profile. The run used four generated rosters with sequential blocks and simultaneous shifts.

## Run the checks

Start a pilot instance with a dedicated rehearsal database and a test coordinator. Follow the [pilot runbook](PILOT_RUNBOOK.md) for startup and health checks. Run the script from the repository root in PowerShell 7.

```powershell
$pilotCoordinator = Get-Credential -Message 'Rehearsal coordinator'
$pilotObserver = Get-Credential -Message 'Separate rehearsal account'
.\scripts\Invoke-PilotRehearsal.ps1 -BaseUrl http://127.0.0.1:8081 -Credential $pilotCoordinator -ObserverCredential $pilotObserver
```

The script checks health, signs in twice as the test coordinator, creates four events and times seven searches. It checks that a submission without a CSRF token returns HTTP 403, then verifies sign-out. A separate observer account checks that the coordinator’s event is absent from the list and that its roster, history and export return HTTP 404 after a repair has been saved. Omit `-ObserverCredential` for a single-account run.

The login check uses the supplied origin and verifies the signed-in session cookie. The cookie must be `HttpOnly` and `SameSite=Lax`. When the base URL uses HTTPS, the cookie must also be `Secure`. Run with the actual private HTTPS URL and a trusted certificate when testing that host. Each invocation creates four uniquely named events in the dedicated rehearsal database and prints a request ID per search for the operator’s logs.

## What passed

- `.\mvnw.cmd -o -B -ntp verify` ran 57 tests with PostgreSQL integration enabled and built the JAR. All 57 passed.
- A stale direct-replacement slot returned HTTP 400. The response kept the valid cancellation and locked slot selected.
- Applying a verified one-cancellation repair advanced the 18-shift event to version 2. A proposal from a second session based on version 1 and a replay of the successful confirmation both returned HTTP 409. The official CSV had 18 version-2 rows and the expected new Help desk assignment.
- At 1366 × 768, pressing Space selected another cancellation and Enter submitted the search. The earlier confirmed cancellation was checked and disabled. The preview showed a verified three-change minimum and the comparison table.
- At an emulated 390 × 844 viewport, selecting two cancellations on the 54-shift event produced a verified six-change minimum. The comparison showed the saved, current and proposed assignments. Horizontal scrolling was contained inside the table.

## Search measurements

| Scenario | Shifts | Volunteers | Outcome | HTTP POST (ms) |
| --- | ---: | ---: | --- | ---: |
| No eligible replacement | 18 | 19 | Infeasible | 63.4 |
| One cancellation | 18 | 19 | Optimal, 3 changes | 52.8 |
| Second session preview before approval | 18 | 19 | Optimal, 3 changes | 53.5 |
| Two cancellations | 54 | 55 | Optimal, 6 changes | 123.6 |
| Two cancellations on the larger roster | 96 | 97 | Optimal, 6 changes | 188.3 |
| One cancellation with Registration locked | 96 | 97 | Infeasible | 163.1 |
| Three cancellations on simultaneous shifts | 48 | 52 | Verified repair, minimum unproven | 371.2 |

These are elapsed local HTTP POST times from the final sequential run. They include reading the saved event and rendering and receiving the result. Time spent importing, approving or reviewing an incident is outside these figures. In each of two successful runs, one of seven requests reached the search limit before proving optimality. That request used 48 simultaneous shifts and 52 volunteers eligible for every shift. The logs recorded 250 ms of search and the page marked the verified repair as unproven.

## Check before tagging v1

The [coordinator session kit](pilot/COORDINATOR_SESSION.md) gives the facilitator five tasks, an answer key, a shared CSV fixture and a record for paired timings. A local HTTP dry run confirmed all five expected outcomes against the packaged pilot app and an isolated PostgreSQL database.

1. Agree with a coordinator on a deidentified sample, its format and the cases to rehearse. Repeat the comparison on a physical phone and with a desktop keyboard.
2. On the authorized private HTTPS host, verify login, owner access, secure cookies, export and restoring a backup. Give the coordinator the latest versioned CSV and agree on the fallback procedure.
3. Record which of five scenarios the coordinator can finish unaided, and time the same incidents in ShiftRescue and in the spreadsheet. Measure click-to-result latency and how often the search runs out of time on representative rosters.
4. Run the private pilot, record any manual fixes or fallback to the spreadsheet, resolve issues that affect confirmed assignments or access, and repeat the release checks before tagging v1. [Product roadmap](PRODUCT_ROADMAP.md#8-етап-5-виміряти-пілот-і-випустити-v1)
