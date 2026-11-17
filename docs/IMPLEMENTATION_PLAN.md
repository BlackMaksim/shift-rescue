# ShiftRescue — implementation specification and agent runbook

Version 1.0 · Local portfolio MVP · Intended repository: BlackMaksim/shift-rescue

This is the implementation contract. It is written for the agent that will build the app and for Maksym, who should be able to run the app, test it, and explain the Java code. Read the whole file before editing. Section 10 is the execution order. Section 11 defines how to resume. The accompanying kickoff message controls how much work is authorized per run.

## 1. Product and definition of done

An event coordinator has a valid volunteer roster. A volunteer cancels shortly before the event, leaving a slot uncovered. The coordinator can test a direct substitute, ask ShiftRescue for a complete repair with minimum disruption, and see why the proposed assignments pass the scheduling rules. A single vacancy can require a chain of moves. The app must visibly distinguish a proved result from a search cut short.

Build a local English-language web application for a coordinator using an included, fictional one-day roster of six slots and eight volunteers. No general roster editor, account system, persistence, shift creation, calendars, notifications, hosted services, LLM calls, paid APIs, fairness scoring, or production staffing claims are part of this MVP. Use fixtures, including additional test fixtures, to make the engine reusable without broadening the product surface. A preview is a recommendation, never an irreversible action. Existing assignments and fixtures remain intact throughout the demo.

The final workflow must run from a fresh checkout on Java 21 with the documented setup and no app secrets. The coordinator starts at the original roster, cancels Alex, tries Dev and sees the missing help-desk skill, gets the verified three-change repair, locks Registration and sees a proved infeasibility result, and resets to the original roster. The application can be used without browser JavaScript. Explain the search, proof boundary, and result checks in the README. A candidate appearing, a page rendering, and a proven optimum are three distinct claims.

## 2. Agent behavior and operating constraints

1. Run the preflight in §10 before any edits. Work only in the ShiftRescue checkout. This plan was prepared from a separate EdgeSentinel workspace. Verify actual repository root and origin; the expected path on Maksym's machine is C:/Users/chorn/OneDrive/Desktop/MadHacks/shift-rescue, and expected origin is https://github.com/BlackMaksim/shift-rescue.git or its SSH equivalent. If the folder has moved, the correct origin and user-selected workspace are controlling. The original baseline was main at d9689a2 with README.md and a Java .gitignore. A later checked-out commit is normal.
2. Respect the user-selected workspace and permission profile. Keep local development in the checkout plus standard tool caches to the extent allowed. Scope dependency downloads to the specific build command or artifact needed; follow the permission tool flow if required. Never print secrets, read unrelated credentials, weaken controls, or broaden filesystem access to work around a denial. No paid calls, deploys, GitHub writes, push, PR, or merge unless Maksym separately asks. Preserve unrelated files and user edits; no destructive reset, clean, or history rewriting.
3. Work in order. Finish the current step, verify the evidence, then proceed to the next authorized step. Use one implementation session and one branch. Keep work in small coherent increments; favor local commits at batch boundaries when the current session allows them and they contain only this work. If Git metadata is protected, leave changes in the checkout, record the limitation, and proceed with local tests. Never do a second clone just to escape permission boundaries.
4. Use the kickoff's batch size. Within a batch, proceed without asking about class names, CSS colors, supported patch versions, test tools already available, or other reversible details. If a genuine blocker affects only one part, do independent work, save a checkpoint, then ask one concise question or report one concrete approval. If the user says "continue", resume from the saved checkpoint using the same batch size unless they adjust it. Do not pretend a new batch will start on its own when a turn has ended.
5. Before declaring a test passed, run it and record what command ran and what happened. Do not silently replace a failed integration test with a unit test, or imply browser behavior was verified by a controller test. A network or sandbox failure is a different outcome from a code failure. Prefer one meaningful verification per change; repeat broader checks when behavior changes or when preparing the final handoff.
6. Treat decisions as follows. Acceptance criteria, scheduling semantics, result truthfulness, sandbox scope, and delivery restrictions are fixed. Class and template naming, version patches, exact layout, and implementation details are flexible. If reality conflicts with a flexible choice, choose the smallest compatible correction and log the old assumption, evidence, decision, and test in PROGRESS.md. If a real contradiction affects a fixed rule, preserve evidence and settle the ambiguity with Maksym while completing independent work. Do not quietly weaken a test or change the demo data to make a broken algorithm pass.
7. Use concise progress notes in Ukrainian at useful milestones. Group routine updates and permission needs. Use a few lines for each handoff: completed steps, checks, any decision/blocker, and one exact continuation instruction. Time estimates are guidance for choosing a checkpoint, never a reminder schedule or a resource cap. No background polling, recurring job, or automation is needed.
8. Keep the spec discoverable. The kickoff asks that this file become docs/IMPLEMENTATION_PLAN.md within the checkout. Read any existing AGENTS.md before following repo conventions. Add or amend a short root AGENTS.md only if needed for durable repo guidance: Java 21 and wrapper, link to the spec and progress, test command, and preservation rules. Avoid duplicating the whole spec. Write human-facing English product text and README, with a short Ukrainian learning note for Maksym at handoff.

## 3. Day-one stack and repository layout

