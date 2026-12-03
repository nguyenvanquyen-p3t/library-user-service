-- Flyway V9: Store VIP purchase orders and the package terms agreed at checkout.
CREATE TABLE "MembershipPurchases" (
    "Id" UUID PRIMARY KEY,
    "UserId" INTEGER NOT NULL REFERENCES "Users" ("Id"),
    "PackageId" TEXT NOT NULL,
    "Price" BIGINT NOT NULL,
    "DurationDays" INTEGER NOT NULL,
    "Status" VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    "PaymentSource" TEXT NOT NULL,
    "PaymentTransactionId" TEXT,
    "CreatedAt" TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "AppliedAt" TIMESTAMPTZ,
    CONSTRAINT "CK_MembershipPurchases_PackageId" CHECK ("PackageId" ~ '[^[:space:]]'),
    CONSTRAINT "CK_MembershipPurchases_Price" CHECK ("Price" > 0),
    CONSTRAINT "CK_MembershipPurchases_DurationDays" CHECK ("DurationDays" > 0),
    CONSTRAINT "CK_MembershipPurchases_Status" CHECK ("Status" IN ('PENDING', 'SUCCEEDED')),
    CONSTRAINT "CK_MembershipPurchases_PaymentReferences" CHECK (
        "PaymentSource" ~ '[^[:space:]]'
        AND ("PaymentTransactionId" IS NULL OR "PaymentTransactionId" ~ '[^[:space:]]')
    ),
    CONSTRAINT "CK_MembershipPurchases_Application" CHECK (
        (("Status" = 'SUCCEEDED') = ("PaymentTransactionId" IS NOT NULL))
        AND (("Status" = 'SUCCEEDED') = ("AppliedAt" IS NOT NULL))
        AND ("AppliedAt" IS NULL OR "AppliedAt" >= "CreatedAt")
    ),
    CONSTRAINT "UQ_MembershipPurchases_Payment"
        UNIQUE ("PaymentSource", "PaymentTransactionId")
);

CREATE INDEX "IDX_MembershipPurchases_UserId" ON "MembershipPurchases" ("UserId");
