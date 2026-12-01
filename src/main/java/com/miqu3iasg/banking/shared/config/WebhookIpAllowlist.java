package com.miqu3iasg.banking.shared.config;

import java.util.ArrayList;
import java.util.List;
import java.util.StringTokenizer;

/**
 * Allowlist of IP addresses permitted to deliver PIX webhooks.
 *
 * <p>Supports exact IP matches and CIDR-style prefixes (e.g. {@code 10.0.0.0/8}) using simple
 * prefix matching on the IP string. Replaces the hardcoded single IP constant for resilience
 * against Efí Bank webhook IP changes.
 */
public class WebhookIpAllowlist {

    /** The Allowed Ips. */
    private final List<String> allowedIps;

    /**
     * Creates an allowlist from a comma-separated list of IPs or CIDR prefixes.
     *
     * @param allowedIps comma-separated list (e.g. {@code "34.193.116.226,10.0.0.0/8"})
     */
    public WebhookIpAllowlist(String allowedIps) {
        this.allowedIps = new ArrayList<>();
        if (allowedIps == null || allowedIps.isBlank()) {
            return;
        }
        StringTokenizer tokenizer = new StringTokenizer(allowedIps, ",");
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

    private long ipToLong(String ip) {
        String[] octets = ip.split("\\.");
        long result = 0;
        for (String octet : octets) {
            result = result * 256 + Integer.parseInt(octet.trim());
        }
        return result;
    }
}
