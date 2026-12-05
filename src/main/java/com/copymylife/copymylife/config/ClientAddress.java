package com.copymylife.copymylife.config;

import jakarta.servlet.http.HttpServletRequest;

import java.util.regex.Pattern;

/**
 * The address a request really came from, for rate limits. Behind Railway every request arrives
 * from the platform's proxy on a private address, and the proxy appends the client's address to
 * X-Forwarded-For. Only that header's right-hand end is trusted: entries are read from the right,
 * past private and loopback hops, so anything a client wrote into the header itself (always to the
 * left of what the proxy appended) is never used. A request from a public address directly is
 * taken as it is, header or not.
 */
public final class ClientAddress {

    private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F:]{2,39}");

    private ClientAddress() {
    }

    public static String of(HttpServletRequest request) {
        String remote = request.getRemoteAddr();

        if (remote == null || !isInternal(remote)) {
            return remote;
        }

        String forwarded = request.getHeader("X-Forwarded-For");

        if (forwarded != null) {
            String[] hops = forwarded.split(",");
            for (int i = hops.length - 1; i >= 0; i--) {
                String hop = hops[i].trim();
                if (!looksLikeAddress(hop)) {
                    break;
                }
                if (!isInternal(hop)) {
                    return hop;
                }
            }
        }

        return remote;
    }

    // Loopback means a request made on the same machine: local development and the tests.
    public static boolean isLoopback(String address) {
        return address != null
                && (address.startsWith("127.") || address.equals("::1") || address.equals("0:0:0:0:0:0:0:1"));
    }

    // Loopback and private, link-local and carrier-grade NAT ranges: never a member's own address.
    public static boolean isInternal(String address) {
        String a = address.toLowerCase();
        if (isLoopback(a) || a.startsWith("10.") || a.startsWith("192.168.") || a.startsWith("169.254.")
                || a.startsWith("fc") || a.startsWith("fd") || a.startsWith("fe80:")) {
            return true;
        }
        return inRange(a, "172.", 16, 31) || inRange(a, "100.", 64, 127);
    }

    private static boolean inRange(String address, String prefix, int low, int high) {
        if (!address.startsWith(prefix)) {
            return false;
        }
        String rest = address.substring(prefix.length());
        int dot = rest.indexOf('.');
        if (dot <= 0) {
            return false;
        }
        try {
            int second = Integer.parseInt(rest.substring(0, dot));
            return second >= low && second <= high;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private static boolean looksLikeAddress(String value) {
        return IPV4.matcher(value).matches() || (value.contains(":") && IPV6.matcher(value).matches());
    }
}