- Java 21, a supported stable Spring Boot release compatible with Java 21, Spring MVC, Thymeleaf, Maven Wrapper, JUnit 5 via the matching Spring Boot test setup. Verify starter names and test annotation imports for the chosen Boot major using Spring Initializr and official docs. Pin an exact stable Boot version in pom.xml and the Maven distribution in the wrapper properties. Use release 21 compilation and UTF-8. Generate or copy authentic wrapper files from official tooling. Prefer the only-script wrapper and record the distribution checksum when available from the official source. Do not introduce snapshots or mock wrapper scripts.
- One Maven module and embedded server. MVC renders HTML and handles form POSTs. Pure domain, validation, and solver code have no dependency on Spring HTTP or template classes. Plain CSS and optional tiny vanilla enhancement after the HTML flow works. No frontend build, Docker, database, job queue, ORM, cloud runtime, external fonts, or dependency for the solver.
- Start on loopback by default, port 8080 by convention. Allow a command-line port override for local conflicts. Log useful build/runtime errors without dumping request bodies. App entry binds to localhost (e.g. 127.0.0.1); use the corresponding URL in the docs. No exposed remote service.
- Under src/main/java use a consistent base package such as com.shiftrescue and subpackages domain, demo, repair, web. Keep types near their use. Potential types: Volunteer, ShiftSlot, Roster, Scenario, AssignmentValidator, RepairSolver, RepairResult, RepairService, DemoRosterFactory, DemoController and a few page view records. Use these as a map of responsibilities, not a mandatory class count. Do not create an interface whose only purpose is to wrap a single small class.
- Use src/main/resources/templates for index and optionally useful fragments, static/css for the stylesheet, application.properties for local runtime defaults, and mirrored src/test/java packages. Keep the fixed demo dataset in a small Java factory so it is readable and reviewed with domain changes. Add machine-readable fixtures only if tests genuinely need them.
- Root: README.md, pom.xml, mvnw, mvnw.cmd, .mvn/wrapper/maven-wrapper.properties, updated .gitignore, optional brief AGENTS.md. Docs: IMPLEMENTATION_PLAN.md and PROGRESS.md. Put run instructions in README; keep the build output and IDE-specific user settings out of Git. Ensure wrapper Unix script line endings/executable mode are correct if staging is available. Leave license choice and external CI configuration to Maksym.

## 4. Domain contract

### Entities and input validity

| Item | Required data and invariant |
|---|---|
| Volunteer | Unique stable ID, display name, set of skill IDs, set of exact slot IDs they can work. An empty availability set means available for zero slots. Availability is explicit per slot. |
| ShiftSlot | Unique stable ID, role label, start and end in the same event-local day, finite set of required skills. End strictly after start; times use whole minutes and cannot cross midnight in this MVP. Every slot requires exactly one person. |
| Roster | Ordered slots, volunteers, original assignment (exactly one known volunteer for each known slot). Known IDs and original baseline must be valid before applying a scenario. Demo code fails clearly if an invalid fixture somehow enters the app. |
| Scenario | Reference to original roster, one optional cancelled volunteer ID (all their assignments and availability are removed in the scenario), set of locked slot IDs. Original baseline and effective locks are separate. |
| Assignment | Map from slot ID to volunteer ID. A complete proposal contains exactly the known slots. The current, unrepaired display is allowed to contain vacancies and is modeled separately or validated through an explicit partial path. |
| Violation | Stable enum or code, relevant slot/volunteer IDs, optional second slot ID, and readable English derived from server data. Deterministic ordering. |

Use immutable defensive copies at domain boundaries. Do not rely on the iteration order of Map.copyOf, Set.copyOf, JSON objects, or HashMap. Pick explicit canonical iteration order when stable presentation or deterministic search matters. Canonical slot display order is start then end then ID, unless the explicitly documented fixture order is used consistently. Canonical comparisons use slot IDs and volunteer IDs, never display names.

Original assignments must have no duplicates per slot, unknown references, skill failures, missing availability, or overlap. Check unique IDs before indexing; map overwrites must not hide duplicate inputs. Reject missing and null values at typed boundaries. Availability may cover two overlapping slots, since choosing both is what violates the rule. Extra volunteers and skill IDs are fine if the data is internally consistent. Empty solver instances can correctly have one empty solution with cost zero, although the UI fixture is nonempty. The solver accepts trusted, prevalidated bounded instances; §7 explains how web inputs are constrained.

### Feasibility and objective

For each proposed assignment, the volunteer must exist, be available for that exact slot, have every required skill, and not be the cancelled volunteer. Two slots assigned to the same person cannot overlap. Treat intervals as half-open [start, end). Given a, b, overlap is a.start < b.end AND b.start < a.end. Adjacent slots are valid. A locked slot keeps its original volunteer. Locks prevent a change at the selected slot; they do not globally freeze a person.

If the cancelled person is the original occupant of a locked slot, the request is well-formed but infeasible. The lock and cancellation are contradictory. The UI must preserve both controls and show that conflict rather than silently unlocking or returning a generic error. Clear the lock explicitly to try again.

Minimize the number of slots whose proposed volunteer ID differs from the ORIGINAL roster occupant. Each changed slot counts once, even if the same volunteer participates in multiple changes. Filled vacancies count as changes relative to the original person. Count across all slots including shifts outside the immediate chain. An unlocked slot is eligible for a move even if it remains filled after cancellation. The coordinator's "current" roster is always original minus the cancelled volunteer, never the previous proposal. The preview and reset flows rely on this.

If multiple solutions have equal minimum cost, any is valid; the same scenario normally returns the same solution because the solver uses deterministic traversal, keeping the first equal-cost assignment. Clock-dependent cutoffs can affect the best found so far; deterministic node-limit tests are separate. Do not promise lexicographic minimum or fairness.

