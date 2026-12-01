package com.vitalflow.app.auth;

import java.util.Collection;

/** How a signed-in user proves who they are again before a sensitive action. */
public enum ReauthMethod {
    PASSWORD, GOOGLE, UNSUPPORTED;

    /** @param providerIds the sign-in providers linked to the account ("password", "google.com", ...) */
    public static ReauthMethod of(Collection<String> providerIds) {
        // A password needs no account picker, so it wins when both are linked.
        if (providerIds.contains("password")) return PASSWORD;
        if (providerIds.contains("google.com")) return GOOGLE;
        return UNSUPPORTED;
    }
}
