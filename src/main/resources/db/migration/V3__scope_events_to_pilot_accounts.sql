ALTER TABLE roster_event
    ADD COLUMN owner_username varchar(64) NOT NULL DEFAULT '';

CREATE INDEX roster_event_owner_created_idx ON roster_event (owner_username, created_at DESC);
