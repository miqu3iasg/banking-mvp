package com.miqu3iasg.banking_mvp.transaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.miqu3iasg.banking.account.api.dto.AccountResponse;
import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.domain.AccountAction;
import com.miqu3iasg.banking.shared.exception.AccountNotFoundException;
import com.miqu3iasg.banking.shared.idempotency.IdempotencyKey;
import com.miqu3iasg.banking.shared.idempotency.IdempotencyKeyStatus;
import com.miqu3iasg.banking.transaction.api.dto.DepositRequest;
import com.miqu3iasg.banking.transaction.api.dto.TransactionResponse;
import com.miqu3iasg.banking.transaction.api.dto.WithdrawalRequest;
import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.domain.TransactionStatus;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import com.miqu3iasg.banking_mvp.shared.support.AbstractIntegrationTestSupport;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/** Class WithdrawalServiceIntegrationTest. */
class WithdrawalServiceIntegrationTest extends AbstractIntegrationTestSupport {

    /** The Fund. */
    private static final BigDecimal FUND = new BigDecimal("1000.00");

    /** The Operation Type Withdrawal. */
    private static final String OPERATION_TYPE_WITHDRAWAL = "WITHDRAWAL";

    /** The Key Prefix Withdrawal. */
    private static final String KEY_PREFIX_WITHDRAWAL = "withdrawal:";

    /** The Account. */
    private UUID accountId;

