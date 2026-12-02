package com.miqu3iasg.banking.pix.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.miqu3iasg.banking.account.domain.Account;
import com.miqu3iasg.banking.account.repository.AccountRepository;
import com.miqu3iasg.banking.pix.domain.PixCharge;
import com.miqu3iasg.banking.pix.domain.PixChargeStatus;
import com.miqu3iasg.banking.pix.domain.PixKey;
import com.miqu3iasg.banking.pix.domain.PixKeyType;
import com.miqu3iasg.banking.pix.repository.PixChargeRepository;
import com.miqu3iasg.banking.pix.repository.PixKeyRepository;
import com.miqu3iasg.banking.transaction.repository.TransactionRepository;
import com.miqu3iasg.banking_mvp.shared.support.AbstractIntegrationTestSupport;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

/** Class PixWebhookIntegrationTest. */
class PixWebhookIntegrationTest extends AbstractIntegrationTestSupport {
    /** The Web Test Client. */
    @LocalServerPort private int port;

    /** The webTestClient. */
    private WebTestClient webTestClient;

    /** The Account. */
    @Autowired private AccountRepository accountRepository;

    /** The transactionRepository. */
    @Autowired private TransactionRepository transactionRepository;

    /** The chargeRepository. */
    @Autowired private PixChargeRepository chargeRepository;

    /** The keyRepository. */
    @Autowired private PixKeyRepository keyRepository;

    /** The accountId. */
    private UUID accountId;

    /** The Pix Charge. */
    private PixCharge pixCharge;

    /** The Valid Ip. */
    private final String VALID_IP = "34.193.116.226";

    @BeforeEach
    void setUp() {
        System.out.println("DEBUG PORT: " + port);
        webTestClient = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();

        transactionRepository.deleteAll();
        chargeRepository.deleteAll();
        keyRepository.deleteAll();
        accountRepository.deleteAll();

        var accountResponse = openChecking(CPF_1);
        this.accountId = accountResponse.id();

        PixKey key =
                PixKey.register(accountId, PixKeyType.RANDOM, "test-pix-key-" + UUID.randomUUID());
        keyRepository.save(key);

        pixCharge =
                PixCharge.create(
                        accountId,
                        new BigDecimal("100.00"),
                        "John Doe",
                        "52998224725",
                        "test-txid-12345",
                        3600);
        pixCharge.enrichWithProviderData("test-txid-12345", "test-qr-code", "test-copy-paste");
        pixCharge = chargeRepository.save(pixCharge);
    }

    @Test
    @DisplayName("processPayment_creditsAccount_whenPixChargeIsPaid")
    void processPaymentCreditsAccountWhenPixChargeIsPaid() {
        String txid = pixCharge.getTxid();

        String endToEndId = "E12345678901234567890123456789-" + UUID.randomUUID();
        BigDecimal balanceBefore =
                accountRepository.findById(accountId).get().getBalance().amount();

        String payload =
                String.format(
                        "{\"pix\": [{\"txid\": \"%s\", \"endToEndId\": \"%s\", \"horario\": \"%s\"}]}",
                        txid, endToEndId, Instant.now().toString());

        webTestClient
                .post()
                .uri("/v1/pix/webhook/pix")
                .header("X-Forwarded-For", VALID_IP)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload)
                .exchange()
                .expectStatus()
                .isOk();

        PixCharge updatedCharge = chargeRepository.findByTxid(txid).orElseThrow();
        assertThat(updatedCharge.getStatus()).isEqualTo(PixChargeStatus.PAID);
        assertThat(updatedCharge.getPaidAt()).isNotNull();

        Account updatedAccount = accountRepository.findById(accountId).get();
        assertThat(updatedAccount.getBalance().amount())
                .isEqualByComparingTo(balanceBefore.add(new BigDecimal("100.00")));

        var transactions = transactionRepository.findByAccountId(accountId);
        assertThat(transactions).hasSize(1);
        assertThat(transactions.get(0).getAmount().amount())
                .isEqualByComparingTo(new BigDecimal("100.00"));
    }

    @Test
    @DisplayName("processPayment_ignores_whenChargeAlreadyPaid")
    void processPaymentIgnoresWhenChargeAlreadyPaid() {
        pixCharge.markAsPaid(Instant.now());
        chargeRepository.save(pixCharge);

        BigDecimal balanceBefore =
                accountRepository.findById(accountId).get().getBalance().amount();
        String txid = pixCharge.getTxid();

        String endToEndId = "E12345678901234567890123456789-" + UUID.randomUUID();

        String payload =
                String.format(
                        "{\"pix\": [{\"txid\": \"%s\", \"endToEndId\": \"%s\", \"horario\": \"%s\"}]}",
                        txid, endToEndId, Instant.now().toString());

        webTestClient
                .post()
                .uri("/v1/pix/webhook/pix")
                .header("X-Forwarded-For", VALID_IP)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload)
                .exchange()
                .expectStatus()
                .isOk();

        Account updatedAccount = accountRepository.findById(accountId).get();
        assertThat(updatedAccount.getBalance().amount()).isEqualByComparingTo(balanceBefore);
        assertThat(transactionRepository.findByAccountId(accountId)).isEmpty();
    }

    @Test
    @DisplayName("processPayment_isIdempotent_whenSameWebhookReceivedTwice")
    void processPaymentIsIdempotentWhenSameWebhookReceivedTwice() {
        String txid = pixCharge.getTxid();

        String endToEndId = "E12345678901234567890123456789-IDEM";
        BigDecimal balanceBefore =
                accountRepository.findById(accountId).get().getBalance().amount();

        String payload =
                String.format(
                        "{\"pix\": [{\"txid\": \"%s\", \"endToEndId\": \"%s\", \"horario\": \"%s\"}]}",
                        txid, endToEndId, Instant.now().toString());

        webTestClient
                .post()
                .uri("/v1/pix/webhook/pix")
                .header("X-Forwarded-For", VALID_IP)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload)
                .exchange()
                .expectStatus()
                .isOk();

        webTestClient
                .post()
                .uri("/v1/pix/webhook/pix")
                .header("X-Forwarded-For", VALID_IP)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload)
                .exchange()
                .expectStatus()
                .isOk();

        Account updatedAccount = accountRepository.findById(accountId).get();
        assertThat(updatedAccount.getBalance().amount())
                .isEqualByComparingTo(balanceBefore.add(new BigDecimal("100.00")));

        assertThat(transactionRepository.findByAccountId(accountId)).hasSize(1);
    }
}