### Result types and claim rules

| Status | Assignment | Meaning and allowable copy |
|---|---|---|
| OPTIMAL | Complete, independently valid, exact cost | Search proved no cheaper valid repair can exist. “Minimum: N changed slots.” |
| FEASIBLE_UNPROVEN | Complete, independently valid, exact candidate cost | Work limit reached with an incumbent. “Found a valid repair with N changed slots. Minimum not verified.” |
| INFEASIBLE | None | Fast sound contradiction or complete search without a solution. “No valid repair with these constraints.” |
| UNFINISHED | None | Work limit reached before finding an incumbent or proving infeasibility. “Search stopped before finding a valid repair.” |

An invalid request, failed internal verification, or unexpected runtime exception is a distinct error. Do not squeeze it into the four statuses. Internal verification failure must prevent showing the bad proposal. Record search effort as visited nodes and elapsed time for diagnostics, with no SLA claim. Store the assignment and cost together or enforce that only the first two statuses can carry both. Use clear terminal code and optionally a precise proof reason for directly established contradictions. Only use “Verified” by an actual independent validation of a complete proposal.

## 5. Fixed fixture and executable examples

Event: Student Maker Fair. Times are local and fictional. Availability below is exhaustive. Role and skills are distinct labels even when one maps naturally to the other.

| Slot ID | English role | Time | Required skill | Original |
|---|---|---|---|---|
| desk | Help desk | 10:00–11:00 | support | alex |
| registration | Registration | 10:00–11:00 | check-in | bea |
| av | AV | 10:00–11:00 | av | chen |
| setup | Setup | 09:00–10:00 | logistics | eli |
| floor | Floor support | 10:00–11:00 | floor | farah |
| teardown | Teardown | 11:00–12:00 | logistics | gio |

| ID / display | Skills | Available slots |
|---|---|---|
| alex / Alex | support | desk |
| bea / Bea | check-in, support | desk, registration |
| chen / Chen | av, check-in | registration, av |
| dev / Dev | av | av, desk |
| eli / Eli | logistics | setup |
| farah / Farah | floor | floor |
| gio / Gio | logistics | teardown |
| hana / Hana | support, floor | floor |

Hana is qualified for the help desk but unavailable for that slot, and can cover Floor support if Farah cancels. Dev is available at the help desk but lacks support. These distinctions make manual diagnostics demonstrable. Set of locks starts empty; the setup/floor/teardown slots are unchanged in the central demo because the optimum has no reason to move them. Setup and teardown count toward roster coverage.

Required reference scenarios:

| Name | Controls | Expected observation |
|---|---|---|
| Original | None | Six covered slots. Optional domain-level repair of original yields OPTIMAL cost 0; the default page need not run a solver. |
| Direct reject, missing skill | Cancel Alex, try Dev at desk | Rejected for the support skill. No roster mutation. |
| Direct reject, overlap | Cancel Alex, try Bea at desk | Bea is eligible for desk in isolation, but concurrently assigned to Registration. Indicate the conflicting slot. |
| Direct reject, unavailable | Cancel Alex, try Hana at desk | Rejected for slot availability. |
| Main chain | Cancel Alex, no locks, run repair | desk→bea; registration→chen; av→dev. All other slots keep original occupants. OPTIMAL cost 3, independent validation passes. |
| Lock blocks chain | Cancel Alex, lock registration, run repair | INFEASIBLE. The demo fixture permits a hand proof. UI may say no valid repair with these constraints, without attributing the cause unless established. |
| Lock contradicts cancel | Cancel Alex, lock desk, run repair | INFEASIBLE with a direct lock/cancellation message. No assignment. |
| Direct success | Cancel Farah, try Hana at floor | Candidate passes without other moves; current roster still has the vacancy. Repair returns OPTIMAL cost 1 and floor→hana. |
| No substitute | Cancel Eli, no locks | INFEASIBLE; Setup has no available eligible person. |
| Reset | From any scenario | Original displayed, no locks, candidate feedback or saved repair. |

Hand proof of the main optimum: after Alex cancels, only Bea can cover desk. Her original registration overlaps. With Bea moved, only Chen can cover registration, and Chen's original AV overlaps. Dev then covers AV. Thus at least three original assignments must change and this proposal changes exactly three. Locking Registration keeps Bea there and eliminates the only feasible desk replacement once overlap is enforced. Put this proof into tests, README, and the demo crib as appropriate. The solver still must derive the result from the input and cannot encode names, slot IDs, fixture branches, or expected outcomes.

## 6. Backend behavior and search

### Independent verifier

Build AssignmentValidator before writing the search. Given the scenario and complete proposed assignment, verify exact coverage, unknown IDs, eligibility, cancellation, original locks, and all pairs of overlapping slots per volunteer. Separately calculate disruption from the original roster as a straightforward slot-by-slot comparison. Do not call the solver, read its domains, trust its internal cost or trust its overlap cache. Sharing pure primitive domain facts is fine; keep a separate implementation of the full check and cost calculation. Take care to skip deeper checks after an unknown ID rather than throw. Do not count an erroneous or unknown volunteer as a valid assignment even if its slot key exists.

