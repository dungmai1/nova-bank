CREATE TABLE wallets (
    id         UUID PRIMARY KEY,
    user_id    UUID           NOT NULL,
    currency   VARCHAR(3)     NOT NULL,
    type       VARCHAR(20)    NOT NULL,
    name       VARCHAR(100)   NOT NULL,
    balance    NUMERIC(19, 2) NOT NULL CHECK (balance >= 0),
    status     VARCHAR(20)    NOT NULL,
    version    BIGINT         NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ    NOT NULL,
    updated_at TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uk_wallets_owner UNIQUE (user_id, currency, type)
);

CREATE INDEX ix_wallets_user_id ON wallets (user_id);

CREATE TABLE transfers (
    id                  UUID PRIMARY KEY,
    reference           VARCHAR(32)    NOT NULL UNIQUE,
    idempotency_key     VARCHAR(128)   NOT NULL,
    request_hash        VARCHAR(64)    NOT NULL,
    sender_user_id      UUID           NOT NULL,
    sender_name         VARCHAR(255)   NOT NULL,
    sender_phone        VARCHAR(20)    NOT NULL,
    sender_wallet_id    UUID           NOT NULL REFERENCES wallets (id),
    recipient_user_id   UUID           NOT NULL,
    recipient_name      VARCHAR(255)   NOT NULL,
    recipient_phone     VARCHAR(20)    NOT NULL,
    recipient_wallet_id UUID           NOT NULL REFERENCES wallets (id),
    amount              NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    currency            VARCHAR(3)     NOT NULL,
    note                VARCHAR(255),
    status              VARCHAR(20)    NOT NULL,
    flagged             BOOLEAN        NOT NULL DEFAULT FALSE,
    fraud_decision      VARCHAR(20),
    fraud_evaluation_id UUID,
    created_at          TIMESTAMPTZ    NOT NULL,
    completed_at        TIMESTAMPTZ    NOT NULL
);

CREATE INDEX ix_transfers_sender ON transfers (sender_user_id, completed_at DESC);
CREATE INDEX ix_transfers_recipient ON transfers (recipient_user_id, completed_at DESC);
CREATE INDEX ix_transfers_completed_at ON transfers (completed_at);

CREATE TABLE ledger_entries (
    id            BIGSERIAL PRIMARY KEY,
    transfer_id   UUID REFERENCES transfers (id),
    wallet_id     UUID           NOT NULL REFERENCES wallets (id),
    direction     VARCHAR(10)    NOT NULL,
    amount        NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    balance_after NUMERIC(19, 2) NOT NULL,
    description   VARCHAR(255),
    created_at    TIMESTAMPTZ    NOT NULL
);

CREATE INDEX ix_ledger_entries_wallet ON ledger_entries (wallet_id, created_at DESC);
CREATE INDEX ix_ledger_entries_transfer ON ledger_entries (transfer_id);

CREATE TABLE idempotency_keys (
    user_id        UUID         NOT NULL,
    idem_key       VARCHAR(128) NOT NULL,
    request_hash   VARCHAR(64)  NOT NULL,
    state          VARCHAR(20)  NOT NULL,
    transfer_id    UUID,
    response_status INTEGER,
    failure_code   VARCHAR(64),
    failure_detail TEXT,
    retryable      BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (user_id, idem_key)
);

CREATE INDEX ix_idempotency_state ON idempotency_keys (state, updated_at);

CREATE TABLE outbox_events (
    id             UUID PRIMARY KEY,
    aggregate_type VARCHAR(64)  NOT NULL,
    aggregate_id   UUID         NOT NULL,
    event_type     VARCHAR(128) NOT NULL,
    payload        JSONB        NOT NULL,
    status         VARCHAR(20)  NOT NULL,
    attempts       INTEGER      NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL,
    published_at   TIMESTAMPTZ
);

CREATE INDEX ix_outbox_pending ON outbox_events (status, created_at);
