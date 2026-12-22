package com.library.userservice.wallet;

import com.library.userservice.security.UserSecurityTestKeys;
import com.library.userservice.wallet.dto.DepositAmountRequest;
import com.library.userservice.wallet.dto.ReleaseDepositRequest;
import com.library.userservice.wallet.persistence.WalletDepositRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "debug=false")
@EnabledIfSystemProperty(named = "spring.datasource.url", matches = "jdbc:postgresql://[^/]+/UserDB_test(?:\\?.*)?")
class WalletDepositIntegrationTests extends UserSecurityTestKeys {
    private static final String PATH = "/api/v1/internal/wallet/hold";
    private static final String RELEASE_PATH = "/api/v1/internal/wallet/release";
    private static final String DEDUCT_PATH = "/api/v1/internal/wallet/deduct";
    private static final String SUCCESS = "WALLET_HOLD_SUCCESS";
    private final List<Integer> fixtureIds = new ArrayList<>();
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper mapper;
    @Autowired PlatformTransactionManager transactions;
    @MockitoSpyBean WalletDepositRepository deposits;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void deleteCommittedFixtures() {
        if (fixtureIds.isEmpty()) return;
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            // Chỉ dọn fixture đã commit trên UserDB_test. DDL và xóa dữ liệu cùng transaction.
            jdbc.execute("ALTER TABLE \"WalletTransactions\" DISABLE TRIGGER \"TR_WalletTransactions_AppendOnly\"");
            for (int id : fixtureIds) {
                jdbc.update("DELETE FROM \"WalletTransactions\" WHERE \"UserId\" = ?", id);
                jdbc.update("DELETE FROM \"DepositHolds\" WHERE \"UserId\" = ?", id);
                jdbc.update("DELETE FROM \"Users\" WHERE \"Id\" = ?", id);
            }
            jdbc.execute("ALTER TABLE \"WalletTransactions\" ENABLE TRIGGER \"TR_WalletTransactions_AppendOnly\"");
        });
    }

    @Test
    void wrongServiceCannotChangeBalancesOrAppendLedger() throws Exception {
        int userId = wallet(100_000L);
        var hold = request(userId, "50000");
        mvc.perform(post(PATH).header(KEY_HEADER, ADMIN_KEY).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(hold))).andExpect(status().isForbidden());
        assertWallet(userId, 100_000, 0, 0);
        success(submit(hold), hold.amount());
        for (String path : List.of(RELEASE_PATH, DEDUCT_PATH)) {
            mvc.perform(post(path).header(KEY_HEADER, ADMIN_KEY).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(hold))).andExpect(status().isForbidden());
            assertWallet(userId, 50_000, 50_000, 1);
        }
    }

    @Test
    void deletedUsersCannotCreateHoldsButReplayStillWorks() throws Exception {
        int id = wallet(100L);
        var original = request(id, "50");
        var first = success(submit(original), "50");
        jdbc.update("UPDATE \"Users\" SET \"Status\"='DELETED' WHERE \"Id\"=?", id);
        failure(submit(request(id, "10")), 409, "STATUS_CONFLICT");
        assertThat(success(submit(original), "50")).isEqualTo(first);
        assertWallet(id, 50, 50, 1);
    }

    @Test
    void commitsOneHoldAndReturnsItsLedgerEntry() throws Exception {
        int userId = wallet(100_000L);
        var request = request(userId, "50000");
        var result = success(submit(request), request.amount());

        assertWallet(userId, 50_000, 50_000, 1);
        assertThat(jdbc.queryForMap("""
                SELECT h."BorrowReference", h."OriginalAmount", h."RemainingAmount", h."ClosedAt",
                       t."Source", t."Type", t."OperationKey", t."AvailableDelta", t."HeldDelta"
                FROM "WalletTransactions" t JOIN "DepositHolds" h ON t."DepositHoldId" = h."Id"
                WHERE t."Id" = ? AND t."UserId" = h."UserId"
                """, result.get("transactionId").asLong()))
                .containsEntry("BorrowReference", request.borrowReference())
                .containsEntry("OriginalAmount", 50_000L)
                .containsEntry("RemainingAmount", 50_000L)
                .containsEntry("ClosedAt", null)
                .containsEntry("Source", "BORROW")
                .containsEntry("Type", "HOLD")
                .containsEntry("OperationKey", request.operationKey())
                .containsEntry("AvailableDelta", -50_000L)
                .containsEntry("HeldDelta", 50_000L);
    }

    @Test
    void rejectsInsufficientBalanceWithoutReservingTheKeyOrReference() throws Exception {
        int userId = wallet(49L);
        var request = request(userId, "50");
        failure(submit(request), 409, "INSUFFICIENT_WALLET_BALANCE");
        assertWallet(userId, 49, 0, 0);

        jdbc.update("UPDATE \"Wallets\" SET \"AvailableBalance\" = 50 WHERE \"UserId\" = ?", userId);
        success(submit(request), request.amount());
        assertWallet(userId, 0, 50, 1);
    }

    @Test
    void rejectsMissingWalletForBothExistingAndUnknownUsers() throws Exception {
        int userId = wallet(null);
        failure(submit(request(userId, "1")), 404, "WALLET_NOT_FOUND");
        failure(submit(request(Integer.MAX_VALUE, "1")), 404, "WALLET_NOT_FOUND");
        assertThat(countRows("DepositHolds", userId)).isZero();
        assertThat(countRows("WalletTransactions", userId)).isZero();
    }

    @Test
    void replaysCommittedHoldAndRejectsConflictingRequests() throws Exception {
        int userId = wallet(100L);
        int otherUserId = wallet(100L);
        var original = request(userId, "50");
        var first = success(submit(original), "50");
        assertThat(success(submit(original), "50")).isEqualTo(first);
        failure(submit(new DepositAmountRequest(userId, original.borrowReference(), original.operationKey(), "51")),
                409, "IDEMPOTENCY_CONFLICT");
        failure(submit(new DepositAmountRequest(otherUserId, original.borrowReference(), original.operationKey(), "50")),
                409, "IDEMPOTENCY_CONFLICT");
        failure(submit(new DepositAmountRequest(userId, key(), original.operationKey(), "50")),
                409, "IDEMPOTENCY_CONFLICT");
        failure(submit(new DepositAmountRequest(otherUserId, original.borrowReference(), key(), "50")),
                409, "DEPOSIT_HOLD_ALREADY_EXISTS");
        assertWallet(userId, 50, 50, 1);
        assertWallet(otherUserId, 100, 0, 0);
    }

    @Test
    void replaysOriginalDeltasAfterDepositCloses() throws Exception {
        int userId = wallet(100L);
        var request = new DepositAmountRequest(userId, " " + key() + " ", key(), "60");
        var original = success(submit(request), "60");
        var release = new ReleaseDepositRequest(userId, request.borrowReference(), " " + key() + " ");
        var released = releaseSuccess(submitRelease(release), 60);
        assertThat(releaseSuccess(submitRelease(release), 60)).isEqualTo(released);
        failure(submitRelease(new ReleaseDepositRequest(userId, request.borrowReference(), key())),
                409, "DEPOSIT_HOLD_ALREADY_CLOSED");
        assertThat(jdbc.queryForMap("""
                SELECT h."OriginalAmount", h."RemainingAmount", h."ClosedAt",
                       t."Type", t."Source", t."OperationKey", t."AvailableDelta", t."HeldDelta"
                FROM "WalletTransactions" t JOIN "DepositHolds" h ON h."Id" = t."DepositHoldId"
                WHERE t."Id" = ? AND t."UserId" = h."UserId"
                """, released.get("transactionId").asLong()))
                .containsEntry("OriginalAmount", 60L)
                .containsEntry("RemainingAmount", 0L)
                .hasEntrySatisfying("ClosedAt", value -> assertThat(value).isNotNull())
                .containsEntry("Type", "RELEASE")
                .containsEntry("Source", "BORROW")
                .containsEntry("OperationKey", release.operationKey())
                .containsEntry("AvailableDelta", 60L)
                .containsEntry("HeldDelta", -60L);
        assertThat(success(submit(request), "60")).isEqualTo(original);
        assertThat(countRows("DepositHolds", userId)).isEqualTo(1);
        assertThat(countRows("WalletTransactions", userId)).isEqualTo(2);
        assertThat(balances(userId)).isEqualTo(List.of(100L, 0L));
    }

    @ParameterizedTest
    @ValueSource(longs = {20, 60})
    void releasesOnlyTheRemainingAmountAfterDeduction(long deducted) throws Exception {
        int userId = wallet(150L);
        var request = request(userId, "60");
        var otherHold = request(userId, "50");
        success(submit(request), "60");
        success(submit(otherHold), "50");
        long remaining = 60 - deducted;
        var deduct = deductRequest(request, deducted);
        var result = deductSuccess(submit(DEDUCT_PATH, deduct), deducted);
        assertThat(balances(userId)).containsExactly(40L, 110L - deducted);
        assertThat(jdbc.queryForMap("""
                SELECT h."OriginalAmount", h."RemainingAmount", h."ClosedAt",
                       t."Type", t."Source", t."OperationKey", t."AvailableDelta", t."HeldDelta"
                FROM "WalletTransactions" t JOIN "DepositHolds" h ON h."Id" = t."DepositHoldId"
                WHERE t."Id" = ? AND t."UserId" = h."UserId" AND h."BorrowReference" = ?
                """, result.path("transactionId").asLong(), request.borrowReference()))
                .containsEntry("OriginalAmount", 60L).containsEntry("RemainingAmount", remaining)
                .hasEntrySatisfying("ClosedAt", value -> assertThat(value == null).isEqualTo(remaining > 0))
                .containsEntry("Type", "DEDUCT").containsEntry("Source", "BORROW")
                .containsEntry("OperationKey", deduct.operationKey())
                .containsEntry("AvailableDelta", 0L).containsEntry("HeldDelta", -deducted);

        var response = submitRelease(releaseRequest(request));
        if (remaining == 0) {
            failure(response, 409, "DEPOSIT_HOLD_ALREADY_CLOSED");
        } else {
            releaseSuccess(response, remaining);
        }
        assertThat(balances(userId)).containsExactly(40 + remaining, 50L);
        assertThat(countRows("WalletTransactions", userId)).isEqualTo(remaining == 0 ? 3 : 4);
        assertThat(jdbc.queryForMap("""
                SELECT "RemainingAmount", "ClosedAt" FROM "DepositHolds" WHERE "BorrowReference" = ?
                """, otherHold.borrowReference())).containsEntry("RemainingAmount", 50L).containsEntry("ClosedAt", null);
        assertThat(deductSuccess(submit(DEDUCT_PATH, deduct), deducted)).isEqualTo(result);
        failure(submit(DEDUCT_PATH, deductRequest(request, 1)), 409, "DEPOSIT_HOLD_ALREADY_CLOSED");
    }

    @Test
    void deductRejectsMoreThanTheSelectedDepositEvenWhenOtherFundsAreHeld() throws Exception {
        int userId = wallet(100L);
        var hold = request(userId, "40");
        success(submit(hold), "40");
        success(submit(request(userId, "50")), "50");
        deductSuccess(submit(DEDUCT_PATH, deductRequest(hold, 10)), 10);
        var before = jdbc.queryForMap("SELECT * FROM \"Wallets\" WHERE \"UserId\" = ?", userId);
        var deduction = deductRequest(hold, 31);

        insufficientHeldAmount(submit(DEDUCT_PATH, deduction), "30");
        assertThat(jdbc.queryForMap("SELECT * FROM \"Wallets\" WHERE \"UserId\" = ?", userId)).isEqualTo(before);
        assertThat(jdbc.queryForMap("""
                SELECT "RemainingAmount", "ClosedAt" FROM "DepositHolds" WHERE "BorrowReference" = ?
                """, hold.borrowReference())).containsEntry("RemainingAmount", 30L).containsEntry("ClosedAt", null);
        assertThat(countRows("WalletTransactions", userId)).isEqualTo(3);
        deductSuccess(submit(DEDUCT_PATH, deductRequest(hold, 30)), 30);
        failure(submit(DEDUCT_PATH, deduction), 409, "DEPOSIT_HOLD_ALREADY_CLOSED");
    }

    @Test
    void deductReportsMissingWalletAndMissingOrForeignDeposit() throws Exception {
        int owner = wallet(100L);
        int other = wallet(100L);
        var hold = request(owner, "60");
        success(submit(hold), "60");

        failure(submit(DEDUCT_PATH, new DepositAmountRequest(wallet(null), hold.borrowReference(), key(), "1")),
                404, "WALLET_NOT_FOUND");
        failure(submit(DEDUCT_PATH, new DepositAmountRequest(Integer.MAX_VALUE, hold.borrowReference(), key(), "1")),
                404, "WALLET_NOT_FOUND");
        failure(submit(DEDUCT_PATH, new DepositAmountRequest(owner, key(), key(), "1")), 404, "DEPOSIT_HOLD_NOT_FOUND");
        failure(submit(DEDUCT_PATH, new DepositAmountRequest(other, hold.borrowReference(), key(), "1")),
                404, "DEPOSIT_HOLD_NOT_FOUND");
        assertWallet(owner, 40, 60, 1);
        assertWallet(other, 100, 0, 0);
    }

    @Test
    void deductRejectsReusingKeysForOtherOperationsOwnersReferencesOrAmounts() throws Exception {
        int owner = wallet(100L);
        var hold = request(owner, "60");
        success(submit(hold), "60");
        var deduct = deductRequest(hold, 20);
        deductSuccess(submit(DEDUCT_PATH, deduct), 20);
        var release = releaseRequest(hold);
        releaseSuccess(submitRelease(release), 40);

        for (var conflict : List.of(
                new DepositAmountRequest(owner, hold.borrowReference(), hold.operationKey(), "60"),
                new DepositAmountRequest(owner, hold.borrowReference(), release.operationKey(), "40"),
                new DepositAmountRequest(owner, key(), deduct.operationKey(), "20"),
                new DepositAmountRequest(Integer.MAX_VALUE, hold.borrowReference(), deduct.operationKey(), "20"),
                new DepositAmountRequest(owner, hold.borrowReference(), deduct.operationKey(), "21"))) {
            failure(submit(DEDUCT_PATH, conflict), 409, "IDEMPOTENCY_CONFLICT");
        }
        failure(submitRelease(new ReleaseDepositRequest(owner, hold.borrowReference(), deduct.operationKey())),
                409, "IDEMPOTENCY_CONFLICT");
        assertThat(balances(owner)).containsExactly(80L, 0L);
        assertThat(countRows("WalletTransactions", owner)).isEqualTo(3);
    }

    @Test
    void deductRollsBackWalletAndClosureAndAllowsRetryWhenLedgerWriteFails() throws Exception {
        int owner = wallet(100L);
        var hold = request(owner, "60");
        success(submit(hold), "60");
        var deduct = deductRequest(hold, 60);
        var walletBefore = jdbc.queryForMap("SELECT * FROM \"Wallets\" WHERE \"UserId\" = ?", owner);
        var holdBefore = jdbc.queryForMap("SELECT * FROM \"DepositHolds\" WHERE \"UserId\" = ?", owner);
        doThrow(new DataAccessResourceFailureException("fixture")).doCallRealMethod().when(deposits)
                .recordDeduction(eq(owner), anyLong(), eq(60L), eq(deduct.operationKey()));

        failure(submit(DEDUCT_PATH, deduct), 503, "SERVICE_UNAVAILABLE");
        assertThat(jdbc.queryForMap("SELECT * FROM \"Wallets\" WHERE \"UserId\" = ?", owner)).isEqualTo(walletBefore);
        assertThat(jdbc.queryForMap("SELECT * FROM \"DepositHolds\" WHERE \"UserId\" = ?", owner)).isEqualTo(holdBefore);
        assertThat(countRows("WalletTransactions", owner)).isEqualTo(1);
        deductSuccess(submit(DEDUCT_PATH, deduct), 60);
        assertThat(balances(owner)).containsExactly(40L, 0L);
        assertThat(countRows("WalletTransactions", owner)).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void concurrentDeductionsReplayOrSeeTheRemainingAmount(boolean sameKey) throws Exception {
        int userId = wallet(100L);
        var hold = request(userId, "60");
        success(submit(hold), "60");
        var first = deductRequest(hold, 40);
        var second = sameKey ? first : deductRequest(hold, 40);
        var pair = overlapDeduction(first, () -> submit(DEDUCT_PATH, second),
                sameKey ? "%pg_advisory_xact_lock%" : "SELECT \"AvailableBalance\"%FOR UPDATE%");
        var result = deductSuccess(pair.first(), 40);
        if (sameKey) {
            assertThat(deductSuccess(pair.second(), 40)).isEqualTo(result);
        } else {
            insufficientHeldAmount(pair.second(), "20");
        }
        assertThat(balances(userId)).containsExactly(40L, 20L);
        assertThat(countRows("WalletTransactions", userId)).isEqualTo(2);
    }

    @Test
    void releaseWaitsForDeductAndReturnsOnlyTheRemainder() throws Exception {
        int userId = wallet(100L);
        var hold = request(userId, "60");
        success(submit(hold), "60");
        var pair = overlapDeduction(deductRequest(hold, 20), () -> submitRelease(releaseRequest(hold)),
                "SELECT \"AvailableBalance\"%FOR UPDATE%");
        deductSuccess(pair.first(), 20);
        releaseSuccess(pair.second(), 40);
        assertThat(balances(userId)).containsExactly(80L, 0L);
        assertThat(countRows("WalletTransactions", userId)).isEqualTo(3);
    }

    @Test
    void releaseRejectsMissingWalletAndMissingOrForeignDeposit() throws Exception {
        int owner = wallet(100L);
        int otherUser = wallet(100L);
        var hold = request(owner, "60");
        success(submit(hold), "60");

        failure(submitRelease(new ReleaseDepositRequest(wallet(null), hold.borrowReference(), key())),
                404, "WALLET_NOT_FOUND");
        failure(submitRelease(new ReleaseDepositRequest(Integer.MAX_VALUE, hold.borrowReference(), key())),
                404, "WALLET_NOT_FOUND");
        failure(submitRelease(new ReleaseDepositRequest(owner, key(), key())), 404, "DEPOSIT_HOLD_NOT_FOUND");
        failure(submitRelease(new ReleaseDepositRequest(otherUser, hold.borrowReference(), key())),
                404, "DEPOSIT_HOLD_NOT_FOUND");
        assertWallet(owner, 40, 60, 1);
        assertWallet(otherUser, 100, 0, 0);
    }

    @Test
    void releaseRejectsReusingKeysForOtherOperationsOwnersOrReferences() throws Exception {
        int owner = wallet(100L);
        int otherUser = wallet(100L);
        var hold = request(owner, "60");
        success(submit(hold), "60");
        failure(submitRelease(new ReleaseDepositRequest(owner, hold.borrowReference(), hold.operationKey())),
                409, "IDEMPOTENCY_CONFLICT");
        var release = releaseRequest(hold);
        releaseSuccess(submitRelease(release), 60);
        failure(submitRelease(new ReleaseDepositRequest(otherUser, hold.borrowReference(), release.operationKey())),
                409, "IDEMPOTENCY_CONFLICT");
        failure(submitRelease(new ReleaseDepositRequest(owner, key(), release.operationKey())),
                409, "IDEMPOTENCY_CONFLICT");
        failure(submit(new DepositAmountRequest(owner, hold.borrowReference(), release.operationKey(), "60")),
                409, "IDEMPOTENCY_CONFLICT");
        assertThat(balances(owner)).containsExactly(100L, 0L);
        assertThat(countRows("WalletTransactions", owner)).isEqualTo(2);
        assertWallet(otherUser, 100, 0, 0);
    }

    @Test
    void releaseRollsBackWalletAndClosureAndAllowsRetryWhenLedgerWriteFails() throws Exception {
        int userId = wallet(100L);
        var hold = request(userId, "60");
        success(submit(hold), "60");
        var release = releaseRequest(hold);
        var originalWallet = jdbc.queryForMap("SELECT * FROM \"Wallets\" WHERE \"UserId\" = ?", userId);
        var originalHold = jdbc.queryForMap("SELECT * FROM \"DepositHolds\" WHERE \"UserId\" = ?", userId);
        doThrow(new DataAccessResourceFailureException("fixture")).doCallRealMethod().when(deposits)
                .recordRelease(eq(userId), anyLong(), eq(60L), eq(release.operationKey()));

        failure(submitRelease(release), 503, "SERVICE_UNAVAILABLE");
        assertWallet(userId, 40, 60, 1);
        assertThat(jdbc.queryForMap("SELECT * FROM \"Wallets\" WHERE \"UserId\" = ?", userId)).isEqualTo(originalWallet);
        assertThat(jdbc.queryForMap("SELECT * FROM \"DepositHolds\" WHERE \"UserId\" = ?", userId)).isEqualTo(originalHold);
        releaseSuccess(submitRelease(release), 60);
        assertThat(balances(userId)).containsExactly(100L, 0L);
        assertThat(countRows("WalletTransactions", userId)).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void concurrentReleasesMoveTheBalanceOnce(boolean sameKey) throws Exception {
        int userId = wallet(100L);
        var hold = request(userId, "60");
        success(submit(hold), "60");
        var first = releaseRequest(hold);
        var second = sameKey ? first : releaseRequest(hold);
        var entered = new CountDownLatch(1);
        var proceed = new CountDownLatch(1);
        doAnswer(call -> {
            entered.countDown();
            assertThat(proceed.await(10, TimeUnit.SECONDS)).isTrue();
            return call.callRealMethod();
        }).when(deposits).recordRelease(eq(userId), anyLong(), eq(60L), eq(first.operationKey()));
        var pair = overlap(() -> submitRelease(first), () -> submitRelease(second), entered, proceed,
                sameKey ? "%pg_advisory_xact_lock%" : "SELECT \"AvailableBalance\"%FOR UPDATE%");
        var original = releaseSuccess(pair.first(), 60);
        if (sameKey) {
            assertThat(releaseSuccess(pair.second(), 60)).isEqualTo(original);
        } else {
            failure(pair.second(), 409, "DEPOSIT_HOLD_ALREADY_CLOSED");
        }
        assertThat(balances(userId)).containsExactly(100L, 0L);
        assertThat(countRows("WalletTransactions", userId)).isEqualTo(2);
    }

    @Test
    void rollsBackWhenLedgerWriteFails() throws Exception {
        int userId = wallet(100L);
        var request = request(userId, "60");
        doThrow(new DataAccessResourceFailureException("fixture")).when(deposits)
                .recordHold(eq(userId), anyLong(), eq(60L), eq(request.operationKey()));
        failure(submit(request), 503, "SERVICE_UNAVAILABLE");
        assertWallet(userId, 100, 0, 0);
    }

    @Test
    void concurrentIdenticalRequestsReturnTheSameTransaction() throws Exception {
        int userId = wallet(100L);
        var request = request(userId, "60");
        var pair = overlap(request, request, "%pg_advisory_xact_lock%");
        assertThat(success(pair.second(), "60")).isEqualTo(success(pair.first(), "60"));
        assertWallet(userId, 40, 60, 1);
    }

    @Test
    void concurrentDifferentWalletsCannotHoldTheSameReference() throws Exception {
        int firstUserId = wallet(100L);
        int secondUserId = wallet(100L);
        var first = request(firstUserId, "60");
        var second = new DepositAmountRequest(secondUserId, first.borrowReference(), key(), "60");
        var pair = overlap(first, second, "INSERT INTO \"DepositHolds\"%");
        success(pair.first(), "60");
        failure(pair.second(), 409, "DEPOSIT_HOLD_ALREADY_EXISTS");
        assertWallet(firstUserId, 40, 60, 1);
        assertWallet(secondUserId, 100, 0, 0);
    }

    @Test
    void concurrentDifferentHoldsCannotOverspendOneWallet() throws Exception {
        int userId = wallet(100L);
        var pair = overlap(request(userId, "60"), request(userId, "60"), "SELECT \"AvailableBalance\"%FOR UPDATE%");
        success(pair.first(), "60");
        failure(pair.second(), 409, "INSUFFICIENT_WALLET_BALANCE");
        assertWallet(userId, 40, 60, 1);
    }

    @Test
    void acceptsBigintMaximumAndPreservesReferenceAndKey() throws Exception {
        int userId = wallet(Long.MAX_VALUE);
        var request = new DepositAmountRequest(userId, " " + key() + " ", " " + key() + " ", Long.toString(Long.MAX_VALUE));
        var original = success(submit(request), request.amount());
        assertThat(success(submit(request), request.amount())).isEqualTo(original);
        assertThat(jdbc.queryForObject("SELECT \"BorrowReference\" FROM \"DepositHolds\" WHERE \"UserId\" = ?",
                String.class, userId)).isEqualTo(request.borrowReference());
        assertThat(jdbc.queryForObject("SELECT \"OperationKey\" FROM \"WalletTransactions\" WHERE \"UserId\" = ?",
                String.class, userId)).isEqualTo(request.operationKey());
        assertWallet(userId, 0, Long.MAX_VALUE, 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"userId":0,"borrowReference":"ref","operationKey":"key","amount":"1"}""",
            """
            {"userId":1,"borrowReference":" ","operationKey":"key","amount":"1"}""",
            """
            {"userId":1,"borrowReference":"ref","operationKey":"key\\u0000","amount":"1"}""",
            """
            {"userId":1,"borrowReference":"ref","operationKey":"key","amount":"0"}""",
            """
            {"userId":1,"borrowReference":"ref","operationKey":"key","amount":"9223372036854775808"}""",
            """
            {"userId":1,"borrowReference":"ref","operationKey":"key","amount":100}""",
            """
            {"userId":1,"borrowReference":"ref","operationKey":"key"}""",
            """
            {"userId":1,"borrowReference":"ref","operationKey":"key","amount":"1","source":"BORROW"}"""
    })
    void rejectsInvalidJsonPayload(String json) throws Exception {
        for (String path : List.of(PATH, DEDUCT_PATH)) {
            var response = mvc.perform(post(path).header(KEY_HEADER, BORROW_KEY).contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest()).andExpect(header().string("Cache-Control", "no-store")).andReturn();
            assertThat(read(response).path("messageCode").asText()).isEqualTo("VALIDATION_ERROR");
        }
    }

    @Test
    void trustAppliesOnlyToImplementedDepositPathsAndKeepsHttpProtocolErrors() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "POST"));
        mvc.perform(post(PATH).header(KEY_HEADER, BORROW_KEY).contentType(MediaType.TEXT_PLAIN).content("test"))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(get(RELEASE_PATH)).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Cache-Control", "no-store")).andExpect(header().string("Allow", "POST"));
        mvc.perform(post(RELEASE_PATH).header(KEY_HEADER, BORROW_KEY).contentType(MediaType.TEXT_PLAIN).content("test"))
                .andExpect(status().isUnsupportedMediaType()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(DEDUCT_PATH)).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Cache-Control", "no-store")).andExpect(header().string("Allow", "POST"));
        mvc.perform(post(DEDUCT_PATH).header(KEY_HEADER, BORROW_KEY).contentType(MediaType.TEXT_PLAIN).content("test"))
                .andExpect(status().isUnsupportedMediaType()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(post("/api/v1/internal/wallet/other")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"userId":0,"borrowReference":"ref","operationKey":"key"}""",
            """
            {"userId":1,"borrowReference":" ","operationKey":"key"}""",
            """
            {"userId":1,"borrowReference":"ref","operationKey":"key\\u0000"}""",
            """
            {"userId":1,"borrowReference":"ref","operationKey":" "}""",
            """
            {"userId":1,"borrowReference":"ref"}""",
            """
            {"userId":1,"borrowReference":"ref","operationKey":"key","amount":"1"}"""
    })
    void releaseRejectsInvalidJsonPayload(String json) throws Exception {
        var response = mvc.perform(post(RELEASE_PATH).header(KEY_HEADER, BORROW_KEY).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest()).andExpect(header().string("Cache-Control", "no-store")).andReturn();
        assertThat(read(response).path("messageCode").asText()).isEqualTo("VALIDATION_ERROR");
    }

    private RequestPair overlap(DepositAmountRequest first, DepositAmountRequest second, String blockingQuery) throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(call -> {
            entered.countDown();
            assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
            return call.callRealMethod();
        }).when(deposits).recordHold(eq(first.userId()), anyLong(), eq(Long.parseLong(first.amount())), eq(first.operationKey()));
        return overlap(() -> submit(first), () -> submit(second), entered, release, blockingQuery);
    }

    private RequestPair overlapDeduction(DepositAmountRequest first, Callable<MvcResult> second, String blockingQuery)
            throws Exception {
        var entered = new CountDownLatch(1);
        var proceed = new CountDownLatch(1);
        doAnswer(call -> {
            entered.countDown();
            assertThat(proceed.await(10, TimeUnit.SECONDS)).isTrue();
            return call.callRealMethod();
        }).when(deposits).recordDeduction(eq(first.userId()), anyLong(), eq(Long.parseLong(first.amount())),
                eq(first.operationKey()));
        return overlap(() -> submit(DEDUCT_PATH, first), second, entered, proceed, blockingQuery);
    }

    private RequestPair overlap(Callable<MvcResult> first, Callable<MvcResult> second, CountDownLatch entered,
                                CountDownLatch proceed, String blockingQuery) throws Exception {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var firstResponse = executor.submit(first);
            try {
                assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
                var secondResponse = executor.submit(second);
                awaitDatabaseLock(blockingQuery);
                assertThat(secondResponse.isDone()).isFalse();
                proceed.countDown();
                return new RequestPair(firstResponse.get(10, TimeUnit.SECONDS), secondResponse.get(10, TimeUnit.SECONDS));
            } finally {
                proceed.countDown();
            }
        }
    }

    private void awaitDatabaseLock(String query) throws InterruptedException {
        var deadline = Instant.now().plus(Duration.ofSeconds(5));
        while (Instant.now().isBefore(deadline)) {
            if (Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE datname = current_database()
                        AND wait_event_type = 'Lock' AND query LIKE ?)
                    """, Boolean.class, query))) return;
            Thread.sleep(25);
        }
        throw new AssertionError("Không thấy request chờ khóa PostgreSQL: " + query);
    }

    private MvcResult submit(DepositAmountRequest request) throws Exception {
        return submit(PATH, request);
    }

    private MvcResult submitRelease(ReleaseDepositRequest request) throws Exception {
        return submit(RELEASE_PATH, request);
    }

    private MvcResult submit(String path, Object request) throws Exception {
        return mvc.perform(post(path).header(KEY_HEADER, BORROW_KEY).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
    }

    private JsonNode success(MvcResult response, String amount) throws Exception {
        return success(response, SUCCESS, "-" + amount, amount);
    }

    private JsonNode releaseSuccess(MvcResult response, long amount) throws Exception {
        return success(response, "WALLET_RELEASE_SUCCESS", Long.toString(amount), Long.toString(-amount));
    }

    private JsonNode deductSuccess(MvcResult response, long amount) throws Exception {
        return success(response, "WALLET_DEDUCT_SUCCESS", "0", Long.toString(-amount));
    }

    private void insufficientHeldAmount(MvcResult response, String remainingAmount) throws Exception {
        assertThat(response.getResponse().getStatus()).isEqualTo(409);
        var body = read(response);
        assertThat(body.path("success").asBoolean()).isFalse();
        assertThat(body.path("messageCode").asText()).isEqualTo("INSUFFICIENT_HELD_AMOUNT");
        assertThat(body.path("data").size()).isEqualTo(1);
        assertThat(body.at("/data/remainingAmount").stringValue()).isEqualTo(remainingAmount);
    }

    private JsonNode success(MvcResult response, String code, String availableDelta, String heldDelta) throws Exception {
        assertThat(response.getResponse().getStatus()).isEqualTo(200);
        var body = read(response);
        assertThat(body.path("success").asBoolean()).isTrue();
        assertThat(body.path("messageCode").asText()).isEqualTo(code);
        var data = body.path("data");
        assertThat(data.path("transactionId").isIntegralNumber()).isTrue();
        assertThat(data.path("transactionId").asLong()).isPositive();
        assertThat(data.path("availableDelta").stringValue()).isEqualTo(availableDelta);
        assertThat(data.path("heldDelta").stringValue()).isEqualTo(heldDelta);
        return data;
    }

    private void failure(MvcResult response, int status, String code) throws Exception {
        assertThat(response.getResponse().getStatus()).isEqualTo(status);
        var body = read(response);
        assertThat(body.path("success").asBoolean()).isFalse();
        assertThat(body.path("messageCode").asText()).isEqualTo(code);
        assertThat(body.path("data").isNull()).isTrue();
    }

    private JsonNode read(MvcResult response) throws Exception {
        return mapper.readTree(response.getResponse().getContentAsByteArray());
    }

    private int wallet(Long availableBalance) {
        String name = "hold-test-" + key();
        int userId = jdbc.queryForObject("""
                INSERT INTO "Users" ("UserName", "Email", "FullName") VALUES (?, ?, 'Hold Test') RETURNING "Id"
                """, Integer.class, name, name + "@example.com");
        fixtureIds.add(userId);
        if (availableBalance != null) {
            jdbc.update("INSERT INTO \"Wallets\" (\"UserId\", \"AvailableBalance\") VALUES (?, ?)", userId, availableBalance);
        }
        return userId;
    }

    private void assertWallet(int userId, long available, long held, int entries) {
        assertThat(balances(userId)).isEqualTo(List.of(available, held));
        assertThat(countRows("DepositHolds", userId)).isEqualTo(entries);
        assertThat(countRows("WalletTransactions", userId)).isEqualTo(entries);
    }

    private List<Long> balances(int userId) {
        return jdbc.queryForObject("""
                SELECT "AvailableBalance", "HeldBalance" FROM "Wallets" WHERE "UserId" = ?
                """, (row, index) -> List.of(row.getLong(1), row.getLong(2)), userId);
    }

    private int countRows(String table, int userId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM \"" + table + "\" WHERE \"UserId\" = ?", Integer.class, userId);
    }

    private DepositAmountRequest request(int userId, String amount) {
        return new DepositAmountRequest(userId, key(), key(), amount);
    }

    private ReleaseDepositRequest releaseRequest(DepositAmountRequest hold) {
        return new ReleaseDepositRequest(hold.userId(), hold.borrowReference(), key());
    }

    private DepositAmountRequest deductRequest(DepositAmountRequest hold, long amount) {
        return new DepositAmountRequest(hold.userId(), hold.borrowReference(), key(), Long.toString(amount));
    }

    private String key() { return UUID.randomUUID().toString(); }

    private record RequestPair(MvcResult first, MvcResult second) {}
}