A manual direct try validates just the requested empty slot against current provisional assignments and constraints. It never requires all vacancies to be filled, never mutates current or original, and must compare with all current assignments of the proposed person. For multiple simultaneous vacancies caused by a single cancellation, reuse the same rule for the chosen vacancy. If a user selects a slot that is still filled, reject the form value clearly. A locked vacancy can never accept a substitute even when eligibility passes. “Can cover this slot directly” tells the coordinator that this single move is legal given current assignments.

### Exact bounded search

1. Accept a validated roster/scenario and explicit bounds. Reject malformed inputs at trust boundaries. Compute static eligible volunteers for every slot using availability, all skills, and cancellation. For locked slots retain only the original volunteer. A locked cancelled assignment or an empty static domain is a sound infeasibility proof.
2. Search with depth-first backtracking and a current partial assignment. Optionally preassign locks after validating them; if so, include their assignments in overlap checks and their cost in bookkeeping. At each node choose an unassigned slot with smallest currently legal candidate list, ties by stable slot ID. Try original occupant first if legal, then remaining candidates in sorted ID order. Maintain all constraints for the partial assignment. Use immutable input and per-call mutable scratch state; undo each assignment after its recursive branch. Validate independently before delivering an assignment across the service boundary.
3. Partial cost increments by one for assigning a person different from the original. If incumbent exists and partial cost is greater than or equal to incumbent cost, prune; future cost cannot decrease, and equal cost need not be visited to pick a different incumbent. Begin with this simple bound. Only add extra pruning after evidence shows it is needed; document and test admissibility for any additional bound.
4. On a complete, legal candidate, update the incumbent only on strictly lower cost. If it has zero cost, the nonnegative objective provides an immediate proof of global optimality. On complete search with an incumbent return OPTIMAL. On complete search without an incumbent return INFEASIBLE. A valid incumbent plus interrupted exploration is FEASIBLE_UNPROVEN unless a sound proof already exists. No incumbent plus interrupted exploration is UNFINISHED. Never return a partial assignment as a complete proposal. Early success from zero cost or a sound static failure need not explore the whole tree.
5. Bound by node count and monotonic elapsed time. Suggested initial web values are 50,000 nodes and 250 ms; record any tuned values with actual demo results. A node is a recursive entry after it is admitted by the node/time guard. Check time before expensive iteration where warranted and between branches. Use System.nanoTime elapsed differences through an injectable LongSupplier or similarly minimal seam. Keep maxNodes configurable for tests; allow zero to simulate no exploration. Use long or an explicit bounded positive range where arithmetic cannot overflow. On reaching the exact budget after the last possible branch, a completed search is still complete. Mark a cutoff only if traversal tried to enter work it could not explore; return that signal through recursion. A cap is a safety bound, not a promised HTTP response-time guarantee. Guard interrupt handling if using threads, but keep search synchronous without creating additional threads for the MVP.
6. Return the candidate, exact cost, status, optional direct reason, elapsed, and nodes. The orchestration service independently verifies each result that exposes a proposal and rechecks the change count. If verification fails, suppress the proposal and return a bounded error or an exception handled by the web layer. Preserve the UI scenario for a safe retry; log the discrepancy for debugging. The report of verification is derived from actual checks, never hardcoded.
7. Make the cost proof straightforward to explain: each completion is explored unless it violates a constraint or its partial cost already cannot beat the best. A cutoff invalidates that proof when unexplored work remains. The validator proves feasibility and recomputes cost; it cannot on its own prove optimality.


## 7. Web request and interaction contract

### Routes and form state

| Request | Input | Response |
|---|---|---|
| GET / | None | HTTP 200, original roster with empty scenario controls. No search is required. |
| POST /scenario | action=update, optional cancelledVolunteerId, zero or more lockedSlotIds | HTTP 200, current roster under the submitted scenario, no saved previous repair. |
| POST /scenario | action=try, same scenario fields, vacantSlotId, candidateVolunteerId | HTTP 200 with direct test feedback under the submitted scenario. |
| POST /scenario | action=repair, same scenario fields | HTTP 200 with a newly computed result and complete before/after when available. All four statuses are valid outcomes. |
| GET / (Reset link) | None | Fresh original page. No mutable state needs clearing. |

Use a form with clear submit buttons, named action values, and explicitly labeled select/checkbox inputs. A separate manual-try form may be used only if it submits the same current control state and cannot accidentally use stale locks or cancellation. The simplest default is one HTML form, one POST mapping, and a Reset link. Candidate fields can be present in the submitted HTML for all actions; interpret them only for try. “Update scenario” applies the selected cancellation and locks and renders the vacancies; label the controls so this is clear. “Find repair” uses all submitted fields directly. Manual vacancy choices are emitted only for vacancies in the rendered scenario. If the user changes cancellation then submits a stale vacancy choice, return usable feedback to update the scenario and choose a current vacancy. Never evaluate cached or independently hidden copies of scope fields.

Normalize the explicit empty cancellation selection to absence. Unknown or malformed action/IDs, multiple distinct values in scalar fields, duplicate lock IDs, and inconsistent required try fields are client errors. Reject oversized or suspiciously long fields with a clear bounded error; a sample ceiling of 64 characters per ID is sufficient. Avoid ad hoc parsing of arbitrary JSON; the only user-provided data is a bounded set of server-known IDs. Limit form field/request sizes via the chosen embedded server if needed, leaving enough headroom for the legitimate demo. Validate before starting any search. Do not store arbitrary user text. A rejected request may re-render recognized scenario fields safely when convenient. Malformed requests get 400 and a human-readable error with a way back. A valid completed try with a rejected candidate gets 200. Treat app exceptions or independent validator failure as an internal error (500), with a safe retry/reset path and server diagnostics, without stack trace or raw data in the UI.

