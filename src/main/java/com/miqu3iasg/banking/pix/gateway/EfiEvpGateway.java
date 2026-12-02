package com.miqu3iasg.banking.pix.gateway;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.miqu3iasg.banking.pix.exception.PixGatewayException;
import com.miqu3iasg.banking.pix.metrics.PixMetrics;
import java.time.Duration;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Gateway for managing EVP (Endereço Virtual de Pagamento) PIX keys at Efí Bank.
 *
 * <p><strong>What is EVP:</strong> EVP stands for Endereço Virtual de Pagamento — a randomly
 * generated UUID issued by BACEN's DICT that serves as a PIX key. Unlike CPF, CNPJ, phone, or
 * e-mail keys, EVP keys have no personal meaning: they are opaque UUIDs that route payments to a
 * specific account.
 *
 * <p><strong>When to use EVP vs regular PIX keys:</strong>
 *
 * <ul>
 *   <li>EVP — preferred for businesses that need multiple dynamic keys (e.g. one per product,
 *       merchant, or payment link), or when privacy is required.
 *   <li>Regular keys (CPF, CNPJ, phone, e-mail) — suitable for individuals or companies that want a
 *       single, memorable key tied to an identity.
 * </ul>
 *
 * <p><strong>Limits:</strong> Efí Bank enforces a maximum number of active EVP keys per account.
 * Attempting to exceed this limit returns HTTP 400.
 *
 * <p><strong>Production only — Sandbox NOT supported:</strong> All three EVP endpoints (POST, GET,
 * DELETE /v2/gn/evp) are unavailable in Efí Bank's homologation (sandbox) environment. Calls
 * against the sandbox base URL will return HTTP 500.
 */
@Slf4j
@ConditionalOnProperty(name = "efi.webclient.enabled", havingValue = "true", matchIfMissing = true)
@Component
public class EfiEvpGateway {

    /** The Web Client. */
    private final WebClient webClient;

    /** The Auth Gateway. */
    private final EfiPixAuthGateway authGateway;

    /** The Metrics. */
    private final PixMetrics metrics;

    /**
     * Constructs an EfiEvpGateway.
     *
     * @param webClientValue the webClientValue.
     * @param authGatewayValue the authGatewayValue.
     * @param metricsValue the metricsValue.
     */
    public EfiEvpGateway(
            @Qualifier("efiPixWebClient") WebClient webClientValue,
            EfiPixAuthGateway authGatewayValue,
            PixMetrics metricsValue) {
        this.webClient = webClientValue;
        this.authGateway = authGatewayValue;
        this.metrics = metricsValue;
    }

    /**
     * Creates a new EVP (random) PIX key via Efí Bank {@code POST /v2/gn/evp}.
     *
     * <p>Each call generates a fresh UUID from BACEN DICT and registers it against the
     * authenticated account.
     *
     * @return the newly created EVP key UUID
     * @throws PixGatewayException if the account has reached its EVP key limit (HTTP 400), or if
     *     any other provider error occurs
     */
    public String createEvpKey() {
        log.info("Calling Efí Bank POST /v2/gn/evp (create random PIX key)");

        return metrics.timeGatewayCall(
                "createEvpKey",
                () -> {
                    var token = authGateway.getAccessToken();
                    var response =
                            webClient
                                    .post()
                                    .uri("/v2/gn/evp")
                                    .header("Authorization", "Bearer " + token)
                                    .retrieve()
                                    .onStatus(
                                            status -> status == HttpStatus.BAD_REQUEST,
                                            clientResponse ->
                                                    clientResponse
                                                            .bodyToMono(String.class)
                                                            .map(
                                                                    body ->
                                                                            new PixGatewayException(
                                                                                    "EVP key creation failed; limit reached: "
                                                                                            + body)))
                                    .onStatus(
                                            HttpStatusCode::isError,
                                            clientResponse ->
                                                    clientResponse
                                                            .bodyToMono(String.class)
                                                            .map(
                                                                    body ->
                                                                            new PixGatewayException(
                                                                                    "Efí Bank EVP create error: "
                                                                                            + body)))
                                    .bodyToMono(EvpCreateResponse.class)
                                    .block(Duration.ofSeconds(10));

                    if (response == null || response.key() == null) {
                        throw new PixGatewayException("Efí Bank returned empty EVP key response");
                    }

                    log.info("Efí Bank EVP key created: key={}", response.key());

                    metrics.recordEvpKeyCreated();

                    return response.key();
                });
    }

