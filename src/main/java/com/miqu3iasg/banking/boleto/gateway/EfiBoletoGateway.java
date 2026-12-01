package com.miqu3iasg.banking.boleto.gateway;

import com.miqu3iasg.banking.boleto.config.EfiBoletoProperties;
import com.miqu3iasg.banking.boleto.domain.Address;
import com.miqu3iasg.banking.boleto.exception.BoletoGatewayException;
import com.miqu3iasg.banking.boleto.gateway.dto.EfiGetChargeDetailResponse;
import com.miqu3iasg.banking.boleto.gateway.dto.EfiIssueBoletoRequest;
import com.miqu3iasg.banking.boleto.gateway.dto.EfiIssueBoletoResponse;
import com.miqu3iasg.banking.boleto.metrics.BoletoMetrics;
import com.miqu3iasg.banking.pix.exception.BoletoAuthenticationException;
import com.miqu3iasg.banking.shared.config.RetryProperties;
import com.miqu3iasg.banking.shared.exception.TransientExceptionClassifier;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.retry.RetryCallback;
import org.springframework.retry.RetryContext;
import org.springframework.retry.RetryListener;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * Efí Bank implementation of {@link BoletoGateway}.
 *
 * <p>Communicates with Efí Bank Cobranças API via mTLS WebClient. OAuth2 access tokens are obtained
 * through {@link EfiBoletoAuthGateway}. Transient failures are retried using the configured {@link
 * RetryTemplate}.
 */
@Slf4j
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@Component
public class EfiBoletoGateway implements BoletoGateway {

    /** The Cnpj Length. */
    private static final int CNPJ_LENGTH = 14;

    /** The Date Format. */
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** The Web Client. */
    private final WebClient webClient;

    /** The Auth Gateway. */
    private final EfiBoletoAuthGateway authGateway;

    /** The Props. */
    private final EfiBoletoProperties props;

    /** The Metrics. */
    private final BoletoMetrics metrics;

    /** The Cache Manager. */
    private final CacheManager cacheManager;

    /** The Retry Props. */
    private final RetryProperties retryProps;

    /** The Retry Template. */
    private final RetryTemplate retryTemplate;

    /**
     * Constructs an EfiBoletoGateway.
     *
     * @param webClient the Efí Boleto WebClient, never {@code null}
     * @param authGateway the Efí Boleto auth gateway, never {@code null}
     * @param props the Efí Boleto properties, never {@code null}
     * @param metrics the boleto metrics, never {@code null}
     * @param cacheManager the cache manager for OAuth token eviction
     * @param retryProps the retry properties, never {@code null}
     * @param retryTemplate the retry template for transient failures
     */
    public EfiBoletoGateway(
            @Qualifier("efiBoletoWebClient") WebClient webClient,
            EfiBoletoAuthGateway authGateway,
            EfiBoletoProperties props,
            BoletoMetrics metrics,
            CacheManager cacheManager,
            RetryProperties retryProps,
            @Qualifier("efiBoletoRetryTemplate") RetryTemplate retryTemplate) {
        this.webClient = webClient;
        this.authGateway = authGateway;
        this.props = props;
        this.metrics = metrics;
        this.cacheManager = cacheManager;
        this.retryProps = retryProps;
        this.retryTemplate = retryTemplate;
        this.retryTemplate.registerListener(efiRetryListener());
    }

    @Override
    public BoletoIssuanceResponse issue(BoletoIssuanceRequest request) {
        log.info(
                "Calling Efí Bank POST /v1/charge/one-step payerDocument={} amount={}",
                request.payerDocument(),
                request.amount());

        return metrics.timeGatewayCall(
                "issueBoleto",
                () ->
                        retryTemplate.execute(
                                context -> {
                                    context.setAttribute("operation", "issueBoleto");

                                    var token = authGateway.getAccessToken();

                                    var body = toEfiRequest(request);

                                    var response =
                                            webClient
                                                    .post()
                                                    .uri("/v1/charge/one-step")
                                                    .header("Authorization", "Bearer " + token)
                                                    .bodyValue(body)
                                                    .retrieve()
                                                    .onStatus(
                                                            HttpStatusCode::isError,
                                                            clientResponse ->
                                                                    clientResponse
                                                                            .bodyToMono(
                                                                                    String.class)
                                                                            .flatMap(
                                                                                    errorBody -> {
                                                                                        if (clientResponse
                                                                                                        .statusCode()
                                                                                                == HttpStatus
                                                                                                        .UNAUTHORIZED) {
                                                                                            evictTokenCache();

                                                                                            return Mono
                                                                                                    .error(
                                                                                                            new BoletoAuthenticationException(
                                                                                                                    "Efí Bank 401 on createCharge; token evicted, will retry: "
                                                                                                                            + errorBody));
                                                                                        }

                                                                                        log.error(
                                                                                                "Efí Bank issueBoleto error: status={} body={}",
                                                                                                clientResponse
                                                                                                        .statusCode(),
                                                                                                errorBody);

                                                                                        return Mono
                                                                                                .error(
                                                                                                        new BoletoGatewayException(
                                                                                                                "Efí Bank returned %s for issueBoleto: %s"
                                                                                                                        .formatted(
                                                                                                                                clientResponse
                                                                                                                                        .statusCode(),
                                                                                                                                errorBody)));
                                                                                    }))
                                                    .bodyToMono(EfiIssueBoletoResponse.class)
                                                    .block(Duration.ofSeconds(30));

                                    if (response == null || response.data() == null) {
                                        throw new BoletoGatewayException(
                                                "Efí Bank returned empty body for issueBoleto");
                                    }

                                    var data = response.data();

                                    var pdfUrl = data.pdf() != null ? data.pdf().charge() : null;

                                    log.info(
                                            "Efí Bank issueBoleto success: chargeId={} status={}",
                                            data.chargeId(),
                                            data.status());

                                    metrics.recordBoletoIssued();

                                    return new BoletoIssuanceResponse(
                                            data.chargeId(),
                                            data.barcode(),
                                            data.billetLink(),
                                            pdfUrl);
                                }));
    }