Responses derive solely from the trusted demo fixture and current request. No session map, localStorage, database, cross-tab state, or server-wide mutable roster. Concurrent requests remain independent. A refresh or form resubmit generates the same scenario semantics and may redo bounded search. Navigation can reset; no state is advertised as saved. Bind only to loopback. Server text uses escaping through the template engine. Do not use unescaped HTML interpolation, unsafe DOM insertion, remote scripts, or arbitrary URLs from inputs. Set realistic browser testing expectations without adding a deployment-grade auth layer to a local-only demo.

### Page and copy

Above the fold show ShiftRescue, “Student Maker Fair”, and a one-line task such as “Repair a volunteer roster after a last-minute cancellation.” Render the actionable controls and the starting roster as the focus. Use section and control names consistently:

- **Scenario**: “Volunteer who cancelled” (None + eight names), visible locks tied to human role names, “Update scenario”, “Find repair”, “Reset demo”. Always represent active cancellation and locks in textual state after submission. No selection should default to a cancellation.
- **Roster**: use a semantic table showing role, time, original assignee, and current after cancellation. Add a proposed column only when a valid proposal exists. Show “Uncovered” explicitly instead of a blank cell. The row with an uncovered current slot is distinct from a changed proposal row. When one person originally worked multiple slots, every affected row is a vacancy. Show a short legend or human-readable cell labels for locked and changed. Keep the original column whenever a proposal is shown.
- **Try a direct replacement**: enable after a vacancy exists. Select vacancy and volunteer from known choices; include Dev and other unsuitable options deliberately so the user can see reasons. Optionally include skills/availability as helper text. Show a scoped result, e.g. “Dev cannot cover Help desk: missing support skill.” For Bea, refer to Registration in the overlap feedback. A passing direct try leaves the current roster unmodified and says what happens if “Find repair” is run only if that is actually supported by the engine.
- **Repair result**: distinguish verified feasible result, minimum proof, no valid repair, and unfinished search. Show N changed slots, before/after change rows, full assigned coverage count, and a short validation summary only when a validated proposal exists. For infeasible or unfinished outcomes render only original/current, preserving the scenario fields. For a lock/cancellation contradiction show the particular locked slot and cancelled occupant. For other infeasible results do not assert a precise cause unless the solver established it. If technical diagnostics appear, keep them secondary, with readable units and no unsupported performance promise.
- **Volunteer details**: a compact expandable summary or table with names, skills and allowed slots. Build labels from canonical server data. It should let someone check why Dev is rejected and why Hana can cover Floor support. Keep detailed mechanics behind a secondary disclosure so the demo flow stays visible.

Visual design: readable, calm event operations UI, with a high-contrast type system and role rows that are easy to scan during a demo. Prefer a simple header, left or top scenario panel, dominant schedule, and a result panel next to or below it. Use consistent spacing, good outlines, and few color accents. Avoid stock photos, ornamental hero blocks, placeholder metrics or status badges, gradients that obscure contrast, and text duplicating a nearby label. Convey state through words plus color. Keep a viewport of ~1366×768 useful without precise scrolling, and allow 390 px compact rendering with wrapping or a deliberately scrollable table region. Provide headings, real labels, keyboard accessible buttons, visible focus, semantic table headers, and feedback identifiable via heading/region. Make result navigation clear after POST; an anchor is optional, and any scroll/focus enhancement must preserve native usability. Empty, validation-error and no-result states should have meaningful text. Test default, verified result and infeasible views on desktop; test keyboard and a narrow viewport on a representative interaction. If a browser is unavailable, record exactly which visual checks remain manual.

## 8. Verification design

Use tests to prove boundaries, alongside a small human demo. Focus tests on independent expectations, edge cases and exact contract outputs. Avoid broad generated snapshots and tests that only mirror production logic. Keep primary tests deterministic, fast, and offline once dependencies are cached.

| Layer | Required cases | Evidence |
|---|---|---|
| Domain and verifier | Construct valid fixture; reject duplicate IDs, missing/unknown keys, missing/unknown person, missing skills including all-of check, unavailable slot, cancelled assignment, changed locked slot, overlapping assignment. Adjacent slots pass. A complete independently written three-change map passes. Inputs remain unchanged. | Assert violation code and relevant IDs, not full prose unless copy is product-critical. |
| Direct try | Dev missing support, Bea overlaps Registration, Hana unavailable, Hana succeeds for Farah vacancy; known intact slot rejected; cancelled person and locked vacancy rejected; no mutation. | Assert reasons and that same current roster still has the vacancy. |
| Search | Original cost 0; single move cost 1; chain cost 3 and exact map; both locks cases infeasible; Eli cancellation infeasible; unaffected original slots untouched. Multiple equal solutions produce repeatable result without asserting a lexicographic claim. | Assert status, exact cost, evaluator validity. At least one non-demo case needs a two-or-more-slot change. |
| Cutoff and proof | No incumbent when budget is zero on a nontrivial feasible case; incumbent before cutoff; exact boundary completes if work really ended; static contradiction can still be proved by valid preprocessing; deterministic time cutoff tested via supplied monotonic clock when applicable. | Assert no proposal with UNFINISHED, a valid proposal with FEASIBLE_UNPROVEN, and no false infeasibility. No sleeps. |
| Service | Verified proposal accepted; malformed or wrong-cost result suppressed; repeated independent scenarios do not leak state. | A narrow dependency seam for simulating invalid output is acceptable if needed. |
| Web | GET original and reset; POST update creates vacancy; try rejection leaves current state; positive direct try leaves vacancy; repair renders coverage/diff; chain lock and direct conflict; malformed form returns 400; search cutoff statuses render honest copy. | Use Spring's integration test support with actual form binding and normal routing. Build version determines correct test annotations. |
| Manual browser | Alex flow, proof labels, lock, reset, keyboard, compact viewport. Optionally run Farah and a form error. | Record URL, browser/viewport, concrete observations and any unfinished checks. |
| Packaging | Wrapper test and verify, jar startup or Spring Boot run, localhost response, shutdown, clean source diff or intentional files only. | Actual commands and exit codes. Document cache dependencies for a fresh checkout. |

