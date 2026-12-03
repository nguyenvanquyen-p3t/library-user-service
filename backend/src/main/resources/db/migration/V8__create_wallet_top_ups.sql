-- Flyway V8: Track top-up requests and link credited requests to the wallet ledger.
CREATE TABLE "WalletTopUps" (
    "Id" UUID PRIMARY KEY,
    "UserId" INTEGER NOT NULL REFERENCES "Wallets" ("UserId"),
    "Amount" BIGINT NOT NULL,
    "Status" VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    "PaymentSource" TEXT NOT NULL,
    "PaymentTransactionId" TEXT,
    "CreatedAt" TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "CreditedAt" TIMESTAMPTZ,
    CONSTRAINT "CK_WalletTopUps_Amount" CHECK ("Amount" > 0),
    CONSTRAINT "CK_WalletTopUps_Status" CHECK ("Status" IN ('PENDING', 'SUCCEEDED')),
    CONSTRAINT "CK_WalletTopUps_PaymentSource" CHECK ("PaymentSource" ~ '[^[:space:]]'),
    CONSTRAINT "CK_WalletTopUps_Credit" CHECK (
        (("Status" = 'SUCCEEDED') = ("PaymentTransactionId" IS NOT NULL))
        AND (("Status" = 'SUCCEEDED') = ("CreditedAt" IS NOT NULL))
        AND ("CreditedAt" IS NULL OR "CreditedAt" >= "CreatedAt")
    ),
    CONSTRAINT "UQ_WalletTopUps_Payment"
        UNIQUE ("PaymentSource", "PaymentTransactionId"),
    CONSTRAINT "FK_WalletTopUps_Payment"
        FOREIGN KEY ("PaymentSource", "PaymentTransactionId")
        REFERENCES "WalletTransactions" ("Source", "OperationKey")
);

CREATE INDEX "IDX_WalletTopUps_UserId" ON "WalletTopUps" ("UserId");
