CREATE TABLE notifications (
    id                UUID PRIMARY KEY,
    user_id           UUID           NOT NULL,
    kind              VARCHAR(20)    NOT NULL,
    title             VARCHAR(160)   NOT NULL,
    body              VARCHAR(500)   NOT NULL,
    transfer_id       UUID,
    transaction_id    VARCHAR(40),
    reference         VARCHAR(32),
    amount            NUMERIC(19, 2),
    currency          VARCHAR(3),
    direction         VARCHAR(10),
    counterparty_name VARCHAR(255),
    read_at           TIMESTAMPTZ,
    created_at        TIMESTAMPTZ    NOT NULL
);

CREATE INDEX ix_notifications_user_created ON notifications (user_id, created_at DESC);
CREATE INDEX ix_notifications_unread ON notifications (user_id, read_at) WHERE read_at IS NULL;

-- One row per (event, consumer group) gives the listener idempotent at-least-once delivery.
CREATE TABLE processed_events (
    event_id       UUID         NOT NULL,
    consumer_group VARCHAR(120) NOT NULL,
    processed_at   TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (event_id, consumer_group)
);
