package com.miqu3iasg.banking_mvp.shared.support;

import com.miqu3iasg.banking.BankingMvpApplication;
import com.miqu3iasg.banking.account.api.dto.AccountResponse;
import com.miqu3iasg.banking.account.api.dto.CreateAccountRequest;
import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.domain.AccountAction;
import com.miqu3iasg.banking.account.domain.AccountType;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.account.service.AccountService;
import com.miqu3iasg.banking.pix.repository.PixChargeRepository;
import com.miqu3iasg.banking.pix.repository.PixKeyRepository;
import com.miqu3iasg.banking.pix.service.PixService;
import com.miqu3iasg.banking.shared.idempotency.IdempotencyKey;
import com.miqu3iasg.banking.shared.idempotency.IdempotencyKeyRepository;
import com.miqu3iasg.banking.transaction.domain.Transaction;
import com.miqu3iasg.banking.transaction.domain.TransactionType;
import com.miqu3iasg.banking.transaction.repository.TransactionRepository;
import com.miqu3iasg.banking.transaction.service.DepositService;
import com.miqu3iasg.banking.transaction.service.TransferService;
import com.miqu3iasg.banking.transaction.service.WithdrawalService;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(
        classes = BankingMvpApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
/** Class AbstractIntegrationTestSupport. */
@ActiveProfiles("integration-test")
public abstract class AbstractIntegrationTestSupport {

    /** The Cpf 1. */
    protected static final String CPF_1 = "529.982.247-25";

    /** The Cpf 2. */
    protected static final String CPF_2 = "111.444.777-35";

    /** The Cpf 3. */
    protected static final String CPF_3 = "222.333.444-05";

    /**
     * The Idempotency Key Retention.
     *
     * @return the result.
     */
    protected static final Duration IDEMPOTENCY_KEY_RETENTION = Duration.ofHours(24);

    /**
     * Total threads spawned in standard concurrent scenarios.
     *
     * @param deterministic the deterministic.
     * @return the result.
     */
    protected static final int CONCURRENT_THREADS = 12;

    /** Threads used in race-condition scenarios (lower to keep tests deterministic). */
    protected static final int RACING_THREADS = 10;

    /** Maximum wall-clock seconds we wait for any single Future before failing the test. */
    protected static final long FUTURE_TIMEOUT_SECONDS = 30;

    /** The Brl. */
    protected static final String BRL = "BRL";

    /**
     * Test user ID used as {@code createdBy} for accounts created in tests. Allows IDOR ownership
     * checks to pass for the same test user.
     */
    protected static final UUID TEST_USER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");

    /**
     * The Amount Sub Cent.
     *
     * @return the result.
     */
    protected static final BigDecimal AMOUNT_SUB_CENT = new BigDecimal("0.0001");

    /**
     * The Amount Min.
     *
     * @return the result.
     */
    protected static final BigDecimal AMOUNT_MIN = new BigDecimal("0.01");

    /**
     * The Amount 1 00.
     *
     * @return the result.
     */
    protected static final BigDecimal AMOUNT_1_00 = new BigDecimal("1.00");

    /**
     * The Amount 100.
     *
     * @return the result.
     */
    protected static final BigDecimal AMOUNT_100 = new BigDecimal("100.00");

    /**
     * The Amount 123 45.
     *
     * @return the result.
     */
    protected static final BigDecimal AMOUNT_123_45 = new BigDecimal("123.45");

    /**
     * The Amount 200.
     *
     * @return the result.
     */
    protected static final BigDecimal AMOUNT_200 = new BigDecimal("200.00");

    /**
     * The Amount 300.
     *
     * @return the result.
     */
    protected static final BigDecimal AMOUNT_300 = new BigDecimal("300.00");

    /**
     * The Amount 500.
     *
     * @return the result.
     */
    protected static final BigDecimal AMOUNT_500 = new BigDecimal("500.00");

    /**
     * The Amount Large.
     *
     * @return the result.
     */
    protected static final BigDecimal AMOUNT_LARGE = new BigDecimal("999.9999");

    /** The Amount 500. */
    protected static final BigDecimal STANDARD = AMOUNT_500;

    /**
     * The Container.
     *
     * @return the result.
     */
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("banking_test")
                    .withUsername("test")
                    .withPassword("test")
                    .withReuse(true)
                    .withStartupTimeout(java.time.Duration.ofMinutes(5));

    /**
     * The Container.
     *
     * @return the result.
     */
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine")
                    .withExposedPorts(6379)
                    .withReuse(true)
                    .withStartupTimeout(java.time.Duration.ofMinutes(5));

    // Start once per JVM: JUnit's @Testcontainers lifecycle restarts containers between test
    // classes, while Spring keeps the cached ApplicationContext pinned to the old mapped port.
    static {
        POSTGRES.start();
        REDIS.start();
    }

    /** The Account Service. */
    @Autowired private AccountService accountService;

    /** The accountRepository. */
    @Autowired private AccountRepository accountRepository;

    /** The transactionRepository. */
    @Autowired private TransactionRepository transactionRepository;

    /** The idempotencyKeyRepository. */
    @Autowired private IdempotencyKeyRepository idempotencyKeyRepository;

    /** The depositService. */
    @Autowired private DepositService depositService;

    /** The withdrawalService. */
    @Autowired private WithdrawalService withdrawalService;

    /** The cacheManager. */
    @Autowired private CacheManager cacheManager;

    /** The pixService. */
    @Autowired private PixService pixService;

    /** The chargeRepository. */
    @Autowired private PixChargeRepository chargeRepository;

    /** The keyRepository. */
    @Autowired private PixKeyRepository keyRepository;

    /**
     * The transferService.
     *
     * @param registry the registry.
     */
    @Autowired private TransferService transferService;

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));

        // Disable outbox processor to prevent background noise during assertions
        registry.add("outbox.processor.enabled", () -> "false");
    }

    protected static CreateAccountRequest checkingRequest(String document) {
        return new CreateAccountRequest(
                "John Doe", document, AccountType.CHECKING, "holder@example.com");
    }

    protected static CreateAccountRequest savingsRequest(String document) {
        return new CreateAccountRequest(
                "Jane Doe", document, AccountType.SAVINGS, "savings@example.com");
    }

    protected AccountResponse openChecking(String document) {
        AccountResponse response =
                accountService.openAccount(checkingRequest(document), TEST_USER_ID);
        // Set createdBy for IDOR ownership checks in tests
        Account raw = accountRepository.findById(response.id()).orElseThrow();
        raw.setCreatedBy(TEST_USER_ID);
        accountRepository.save(raw);
        return response;
    }

    protected AccountResponse openThenBlock(String document) {
        AccountResponse account = openChecking(document);
        return accountService.applyStatusAction(
                account.id(), TEST_USER_ID, AccountAction.BLOCK_ACCOUNT_USAGE);
    }

    protected AccountResponse openThenClose(String document) {
        AccountResponse account = openChecking(document);
        return accountService.applyStatusAction(
                account.id(), TEST_USER_ID, AccountAction.CLOSE_ACCOUNT);
    }

    protected String generateCpf(int seed) {
        int base = (seed + 1) * 13;

        int[] digits = new int[11];

        for (int i = 8; i >= 0; i--) {
            digits[i] = base % 10;
            base /= 10;
        }

        int sum = 0;

        for (int i = 0; i < 9; i++) sum += digits[i] * (10 - i);

        int remainder = sum % 11;

        digits[9] = remainder < 2 ? 0 : 11 - remainder;

        sum = 0;

        for (int i = 0; i < 10; i++) sum += digits[i] * (11 - i);

        remainder = sum % 11;

        digits[10] = remainder < 2 ? 0 : 11 - remainder;

        return String.format(
                "%d%d%d.%d%d%d.%d%d%d-%d%d",
                digits[0],
                digits[1],
                digits[2],
                digits[3],
                digits[4],
                digits[5],
                digits[6],
                digits[7],
                digits[8],
                digits[9],
                digits[10]);
    }

    protected Account loadAccount(UUID accountId) {
        return accountRepository
                .findById(accountId)
                .orElseThrow(
                        () ->
                                new AssertionError(
                                        "Expected account ["
                                                + accountId
                                                + "] to exist, but it was not found. "
                                                + "Check setUp/tearDown ordering or transaction rollback config."));
    }

    protected BigDecimal loadBalance(UUID accountId) {
        return loadAccount(accountId).getBalance().amount();
    }

    protected BigDecimal balanceOf(UUID accountId) {
        return loadBalance(accountId);
    }

    protected BigDecimal sumTransactionAmountsByType(UUID accountId, TransactionType type) {
        return transactionRepository.findByAccountId(accountId).stream()
                .filter(tx -> tx.getType() == type)
                .map(tx -> tx.getAmount().amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    protected Transaction requireTransaction(UUID id, String operationContext) {
        return transactionRepository
                .findById(id)
                .orElseThrow(
                        () ->
                                new AssertionError(
                                        "Transaction row must exist after ["
                                                + operationContext
                                                + "] but was not found: id="
                                                + id));
    }

    protected Transaction requireTransactionByKey(String key) {
        return transactionRepository
                .findByIdempotencyKey(key)
                .orElseThrow(
                        () ->
                                new AssertionError(
                                        "findByIdempotencyKey returned empty; index or mapping may be broken: key="
                                                + key));
    }

    protected IdempotencyKey requireIdempotencyRecord(String key, String operationContext) {
        return idempotencyKeyRepository
                .findByKey(key)
                .orElseThrow(
                        () ->
                                new AssertionError(
                                        "Idempotency record must be persisted after a successful ["
                                                + operationContext
                                                + "]: key="
                                                + key));
    }

    protected void clearAllCaches() {
        cacheManager.getCacheNames().stream()
                .map(cacheManager::getCache)
                .filter(Objects::nonNull)
                .forEach(Cache::clear);
    }

    protected ConcurrentTestResult runConcurrent(int threadCount, ConcurrentTask task)
            throws InterruptedException, ExecutionException, TimeoutException {

        CountDownLatch ready = new CountDownLatch(threadCount);

        CountDownLatch start = new CountDownLatch(1);

        AtomicInteger successes = new AtomicInteger();
        CopyOnWriteArrayList<Throwable> failures = new CopyOnWriteArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(threadCount)) {
            List<Future<Void>> futures =
                    IntStream.range(0, threadCount)
                            .mapToObj(
                                    i ->
                                            pool.submit(
                                                    (Callable<Void>)
                                                            () -> {
                                                                ready.countDown();
                                                                start.await(); // wait until all
                                                                // threads are
                                                                // ready to fire
                                                                // together

                                                                try {
                                                                    task.execute(i);
                                                                    successes.incrementAndGet();
                                                                } catch (Exception e) {
                                                                    failures.add(e);
                                                                }

                                                                return null;
                                                            }))
                            .toList();

            ready.await();
            start.countDown();

            for (Future<Void> f : futures) {
                f.get(FUTURE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            }
        }

        return new ConcurrentTestResult(successes.get(), List.copyOf(failures));
    }

    @FunctionalInterface
    protected interface ConcurrentTask {
        void execute(int threadIndex) throws Exception;
    }

    protected record ConcurrentTestResult(int successes, List<Throwable> failures) {}

    /**
     * Like {@link #runConcurrent(int, ConcurrentTask)}, but also collects per-thread latency (in
     * ms), allowing p50/p95 calculation and performance SLO assertions in concurrency tests.
     *
     * @param threadCount the threadCount.
     * @param task the task.
     * @return the result.
     */
    protected ConcurrentTimedResult runConcurrentTimed(int threadCount, ConcurrentTask task)
            throws InterruptedException, ExecutionException, TimeoutException {

        CountDownLatch ready = new CountDownLatch(threadCount);

        CountDownLatch start = new CountDownLatch(1);

        AtomicInteger successes = new AtomicInteger();
        CopyOnWriteArrayList<Throwable> failures = new CopyOnWriteArrayList<>();
        CopyOnWriteArrayList<Long> latencies = new CopyOnWriteArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(threadCount)) {
            List<Future<Void>> futures =
                    IntStream.range(0, threadCount)
                            .mapToObj(
                                    i ->
                                            pool.submit(
                                                    (Callable<Void>)
                                                            () -> {
                                                                ready.countDown();
                                                                start.await(); // wait until all
                                                                // threads are
                                                                // ready to fire
                                                                // together

                                                                long startNs = System.nanoTime();
                                                                try {
                                                                    task.execute(i);
                                                                    successes.incrementAndGet();
                                                                } catch (Exception e) {
                                                                    failures.add(e);
                                                                }
                                                                long endNs = System.nanoTime();
                                                                latencies.add(
                                                                        TimeUnit.NANOSECONDS
                                                                                .toMillis(
                                                                                        endNs
                                                                                                - startNs));

                                                                return null;
                                                            }))
                            .toList();

            ready.await();
            start.countDown();

            for (Future<Void> f : futures) {
                f.get(FUTURE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            }
        }

        return new ConcurrentTimedResult(
                successes.get(), List.copyOf(failures), List.copyOf(latencies));
    }

    /**
     * Calculates the closest percentile of a list of values, sorted internally. p=50 returns the
     * median; p=95 returns the value below which 95% of samples fall.
     *
     * @param values the values.
     * @param p the p.
     * @return the result.
     */
    protected static double percentile(List<Long> values, double p) {
        if (values.isEmpty()) {
            return 0;
        }
        var sorted = values.stream().sorted(Long::compareTo).toList();

        int rank = (int) Math.ceil(p / 100.0 * sorted.size()) - 1;
        rank = Math.max(0, Math.min(rank, sorted.size() - 1));
        return sorted.get(rank);
    }

    /**
     * Concurrent test result with per-thread latencies in ms.
     *
     * @param successes the successes.
     * @param failures the failures.
     * @param latenciesMs the latenciesMs.
     * @return the result.
     */
    protected record ConcurrentTimedResult(
            int successes, List<Throwable> failures, List<Long> latenciesMs) {}

    /**
     * The accountService. *
     *
     * @return the accountService.
     */
    public AccountService getAccountService() {
        return accountService;
    }

    /**
     * The accountRepository. *
     *
     * @return the accountRepository.
     */
    public AccountRepository getAccountRepository() {
        return accountRepository;
    }

    /**
     * The transactionRepository. *
     *
     * @return the transactionRepository.
     */
    public TransactionRepository getTransactionRepository() {
        return transactionRepository;
    }

    /**
     * The idempotencyKeyRepository. *
     *
     * @return the idempotencyKeyRepository.
     */
    public IdempotencyKeyRepository getIdempotencyKeyRepository() {
        return idempotencyKeyRepository;
    }

    /**
     * The depositService. *
     *
     * @return the depositService.
     */
    public DepositService getDepositService() {
        return depositService;
    }

    /**
     * The withdrawalService. *
     *
     * @return the withdrawalService.
     */
    public WithdrawalService getWithdrawalService() {
        return withdrawalService;
    }

    /**
     * The cacheManager. *
     *
     * @return the cacheManager.
     */
    public CacheManager getCacheManager() {
        return cacheManager;
    }

    /**
     * The pixService. *
     *
     * @return the pixService.
     */
    public PixService getPixService() {
        return pixService;
    }

    /**
     * The chargeRepository. *
     *
     * @return the chargeRepository.
     */
    public PixChargeRepository getChargeRepository() {
        return chargeRepository;
    }

    /**
     * The keyRepository. *
     *
     * @return the keyRepository.
     */
    public PixKeyRepository getKeyRepository() {
        return keyRepository;
    }

    /**
     * The transferService. *
     *
     * @return the transferService.
     */
    public TransferService getTransferService() {
        return transferService;
    }
}