    /**
     * Lists all active EVP keys registered to the authenticated account via Efí Bank {@code GET
     * /v2/gn/evp}.
     *
     * <p>Returns an empty list if the account has no active EVP keys.
     *
     * @return an immutable list of EVP key UUIDs; never {@code null}, may be empty
     * @throws PixGatewayException if the provider returns an unexpected error
     */
    public List<String> listEvpKeys() {
        log.debug("Calling Efí Bank GET /v2/gn/evp (list random PIX keys)");

        return metrics.timeGatewayCall(
                "listEvpKeys",
                () -> {
                    var token = authGateway.getAccessToken();
                    var response =
                            webClient
                                    .get()
                                    .uri("/v2/gn/evp")
                                    .header("Authorization", "Bearer " + token)
                                    .retrieve()
                                    .onStatus(
                                            HttpStatusCode::isError,
                                            clientResponse ->
                                                    clientResponse
                                                            .bodyToMono(String.class)
                                                            .map(
                                                                    body ->
                                                                            new PixGatewayException(
                                                                                    "Efí Bank EVP list error: "
                                                                                            + body)))
                                    .bodyToMono(EvpListResponse.class)
                                    .block(Duration.ofSeconds(10));

                    if (response == null || response.keys() == null) {
                        return List.of();
                    }

                    metrics.recordEvpKeyListed();

                    return response.keys();
                });
    }

    /**
     * Deletes a random (EVP) PIX key from Efí Bank via {@code DELETE /v2/gn/evp/{key}}.
     *
     * <p><strong>WARNING — IRREVERSIBLE:</strong> The UUID generated by BACEN DICT cannot be
     * recreated after deletion.
     *
     * @param key the UUID of the EVP key to delete
     * @throws PixGatewayException if deletion fails with an unexpected provider error
     */
    public void deleteEvpKey(String key) {
        log.info("Calling Efí Bank DELETE /v2/gn/evp/{} (delete random PIX key)", key);

        metrics.timeGatewayCall(
                "deleteEvpKey",
                () -> {
                    var token = authGateway.getAccessToken();

                    webClient
                            .delete()
                            .uri("/v2/gn/evp/{key}", key)
                            .header("Authorization", "Bearer " + token)
                            .retrieve()
                            .onStatus(
                                    status -> status != HttpStatus.BAD_REQUEST && status.isError(),
                                    clientResponse ->
                                            clientResponse
                                                    .bodyToMono(String.class)
                                                    .map(
                                                            body ->
                                                                    new PixGatewayException(
                                                                            "Efí Bank EVP delete error: "
                                                                                    + body)))
                            .bodyToMono(Void.class)
                            .block(Duration.ofSeconds(10));

                    log.info("Efí Bank EVP key deleted: key={}", key);
                    metrics.recordEvpKeyDeleted();

                    return null;
                });
    }

    /**
     * Response for POST /v2/gn/evp: {@code { "key": "uuid" } }.
     *
     * @param key the key.
     * @return the result.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record EvpCreateResponse(@JsonProperty("chave") String key) {}

    /**
     * Response for GET /v2/gn/evp: {@code { "keys": ["uuid1", "uuid2"] } }.
     *
     * @param keys the keys.
     * @return the result.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record EvpListResponse(@JsonProperty("chaves") List<String> keys) {}
}
