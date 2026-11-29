-- Wymagane, aby w EXCLUDE (gist) użyć operatora = na kolumnie BIGINT
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE reservation (
    id         BIGSERIAL   PRIMARY KEY,
    charger_id BIGINT      NOT NULL REFERENCES charger (id),
    client_id  VARCHAR(64) NOT NULL,
    start_time TIMESTAMPTZ NOT NULL,
    end_time   TIMESTAMPTZ NOT NULL,
    status     VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_reservation_status
        CHECK (status IN ('ACTIVE', 'CANCELLED')),

    -- od 1 do 6 pełnych godzin
    CONSTRAINT chk_reservation_duration
        CHECK (end_time - start_time IN (
            INTERVAL '1 hour', INTERVAL '2 hours', INTERVAL '3 hours',
            INTERVAL '4 hours', INTERVAL '5 hours', INTERVAL '6 hours')),

    CONSTRAINT no_overlapping_reservations
        EXCLUDE USING gist (
            charger_id WITH =,
            tstzrange(start_time, end_time, '[)') WITH &&
        ) WHERE (status = 'ACTIVE')
);

CREATE INDEX idx_reservation_client_id ON reservation (client_id);
