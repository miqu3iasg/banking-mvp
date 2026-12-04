package com.miqu3iasg.banking.shared.config;

import java.util.ArrayList;
import java.util.List;
import java.util.StringTokenizer;

/**
 * Allowlist of IP addresses permitted to deliver PIX and Boleto webhooks.
 *
 * <p>Supports exact IPv4 matches and IPv4 CIDR blocks (for example {@code 10.0.0.0/8}), converted
 * to a 32-bit value and compared under a prefix mask. An empty or blank configuration yields an
 * empty allowlist, so every request is rejected.
 *
 * <p>The implementation is IPv4-only: an IPv6 address cannot be parsed by {@link #ipToLong}, and a
 * CIDR entry combined with a non-IPv4 candidate raises {@link NumberFormatException}. Prefix
 * lengths are not validated, so values outside 0–32 produce an incorrect mask.
 */
public class WebhookIpAllowlist {

    /** Configured entries, either exact addresses or {@code network/prefix} blocks. */
    private final List<String> allowedIps;

    /**
     * Creates an allowlist from a comma-separated list of IPs or CIDR prefixes.
     *
     * <p>Tokens are trimmed and empty tokens are dropped. A {@code null} or blank value produces an
     * empty allowlist rather than a permissive one.
     *
     * @param allowedIpsValue comma-separated addresses or CIDR blocks
     */
    public WebhookIpAllowlist(String allowedIpsValue) {
        this.allowedIps = new ArrayList<>();
        if (allowedIpsValue == null || allowedIpsValue.isBlank()) {
            return;
        }
        StringTokenizer tokenizer = new StringTokenizer(allowedIpsValue, ",");
        while (tokenizer.hasMoreTokens()) {
            String token = tokenizer.nextToken().trim();
            if (!token.isEmpty()) {
                this.allowedIps.add(token);
            }
        }
    }

    /**
     * Checks whether the given IP is allowed to deliver webhooks.
     *
     * <p>Checks exact matches first, then each CIDR entry. A {@code null} or empty address is
     * rejected without inspecting the allowlist.
     *
     * @param ip the IP address to check
     * @return {@code true} if the IP matches an entry in the allowlist
     */
    public boolean isAllowed(String ip) {
        if (ip == null || ip.isEmpty()) {
            return false;
        }
        for (String allowed : allowedIps) {
            if (allowed.equals(ip)) {
                return true;
            }
            // CIDR match: "10.0.0.0/8" matches any IP in that subnet
            if (allowed.contains("/")) {
                if (ipMatchesCidr(ip, allowed)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Compares an IPv4 address with a CIDR block by masking both to the prefix length.
     *
     * @param ip the candidate address
     * @param cidr the block in {@code network/prefix} form
     * @return {@code true} if both fall in the same block; {@code false} for a malformed entry
     * @throws NumberFormatException if the candidate or network is not dotted-decimal IPv4
     */
    private boolean ipMatchesCidr(String ip, String cidr) {
        String[] parts = cidr.split("/");
        if (parts.length != 2) {
            return false;
        }
        String network = parts[0];

        int prefixLength;
        try {
            prefixLength = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return false;
        }

        long ipLong = ipToLong(ip);

        long networkLong = ipToLong(network);

        long mask;
        if (prefixLength == 0) {
            mask = 0L;
        } else {
            mask = (~0L << (32 - prefixLength)) & 0xFFFFFFFFL;
        }

        return (ipLong & mask) == (networkLong & mask);
    }

    /**
     * Converts a dotted-decimal IPv4 address to its 32-bit value.
     *
     * <p>Octets are not range-checked; the method assumes valid IPv4 input.
     *
     * @param ip the address to convert
     * @return the address as an unsigned 32-bit value held in a {@code long}
     */
    private long ipToLong(String ip) {
        String[] octets = ip.split("\\.");
        long result = 0;
        for (String octet : octets) {
            result = result * 256 + Integer.parseInt(octet.trim());
        }
        return result;
    }
}
