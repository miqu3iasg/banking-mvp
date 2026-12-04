package com.miqu3iasg.banking.compliance.gateway;

import com.miqu3iasg.banking.compliance.exception.CnpjNotFoundException;
import com.miqu3iasg.banking.compliance.exception.ComplianceServiceUnavailableException;
import com.miqu3iasg.banking.compliance.gateway.dto.BrasilApiCnpjResponse;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * BrasilAPI implementation of {@link ComplianceGateway}.
 *
 * <p>Queries BrasilAPI for CNPJ data and maps the HTTP outcome to a compliance exception:
 *
 * <ul>
 *   <li>404 → {@link CnpjNotFoundException};
 *   <li>400 → {@link ComplianceServiceUnavailableException} carrying the response body, so a
 *       malformed CNPJ is reported as an outage rather than a client error;
 *   <li>any other error status → {@link ComplianceServiceUnavailableException} with the status and
 *       body logged at error level;
 *   <li>a {@code null} body, which is how an empty 200 response surfaces → {@link
 *       ComplianceServiceUnavailableException}.
 * </ul>
 *
 * <p>The call blocks the calling thread for at most eight seconds. There is no retry and no circuit
 * breaker here; the read timeout from {@code BrasilApiProperties} usually fires first.
 */
@Slf4j
@Component
public class BrasilApiComplianceGateway implements ComplianceGateway {

    /** Client already bound to the BrasilAPI base URL by {@code BrasilApiWebClientConfig}. */
    private final WebClient webClient;

    /**
     * Constructs a BrasilApiComplianceGateway.
     *
     * @param webClientValue the BrasilAPI WebClient, qualified as {@code brasilApiWebClient}
     */
    public BrasilApiComplianceGateway(@Qualifier("brasilApiWebClient") WebClient webClientValue) {
        this.webClient = webClientValue;
    }

    /**
     * Fetches a CNPJ record from BrasilAPI.
     *
     * <p>Runs synchronously: it subscribes with {@code block} and returns only after the response
     * is decoded.
     *
     * @param cnpj the CNPJ to look up, already sanitised to digits
     * @return the decoded response, never {@code null}
     * @throws CnpjNotFoundException if BrasilAPI responds 404
     * @throws ComplianceServiceUnavailableException if BrasilAPI responds with another error, the
     *     call times out, or the body is empty
     */
    @Override
    public BrasilApiCnpjResponse fetchCnpj(String cnpj) {
        var response =
                webClient
                        .get()
                        .uri("/cnpj/v1/{cnpj}", cnpj)
                        .retrieve()
                        .onStatus(
                                status -> status == HttpStatus.NOT_FOUND,
                                clientResponse -> Mono.error(new CnpjNotFoundException(cnpj)))
                        .onStatus(
                                status -> status == HttpStatus.BAD_REQUEST,
                                clientResponse ->
                                        clientResponse
                                                .bodyToMono(String.class)
                                                .flatMap(
                                                        body ->
                                                                Mono.error(
                                                                        new ComplianceServiceUnavailableException(
                                                                                "BrasilAPI rejected the request: "
                                                                                        + body))))
                        .onStatus(
                                HttpStatusCode::isError,
                                clientResponse ->
                                        clientResponse
                                                .bodyToMono(String.class)
                                                .flatMap(
                                                        body -> {
                                                            log.error(
                                                                    "BrasilAPI error fetching CNPJ {}: status={} body={}",
                                                                    cnpj,
                                                                    clientResponse.statusCode(),
                                                                    body);

                                                            return Mono.error(
                                                                    new ComplianceServiceUnavailableException(
                                                                            "BrasilAPI returned %s: %s"
                                                                                    .formatted(
                                                                                            clientResponse
                                                                                                    .statusCode(),
                                                                                            body)));
                                                        }))
                        .bodyToMono(BrasilApiCnpjResponse.class)
                        .block(Duration.ofSeconds(8));

        if (response == null) {
            throw new ComplianceServiceUnavailableException(
                    "BrasilAPI returned an empty response for CNPJ " + cnpj);
        }

        log.debug("BrasilAPI CNPJ fetch success: cnpj={}", cnpj);

        return response;
    }
}
