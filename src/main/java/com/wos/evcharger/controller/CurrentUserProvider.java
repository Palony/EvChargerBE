package com.wos.evcharger.controller;

import com.wos.evcharger.exception.InvalidClientIdException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * Identyfikuje użytkownika po nagłówku X-Client-Id.
 * Format ograniczony do znaków bezpiecznych i max 64 (długość kolumny client_id).
 */
@Component
@RequiredArgsConstructor
public class CurrentUserProvider {

    public static final String HEADER = "X-Client-Id";

    private static final Pattern VALID_CLIENT_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    /** Spring wstrzykuje proxy, które zawsze wskazuje na bieżące żądanie. */
    private final HttpServletRequest request;

    public String getClientId() {
        String clientId = request.getHeader(HEADER);
        if (clientId == null || clientId.isBlank()) {
            throw new InvalidClientIdException("Missing " + HEADER + " header");
        }
        if (!VALID_CLIENT_ID.matcher(clientId).matches()) {
            throw new InvalidClientIdException(
                    HEADER + " must be 1-64 characters: letters, digits, '-' or '_'");
        }
        return clientId;
    }
}
