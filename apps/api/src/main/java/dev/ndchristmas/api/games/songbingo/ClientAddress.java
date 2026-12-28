package dev.ndchristmas.api.games.songbingo;

import java.net.InetAddress;
import java.net.UnknownHostException;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The address of the phone that sent a request. Behind the web app's proxy every request comes
 * from this computer, and the proxy names the phone in {@code X-Forwarded-For}. The header is only
 * believed from loopback: anyone else could write whatever they like in it.
 */
final class ClientAddress {

    private ClientAddress() {
    }

    static String of(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || !isLoopback(remote)) {
            return remote;
        }
        // The proxy appends to what it received, so only the last entry is its own.
        String last = forwarded.substring(forwarded.lastIndexOf(',') + 1).strip();
        return last.isEmpty() ? remote : last;
    }

    private static boolean isLoopback(String address) {
        try {
            // A literal address, as the servlet container gives it, is never looked up by name.
            return InetAddress.getByName(address).isLoopbackAddress();
        } catch (UnknownHostException unreadable) {
            return false;
        }
    }
}
