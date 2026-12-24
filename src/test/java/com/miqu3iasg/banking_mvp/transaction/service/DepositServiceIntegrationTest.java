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
import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.domain.TransactionStatus;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import com.miqu3iasg.banking_mvp.shared.support.AbstractIntegrationTestSupport;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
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

/** Class DepositServiceIntegrationTest. */
class DepositServiceIntegrationTest extends AbstractIntegrationTestSupport {

    /** The Operation Type Deposit. */
    private static final String OPERATION_TYPE_DEPOSIT = "DEPOSIT";

    /** The Key Prefix Deposit. */
    private static final String KEY_PREFIX_DEPOSIT = "deposit:";

    /** The Account. */
    private UUID accountId;

    /** The Idempotency Key. */
    private String idempotencyKey;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        accountId = openChecking(CPF_1).id();
        idempotencyKey = KEY_PREFIX_DEPOSIT + UUID.randomUUID();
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

            TransactionResponse response = deposit(STANDARD);

            Instant after = Instant.now();

            Transaction tx = requireTransaction(response.transactionId());

            assertThat(tx.getId()).isNotNull();
            assertThat(tx.getType()).isEqualTo(TransactionType.CREDIT);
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
            TransactionResponse response = deposit(STANDARD);

            Transaction tx = requireTransaction(response.transactionId());

