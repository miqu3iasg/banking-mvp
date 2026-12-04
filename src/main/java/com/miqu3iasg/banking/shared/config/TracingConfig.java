package com.miqu3iasg.banking.shared.config;

import com.miqu3iasg.banking.shared.observability.TracingAttributes;
import io.micrometer.common.KeyValue;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationFilter;
import io.micrometer.observation.transport.RequestReplyReceiverContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequest;

/**
 * Configures the observation filter that enriches outbound HTTP observations.
 *
 * <p>The filter inspects the request URL and adds domain-specific high-cardinality key values for
 * Efí Bank PIX, Efí Bank Boleto and BrasilAPI CNPJ calls: an operation name plus, where present,
 * the transaction id, PIX key or CNPJ. It is a no-op for URLs it does not recognise.
 *
 * <p>The PIX key and CNPJ become part of the span, so any configured trace exporter receives them;
 * a PIX key may itself be a CPF, phone number, or e-mail address.
 */
@Configuration
public class TracingConfig {

    /**
     * Observation filter that enriches Efí Bank and BrasilAPI observations with domain-specific
     * attributes.
     *
     * <p>Recognised URL fragments are {@code /v2/cob/} (PIX charge), {@code /v2/gn/evp} (PIX key
     * management), {@code /v2/webhook/} (webhook registration), {@code /v1/charge/} (Boleto),
     * {@code /v1/charge/one-step} (Boleto issuance) and {@code /cnpj/v1/} (CNPJ lookup).
     *
     * @return the configured ObservationFilter
     */
    @Bean
    ObservationFilter efiOperationFilter() {
        return context -> {
            String httpUrl = extractHttpUrl(context);
            if (httpUrl == null) {
                return context;
            }

            enrichEfiPix(context, httpUrl);
            enrichEfiBoleto(context, httpUrl);
            enrichCnpjLookup(context, httpUrl);

            return context;
        };
    }

    /**
     * Adds PIX operation, transaction id and PIX key attributes for Efí PIX URLs.
     *
     * @param context the observation context to enrich
     * @param httpUrl the request URL
     */
    private void enrichEfiPix(Observation.Context context, String httpUrl) {
        if (httpUrl.contains("/v2/cob/")) {
            context.addHighCardinalityKeyValue(
                    KeyValue.of(TracingAttributes.OPERATION, extractEfiPixOperation(httpUrl)));
            String txid = extractPathSegment(httpUrl, "/v2/cob/");
            if (txid != null) {
                context.addHighCardinalityKeyValue(KeyValue.of(TracingAttributes.TXID, txid));
            }
        }

        if (httpUrl.contains("/v2/gn/evp")) {
            context.addHighCardinalityKeyValue(
                    KeyValue.of(TracingAttributes.OPERATION, "evpKeyManagement"));
            String key = extractPathSegment(httpUrl, "/v2/gn/evp/");
            if (key != null) {
                context.addHighCardinalityKeyValue(KeyValue.of(TracingAttributes.PIX_KEY, key));
            }
        }

        if (httpUrl.contains("/v2/webhook/")) {
            context.addHighCardinalityKeyValue(
                    KeyValue.of(TracingAttributes.OPERATION, "webhookRegistration"));
            String key = extractPathSegment(httpUrl, "/v2/webhook/");
            if (key != null) {
                context.addHighCardinalityKeyValue(KeyValue.of(TracingAttributes.PIX_KEY, key));
            }
        }
    }

    /**
     * Adds the Boleto operation name for Efí Boleto URLs.
     *
     * @param context the observation context to enrich
     * @param httpUrl the request URL
     */
    private void enrichEfiBoleto(Observation.Context context, String httpUrl) {
        if (httpUrl.contains("/v1/charge/")) {
            context.addHighCardinalityKeyValue(
                    KeyValue.of(TracingAttributes.OPERATION, extractEfiBoletoOperation(httpUrl)));
        }
    }

