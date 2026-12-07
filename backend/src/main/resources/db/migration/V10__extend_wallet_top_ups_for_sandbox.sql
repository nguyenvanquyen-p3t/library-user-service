-- Flyway V10: Prepare sandbox top-ups without inventing data for old requests.
-- Run transactionally; never delete requests to bypass this precondition.
DO $$
BEGIN
    LOCK TABLE "WalletTopUps" IN ACCESS EXCLUSIVE MODE;
    IF EXISTS (SELECT 1 FROM "WalletTopUps") THEN
        RAISE EXCEPTION 'V10 requires an empty WalletTopUps table; no existing requests were modified';
    END IF;
END;
$$;

ALTER TABLE "WalletTopUps"
    ADD COLUMN "IdempotencyKey" UUID NOT NULL,
    ADD COLUMN "ExpiresAt" TIMESTAMPTZ NOT NULL,
    ADD COLUMN "PaymentUrl" TEXT NOT NULL,
    ADD CONSTRAINT "UQ_WalletTopUps_UserId_IdempotencyKey"
        UNIQUE ("UserId", "IdempotencyKey"),
    ADD CONSTRAINT "CK_WalletTopUps_ExpiresAt"
        CHECK ("ExpiresAt" > "CreatedAt"),
    ADD CONSTRAINT "CK_WalletTopUps_PaymentUrl"
        CHECK ("PaymentUrl" ~ '[^[:space:]]'),
    DROP CONSTRAINT "CK_WalletTopUps_Status",
    ADD CONSTRAINT "CK_WalletTopUps_Status"
        CHECK ("Status" IN ('PENDING', 'SUCCEEDED', 'FAILED', 'CANCELLED', 'EXPIRED'));

CREATE INDEX "IDX_WalletTopUps_Pending_ExpiresAt"
    ON "WalletTopUps" ("ExpiresAt", "Id")
    WHERE "Status" = 'PENDING';
