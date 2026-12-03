package com.miqu3iasg.banking.pix.gateway;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response from the provider for a PIX charge creation.
 *
 * @param txid the txid.
 * @param location the location.
 * @param copyPaste the copyPaste.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PixChargeCreationResponse(
        String txid, String location, @JsonProperty("pixCopiaECola") String copyPaste) {}
