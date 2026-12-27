package com.iiitbasar.placement.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The network address of the visitor, for the rate limits.
 *
 * Behind a hosting platform every request comes from its proxy, which passes the visitor's address in a
 * header. Only the header named in CLIENT_IP_HEADER is trusted. It must be one that the platform always sets
 * itself. X-Forwarded-For is not: visitors can send their own, and most proxies only add to it.
 */
@Component
public class ClientAddress {

    private final String header;

    public ClientAddress(@Value("${app.client-ip-header}") String header) {
        this.header = header.trim();
    }

    public String of(HttpServletRequest request) {

        String value = header.isEmpty() ? null : request.getHeader(header);

        // The longest IPv6 address has 45 characters. Anything else is not an address.
        return value == null || value.isBlank() || value.length() > 45 ? request.getRemoteAddr() : value.trim();
    }
}
