-- liquibase formatted sql

-- changeset System:1 labels:v1 comment:Create transactions table
-- preconditions onFail:MARK_RAN
-- precondition-sql-check expectedResult:0 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'transactions'
CREATE TABLE transactions (
    id                  UUID            NOT NULL DEFAULT gen_random_uuid(),
    account_id          UUID            NOT NULL,
    transaction_type    VARCHAR(20)     NOT NULL,
    amount              NUMERIC(19, 2)  NOT NULL,
    balance_before      NUMERIC(19, 2)  NULL,
    balance_after       NUMERIC(19, 2)  NULL,
    status              VARCHAR(20)     NOT NULL DEFAULT 'PENDING',
    request_payload     TEXT            NULL,
    response_payload    TEXT            NULL,
    timestamp           TIMESTAMP       NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_transactions
        PRIMARY KEY (id),
    CONSTRAINT chk_transactions_amount_positive
        CHECK (amount > 0),
    CONSTRAINT chk_transactions_type
        CHECK (transaction_type IN ('CONSIGNACION', 'RETIRO')),
    CONSTRAINT chk_transactions_status
        CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_transactions_balance_before_non_negative
        CHECK (balance_before IS NULL OR balance_before >= 0),
    CONSTRAINT chk_transactions_balance_after_non_negative
        CHECK (balance_after IS NULL OR balance_after >= 0)
);

CREATE INDEX idx_transactions_account_id ON transactions (account_id);
CREATE INDEX idx_transactions_status ON transactions (status);
CREATE INDEX idx_transactions_timestamp ON transactions (timestamp DESC);

-- rollback DROP TABLE IF EXISTS transactions;