Add a tiny independent oracle test for exact search. Enumerate assignment vectors for 2–4 slots and 2–4 people using plain validation with the verifier or separate test predicates. Compute minimum by comparison against original and compare with completed solver results. Compare validity and minimum, not tied candidate identity. Use hand-checked tests to establish validator rules because an oracle using that validator cannot detect its own bug. Use deterministic fixtures and, if meaningful, a fixed seed with a bounded number of samples. On failure record the seed or fixture. Avoid turning this into a performance benchmark.

For a deterministic FEASIBLE_UNPROVEN search test, use an instance with at least two relevant branches where a positive-cost incumbent is found before another branch still needs entry. Set a node limit using the documented admission rule, or use a fake monotonic clock; ensure the fixture mathematically has unexplored work under that cap. Do not get this status by mock-returning a result in the solver test. The web copy test may use an injected result fixture.

Compare elapsed time only as observed, never as correctness in automated tests. The tiny demo should feel immediate once started. If it fails regularly at the proposed UI bound, investigate domain filtering, branching and bound tuning. Keep a real cutoff even when a demo is small.

## 9. Running, preflight and recovery on this machine

At the time this plan was written, GitHub showed the repository as Private, and its main branch had initial commit d9689a2 with README.md and .gitignore. The local checkout's origin and HEAD matched. VS Code was already open in shift-rescue. A Temurin JDK 21.0.9 installation was verified at C:/Users/chorn/.jdks/temurin-21.0.9 by running both binaries by absolute path. Plain java was not on PATH in the prior shell. Recheck the actual environment on start. A GitHub network check via shell in the planning chat was restricted, while browser verification and local history succeeded. That does not tell you whether the next checkout's Maven network access is available.

Preferred Windows preflight from the project root in a single PowerShell session:

    git rev-parse --show-toplevel
    git remote get-url origin
    git status --short --branch
    git log -1 --oneline
    Get-Command java,javac -ErrorAction SilentlyContinue
    $shiftRescueJdk = Join-Path $env:USERPROFILE '.jdks\temurin-21.0.9'
    if (Test-Path (Join-Path $shiftRescueJdk 'bin\javac.exe')) {
        $env:JAVA_HOME = $shiftRescueJdk
        $env:Path = (Join-Path $shiftRescueJdk 'bin') + ';' + $env:Path
    }
    java -version
    javac -version

Use the JDK path only if present. Prefer any already working Java 21 JDK in future environments and keep machine-specific paths in the progress note or instructions, never tracked build settings. If commands run in separate shells, reapply process-scoped setup in each command or use an existing shell session. Avoid changing user/system PATH or Java settings. A command failing in the wrong workspace is fixed by selecting the right workspace, not by weakening permissions.

Once scaffold exists:

    .\mvnw.cmd -v
    .\mvnw.cmd test
    .\mvnw.cmd verify
    .\mvnw.cmd spring-boot:run

POSIX equivalents are ./mvnw -v, ./mvnw test, ./mvnw verify, and ./mvnw spring-boot:run with a valid Java 21 JAVA_HOME when necessary. The run command stays active; use a separate terminal for HTTP checks or a task-managed process with an observed PID. Use Ctrl+C or stop only the process started for this task. Never kill all Java processes. Use packaging smoke on the produced runnable jar if it has been built; identify it by actual filename rather than a wildcard with multiple matches. If 8080 is in use, keep the project default and run the app with a documented override such as --server.port=8081 passed to the jar, then check that address.

If wrapper distribution or dependencies are missing, verify whether a known-good local artifact already exists and use the permitted cache in the normal way. Do not fake Maven output or substitute arbitrary binary sources. Request only the narrow dependency operation if approval is required. If app start or remote connection is blocked, complete spec/domain work as appropriate, record the precise missing dependency or access, and do not mark the affected stage complete. e.g., a manually run javac check of pure classes is useful as a partial check and does not replace Maven integration. For a compile failure, isolate the smallest relevant module or test, fix, then run the required stage command. For a port issue, do not touch a process you did not start. Do not introduce CI, deploy, secrets, new accounts or broad permissions to unblock a local MVP.


## 10. Implementation order and exact stop points

Complete the following in order. Use batch IDs, and do the steps inside a batch sequentially. Each batch should end in a runnable or independently reviewable state, with the affected tests run and a progress update saved. Most routine decisions in a batch are preauthorized by §2. If a batch starts to sprawl, stop at a completed substep and record where to resume inside the same batch. A planning estimate of roughly 10 minutes is useful for deciding when to checkpoint but is not a timer the agent can guarantee. If a documented prerequisite is missing, label the batch BLOCKED or IN PROGRESS rather than DONE.