    /**
     * Adds the CNPJ lookup operation and the CNPJ value for BrasilAPI URLs.
     *
     * @param context the observation context to enrich
     * @param httpUrl the request URL
     */
    private void enrichCnpjLookup(Observation.Context context, String httpUrl) {
        if (httpUrl.contains("/cnpj/v1/")) {
            context.addHighCardinalityKeyValue(
                    KeyValue.of(TracingAttributes.OPERATION, "cnpjLookup"));
            String cnpj = extractPathSegment(httpUrl, "/cnpj/v1/");
            if (cnpj != null) {
                context.addHighCardinalityKeyValue(KeyValue.of(TracingAttributes.CNPJ, cnpj));
            }
        }
    }

    /**
     * Extracts the request URL from the observation context.
     *
     * <p>Prefers the carrier of a {@code RequestReplyReceiverContext} when it is a {@code
     * ClientHttpRequest}, then falls back to the {@code http.url} context key.
     *
     * @param context the observation context
     * @return the URL, or {@code null} when the context carries none
     */
    private String extractHttpUrl(Observation.Context context) {
        if (context instanceof RequestReplyReceiverContext<?, ?> receiverCtx) {
            var url = receiverHttpUrl(receiverCtx);
            if (url != null) {
                return url;
            }
        }
        var uri = context.get("http.url");

        return uri != null ? uri.toString() : null;
    }

    /**
     * Reads the URL from a receiver context whose carrier is a client request.
     *
     * <p>The carrier type is erased, so the cast is unchecked; a different carrier type simply
     * yields {@code null}.
     *
     * @param receiverCtx the receiver context
     * @return the carrier URL, or {@code null} if the carrier is not a client request
     */
    @SuppressWarnings("unchecked")
    private String receiverHttpUrl(RequestReplyReceiverContext<?, ?> receiverCtx) {
        try {
            var carrier = ((RequestReplyReceiverContext<Object, Object>) receiverCtx).getCarrier();
            if (carrier instanceof ClientHttpRequest request) {
                return request.getURI().toString();
            }
        } catch (ClassCastException ignored) {
        }
        return null;
    }

    /**
     * Names the PIX operation for a charge URL.
     *
     * <p>The method is only called when the URL contains {@code /v2/cob/}, so the {@code efiPix}
     * fallback is unreachable.
     *
     * @param url the request URL
     * @return {@code pixCharge}
     */
    private String extractEfiPixOperation(String url) {
        if (url.contains("/v2/cob/")) {
            return "pixCharge";
        }
        return "efiPix";
    }

    /**
     * Names the Boleto operation for a charge URL.
     *
     * <p>Distinguishes one-step issuance from status queries; the {@code efiBoleto} fallback is
     * unreachable because the caller already checked for {@code /v1/charge/}.
     *
     * @param url the request URL
     * @return {@code issueBoleto} or {@code getChargeStatus}
     */
    private String extractEfiBoletoOperation(String url) {
        if (url.contains("/v1/charge/one-step")) {
            return "issueBoleto";
        }
        if (url.contains("/v1/charge/")) {
            return "getChargeStatus";
        }
        return "efiBoleto";
    }

    /**
     * Extracts the first path segment after a prefix, ignoring a query string.
     *
     * @param url the request URL
     * @param prefix the marker to search for
     * @return the segment, or {@code null} when the prefix is absent or the segment is empty
     */
    private String extractPathSegment(String url, String prefix) {
        int idx = url.indexOf(prefix);
        if (idx < 0) {
            return null;
        }
        String after = url.substring(idx + prefix.length());

        int queryIdx = after.indexOf('?');

        String segment = queryIdx >= 0 ? after.substring(0, queryIdx) : after;

        int slashIdx = segment.indexOf('/');
        if (slashIdx >= 0) {
            segment = segment.substring(0, slashIdx);
        }
        return segment.isEmpty() ? null : segment;
    }
}
