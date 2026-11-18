CREATE TABLE roster_event (
    id uuid PRIMARY KEY,
    name varchar(100) NOT NULL CHECK (length(trim(name)) > 0),
    event_date date NOT NULL,
    time_zone varchar(100) NOT NULL,
    offset_seconds integer NOT NULL CHECK (offset_seconds BETWEEN -64800 AND 64800),
    version bigint NOT NULL DEFAULT 1 CHECK (version > 0),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE event_volunteer (
    event_id uuid NOT NULL REFERENCES roster_event (id) ON DELETE CASCADE,
    volunteer_id varchar(64) NOT NULL,
    display_name varchar(100) NOT NULL,
    skills text[] NOT NULL,
    PRIMARY KEY (event_id, volunteer_id)
);

CREATE TABLE event_shift (
    event_id uuid NOT NULL REFERENCES roster_event (id) ON DELETE CASCADE,
    shift_id varchar(64) NOT NULL,
    role varchar(100) NOT NULL,
    starts_at time(0) NOT NULL,
    ends_at time(0) NOT NULL CHECK (ends_at > starts_at),
    required_skills text[] NOT NULL,
    assigned_volunteer_id varchar(64) NOT NULL,
    PRIMARY KEY (event_id, shift_id),
    FOREIGN KEY (event_id, assigned_volunteer_id) REFERENCES event_volunteer (event_id, volunteer_id)
);

CREATE TABLE event_availability (
    event_id uuid NOT NULL,
    volunteer_id varchar(64) NOT NULL,
    shift_id varchar(64) NOT NULL,
    PRIMARY KEY (event_id, volunteer_id, shift_id),
    FOREIGN KEY (event_id, volunteer_id) REFERENCES event_volunteer (event_id, volunteer_id) ON DELETE CASCADE,
    FOREIGN KEY (event_id, shift_id) REFERENCES event_shift (event_id, shift_id) ON DELETE CASCADE
);