### Batch 1 — verify the project and make it build

1. Confirm root/origin, active branch, current files, and tool availability using §9. Inspect README/.gitignore and any agent instructions. If the workspace is the EdgeSentinel checkout, perform no write and identify the exact folder to open. If the user already made coherent changes in ShiftRescue, retain them and adapt scaffold steps to the observed state. Use branch codex/shift-rescue-mvp if starting fresh and creating a branch is permitted. Reuse it if it already contains the intended work. Otherwise record current branch and do not keep retrying Git metadata writes.
2. Copy this full spec to docs/IMPLEMENTATION_PLAN.md from the user attachment or its explicit read-only path. Do not fetch it from a public paste service. Start docs/PROGRESS.md. If the plan is unavailable in the new chat, report the missing attachment or path before inventing product rules. If there is already a newer approved in-repo plan, use that and log the difference.
3. Pin the chosen stable Spring Boot and Maven distribution. Prefer the official Java 21 Maven scaffold, obtained in a temporary location or brought in selectively so README, .gitignore, history and user files are preserved. Verify what was generated before copying it. Add a Boot application entry, default loopback properties, minimum usable home route/template identifying ShiftRescue, and scoped ignore rules for Maven output. Make one integration smoke test start the context and verify GET / returns the page or a meaningful framework smoke equivalent. Do not introduce a placeholder engine, fake metrics, or default password/login. Build with the wrapper under Java 21.
4. Verify wrapper version and run tests. If possible start the app, observe a localhost response containing ShiftRescue, and shut down that specific process. Record implementation versions, Java resolution, and web port in PROGRESS.md. Document the usable run commands in README even if more product content will follow. No scheduling behavior is expected yet.

**Exit evidence:** correct checkout, plan saved, exact versions pinned, wrapper works, first page smoke tested, known network caveats listed. If the dependency step fails after a scoped recovery attempt, preserve files and finish the environment notes. Commit locally if allowed and ready. Batch 1 never proceeds into domain implementation by default.

### Batch 2 — make the roster and verifier trustworthy

1. Add immutable domain types and validation at construction or service boundaries. Implement canonical display order and explicit overlap semantics. Keep original and current representations distinct.
2. Add the exact roster fixture in §5. Build predictable rendering data from source entities and reject malformed fixture data. Write assertions that preserve the table contract, including Dev's desk availability and Hana's desk skill, so the adversarial-looking examples stay meaningful.
3. Implement the independent verifier and cost recomputation. Add meaningful positive/negative tests for invariant violations. Keep candidate evaluation a separate entry point with only direct-fit checks.
4. Implement direct-try semantics for vacancies and add the expected tests. Verify an eligible direct try cannot mutate the roster. Test a volunteer with two adjacent legal assignments and a genuine overlap. Use one fixture with a cancellation removing more than one original assignment, even though the main demo has one.
5. Run the relevant then full test suite if needed. Document current limitation that the browser still has no repair flow.

**Exit evidence:** validated fixture, direct try, independent complete validator, separately computed disruption; no algorithm needed for these assertions.

### Batch 3 — exact search and service verification

1. Implement result invariants and static candidate filtering. Test true static contradictions separately from incomplete search.
2. Add deterministic depth-first exploration, MRV, stable order and original-first traversal. Start with partial-cost pruning only. Ensure per-request isolated scratch data. Check chain result and unaffected slots before tuning.
3. Implement cancellation and lock behavior for fixed domains, monotonic time check, node limits, and cutoff propagation. Write deterministic cases for both limit statuses and exact completion at the boundary. Try a smaller targeted fixture if a demo-dependent bound test would be brittle.
4. Wire solver output through the independent validation service. On mismatch or invalid result use the explicit error path. Add the oracle comparison and hand-checked gold cases. Measure a representative local repair only for diagnostics. Record actual node totals and status, not a guarantee.
5. Explain the invariant of branching and cost pruning in a short section in README or progress. Include why the proof depends on complete traversal or a sound shortcut.

**Exit evidence:** all four statuses demonstrated by real engine tests, optimum exactly three in the fixture, disagreement suppressed at service boundary, no accidental assumptions derived from the demo's names.

### Batch 4 — make the coordinator flow work end to end

1. Bind validated forms to actions and domain objects. Implement rendering from server-known controls and view data. Use request locality and preserve submitted scenario on valid failures.
2. Connect original and current roster, cancellation, locks, direct try and reset. Run the GET/update/direct/reset web tests before exposing solver results. Keep plain POST interactions functional without JS.
3. Integrate verified proposal and every outcome. Show original/current/proposed correctly, coverage, changed rows, exact claim labels, and validation summary. Produce human-readable error and retry paths. Do not offer “Apply” or save in demo scope.
4. Add route tests and browser/manual smoke if browser access is available. Check multiple scenario runs and reset. Keyboard activation of actions should pick explicit button actions; pressing Enter in a control should not silently perform an unintended mutation.

**Exit evidence:** normal browser or explicit HTTP form flow exercises demo, lock, direct try, and reset. Tests prove render/status coupling and valid response codes. A polished look is next.

### Batch 5 — polish the demo and verify accessibility