    @Override
    public String getChargeStatus(long chargeId) {
        log.debug("Calling Efí Bank GET /v1/charge/{}", chargeId);

        return metrics.timeGatewayCall(
                "getChargeStatus",
                () ->
                        retryTemplate.execute(
                                context -> {
                                    context.setAttribute("operation", "getChargeStatus");

                                    var token = authGateway.getAccessToken();

                                    var response =
                                            webClient
                                                    .get()
                                                    .uri(
                                                            props.baseUrl() + "/v1/charge/{id}",
                                                            chargeId)
                                                    .header("Authorization", "Bearer " + token)
                                                    .retrieve()
                                                    .onStatus(
                                                            HttpStatusCode::isError,
                                                            clientResponse ->
                                                                    clientResponse
                                                                            .bodyToMono(
                                                                                    String.class)
                                                                            .flatMap(
                                                                                    errorBody -> {
                                                                                        if (clientResponse
                                                                                                        .statusCode()
                                                                                                == HttpStatus
                                                                                                        .UNAUTHORIZED) {
                                                                                            evictTokenCache();

                                                                                            return Mono
                                                                                                    .error(
                                                                                                            new BoletoAuthenticationException(
                                                                                                                    "Efí Bank 401 on createCharge; token evicted, will retry: "
                                                                                                                            + errorBody));
                                                                                        }

                                                                                        return Mono
                                                                                                .error(
                                                                                                        new BoletoGatewayException(
                                                                                                                "Efí Bank getChargeStatus error %s: %s"
                                                                                                                        .formatted(
                                                                                                                                clientResponse
                                                                                                                                        .statusCode(),
                                                                                                                                errorBody)));
                                                                                    }))
                                                    .bodyToMono(EfiGetChargeDetailResponse.class)
                                                    .block(Duration.ofSeconds(15));

                                    if (response == null || response.data() == null) {
                                        throw new BoletoGatewayException(
                                                "Efí Bank returned empty body for getChargeStatus chargeId="
                                                        + chargeId);
                                    }

                                    log.debug(
                                            "Efí Bank getChargeStatus chargeId={} status={}",
                                            chargeId,
                                            response.data().status());

                                    return response.data().status();
                                }));
    }

    private RetryListener efiRetryListener() {
        return new RetryListener() {
            @Override
            public <T, E extends Throwable> void onError(
                    RetryContext context, RetryCallback<T, E> callback, Throwable t) {
                int attempt = context.getRetryCount();

                String operation = (String) context.getAttribute("operation");

                if (TransientExceptionClassifier.isRetryable(t)) {
                    log.warn(
                            "Efí Bank transient error on {} (attempt {}/{}), retrying…",
                            operation,
                            attempt + 1,
                            retryProps.maxAttempts(),
                            t);

                    metrics.recordGatewayRetry(operation != null ? operation : "-", attempt + 1);
                } else {
                    log.error(
                            "Non-retryable failure on Efí Bank {} (attempt {})",
                            operation,
                            attempt + 1,
                            t);
                }

                log.error(
                        "Efí Bank {} attempt {} failed for: {}",
                        operation,
                        attempt + 1,
                        t.getMessage());
            }
        };
    }

    private EfiIssueBoletoRequest toEfiRequest(BoletoIssuanceRequest req) {
        var efiAddress = toEfiAddress(req.payerAddress());

        var customer =
                req.payerDocument().length() == CNPJ_LENGTH
                        ? EfiIssueBoletoRequest.Customer.cnpj(
                                req.payerName(), req.payerDocument(), efiAddress)
                        : EfiIssueBoletoRequest.Customer.cpf(
                                req.payerName(), req.payerDocument(), efiAddress);

        int amountInCents =
                req.amount()
                        .multiply(BigDecimal.valueOf(100))
                        .setScale(0, RoundingMode.HALF_UP)
                        .intValueExact();

        var billet =
                new EfiIssueBoletoRequest.BankingBillet(
                        customer, req.dueDate().format(DATE_FORMAT), req.description());
        var metadata = new EfiIssueBoletoRequest.Metadata(req.notificationUrl(), null);

        var item = new EfiIssueBoletoRequest.Item(req.description(), amountInCents, 1);

        return new EfiIssueBoletoRequest(
                List.of(item), metadata, new EfiIssueBoletoRequest.Payment(billet));
    }

    private EfiIssueBoletoRequest.Address toEfiAddress(Address address) {
        return new EfiIssueBoletoRequest.Address(
                address.getStreet(),
                address.getNumber(),
                address.getNeighborhood(),
                address.getZipcode(),
                address.getCity(),
                address.getState());
    }

    private void evictTokenCache() {
        var cache = cacheManager.getCache("efi-cobrancas-oauth-token");

        if (cache != null) {
            cache.evict("access_token");
            log.info("Evicted Efí Cobranças OAuth2 token from cache after 401 response");
        }
    }
}
