-- BondForge schema.
-- NUMERIC columns have no precision limit on purpose: values are stored exactly as the engine
-- produced them. A fixed precision would silently round some inputs (and would make one extreme
-- result overflow and fail a whole batch). See docs/DECISIONS.md.

-- Bond terms. Immutable once stored, so past prices stay reproducible.
CREATE TABLE bond (
    bond_id                 VARCHAR(32) PRIMARY KEY,
    isin                    VARCHAR(12),
    face_value              NUMERIC     NOT NULL CHECK (face_value > 0),
    coupon_rate             NUMERIC     NOT NULL CHECK (coupon_rate >= 0 AND coupon_rate <= 1),
    frequency               VARCHAR(16) NOT NULL,
    day_count               VARCHAR(32) NOT NULL,
    issue_date              DATE        NOT NULL,
    maturity_date           DATE        NOT NULL,
    first_coupon_date       DATE,
    business_day_convention VARCHAR(32) NOT NULL,
    calendar_id             VARCHAR(32) NOT NULL,
    end_of_month            BOOLEAN     NOT NULL,
    settlement_lag_days     INT         NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (maturity_date > issue_date)
);

-- One zero curve per name and date.
CREATE TABLE yield_curve (
    curve_id    BIGSERIAL PRIMARY KEY,
    name        VARCHAR(32) NOT NULL,
    curve_date  DATE        NOT NULL,
    compounding VARCHAR(16) NOT NULL DEFAULT 'CONTINUOUS',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (name, curve_date)
);

CREATE TABLE curve_point (
    curve_id    BIGINT  NOT NULL REFERENCES yield_curve (curve_id) ON DELETE CASCADE,
    tenor_years NUMERIC NOT NULL,
    zero_rate   NUMERIC NOT NULL,
    PRIMARY KEY (curve_id, tenor_years)
);

-- One row per batch run. The unique key makes repeated requests safe.
CREATE TABLE pricing_run (
    run_id          BIGSERIAL PRIMARY KEY,
    idempotency_key VARCHAR(64) UNIQUE,
    request_hash    CHAR(64)    NOT NULL,
    requested_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    item_count      INT         NOT NULL,
    success_count   INT         NOT NULL,
    error_count     INT         NOT NULL,
    duration_ms     BIGINT      NOT NULL,
    engine_version  VARCHAR(32) NOT NULL
);

-- One row per batch item, successful or not. Text columns are TEXT because failed items may carry
-- whatever the caller sent.
CREATE TABLE pricing_result (
    result_id         BIGSERIAL PRIMARY KEY,
    run_id            BIGINT      NOT NULL REFERENCES pricing_run (run_id),
    item_index        INT         NOT NULL,
    request_id        TEXT        NOT NULL,
    bond_id           TEXT,
    settlement_date   DATE,
    method            VARCHAR(16) NOT NULL,
    curve_id          BIGINT REFERENCES yield_curve (curve_id),
    clean_price       NUMERIC,
    accrued_interest  NUMERIC,
    dirty_price       NUMERIC,
    yield             NUMERIC,
    macaulay_duration NUMERIC,
    modified_duration NUMERIC,
    convexity         NUMERIC,
    dv01              NUMERIC,
    yield_elasticity  NUMERIC,
    curve_dirty_price NUMERIC,
    z_spread_bps      NUMERIC,
    error_code        VARCHAR(32),
    error_message     TEXT,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (run_id, item_index)
);

-- Serves "latest results for one bond" without sorting the whole table.
CREATE INDEX idx_pricing_result_bond_time ON pricing_result (bond_id, created_at DESC);