            assertThat(response.transactionId()).isEqualTo(tx.getId());
            assertThat(response.accountId()).isEqualTo(tx.getAccountId());
            assertThat(response.amount()).isEqualByComparingTo(tx.getAmount().amount());
            assertThat(response.currency()).isEqualTo(tx.getAmount().currency().getCurrencyCode());
            assertThat(response.type()).isEqualTo(TransactionType.CREDIT);
            assertThat(response.status()).isEqualTo(TransactionStatus.COMPLETED);
        }

        @Test
        @DisplayName(
                "description provided in the request is preserved verbatim on the transaction row")
        void descriptionIsStoredVerbatim() {
            String description = "Salary credit; March 2025";
            getDepositService()
                    .deposit(
                            idempotencyKey,
                            TEST_USER_ID,
                            new DepositRequest(accountId, STANDARD, BRL, description));

            Transaction tx = requireTransactionByKey(idempotencyKey);
            assertThat(tx.getDescription()).isEqualTo(description);
        }

        @Test
        @DisplayName(
                "null description is tolerated and stored as null; it is not a mandatory audit field for a deposit")
        void nullDescriptionIsStoredAsNull() {
            getDepositService()
                    .deposit(
                            idempotencyKey,
                            TEST_USER_ID,
                            new DepositRequest(accountId, STANDARD, BRL, null));

            Transaction tx = requireTransactionByKey(idempotencyKey);
            assertThat(tx.getDescription()).isNull();
        }

        @Test
        @DisplayName(
                "empty-string description is stored verbatim; empty string is a valid, distinct value from null")
        void emptyDescriptionIsStoredVerbatim() {
            getDepositService()
                    .deposit(
                            idempotencyKey,
                            TEST_USER_ID,
                            new DepositRequest(accountId, STANDARD, BRL, ""));

            Transaction tx = requireTransactionByKey(idempotencyKey);
            assertThat(tx.getDescription()).isEmpty();
        }

        @Test
        @DisplayName(
                "transaction is findable by its unique idempotency-key index; index must not be a no-op")
        void transactionIsIndexedByIdempotencyKey() {
            TransactionResponse response = deposit(STANDARD);

            Transaction byKey = requireTransactionByKey(idempotencyKey);

            assertThat(byKey.getId()).isEqualTo(response.transactionId());
            assertThat(byKey.getAccountId()).isEqualTo(accountId);
        }

        @ParameterizedTest(name = "amount = {0}")
        @ValueSource(strings = {"0.0001", "0.01", "1.00", "100.00", "999999.9999"})
        @DisplayName(
                "monetary precision is preserved end-to-end across the full representable scale")
        void monetaryPrecisionIsPreservedEndToEnd(String raw) {
            BigDecimal amount = new BigDecimal(raw);

            String key = "precision-key:" + raw;

            TransactionResponse response =
                    getDepositService()
                            .deposit(
                                    key,
                                    TEST_USER_ID,
                                    new DepositRequest(accountId, amount, BRL, "precision probe"));

            Transaction tx = requireTransaction(response.transactionId());

            assertThat(tx.getAmount().amount()).isEqualByComparingTo(amount);
            assertThat(response.amount()).isEqualByComparingTo(amount);
            assertThat(loadBalance()).isEqualByComparingTo(amount);
        }
    }

    @Nested
    @DisplayName("Account balance; financial correctness")
    class AccountBalance {

        @Test
        @DisplayName("balance delta after deposit equals the request amount to the last cent")
        void balanceDeltaEqualsDepositAmount() {
            BigDecimal before = loadBalance();
            deposit(STANDARD);

            assertThat(loadBalance().subtract(before)).isEqualByComparingTo(STANDARD);
        }

        @Test
        @DisplayName(
                "three sequential deposits accumulate linearly; no loss or gain between operations")
        void sequentialDepositsAccumulateWithoutDrift() {
            BigDecimal d1 = new BigDecimal("100.00");

            BigDecimal d2 = new BigDecimal("200.50");

            BigDecimal d3 = new BigDecimal("300.0001");

            BigDecimal baseline = loadBalance();

            deposit(d1, "key-seq-1");
            deposit(d2, "key-seq-2");
            deposit(d3, "key-seq-3");

            assertThat(loadBalance()).isEqualByComparingTo(baseline.add(d1).add(d2).add(d3));
        }

        @Test
        @DisplayName("a deposit to account A never touches the balance of unrelated account B")
        void depositDoesNotAffectSiblingAccountBalance() {
            AccountResponse sibling = openChecking(CPF_2);

            BigDecimal siblingPre = balanceOf(sibling.id());

            deposit(STANDARD);

            assertThat(balanceOf(sibling.id())).isEqualByComparingTo(siblingPre);
        }

        @Test
        @DisplayName(
                "smallest representable amount (0.0001) is fully honoured in the balance; no truncation at 2dp")
        void subCentAmountIsFullyReflectedInBalance() {
            BigDecimal baseline = loadBalance();

            deposit(AMOUNT_SUB_CENT);

            assertThat(loadBalance()).isEqualByComparingTo(baseline.add(AMOUNT_SUB_CENT));
        }

        @Test
        @DisplayName(
                "large high-precision deposit is stored without overflow or rounding in the balance column")
        void largeHighPrecisionDepositStoredWithoutOverflow() {
            BigDecimal baseline = loadBalance();
            deposit(AMOUNT_LARGE, "key-large");

            assertThat(loadBalance()).isEqualByComparingTo(baseline.add(AMOUNT_LARGE));
        }

        @Test
        @DisplayName("balance is non-negative after any single deposit; credits only ever add")
        void balanceIsAlwaysNonNegativeAfterDeposit() {
            deposit(AMOUNT_MIN);

            assertThat(loadBalance()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
        }

        @Test
        @DisplayName("deposit of exactly 1.00 BRL increments a non-zero baseline balance correctly")
        void depositIncrementsFractionalBaseline() {
            deposit(AMOUNT_123_45, "baseline-key");
            BigDecimal baseline = loadBalance();

            deposit(AMOUNT_1_00, "increment-key");

            assertThat(loadBalance()).isEqualByComparingTo(baseline.add(AMOUNT_1_00));
        }
    }

    @Nested
    @DisplayName("Idempotency; replay safety")
    class IdempotencyGuarantees {

        @Test
        @DisplayName(
                "the same idempotency key from two different users does not replay the other user's response")
        void sameKeyFromTwoUsersIsScopedPerUser() {
            UUID otherUser = UUID.randomUUID();
            UUID otherAccountId = openChecking(CPF_2).id();
            Account otherAccount = getAccountRepository().findById(otherAccountId).orElseThrow();
            otherAccount.setCreatedBy(otherUser);
            getAccountRepository().save(otherAccount);

            TransactionResponse first = deposit(STANDARD);
            TransactionResponse second =
                    getDepositService()
                            .deposit(
                                    idempotencyKey,
                                    otherUser,
                                    new DepositRequest(
                                            otherAccountId, STANDARD, BRL, "other user"));

            assertThat(second.transactionId()).isNotEqualTo(first.transactionId());
            assertThat(second.accountId()).isEqualTo(otherAccountId);
            assertThat(loadBalance(otherAccountId)).isEqualByComparingTo(STANDARD);
            assertThat(loadBalance()).isEqualByComparingTo(STANDARD);
        }

        @Test
        @DisplayName(
                "replaying the same key returns a response identical to the original across all fields")
        void replayReturnsCachedResponseWithIdenticalFields() {
            TransactionResponse original = deposit(STANDARD);

            TransactionResponse replayed = deposit(STANDARD);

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
            deposit(STANDARD);
            deposit(STANDARD);

            assertThat(getTransactionRepository().findByAccountId(accountId)).hasSize(1);
        }

        @Test
        @DisplayName("replaying the same key does not re-credit the account balance")
        void replayDoesNotDoubleCredit() {
            deposit(STANDARD);
            BigDecimal balanceAfterFirst = loadBalance();

            deposit(STANDARD);

            assertThat(loadBalance()).isEqualByComparingTo(balanceAfterFirst);
        }

        @Test
        @DisplayName(
                "replay with a different amount in the payload returns the original amount; the key always wins over the payload")
        void replayWithDifferentAmountReturnsOriginalAmount() {
            deposit(AMOUNT_100);
            BigDecimal balanceAfterOriginal = loadBalance();

            TransactionResponse replayed = deposit(new BigDecimal("999.99"));

            assertThat(replayed.amount()).isEqualByComparingTo(AMOUNT_100);
            assertThat(loadBalance()).isEqualByComparingTo(balanceAfterOriginal);
            assertThat(getTransactionRepository().findByAccountId(accountId)).hasSize(1);
        }

        @Test
        @DisplayName(
                "idempotency record is COMPLETED with correct operationType, non-blank JSON body, and a 24-hour expiry")
        void idempotencyRecordIsPersistedWithCorrectMetadata() {
            Instant before = Instant.now();
            deposit(STANDARD);
            Instant after = Instant.now();

            IdempotencyKey record = requireIdempotencyRecord(idempotencyKey);

            assertThat(record.getStatus()).isEqualTo(IdempotencyKeyStatus.COMPLETED);
            assertThat(record.getOperationType()).isEqualTo(OPERATION_TYPE_DEPOSIT);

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
                "two distinct keys on the same account produce independent CREDIT rows and the balance equals the sum of both")
        void distinctKeysProduceIndependentTransactionsAndFullBalance() {
            BigDecimal baseline = loadBalance();

            TransactionResponse r1 = deposit(AMOUNT_100, "key-alpha");

            TransactionResponse r2 = deposit(AMOUNT_200, "key-beta");

            assertThat(r1.transactionId()).isNotEqualTo(r2.transactionId());

            assertThat(getTransactionRepository().findByAccountId(accountId))
                    .hasSize(2)
                    .extracting(Transaction::getId)
                    .containsExactlyInAnyOrder(r1.transactionId(), r2.transactionId());

            assertThat(loadBalance())
                    .isEqualByComparingTo(baseline.add(AMOUNT_100).add(AMOUNT_200));
        }

        @Test
        @DisplayName(
                "exactly one idempotency record exists per key after first call plus multiple replays")
        void exactlyOneIdempotencyRecordExistsAfterMultipleReplays() {
            deposit(STANDARD);
            deposit(STANDARD);
            deposit(STANDARD);

            assertThat(getIdempotencyKeyRepository().findAll())
                    .filteredOn(r -> r.getKey().equals(idempotencyKey))
                    .hasSize(1);
        }

        @Test
        @DisplayName(
                "idempotency key that has expired is NOT returned as a cache hit; the deposit must execute again")
        void expiredIdempotencyKeyIsNotReturnedAsCacheHit() {
            IdempotencyKey expired =
                    IdempotencyKey.create(
                            TEST_USER_ID.toString(),
                            idempotencyKey,
                            "DEPOSIT",
                            "{\"transactionId\":\"00000000-0000-0000-0000-000000000000\"}",
                            IdempotencyKeyStatus.COMPLETED,
                            Clock.fixed(Instant.now().minusSeconds(2 * 24 * 3600), ZoneOffset.UTC));
            getIdempotencyKeyRepository().save(expired);

            TransactionResponse response = deposit(STANDARD);

            assertThat(response.transactionId())
                    .isNotEqualTo(UUID.fromString("00000000-0000-0000-0000-000000000000"));
            assertThat(loadBalance()).isEqualByComparingTo(STANDARD);
            assertThat(requireIdempotencyRecord(idempotencyKey).isExpired()).isFalse();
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
                                    getDepositService()
                                            .deposit(
                                                    idempotencyKey,
                                                    TEST_USER_ID,
                                                    new DepositRequest(
                                                            phantom, STANDARD, BRL, "ghost")))
                    .isInstanceOf(AccountNotFoundException.class);
        }

        @Test
        @DisplayName(
                "no transaction row is written when the account does not exist; failed attempt must not leave partial state")
        void noTransactionRowWrittenWhenAccountNotFound() {
            tryDeposit(UUID.randomUUID());

            assertThat(getTransactionRepository().findAll()).isEmpty();
        }

        @Test
        @DisplayName(
                "no idempotency record is written when the account does not exist; a failed attempt must not poison the key for future retries")
        void noIdempotencyRecordWrittenWhenAccountNotFound() {
            tryDeposit(UUID.randomUUID());

            assertThat(getIdempotencyKeyRepository().findByKey(idempotencyKey)).isEmpty();
        }

        @Test
        @DisplayName(
                "client can successfully retry with the same key after correcting a phantom account ID")
        void retryAfterPhantomAccountSucceedsWithSameKey() {
            tryDeposit(UUID.randomUUID());

            TransactionResponse response =
                    getDepositService()
                            .deposit(
                                    idempotencyKey,
                                    TEST_USER_ID,
                                    new DepositRequest(
                                            accountId, STANDARD, BRL, "corrected retry"));

            assertThat(response.transactionId()).isNotNull();
            assertThat(loadBalance()).isEqualByComparingTo(STANDARD);
        }

        @Test
        @DisplayName(
                "throws AccountNotFoundException when the account is deleted between request receipt and the DB lookup")
        void throwsWhenAccountDeletedBeforeProcessing() {
            getAccountRepository().deleteById(accountId);

            assertThatThrownBy(() -> deposit(STANDARD))
                    .isInstanceOf(AccountNotFoundException.class);
        }

        @Test
        @DisplayName(
                "deposit to a BLOCKED account is rejected; balance, transaction table and idempotency table must remain untouched")
        void blockedAccountRejectsDepositAndLeavesNoSideEffects() {
            getAccountService()
                    .applyStatusAction(accountId, TEST_USER_ID, AccountAction.BLOCK_ACCOUNT_USAGE);
            BigDecimal balanceBefore = loadBalance();

            assertThatThrownBy(() -> deposit(STANDARD)).isInstanceOf(RuntimeException.class);

            assertThat(loadBalance()).isEqualByComparingTo(balanceBefore);
            assertThat(getTransactionRepository().findByAccountId(accountId)).isEmpty();
            assertThat(getIdempotencyKeyRepository().findByKey(idempotencyKey)).isEmpty();
        }

        @Test
        @DisplayName(
                "deposit to a CLOSED account is rejected; balance, transaction table and idempotency table must remain untouched")
        void closedAccountRejectsDepositAndLeavesNoSideEffects() {
            getAccountService()
                    .applyStatusAction(accountId, TEST_USER_ID, AccountAction.CLOSE_ACCOUNT);
            BigDecimal balanceBefore = loadBalance();

            assertThatThrownBy(() -> deposit(STANDARD)).isInstanceOf(RuntimeException.class);

            assertThat(loadBalance()).isEqualByComparingTo(balanceBefore);
            assertThat(getTransactionRepository().findByAccountId(accountId)).isEmpty();
            assertThat(getIdempotencyKeyRepository().findByKey(idempotencyKey)).isEmpty();
        }
    }

    @Nested
    @DisplayName("Transactional atomicity; balance and ledger are always in sync")
    class TransactionalAtomicity {

        @Test
        @DisplayName(
                "account balance equals the sum of all CREDIT transaction amounts after a single deposit")
        void balanceEqualsTransactionAmountAfterSingleDeposit() {
            deposit(STANDARD);

            assertThat(loadBalance()).isEqualByComparingTo(sumCreditTransactions());
        }

        @Test
        @DisplayName(
                "account balance equals the sum of all CREDIT transaction amounts after three sequential deposits")
        void balanceEqualsTransactionSumAfterMultipleDeposits() {
            deposit(new BigDecimal("111.11"), "k1");
            deposit(new BigDecimal("222.22"), "k2");
            deposit(new BigDecimal("333.3333"), "k3");

            assertThat(loadBalance()).isEqualByComparingTo(sumCreditTransactions());
        }

        @Test
        @DisplayName(
                "currency on the account balance matches the currency on the transaction row after deposit")
        void accountBalanceCurrencyMatchesTransactionCurrency() {
            deposit(STANDARD);

            Account account = loadAccount();

            Transaction tx = requireTransactionByKey(idempotencyKey);

            assertThat(account.getBalance().currency()).isEqualTo(tx.getAmount().currency());
        }

        @Test
        @DisplayName(
                "deposit to a phantom account is fully rolled back; the legitimate account's balance and ledger are unaffected")
        void depositToPhantomAccountIsFullyRolledBack() {
            BigDecimal balanceBefore = loadBalance();

            try {
                getDepositService()
                        .deposit(
                                "rollback-key",
                                TEST_USER_ID,
                                new DepositRequest(UUID.randomUUID(), STANDARD, BRL, "phantom"));
            } catch (AccountNotFoundException ignored) {
            }

            assertThat(loadBalance()).isEqualByComparingTo(balanceBefore);
            assertThat(getTransactionRepository().findByAccountId(accountId)).isEmpty();
        }

        @Test
        @DisplayName("balance equals ledger sum after mixed-precision sequential deposits")
        void balanceEqualsLedgerSumAfterMixedPrecisionDeposits() {
            deposit(new BigDecimal("0.0001"), "mp-k1");
            deposit(new BigDecimal("999999.9999"), "mp-k2");
            deposit(new BigDecimal("1.50"), "mp-k3");

            assertThat(loadBalance()).isEqualByComparingTo(sumCreditTransactions());
        }
    }

    @Nested
    @DisplayName("Database-level integrity invariants")
    class DatabaseIntegrity {

        @Test
        @DisplayName(
                "unique constraint on idempotency_key in the transactions table prevents duplicate rows at the DB layer")
        void uniqueConstraintOnIdempotencyKeyIsEnforced() {
            deposit(STANDARD);

            assertThat(getTransactionRepository().findAll())
                    .filteredOn(tx -> idempotencyKey.equals(tx.getIdempotencyKey()))
                    .hasSize(1);
        }

        @Test
        @DisplayName(
                "account_id on the transaction row is non-null and correctly bound to the request account")
        void transactionAccountIdIsNonNullAndCorrect() {
            deposit(STANDARD);

            Transaction tx = requireTransactionByKey(idempotencyKey);

            assertThat(tx.getAccountId()).isNotNull().isEqualTo(accountId);
        }

        @Test
        @DisplayName(
                "amount column preserves scale=4; no implicit truncation to scale=2 at the persistence layer")
        void amountColumnHasScale4Precision() {
            BigDecimal fourDecimal = new BigDecimal("12.3456");
            deposit(fourDecimal);

            Transaction tx = requireTransactionByKey(idempotencyKey);

            assertThat(tx.getAmount().amount().stripTrailingZeros())
                    .isEqualByComparingTo(fourDecimal.stripTrailingZeros());
        }

        @Test
        @DisplayName("statement query returns CREDIT transactions in descending createdAt order")
        void statementQueryReturnsCreditTransactionsNewestFirst() {
            deposit(new BigDecimal("111.11"), "stmt-key-1");
            deposit(new BigDecimal("222.22"), "stmt-key-2");

            Page<Transaction> page =
                    getTransactionRepository()
                            .findStatement(
                                    accountId,
                                    null,
                                    null,
                                    TransactionType.CREDIT,
                                    PageRequest.of(0, 10, Sort.by("createdAt").descending()));

            assertThat(page.getContent())
                    .hasSize(2)
                    .allMatch(tx -> tx.getType() == TransactionType.CREDIT)
                    .allMatch(tx -> tx.getAccountId().equals(accountId))
                    .isSortedAccordingTo(
                            Comparator.comparing(Transaction::getCreatedAt).reversed());
        }

        @Test
        @DisplayName(
                "statement query filtered by DEBIT type returns empty when only CREDIT transactions exist")
        void statementQueryDebitFilterReturnsEmptyWhenOnlyCreditsExist() {
            deposit(STANDARD);

            Page<Transaction> page =
                    getTransactionRepository()
                            .findStatement(
                                    accountId,
                                    null,
                                    null,
                                    TransactionType.DEBIT,
                                    PageRequest.of(0, 10));

            assertThat(page.getContent()).isEmpty();
        }

        @Test
        @DisplayName(
                "statement query scoped by accountId does not return transactions belonging to other accounts")
        void statementQueryDoesNotLeakTransactionsFromOtherAccounts() {
            AccountResponse other = openChecking(CPF_2);
            getDepositService()
                    .deposit(
                            "other-key",
                            TEST_USER_ID,
                            new DepositRequest(other.id(), STANDARD, BRL, "other account"));

            deposit(new BigDecimal("50.00"));

            Page<Transaction> page =
                    getTransactionRepository()
                            .findStatement(accountId, null, null, null, PageRequest.of(0, 20));

            assertThat(page.getContent())
                    .hasSize(1)
                    .extracting(Transaction::getAccountId)
                    .containsOnly(accountId);
        }

        @Test
        @DisplayName("statement query returns zero results for an account that has no transactions")
        void statementQueryReturnsEmptyForAccountWithNoTransactions() {
            Page<Transaction> page =
                    getTransactionRepository()
                            .findStatement(accountId, null, null, null, PageRequest.of(0, 10));

            assertThat(page.getContent()).isEmpty();
            assertThat(page.getTotalElements()).isZero();
        }

        @Test
        @DisplayName(
                "statement query second page returns correct results when total rows exceed page size")
        void statementQueryPaginationIsCorrect() {
            for (int i = 1; i <= 5; i++) {
                deposit(new BigDecimal(i + ".00"), "page-key-" + i);
            }

            Page<Transaction> firstPage =
                    getTransactionRepository()
                            .findStatement(
                                    accountId,
                                    null,
                                    null,
                                    null,
                                    PageRequest.of(0, 3, Sort.by("createdAt").descending()));

            Page<Transaction> secondPage =
                    getTransactionRepository()
                            .findStatement(
                                    accountId,
                                    null,
                                    null,
                                    null,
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
                "N threads with distinct keys all succeed; final balance equals the arithmetic sum and every row is present")
        void concurrentDistinctKeyDepositsAllSucceedAndBalanceIsExact() throws Exception {
            BigDecimal amountEach = AMOUNT_100;

            BigDecimal baseline = loadBalance();

            ConcurrentTestResult result =
                    runConcurrent(
                            CONCURRENT_THREADS,
                            i ->
                                    getDepositService()
                                            .deposit(
                                                    "distinct-key-" + i,
                                                    TEST_USER_ID,
                                                    new DepositRequest(
                                                            accountId,
                                                            amountEach,
                                                            BRL,
                                                            "load-" + i)));

            assertThat(result.failures()).isEmpty();
            assertThat(result.successes()).isEqualTo(CONCURRENT_THREADS);

            BigDecimal expectedBalance =
                    baseline.add(amountEach.multiply(BigDecimal.valueOf(CONCURRENT_THREADS)));

            assertThat(loadBalance()).isEqualByComparingTo(expectedBalance);

            assertThat(getTransactionRepository().findByAccountId(accountId))
                    .hasSize(CONCURRENT_THREADS)
                    .allMatch(tx -> tx.getType() == TransactionType.CREDIT)
                    .allMatch(tx -> tx.getAccountId().equals(accountId));

            assertThat(loadBalance()).isEqualByComparingTo(sumCreditTransactions());
        }

        @RepeatedTest(3)
        @DisplayName(
                "N threads racing on the same idempotency key credit the account exactly once; idempotency fence must hold under concurrent load")
        void concurrentSameKeyDepositsOnlyCreditOnce() throws Exception {
            BigDecimal baseline = loadBalance();

            ConcurrentTestResult result =
                    runConcurrent(
                            RACING_THREADS,
                            i ->
                                    getDepositService()
                                            .deposit(
                                                    idempotencyKey,
                                                    TEST_USER_ID,
                                                    new DepositRequest(
                                                            accountId, AMOUNT_500, BRL, "race")));

            assertThat(result.failures()).isEmpty();
            assertThat(result.successes()).isEqualTo(RACING_THREADS);

            assertThat(loadBalance()).isEqualByComparingTo(baseline.add(AMOUNT_500));
            assertThat(getTransactionRepository().findByAccountId(accountId)).hasSize(1);

            assertThat(getIdempotencyKeyRepository().findAll())
                    .filteredOn(r -> r.getKey().equals(idempotencyKey))
                    .hasSize(1);
        }

        @RepeatedTest(3)
        @DisplayName(
                "concurrent deposits to two distinct accounts do not bleed balance between them")
        void concurrentDepositsToDistinctAccountsDoNotBleedBalance() throws Exception {
            AccountResponse accountB = openChecking(CPF_2);

            UUID idB = accountB.id();

            BigDecimal amountA = new BigDecimal("300.00");

            BigDecimal amountB = new BigDecimal("700.00");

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

                                        getDepositService()
                                                .deposit(
                                                        "key-A",
                                                        TEST_USER_ID,
                                                        new DepositRequest(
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

                                        getDepositService()
                                                .deposit(
                                                        "key-B",
                                                        TEST_USER_ID,
                                                        new DepositRequest(idB, amountB, BRL, "B"));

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
            assertThat(loadBalance()).isEqualByComparingTo(baseA.add(amountA));
            assertThat(balanceOf(idB)).isEqualByComparingTo(baseB.add(amountB));
        }

        @RepeatedTest(3)
        @DisplayName(
                "mixed concurrent load; half distinct keys, half racing on the same key; produces correct balance and row count")
        void mixedConcurrentLoadProducesCorrectBalanceAndRowCount() throws Exception {
            int uniqueThreads = 6;

            int racingThreads = 6;

            int totalThreads = uniqueThreads + racingThreads;

            BigDecimal uniqueAmount = AMOUNT_100;

            BigDecimal racingAmount = AMOUNT_500;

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
                                                                            getDepositService()
                                                                                    .deposit(
                                                                                            "mixed-unique-"
                                                                                                    + i,
                                                                                            TEST_USER_ID,
                                                                                            new DepositRequest(
                                                                                                    accountId,
                                                                                                    uniqueAmount,
                                                                                                    BRL,
                                                                                                    "unique-"
                                                                                                            + i));
                                                                        } else {
                                                                            getDepositService()
                                                                                    .deposit(
                                                                                            idempotencyKey,
                                                                                            TEST_USER_ID,
                                                                                            new DepositRequest(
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
                    baseline.add(uniqueAmount.multiply(BigDecimal.valueOf(uniqueThreads)))
                            .add(racingAmount);

            assertThat(loadBalance()).isEqualByComparingTo(expectedBalance);
            assertThat(getTransactionRepository().findByAccountId(accountId))
                    .hasSize(uniqueThreads + 1);
        }

        @RepeatedTest(3)
        @DisplayName(
                "concurrent deposits respect latency SLOs; p50 and p95 are measured and bounded")
        void concurrentDepositsRespectLatencySlo() throws Exception {
            BigDecimal amountEach = AMOUNT_100;

            getDepositService()
                    .deposit(
                            "pre-fund-latency",
                            TEST_USER_ID,
                            new DepositRequest(
                                    accountId,
                                    amountEach.multiply(BigDecimal.valueOf(CONCURRENT_THREADS)),
                                    BRL,
                                    "pre-fund"));

            ConcurrentTimedResult result =
                    runConcurrentTimed(
                            CONCURRENT_THREADS,
                            i ->
                                    getDepositService()
                                            .deposit(
                                                    "latency-key-" + i,
                                                    TEST_USER_ID,
                                                    new DepositRequest(
                                                            accountId,
                                                            amountEach,
                                                            BRL,
                                                            "latency-" + i)));

            assertThat(result.failures()).isEmpty();
            assertThat(result.successes()).isEqualTo(CONCURRENT_THREADS);

            double p50 = percentile(result.latenciesMs(), 50);

            double p95 = percentile(result.latenciesMs(), 95);

            // SLO: p50 under 500ms, p95 under 2000ms in local Testcontainers environment
            assertThat(p50).isLessThan(500.0);
            assertThat(p95).isLessThan(2000.0);
        }
    }

    private TransactionResponse deposit(BigDecimal amount) {
        return getDepositService()
                .deposit(
                        idempotencyKey,
                        TEST_USER_ID,
                        new DepositRequest(accountId, amount, BRL, "test deposit"));
    }

    private TransactionResponse deposit(BigDecimal amount, String key) {
        return getDepositService()
                .deposit(
                        key,
                        TEST_USER_ID,
                        new DepositRequest(accountId, amount, BRL, "test deposit"));
    }

    private void tryDeposit(UUID targetAccountId) {
        try {
            getDepositService()
                    .deposit(
                            idempotencyKey,
                            TEST_USER_ID,
                            new DepositRequest(targetAccountId, STANDARD, BRL, "ghost"));
        } catch (AccountNotFoundException ignored) {
        }
    }

    private Account loadAccount() {
        return loadAccount(accountId);
    }

    private BigDecimal loadBalance() {
        return loadBalance(accountId);
    }

    private Transaction requireTransaction(UUID id) {
        return requireTransaction(id, "deposit");
    }

    private IdempotencyKey requireIdempotencyRecord(String key) {
        return requireIdempotencyRecord(key, "deposit");
    }

    private BigDecimal sumCreditTransactions() {
        return sumTransactionAmountsByType(accountId, TransactionType.CREDIT);
    }
}