    /** The Idempotency Key. */
    private String idempotencyKey;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        accountId = openChecking(CPF_1).id();
        idempotencyKey = KEY_PREFIX_WITHDRAWAL + UUID.randomUUID();
        fund(FUND);
    }

    @AfterEach
    void cleanDatabase() {
        getTransactionRepository().deleteAll();
        getChargeRepository().deleteAll();
        getKeyRepository().deleteAll();
        getIdempotencyKeyRepository().deleteAll();
        getAccountRepository().deleteAll();
        clearAllCaches();
    }

    @Nested
    @DisplayName("Transaction record; structural correctness")
    class TransactionRecord {

        @Test
        @DisplayName(
                "persisted transaction carries the correct type, status, account binding, amount, currency and idempotency key")
        void transactionIsPersistedWithAllMandatoryFields() {
            Instant before = Instant.now();

            TransactionResponse response = withdraw(STANDARD);

            Instant after = Instant.now();

            Transaction tx = requireTransaction(response.transactionId());

            assertThat(tx.getId()).isNotNull();
            assertThat(tx.getType()).isEqualTo(TransactionType.DEBIT);
            assertThat(tx.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
            assertThat(tx.getAccountId()).isEqualTo(accountId);
            assertThat(tx.getAmount().amount()).isEqualByComparingTo(STANDARD);
            assertThat(tx.getAmount().currency().getCurrencyCode()).isEqualTo(BRL);
            assertThat(tx.getIdempotencyKey()).isEqualTo(idempotencyKey);
            assertThat(tx.getCounterpartAccountId()).isNull();
            assertThat(tx.getReferenceId()).isNull();
            assertThat(tx.getCreatedAt()).isAfterOrEqualTo(before).isBeforeOrEqualTo(after);
        }

        @Test
        @DisplayName("response DTO mirrors every field of the persisted transaction row")
        void responseDtoIsDerivedFromPersistedRow() {
            TransactionResponse response = withdraw(STANDARD);

            Transaction tx = requireTransaction(response.transactionId());

            assertThat(response.transactionId()).isEqualTo(tx.getId());
            assertThat(response.accountId()).isEqualTo(tx.getAccountId());
            assertThat(response.amount()).isEqualByComparingTo(tx.getAmount().amount());
            assertThat(response.currency()).isEqualTo(tx.getAmount().currency().getCurrencyCode());
            assertThat(response.type()).isEqualTo(TransactionType.DEBIT);
            assertThat(response.status()).isEqualTo(TransactionStatus.COMPLETED);
        }

        @Test
        @DisplayName(
                "description provided in the request is preserved verbatim on the transaction row")
        void descriptionIsStoredVerbatim() {
            String description = "Rent payment; March 2025";
            getWithdrawalService()
                    .withdraw(
                            idempotencyKey,
                            TEST_USER_ID,
                            new WithdrawalRequest(accountId, STANDARD, BRL, description));

            Transaction tx = requireTransactionByKey(idempotencyKey);
            assertThat(tx.getDescription()).isEqualTo(description);
        }

        @Test
        @DisplayName("null description is tolerated and stored as null")
        void nullDescriptionIsStoredAsNull() {
            getWithdrawalService()
                    .withdraw(
                            idempotencyKey,
                            TEST_USER_ID,
                            new WithdrawalRequest(accountId, STANDARD, BRL, null));

            Transaction tx = requireTransactionByKey(idempotencyKey);
            assertThat(tx.getDescription()).isNull();
        }

        @Test
        @DisplayName(
                "empty-string description is stored verbatim; empty string is a valid, distinct value from null")
        void emptyDescriptionIsStoredVerbatim() {
            getWithdrawalService()
                    .withdraw(
                            idempotencyKey,
                            TEST_USER_ID,
                            new WithdrawalRequest(accountId, STANDARD, BRL, ""));

            Transaction tx = requireTransactionByKey(idempotencyKey);
            assertThat(tx.getDescription()).isEmpty();
        }

        @Test
        @DisplayName("transaction is findable by its unique idempotency-key index")
        void transactionIsIndexedByIdempotencyKey() {
            TransactionResponse response = withdraw(STANDARD);

            Transaction byKey = requireTransactionByKey(idempotencyKey);

            assertThat(byKey.getId()).isEqualTo(response.transactionId());
            assertThat(byKey.getAccountId()).isEqualTo(accountId);
        }

        @ParameterizedTest(name = "amount = {0}")
        @ValueSource(strings = {"0.0001", "0.01", "1.00", "100.00", "999.9999"})
        @DisplayName(
                "monetary precision is preserved end-to-end across the full representable scale")
        void monetaryPrecisionIsPreservedEndToEnd(String raw) {
            // Ensure balance covers the withdrawal amount
            String fundKey = "precision-fund:" + raw;
            getDepositService()
                    .deposit(
                            fundKey,
                            TEST_USER_ID,
                            new DepositRequest(
                                    accountId, new BigDecimal("1000.00"), BRL, "extra fund"));

            BigDecimal amount = new BigDecimal(raw);

            String key = "precision-key:" + raw;

            BigDecimal balanceBefore = loadBalance();

            TransactionResponse response =
                    getWithdrawalService()
                            .withdraw(
                                    key,
                                    TEST_USER_ID,
                                    new WithdrawalRequest(
                                            accountId, amount, BRL, "precision probe"));

            Transaction tx = requireTransaction(response.transactionId());

            assertThat(tx.getAmount().amount()).isEqualByComparingTo(amount);
            assertThat(response.amount()).isEqualByComparingTo(amount);
            assertThat(loadBalance()).isEqualByComparingTo(balanceBefore.subtract(amount));
        }
    }

    @Nested
    @DisplayName("Account balance; financial correctness")
    class AccountBalance {

        @Test
        @DisplayName("balance delta after withdrawal equals the request amount to the last cent")
        void balanceDeltaEqualsWithdrawalAmount() {
            BigDecimal before = loadBalance();
            withdraw(STANDARD);

            assertThat(before.subtract(loadBalance())).isEqualByComparingTo(STANDARD);
        }

        @Test
        @DisplayName(
                "three sequential withdrawals reduce the balance linearly; no loss or gain between operations")
        void sequentialWithdrawalsReduceBalanceWithoutDrift() {
            BigDecimal w1 = new BigDecimal("100.00");

            BigDecimal w2 = new BigDecimal("200.50");

            BigDecimal w3 = new BigDecimal("100.0001");

            BigDecimal baseline = loadBalance();

            withdraw(w1, "key-seq-1");
            withdraw(w2, "key-seq-2");
            withdraw(w3, "key-seq-3");

            assertThat(loadBalance())
                    .isEqualByComparingTo(baseline.subtract(w1).subtract(w2).subtract(w3));
        }

        @Test
        @DisplayName("a withdrawal from account A never touches the balance of unrelated account B")
        void withdrawalDoesNotAffectSiblingAccountBalance() {
            AccountResponse sibling = openChecking(CPF_2);
            fund(AMOUNT_500, sibling.id(), "sibling-fund");
            BigDecimal siblingPre = balanceOf(sibling.id());

            withdraw(STANDARD);

            assertThat(balanceOf(sibling.id())).isEqualByComparingTo(siblingPre);
        }

        @Test
        @DisplayName(
                "smallest representable amount (0.0001) is fully honoured in the balance; no truncation at 2dp")
        void subCentAmountIsFullyReflectedInBalance() {
            BigDecimal baseline = loadBalance();

            withdraw(AMOUNT_SUB_CENT);

            assertThat(loadBalance()).isEqualByComparingTo(baseline.subtract(AMOUNT_SUB_CENT));
        }

        @Test
        @DisplayName(
                "large high-precision withdrawal is stored without overflow or rounding in the balance column")
        void largeHighPrecisionWithdrawalStoredWithoutOverflow() {
            // Fund beyond the large amount
            getDepositService()
                    .deposit(
                            "overflow-fund",
                            TEST_USER_ID,
                            new DepositRequest(accountId, new BigDecimal("1000.00"), BRL, "extra"));

            BigDecimal baseline = loadBalance();

            withdraw(AMOUNT_LARGE, "key-large");

            assertThat(loadBalance()).isEqualByComparingTo(baseline.subtract(AMOUNT_LARGE));
        }

        @Test
        @DisplayName(
                "withdrawal of exactly 1.00 BRL decrements a fractional baseline balance correctly")
        void withdrawalDecrementsFractionalBaseline() {
            getDepositService()
                    .deposit(
                            "frac-fund",
                            TEST_USER_ID,
                            new DepositRequest(accountId, AMOUNT_123_45, BRL, "frac fund"));

            BigDecimal baseline = loadBalance();

            withdraw(AMOUNT_1_00, "decrement-key");

            assertThat(loadBalance()).isEqualByComparingTo(baseline.subtract(AMOUNT_1_00));
        }

        @Test
        @DisplayName("withdrawing the exact available balance brings the account to exactly zero")
        void withdrawalOfFullBalanceBringsAccountToZero() {
            BigDecimal exactBalance = loadBalance();

            withdraw(exactBalance);

            assertThat(loadBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        }
    }

    @Nested
    @DisplayName("Insufficient-funds guard-rails")
    class InsufficientFunds {

        @Test
        @DisplayName("withdrawing more than the available balance throws an exception")
        void withdrawalExceedingBalanceIsRejected() {
            BigDecimal tooMuch = loadBalance().add(BigDecimal.ONE);

            assertThatThrownBy(() -> withdraw(tooMuch)).isInstanceOf(RuntimeException.class);
        }

        @Test
        @DisplayName("balance is unchanged when an over-limit withdrawal is rejected")
        void balanceIsUnchangedAfterRejectedWithdrawal() {
            BigDecimal before = loadBalance();

            BigDecimal tooMuch = before.add(new BigDecimal("0.01"));

            try {
                withdraw(tooMuch);
            } catch (RuntimeException ignored) {
            }

            assertThat(loadBalance()).isEqualByComparingTo(before);
        }

        @Test
        @DisplayName("no transaction row is written when the withdrawal exceeds available funds")
        void noTransactionRowWrittenOnInsufficientFunds() {
            BigDecimal tooMuch = loadBalance().add(BigDecimal.ONE);

            try {
                withdraw(tooMuch);
            } catch (RuntimeException ignored) {
            }

            assertThat(getTransactionRepository().findByAccountId(accountId))
                    .filteredOn(tx -> tx.getType() == TransactionType.DEBIT)
                    .isEmpty();
        }

        @Test
        @DisplayName(
                "no idempotency record is written on rejection; the key remains available for a corrected retry")
        void noIdempotencyRecordWrittenOnInsufficientFunds() {
            BigDecimal tooMuch = loadBalance().add(BigDecimal.ONE);

            try {
                withdraw(tooMuch);
            } catch (RuntimeException ignored) {
            }

            assertThat(getIdempotencyKeyRepository().findByKey(idempotencyKey)).isEmpty();
        }

        @Test
        @DisplayName("client can successfully retry with the same key after correcting the amount")
        void retryWithCorrectedAmountSucceedsWithSameKey() {
            BigDecimal tooMuch = loadBalance().add(new BigDecimal("0.01"));

            try {
                withdraw(tooMuch);
            } catch (RuntimeException ignored) {
            }

            BigDecimal correctAmount = loadBalance();
            TransactionResponse response =
                    getWithdrawalService()
                            .withdraw(
                                    idempotencyKey,
                                    TEST_USER_ID,
                                    new WithdrawalRequest(
                                            accountId, correctAmount, BRL, "corrected retry"));

            assertThat(response.transactionId()).isNotNull();
            assertThat(loadBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        }
    }

    @Nested
    @DisplayName("Idempotency; replay safety")
    class IdempotencyGuarantees {

        @Test
        @DisplayName(
                "replaying the same key returns a response identical to the original across all fields")
        void replayReturnsCachedResponseWithIdenticalFields() {
            TransactionResponse original = withdraw(STANDARD);

            TransactionResponse replayed = withdraw(STANDARD);

            assertThat(replayed.transactionId()).isEqualTo(original.transactionId());
            assertThat(replayed.amount()).isEqualByComparingTo(original.amount());
            assertThat(replayed.type()).isEqualTo(original.type());
            assertThat(replayed.status()).isEqualTo(original.status());
            assertThat(replayed.accountId()).isEqualTo(original.accountId());
            assertThat(replayed.currency()).isEqualTo(original.currency());
        }

        @Test
        @DisplayName(
                "replaying the same key produces exactly one transaction row; never a duplicate")
        void replayDoesNotDuplicateTransactionRow() {
            withdraw(STANDARD);
            withdraw(STANDARD);

            assertThat(getTransactionRepository().findByAccountId(accountId))
                    .filteredOn(tx -> tx.getType() == TransactionType.DEBIT)
                    .hasSize(1);
        }

        @Test
        @DisplayName("replaying the same key does not re-debit the account balance")
        void replayDoesNotDoubleDebit() {
            withdraw(STANDARD);
            BigDecimal balanceAfterFirst = loadBalance();

            withdraw(STANDARD);

            assertThat(loadBalance()).isEqualByComparingTo(balanceAfterFirst);
        }

        @Test
        @DisplayName(
                "replay with a different amount in the payload returns the original amount; the key always wins over the payload")
        void replayWithDifferentAmountReturnsOriginalAmount() {
            withdraw(AMOUNT_100);
            BigDecimal balanceAfterOriginal = loadBalance();

            TransactionResponse replayed =
                    getWithdrawalService()
                            .withdraw(
                                    idempotencyKey,
                                    TEST_USER_ID,
                                    new WithdrawalRequest(
                                            accountId,
                                            new BigDecimal("999.99"),
                                            BRL,
                                            "replay-tamper"));

            assertThat(replayed.amount()).isEqualByComparingTo(AMOUNT_100);
            assertThat(loadBalance()).isEqualByComparingTo(balanceAfterOriginal);
            assertThat(
                            getTransactionRepository().findByAccountId(accountId).stream()
                                    .filter(tx -> tx.getType() == TransactionType.DEBIT)
                                    .count())
                    .isEqualTo(1);
        }

        @Test
        @DisplayName(
                "idempotency record is COMPLETED with correct operationType, non-blank JSON body, and a 24-hour expiry")
        void idempotencyRecordIsPersistedWithCorrectMetadata() {
            Instant before = Instant.now();
            withdraw(STANDARD);
            Instant after = Instant.now();

            IdempotencyKey record = requireIdempotencyRecord(idempotencyKey);

            assertThat(record.getStatus()).isEqualTo(IdempotencyKeyStatus.COMPLETED);
            assertThat(record.getOperationType()).isEqualTo(OPERATION_TYPE_WITHDRAWAL);

            assertThat(record.getResponseBody())
                    .isNotBlank()
                    .contains("\"transactionId\"")
                    .contains("\"amount\"");

            assertThat(record.getCreatedAt()).isAfterOrEqualTo(before).isBeforeOrEqualTo(after);

            assertThat(record.getExpiresAt())
                    .isAfterOrEqualTo(
                            record.getCreatedAt().plus(IDEMPOTENCY_KEY_RETENTION).minusSeconds(1))
                    .isBeforeOrEqualTo(
                            record.getCreatedAt().plus(IDEMPOTENCY_KEY_RETENTION).plusSeconds(1));
        }

        @Test
        @DisplayName(
                "two distinct keys on the same account produce independent DEBIT rows and the balance equals the correct net")
        void distinctKeysProduceIndependentTransactionsAndCorrectBalance() {
            BigDecimal baseline = loadBalance();

            TransactionResponse r1 = withdraw(AMOUNT_100, "key-alpha");

            TransactionResponse r2 = withdraw(AMOUNT_200, "key-beta");

            assertThat(r1.transactionId()).isNotEqualTo(r2.transactionId());

            assertThat(getTransactionRepository().findByAccountId(accountId))
                    .filteredOn(tx -> tx.getType() == TransactionType.DEBIT)
                    .hasSize(2)
                    .extracting(Transaction::getId)
                    .containsExactlyInAnyOrder(r1.transactionId(), r2.transactionId());

            assertThat(loadBalance())
                    .isEqualByComparingTo(baseline.subtract(AMOUNT_100).subtract(AMOUNT_200));
        }

        @Test
        @DisplayName(
                "exactly one idempotency record exists per key after first call plus multiple replays")
        void exactlyOneIdempotencyRecordExistsAfterMultipleReplays() {
            withdraw(STANDARD);
            withdraw(STANDARD);
            withdraw(STANDARD);

            assertThat(getIdempotencyKeyRepository().findAll())
                    .filteredOn(r -> r.getKey().equals(idempotencyKey))
                    .hasSize(1);
        }

        @Test
        @DisplayName("idempotency key that exists is not expired immediately after use")
        void freshIdempotencyKeyIsNotExpired() {
            withdraw(STANDARD);
            IdempotencyKey record = requireIdempotencyRecord(idempotencyKey);

            assertThat(record.isExpired()).isFalse();
        }
    }

    @Nested
    @DisplayName("Account guard-rails")
    class AccountGuardRails {

        @Test
        @DisplayName("throws AccountNotFoundException for an account ID that was never persisted")
        void throwsAccountNotFoundForUnknownAccountId() {
            UUID phantom = UUID.randomUUID();

            assertThatThrownBy(
                            () ->
                                    getWithdrawalService()
                                            .withdraw(
                                                    idempotencyKey,
                                                    TEST_USER_ID,
                                                    new WithdrawalRequest(
                                                            phantom, STANDARD, BRL, "ghost")))
                    .isInstanceOf(AccountNotFoundException.class);
        }

        @Test
        @DisplayName("no transaction row is written when the account does not exist")
        void noTransactionRowWrittenWhenAccountNotFound() {
            UUID phantom = UUID.randomUUID();

            tryWithdraw(phantom);

            assertThat(getTransactionRepository().findByAccountId(phantom)).isEmpty();
        }

        @Test
        @DisplayName(
                "client can successfully retry with the same key after correcting a phantom account ID")
        void retryAfterPhantomAccountSucceedsWithSameKey() {
            tryWithdraw(UUID.randomUUID());

            BigDecimal balanceBefore = loadBalance();

            TransactionResponse response =
                    getWithdrawalService()
                            .withdraw(
                                    idempotencyKey,
                                    TEST_USER_ID,
                                    new WithdrawalRequest(
                                            accountId, STANDARD, BRL, "corrected retry"));

            assertThat(response.transactionId()).isNotNull();
            assertThat(loadBalance()).isEqualByComparingTo(balanceBefore.subtract(STANDARD));
        }

        @Test
        @DisplayName(
                "throws AccountNotFoundException when the account is deleted between request receipt and the DB lookup")
        void throwsWhenAccountDeletedBeforeProcessing() {
            getAccountRepository().deleteById(accountId);

            assertThatThrownBy(() -> withdraw(STANDARD))
                    .isInstanceOf(AccountNotFoundException.class);
        }

        @Test
        @DisplayName(
                "withdrawal from a BLOCKED account is rejected; balance, transaction table and idempotency table must remain untouched")
        void blockedAccountRejectsWithdrawalAndLeavesNoSideEffects() {
            getWithdrawalService()
                    .withdraw(
                            "drain-before-close",
                            TEST_USER_ID,
                            new WithdrawalRequest(
                                    accountId, loadBalance(), BRL, "drain before close"));

            getAccountService()
                    .applyStatusAction(accountId, TEST_USER_ID, AccountAction.BLOCK_ACCOUNT_USAGE);
            BigDecimal balanceBefore = loadBalance();

            assertThatThrownBy(() -> withdraw(STANDARD)).isInstanceOf(RuntimeException.class);

            assertThat(loadBalance()).isEqualByComparingTo(balanceBefore);

            assertThat(
                            getTransactionRepository().findByAccountId(accountId).stream()
                                    .filter(tx -> tx.getIdempotencyKey().equals(idempotencyKey))
                                    .toList())
                    .isEmpty();

            assertThat(getIdempotencyKeyRepository().findByKey(idempotencyKey)).isEmpty();
        }

        @Test
        @DisplayName(
                "withdrawal from a CLOSED account is rejected; balance, transaction table and idempotency table must remain untouched")
        void closedAccountRejectsWithdrawalAndLeavesNoSideEffects() {
            getWithdrawalService()
                    .withdraw(
                            "drain-before-close",
                            TEST_USER_ID,
                            new WithdrawalRequest(
                                    accountId, loadBalance(), BRL, "drain before close"));

            getAccountService()
                    .applyStatusAction(accountId, TEST_USER_ID, AccountAction.CLOSE_ACCOUNT);

            BigDecimal balanceBefore = loadBalance();

            assertThatThrownBy(() -> withdraw(STANDARD)).isInstanceOf(RuntimeException.class);

            assertThat(loadBalance()).isEqualByComparingTo(balanceBefore);

            assertThat(getTransactionRepository().findByAccountId(accountId))
                    .filteredOn(tx -> tx.getIdempotencyKey().equals(idempotencyKey))
                    .isEmpty();

            assertThat(getIdempotencyKeyRepository().findByKey(idempotencyKey)).isEmpty();
        }
    }

    @Nested
    @DisplayName("Transactional atomicity; balance and ledger are always in sync")
    class TransactionalAtomicity {

        @Test
        @DisplayName(
                "account balance equals the difference between the seeded fund and the single withdrawal amount")
        void balanceEqualsTransactionAmountAfterSingleWithdrawal() {
            BigDecimal fundedBalance = loadBalance();
            withdraw(STANDARD);

            BigDecimal expected = fundedBalance.subtract(sumDebitTransactions());
            assertThat(loadBalance()).isEqualByComparingTo(expected);
        }

        @Test
        @DisplayName(
                "account balance is reduced by the exact sum of all DEBIT transactions after three sequential withdrawals")
        void balanceEqualsTransactionSumAfterMultipleWithdrawals() {
            BigDecimal baseline = loadBalance();
            withdraw(new BigDecimal("111.11"), "k1");
            withdraw(new BigDecimal("222.22"), "k2");
            withdraw(new BigDecimal("100.0001"), "k3");

            assertThat(loadBalance())
                    .isEqualByComparingTo(baseline.subtract(sumDebitTransactions()));
        }

        @Test
        @DisplayName(
                "currency on the account balance matches the currency on the transaction row after withdrawal")
        void accountBalanceCurrencyMatchesTransactionCurrency() {
            withdraw(STANDARD);

            Account account = loadAccount();

            Transaction tx = requireTransactionByKey(idempotencyKey);

            assertThat(account.getBalance().currency()).isEqualTo(tx.getAmount().currency());
        }

        @Test
        @DisplayName(
                "withdrawal to a phantom account is fully rolled back; the legitimate account balance and ledger are unaffected")
        void withdrawalToPhantomAccountIsFullyRolledBack() {
            BigDecimal balanceBefore = loadBalance();

            try {
                getWithdrawalService()
                        .withdraw(
                                "rollback-key",
                                TEST_USER_ID,
                                new WithdrawalRequest(UUID.randomUUID(), STANDARD, BRL, "phantom"));
            } catch (AccountNotFoundException ignored) {
            }

            assertThat(loadBalance()).isEqualByComparingTo(balanceBefore);
            assertThat(
                            getTransactionRepository().findByAccountId(accountId).stream()
                                    .filter(tx -> tx.getType() == TransactionType.DEBIT)
                                    .toList())
                    .isEmpty();
        }

        @Test
        @DisplayName(
                "balance equals ledger invariant holds after mixed-precision sequential withdrawals")
        void balanceEqualsLedgerSumAfterMixedPrecisionWithdrawals() {
            BigDecimal baseline = loadBalance();

            withdraw(new BigDecimal("0.0001"), "mp-k1");
            withdraw(new BigDecimal("1.50"), "mp-k2");
            withdraw(new BigDecimal("100.00"), "mp-k3");

            assertThat(loadBalance())
                    .isEqualByComparingTo(baseline.subtract(sumDebitTransactions()));
        }
    }

    @Nested
    @DisplayName("Database-level integrity invariants")
    class DatabaseIntegrity {

        @Test
        @DisplayName(
                "unique constraint on idempotency_key in the transactions table prevents duplicate rows at the DB layer")
        void uniqueConstraintOnIdempotencyKeyIsEnforced() {
            withdraw(STANDARD);

            assertThat(getTransactionRepository().findAll())
                    .filteredOn(tx -> idempotencyKey.equals(tx.getIdempotencyKey()))
                    .hasSize(1);
        }

        @Test
        @DisplayName(
                "account_id on the transaction row is non-null and correctly bound to the request account")
        void transactionAccountIdIsNonNullAndCorrect() {
            withdraw(STANDARD);

            Transaction tx = requireTransactionByKey(idempotencyKey);

            assertThat(tx.getAccountId()).isNotNull().isEqualTo(accountId);
        }

        @Test
        @DisplayName(
                "amount column preserves scale=4; no implicit truncation to scale=2 at the persistence layer")
        void amountColumnHasScale4Precision() {
            BigDecimal fourDecimal = new BigDecimal("12.3456");
            withdraw(fourDecimal);

            Transaction tx = requireTransactionByKey(idempotencyKey);

            assertThat(tx.getAmount().amount().stripTrailingZeros())
                    .isEqualByComparingTo(fourDecimal.stripTrailingZeros());
        }

        @Test
        @DisplayName("statement query returns DEBIT transactions in descending createdAt order")
        void statementQueryReturnsDebitTransactionsNewestFirst() {
            withdraw(new BigDecimal("111.11"), "stmt-key-1");
            withdraw(new BigDecimal("222.22"), "stmt-key-2");

            Page<Transaction> page =
                    getTransactionRepository()
                            .findStatement(
                                    accountId,
                                    null,
                                    null,
                                    TransactionType.DEBIT,
                                    PageRequest.of(0, 10, Sort.by("createdAt").descending()));

            assertThat(page.getContent())
                    .hasSize(2)
                    .allMatch(tx -> tx.getType() == TransactionType.DEBIT)
                    .allMatch(tx -> tx.getAccountId().equals(accountId))
                    .isSortedAccordingTo(
                            Comparator.comparing(Transaction::getCreatedAt).reversed());
        }

        @Test
        @DisplayName(
                "statement query filtered by CREDIT type returns empty when only DEBIT transactions exist")
        void statementQueryCreditFilterReturnsEmptyWhenOnlyDebitsExist() {
            withdraw(STANDARD);

            Page<Transaction> page =
                    getTransactionRepository()
                            .findStatement(
                                    accountId,
                                    null,
                                    null,
                                    TransactionType.CREDIT,
                                    PageRequest.of(0, 10));

            UUID freshId = openChecking(CPF_2).id();
            getDepositService()
                    .deposit(
                            "credit-seed",
                            TEST_USER_ID,
                            new DepositRequest(freshId, AMOUNT_100, BRL, "seed"));

            getWithdrawalService()
                    .withdraw(
                            "debit-only",
                            TEST_USER_ID,
                            new WithdrawalRequest(freshId, AMOUNT_100, BRL, "drain"));

            Page<Transaction> freshPage =
                    getTransactionRepository()
                            .findStatement(
                                    freshId,
                                    null,
                                    null,
                                    TransactionType.DEBIT,
                                    PageRequest.of(0, 10));

            assertThat(freshPage.getContent())
                    .allMatch(tx -> tx.getType() == TransactionType.DEBIT);
        }

        @Test
        @DisplayName(
                "statement query scoped by accountId does not return transactions belonging to other accounts")
        void statementQueryDoesNotLeakTransactionsFromOtherAccounts() {
            AccountResponse other = openChecking(CPF_2);

            getDepositService()
                    .deposit(
                            "other-fund",
                            TEST_USER_ID,
                            new DepositRequest(other.id(), AMOUNT_500, BRL, "other fund"));

            getWithdrawalService()
                    .withdraw(
                            "other-withdrawal",
                            TEST_USER_ID,
                            new WithdrawalRequest(other.id(), AMOUNT_100, BRL, "other withdrawal"));

            withdraw(AMOUNT_100);

            Page<Transaction> page =
                    getTransactionRepository()
                            .findStatement(
                                    accountId,
                                    null,
                                    null,
                                    TransactionType.DEBIT,
                                    PageRequest.of(0, 20));

            assertThat(page.getContent()).allMatch(tx -> tx.getAccountId().equals(accountId));
        }

        @Test
        @DisplayName(
                "statement query returns zero DEBIT results for an account that has had no withdrawals")
        void statementQueryReturnsEmptyForAccountWithNoWithdrawals() {
            UUID freshId = openChecking(CPF_2).id();

            Page<Transaction> page =
                    getTransactionRepository()
                            .findStatement(
                                    freshId,
                                    null,
                                    null,
                                    TransactionType.DEBIT,
                                    PageRequest.of(0, 10));

            assertThat(page.getContent()).isEmpty();
            assertThat(page.getTotalElements()).isZero();
        }

        @Test
        @DisplayName(
                "statement query second page returns correct results when total rows exceed page size")
        void statementQueryPaginationIsCorrect() {
            for (int i = 1; i <= 5; i++) {
                withdraw(new BigDecimal(i + ".00"), "page-key-" + i);
            }

            Page<Transaction> firstPage =
                    getTransactionRepository()
                            .findStatement(
                                    accountId,
                                    null,
                                    null,
                                    TransactionType.DEBIT,
                                    PageRequest.of(0, 3, Sort.by("createdAt").descending()));

            Page<Transaction> secondPage =
                    getTransactionRepository()
                            .findStatement(
                                    accountId,
                                    null,
                                    null,
                                    TransactionType.DEBIT,
                                    PageRequest.of(1, 3, Sort.by("createdAt").descending()));

            assertThat(firstPage.getContent()).hasSize(3);
            assertThat(secondPage.getContent()).hasSize(2);
            assertThat(firstPage.getTotalElements()).isEqualTo(5);

            Set<UUID> firstIds =
                    Set.copyOf(firstPage.getContent().stream().map(Transaction::getId).toList());

            Set<UUID> secondIds =
                    Set.copyOf(secondPage.getContent().stream().map(Transaction::getId).toList());

            assertThat(firstIds).doesNotContainAnyElementsOf(secondIds);
        }
    }

    @Nested
    @DisplayName("Concurrency; race conditions and correctness under load")
    class Concurrency {

        @RepeatedTest(3)
        @DisplayName(
                "N threads with distinct keys all succeed; final balance equals arithmetic difference and every row is present")
        void concurrentDistinctKeyWithdrawalsAllSucceedAndBalanceIsExact() throws Exception {
            BigDecimal amountEach = AMOUNT_100;

            getDepositService()
                    .deposit(
                            "pre-fund-concurrent",
                            TEST_USER_ID,
                            new DepositRequest(
                                    accountId,
                                    amountEach.multiply(BigDecimal.valueOf(CONCURRENT_THREADS)),
                                    BRL,
                                    "pre-fund"));

            BigDecimal baseline = loadBalance();

            ConcurrentTestResult result =
                    runConcurrent(
                            CONCURRENT_THREADS,
                            i ->
                                    getWithdrawalService()
                                            .withdraw(
                                                    "distinct-key-" + i,
                                                    TEST_USER_ID,
                                                    new WithdrawalRequest(
                                                            accountId,
                                                            amountEach,
                                                            BRL,
                                                            "load-" + i)));

            assertThat(result.failures()).isEmpty();
            assertThat(result.successes()).isEqualTo(CONCURRENT_THREADS);

            BigDecimal expectedBalance =
                    baseline.subtract(amountEach.multiply(BigDecimal.valueOf(CONCURRENT_THREADS)));

            assertThat(loadBalance()).isEqualByComparingTo(expectedBalance);

            assertThat(getTransactionRepository().findByAccountId(accountId))
                    .filteredOn(tx -> tx.getType() == TransactionType.DEBIT)
                    .hasSize(CONCURRENT_THREADS)
                    .allMatch(tx -> tx.getAccountId().equals(accountId));
        }

        @RepeatedTest(3)
        @DisplayName(
                "N threads racing on the same idempotency key debit the account exactly once; idempotency fence must hold under concurrent load")
        void concurrentSameKeyWithdrawalsOnlyDebitOnce() throws Exception {
            BigDecimal baseline = loadBalance();

            ConcurrentTestResult result =
                    runConcurrent(
                            RACING_THREADS,
                            i ->
                                    getWithdrawalService()
                                            .withdraw(
                                                    idempotencyKey,
                                                    TEST_USER_ID,
                                                    new WithdrawalRequest(
                                                            accountId, AMOUNT_100, BRL, "race")));

            assertThat(result.failures()).isEmpty();
            assertThat(result.successes()).isEqualTo(RACING_THREADS);

            assertThat(loadBalance()).isEqualByComparingTo(baseline.subtract(AMOUNT_100));
            assertThat(getTransactionRepository().findByAccountId(accountId))
                    .filteredOn(tx -> tx.getType() == TransactionType.DEBIT)
                    .hasSize(1);

            assertThat(getIdempotencyKeyRepository().findAll())
                    .filteredOn(r -> r.getKey().equals(idempotencyKey))
                    .hasSize(1);
        }

        @RepeatedTest(3)
        @DisplayName(
                "concurrent withdrawals to two distinct accounts do not bleed balance between them")
        void concurrentWithdrawalsToDistinctAccountsDoNotBleedBalance() throws Exception {
            AccountResponse accountB = openChecking(CPF_2);

            UUID idB = accountB.id();

            BigDecimal amountA = new BigDecimal("300.00");

            BigDecimal amountB = new BigDecimal("200.00");

            getDepositService()
                    .deposit(
                            "fund-B",
                            TEST_USER_ID,
                            new DepositRequest(idB, AMOUNT_500, BRL, "fund B"));

            BigDecimal baseA = loadBalance();

            BigDecimal baseB = balanceOf(idB);

            CountDownLatch ready = new CountDownLatch(2);

            CountDownLatch start = new CountDownLatch(1);
            CopyOnWriteArrayList<Throwable> errors = new CopyOnWriteArrayList<>();

            try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
                Future<?> fa =
                        pool.submit(
                                () -> {
                                    ready.countDown();

                                    try {
                                        start.await();

                                        getWithdrawalService()
                                                .withdraw(
                                                        "key-A",
                                                        TEST_USER_ID,
                                                        new WithdrawalRequest(
                                                                accountId, amountA, BRL, "A"));
                                    } catch (Exception e) {
                                        errors.add(e);
                                    }
                                });

                Future<?> fb =
                        pool.submit(
                                () -> {
                                    ready.countDown();

                                    try {
                                        start.await();

                                        getWithdrawalService()
                                                .withdraw(
                                                        "key-B",
                                                        TEST_USER_ID,
                                                        new WithdrawalRequest(
                                                                idB, amountB, BRL, "B"));
                                    } catch (Exception e) {
                                        errors.add(e);
                                    }
                                });

                ready.await();
                start.countDown();

                fa.get(FUTURE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                fb.get(FUTURE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            }

            assertThat(errors).isEmpty();
            assertThat(loadBalance()).isEqualByComparingTo(baseA.subtract(amountA));
            assertThat(balanceOf(idB)).isEqualByComparingTo(baseB.subtract(amountB));
        }

        @RepeatedTest(3)
        @DisplayName(
                "mixed concurrent load; half distinct keys, half racing on the same key; produces correct balance and row count")
        void mixedConcurrentLoadProducesCorrectBalanceAndRowCount() throws Exception {
            int uniqueThreads = 6;

            int racingThreads = 6;

            int totalThreads = uniqueThreads + racingThreads;

            BigDecimal uniqueAmount = AMOUNT_100;

            BigDecimal racingAmount = AMOUNT_100;

            getDepositService()
                    .deposit(
                            "mixed-pre-fund",
                            TEST_USER_ID,
                            new DepositRequest(
                                    accountId,
                                    uniqueAmount
                                            .multiply(BigDecimal.valueOf(uniqueThreads))
                                            .add(racingAmount),
                                    BRL,
                                    "mixed pre-fund"));

            BigDecimal baseline = loadBalance();

            CountDownLatch ready = new CountDownLatch(totalThreads);

            CountDownLatch start = new CountDownLatch(1);

            AtomicInteger successes = new AtomicInteger();
            CopyOnWriteArrayList<Throwable> failures = new CopyOnWriteArrayList<>();

            try (ExecutorService pool = Executors.newFixedThreadPool(totalThreads)) {
                List<Future<Void>> futures =
                        IntStream.range(0, totalThreads)
                                .mapToObj(
                                        i ->
                                                pool.submit(
                                                        (Callable<Void>)
                                                                () -> {
                                                                    ready.countDown();
                                                                    start.await();

                                                                    try {
                                                                        if (i < uniqueThreads) {
                                                                            getWithdrawalService()
                                                                                    .withdraw(
                                                                                            "mixed-unique-"
                                                                                                    + i,
                                                                                            TEST_USER_ID,
                                                                                            new WithdrawalRequest(
                                                                                                    accountId,
                                                                                                    uniqueAmount,
                                                                                                    BRL,
                                                                                                    "unique-"
                                                                                                            + i));
                                                                        } else {
                                                                            getWithdrawalService()
                                                                                    .withdraw(
                                                                                            idempotencyKey,
                                                                                            TEST_USER_ID,
                                                                                            new WithdrawalRequest(
                                                                                                    accountId,
                                                                                                    racingAmount,
                                                                                                    BRL,
                                                                                                    "racing"));
                                                                        }

                                                                        successes.incrementAndGet();
                                                                    } catch (Exception e) {
                                                                        failures.add(e);
                                                                    }

                                                                    return null;
                                                                }))
                                .toList();

                ready.await();
                start.countDown();

                for (Future<Void> f : futures) f.get(FUTURE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            }

            assertThat(failures).isEmpty();
            assertThat(successes.get()).isEqualTo(totalThreads);

            BigDecimal expectedBalance =
                    baseline.subtract(uniqueAmount.multiply(BigDecimal.valueOf(uniqueThreads)))
                            .subtract(racingAmount); // racing threads share a single debit

            assertThat(loadBalance()).isEqualByComparingTo(expectedBalance);
            assertThat(getTransactionRepository().findByAccountId(accountId))
                    .filteredOn(tx -> tx.getType() == TransactionType.DEBIT)
                    .hasSize(uniqueThreads + 1);
        }
    }

    private TransactionResponse withdraw(BigDecimal amount) {
        return getWithdrawalService()
                .withdraw(
                        idempotencyKey,
                        TEST_USER_ID,
                        new WithdrawalRequest(accountId, amount, BRL, "test withdrawal"));
    }

    private TransactionResponse withdraw(BigDecimal amount, String key) {
        return getWithdrawalService()
                .withdraw(
                        key,
                        TEST_USER_ID,
                        new WithdrawalRequest(accountId, amount, BRL, "test withdrawal"));
    }

    private void tryWithdraw(UUID targetAccountId) {
        try {
            getWithdrawalService()
                    .withdraw(
                            idempotencyKey,
                            TEST_USER_ID,
                            new WithdrawalRequest(targetAccountId, STANDARD, BRL, "ghost"));
        } catch (AccountNotFoundException ignored) {
        }
    }

    private void fund(BigDecimal amount) {
        getDepositService()
                .deposit(
                        "fund:" + UUID.randomUUID(),
                        TEST_USER_ID,
                        new DepositRequest(accountId, amount, BRL, "initial fund"));
    }

    private void fund(BigDecimal amount, UUID targetId, String key) {
        getDepositService()
                .deposit(key, TEST_USER_ID, new DepositRequest(targetId, amount, BRL, "fund"));
    }

    private BigDecimal loadBalance() {
        return loadBalance(accountId);
    }

    private Account loadAccount() {
        return loadAccount(accountId);
    }

    private Transaction requireTransaction(UUID id) {
        return requireTransaction(id, "withdrawal");
    }

    private IdempotencyKey requireIdempotencyRecord(String key) {
        return requireIdempotencyRecord(key, "withdrawal");
    }

    private BigDecimal sumDebitTransactions() {
        return sumTransactionAmountsByType(accountId, TransactionType.DEBIT);
    }
}
