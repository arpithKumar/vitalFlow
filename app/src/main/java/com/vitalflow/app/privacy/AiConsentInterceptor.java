package com.vitalflow.app.privacy;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.util.function.BooleanSupplier;

import okhttp3.Interceptor;
import okhttp3.Response;

/**
 * Last line of defence for AI consent, on the HTTP client that talks only to Gemini: without the
 * user's yes, no request leaves the phone, even from a code path that forgot to ask. GeminiRepository
 * checks first; this catches what it might miss.
 */
public final class AiConsentInterceptor implements Interceptor {

    private final BooleanSupplier allowed;

    public AiConsentInterceptor(BooleanSupplier allowed) {
        this.allowed = allowed;
    }

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        if (!allowed.getAsBoolean()) throw new IOException("AI_NOT_ALLOWED: no request sent to Gemini");
        return chain.proceed(chain.request());
    }
}
