-- Flyway V11: Prepare sandbox VIP purchases without inventing data for old orders.
-- Run transactionally; never delete orders to bypass this precondition.
DO $$
BEGIN
    LOCK TABLE "MembershipPurchases" IN ACCESS EXCLUSIVE MODE;
    IF EXISTS (SELECT 1 FROM "MembershipPurchases") THEN
        RAISE EXCEPTION 'V11 requires an empty MembershipPurchases table; no existing orders were modified';
    END IF;
END;
$$;

ALTER TABLE "MembershipPurchases"
    ADD COLUMN "IdempotencyKey" UUID NOT NULL,
    ADD COLUMN "ExpiresAt" TIMESTAMPTZ NOT NULL,
    ADD COLUMN "PaymentUrl" TEXT NOT NULL,
    ADD CONSTRAINT "UQ_MembershipPurchases_UserId_IdempotencyKey"
        UNIQUE ("UserId", "IdempotencyKey"),
    ADD CONSTRAINT "CK_MembershipPurchases_ExpiresAt"
        CHECK ("ExpiresAt" > "CreatedAt"),
    ADD CONSTRAINT "CK_MembershipPurchases_PaymentUrl"
        CHECK ("PaymentUrl" ~ '[^[:space:]]'),
    DROP CONSTRAINT "CK_MembershipPurchases_Status",
    ADD CONSTRAINT "CK_MembershipPurchases_Status"
        CHECK ("Status" IN ('PENDING', 'SUCCEEDED', 'FAILED', 'CANCELLED', 'EXPIRED'));

CREATE INDEX "IDX_MembershipPurchases_Pending_ExpiresAt"
    ON "MembershipPurchases" ("ExpiresAt", "Id")
    WHERE "Status" = 'PENDING';