1. Apply the design from §7. Make controls obvious in the order that a coordinator needs them. Preserve HTML semantics and keyboard support through responsive layout. At desktop, make the current gap and result scan quickly; at narrow width, keep headings, button action labels and table navigation legible.
2. Tune sentence copy and verify it matches actual rules. Use labels that distinguish scenario edits from prior output. Ensure missing skill, overlap, and direct lock conflict are visible in the relevant views. Validate no misleading success state for cutoff or error.
3. Test default, Alex repair, locked repair, and reset in a browser. Verify keyboard focus order and narrow viewport. Use a screenshot or saved artifact only if it helps the handoff and available tools support it. If a constraint prevents browser testing, document precisely which checks are pending and provide a reproduction sequence.
4. Remove dead UI and unused styles. Re-run tests touched by template edits and make sure no assets require a remote connection.

**Exit evidence:** accessible desktop and compact workflow, or explicit set of unverified visual checks; no feature additions that alter the MVP contract.

### Batch 6 — release-quality local handoff

1. Validate actual installation steps from README. Use wrapper verify, smoke a real startup, verify loopback URL, and stop the task-owned app process. A new dependency download should not be required to run once built, except tool caches if absent. Review Git diff, status, and generated paths; preserve user changes. Check for accidental secrets or absolute paths in tracked build configuration without opening unrelated files.
2. Walk the complete demo below, including both proof and lock failure. Confirm every README assertion matches observed behavior or is marked as a limitation.
3. Complete English README: problem, 90–120 second demo, run/build commands, decision/limits, file map, and why the independent check matters. Add a short Ukrainian ownership note mapping route → scenario → search → verifier → result view. Give Maksym three concrete code reading entry points and one idea to extend after the demo, such as importing a checked CSV roster, without implementing the extension.
4. Log final evidence in PROGRESS.md. If local commit is permitted, summarize the resulting history. If push is later requested, show current branch, target remote, tests, and suggested command/PR scope. No automatic publishing. The deliverable is usable even while everything remains local.

**Exit evidence:** working local application and end-to-end proof, reproducible build instructions, understandable code, clean handoff, and no unapproved remote changes.

### Rehearsal sequence

1. Open the home page. Point to the six covered slots and the role/time row for Help desk.
2. Select Alex and choose Update scenario. Observe the uncovered Help desk and the five remaining assignments.
3. Try Dev at Help desk. Show that AV skill is not support. If there is room, test Bea and point to her existing Registration conflict.
4. Choose Find repair. Point to the new occupants at Help desk, Registration, and AV. Highlight “Minimum: 3 changed slots” and “Verified” only when these are visibly backed by the response.
5. Lock Registration and run repair again. Show “No valid repair with these constraints,” and explain that Bea can't cover the help desk while assigned to Registration.
6. Reset. If time allows, cancel Farah and demonstrate a direct valid substitute and one-change repair. Verify the appropriate counts and highlight.

## 11. Checkpoint and continuation protocol

The project progress file is the source of truth for implementation state. Keep it concise with date and branch, and update before every handoff, before requesting a genuine dependency approval, or when a substantive correction changes later work. Check actual source and results when resuming. A checkbox without evidence is a reminder, not proof. Use this structure:

    # ShiftRescue progress
    - Work mode: Local
    - Branch and starting commit:
    - Current batch and precise next substep:
    - State: NOT STARTED / IN PROGRESS / BLOCKED / DONE
    - Last completed substep:
    - Files changed or pending:
    - Verified: command, observed outcome, and relevant test cases
    - Not verified: check, reason, and next way to verify
    - Decisions or deviations: original assumption, evidence, change, check
    - Next command or action:
    - Remote state: last known state; remote changes only if requested

On restart, read this plan, PROGRESS.md, git status and recent commits. Confirm whether the prior agent or user changed files after progress was written. Resume from first incomplete substep. Reuse finished tests and inspect suspicious inconsistency before rerunning expensive operations. If a step partly succeeded, keep good work and address the specific incomplete validation. Never start another implementation branch because the chat changed unless Maksym asks or a real Git conflict needs isolation.

Use one batch by default so Maksym can decide when to spend another run. He may explicitly authorize two batches in one turn to reduce interruptions. Continue through authorized batches locally without asking him to approve each file. If the user is away, stop at the authorized checkpoint or the one true blocker. A message like “Продовжуй” starts the next batch; a message like “Продовжуй два батчі” authorizes at most two. Credit usage varies by task and model; no step count guarantees a spend limit. Do not silently switch models, turn on premium speed, or use paid external resources.

For each checkpoint, the user-facing note should answer: What works already? What was verified? What limitation matters? What exact short instruction continues? At the final handoff also give the run command and demo URL.

## 12. Product boundary and future changes

Promote the app beyond a fixture only in a new scoped phase. A real coordinator tool would need validated imports or schedule entry, event timezone/date handling, access rules, privacy for real personnel and availability, persistence and concurrent updates, draft/application flow, clearer solver limits, and defined policy for partial coverage. Each is a product decision. Keep the v1 domain pure so adding one later does not require rewriting a web endpoint and the solver together. A documented constraint has a test that fails if someone removes it. A new feature that adds substantial dependencies or unclear trade-offs requires updating this plan and the relevant tests.

Documentation for version and tooling checks:
- Spring Boot: https://spring.io/projects/spring-boot
- System requirements: https://docs.spring.io/spring-boot/system-requirements.html
- Spring Initializr: https://start.spring.io/
- Maven Wrapper: https://maven.apache.org/tools/wrapper/
- Codex Local: https://learn.chatgpt.com/docs/environments/modes
- Codex permissions: https://learn.chatgpt.com/docs/permission-modes

