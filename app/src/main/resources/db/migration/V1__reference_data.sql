CREATE TABLE reference.directories (
    directory_code VARCHAR(40) PRIMARY KEY CHECK (directory_code ~ '^[a-z0-9_]{2,40}$'),
    name TEXT NOT NULL,
    source VARCHAR(8) NOT NULL CHECK (source IN ('NBU', 'BUILT_IN', 'BANK')),
    source_revision VARCHAR(100),
    -- 0 until the first successful load.
    version BIGINT NOT NULL CHECK (version >= 0),
    checksum VARCHAR(64),
    active_entries INTEGER NOT NULL CHECK (active_entries >= 0),
    checked_at TIMESTAMPTZ,
    changed_at TIMESTAMPTZ,
    last_error VARCHAR(64),
    CHECK ((version = 0) = (checksum IS NULL))
);

-- A code that leaves the source stays as inactive: stored documents still refer to it.
CREATE TABLE reference.directory_entries (
    directory_code VARCHAR(40) NOT NULL REFERENCES reference.directories (directory_code),
    entry_code VARCHAR(200) COLLATE "C" NOT NULL,
    name TEXT NOT NULL,
    attributes JSONB NOT NULL CHECK (jsonb_typeof(attributes) = 'object'),
    active BOOLEAN NOT NULL,
    changed_version BIGINT NOT NULL CHECK (changed_version > 0),
    PRIMARY KEY (directory_code, entry_code)
);

CREATE TABLE reference.official_rates (
    currency VARCHAR(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    rate_date DATE NOT NULL,
    numeric_code VARCHAR(3) NOT NULL CHECK (numeric_code ~ '^[0-9]{3}$'),
    name TEXT NOT NULL,
    uah_per_unit NUMERIC(30, 15) NOT NULL CHECK (uah_per_unit > 0),
    recorded_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (rate_date, currency)
);

CREATE TABLE reference.audit_outbox (
    sequence BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    partition_key VARCHAR(200) NOT NULL,
    payload TEXT NOT NULL CHECK (octet_length(payload) <= 65536),
    state VARCHAR(12) NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING','LEASED','PUBLISHED')),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    available_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    lease_owner UUID,
    lease_until TIMESTAMPTZ,
    published_at TIMESTAMPTZ,
    CHECK ((state = 'LEASED') = (lease_owner IS NOT NULL AND lease_until IS NOT NULL)),
    CHECK ((state = 'PUBLISHED') = (published_at IS NOT NULL))
);
CREATE INDEX audit_outbox_due ON reference.audit_outbox (available_at,sequence) WHERE state <> 'PUBLISHED';
CREATE INDEX audit_outbox_key ON reference.audit_outbox (partition_key,sequence) WHERE state <> 'PUBLISHED';
