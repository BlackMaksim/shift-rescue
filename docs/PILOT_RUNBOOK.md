# Run a private ShiftRescue pilot

The pilot profile is a single-process Spring Boot app with PostgreSQL. Each configured coordinator owns the events they import. Start with a synthetic roster and a dedicated database, then agree with the organizer which data may be imported, who can export it and when it should be deleted.

## Start and check the service

1. Use a dedicated database and a stable username for each invited coordinator. Renaming a configured username changes which events that account can see. Earlier events created in the unauthenticated `postgres` profile remain local-only. Start pilot data with a fresh import.
2. Set the database variables described in the [README](../README.md). Choose the pilot usernames and provide their credentials through the launch environment. Store operational secrets outside the checkout.
3. Build with `./mvnw verify` or the Windows wrapper. Start the packaged JAR with `--spring.profiles.active=pilot`. Flyway migrates the database as the application starts.
4. Request `GET /health`. HTTP 204 confirms that the app can reach the database. In the pilot profile, `X-Request-ID` identifies a request in application logs. Repair logs record result, elapsed time and visited nodes.
5. For a remote pilot, use a private HTTPS entry point and keep the Spring Boot listener on loopback. Set `SHIFTRESCUE_PILOT_SECURE_COOKIE=true` for HTTPS. Verify sign-in, upload, sign-out and a secure session cookie at the actual HTTPS address before sharing it.

## First rehearsal

1. Sign in with one configured account and import the synthetic files. Save the event, generate a repair and confirm it.
2. Check the new version, authenticated username in **Change history**, and the version in the exported CSV.
3. Open a private browser window and sign in as a different test account. Check that the first event is absent from **Saved events** and its direct URL and export return 404.
4. Sign out and open **Saved events** again. The sign-in screen should appear.
5. Give the coordinator a dated, versioned CSV as a fallback for the rehearsal. Record who owns decisions on repairs and who can recover the service. The current pilot gives each coordinator their own events.

Run the [PowerShell rehearsal](PILOT_REHEARSAL.md#run-the-checks) with two test accounts on the dedicated instance to verify sign-in, session cookies, owner isolation, approvals, export and search timing. Use the [coordinator session kit](pilot/COORDINATOR_SESSION.md) for a facilitated rehearsal with five tasks and a spreadsheet baseline.

## Back up and restore

Take a backup before migrations and before the event. Keep backup access limited to the operator and agree on retention and the acceptable recovery window with the organizer. These example commands use the PostgreSQL client tools. Run the restore as an operator with permission to create the separate database.

```sh
pg_dump -h 127.0.0.1 -U shiftrescue -d shiftrescue -Fc -f shiftrescue-pilot.dump
createdb -h 127.0.0.1 -U shiftrescue shiftrescue_restore
pg_restore -h 127.0.0.1 -U shiftrescue -d shiftrescue_restore --exit-on-error --no-owner shiftrescue-pilot.dump
```

Restore into a separate empty database. Launch a verification instance against it with the same pilot account IDs. Compare a CSV exported before backup with the restored event export, then check version, history and owner isolation. PostgreSQL backups contain the roster as well as its assignment history. [PostgreSQL backup and restore](https://www.postgresql.org/docs/current/backup-dump.html)

The local engineering rehearsal used a copy of a safely stopped synthetic PostgreSQL cluster on a separate port. It confirmed that the official export matched and that the restored history and owner boundary held. Rehearse the backup method your pilot host uses before using real data.

## If the app fails during an event

- The coordinator continues from the most recent verified CSV. Record its version and track any manual adjustments.
- For a database issue use the health response, request ID and logs. Restore in isolation before switching the running service to recovered data.
- Keep the previous JAR and the pre-migration backup. Check schema compatibility before switching JARs. Verify the version, export and access controls before returning to the site.
- After the event, document any manual reconciliation and confirm the retention schedule with the organizer.
