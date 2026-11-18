CREATE TABLE event_cancellation (
    event_id uuid NOT NULL,
    volunteer_id varchar(64) NOT NULL,
    PRIMARY KEY (event_id, volunteer_id),
    FOREIGN KEY (event_id, volunteer_id) REFERENCES event_volunteer (event_id, volunteer_id) ON DELETE CASCADE
);

CREATE TABLE event_repair (
    id uuid PRIMARY KEY,
    event_id uuid NOT NULL REFERENCES roster_event (id) ON DELETE CASCADE,
    version bigint NOT NULL CHECK (version > 1),
    applied_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actor varchar(100) NOT NULL,
    outcome varchar(20) NOT NULL CHECK (outcome IN ('OPTIMAL', 'FEASIBLE_UNPROVEN')),
    cancellations text[] NOT NULL,
    UNIQUE (event_id, version)
);

CREATE TABLE event_repair_shift (
    repair_id uuid NOT NULL REFERENCES event_repair (id) ON DELETE CASCADE,
    shift_id varchar(64) NOT NULL,
    role varchar(100) NOT NULL,
    previous_name varchar(100) NOT NULL,
    replacement_name varchar(100) NOT NULL,
    PRIMARY KEY (repair_id, shift_id)
);
