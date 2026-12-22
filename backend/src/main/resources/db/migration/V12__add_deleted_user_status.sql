ALTER TABLE "Users"
    DROP CONSTRAINT "CK_Users_Status",
    ADD CONSTRAINT "CK_Users_Status" CHECK ("Status" IN ('ACTIVE', 'BANNED', 'DELETED'));
