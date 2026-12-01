package com.vitalflow.app.di;

import android.content.Context;

import com.vitalflow.app.data.network.GeminiApiService;
import com.vitalflow.app.privacy.AiConsent;
import com.vitalflow.app.privacy.AiConsentInterceptor;

import java.util.concurrent.TimeUnit;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;
import dagger.hilt.InstallIn;
import dagger.hilt.android.qualifiers.ApplicationContext;
import dagger.hilt.components.SingletonComponent;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

@Module
@InstallIn(SingletonComponent.class)
public class NetworkModule {

    @Provides
    @Singleton
    public GeminiApiService provideGeminiApiService(@ApplicationContext Context context) {

        OkHttpClient okHttpClient = new OkHttpClient.Builder()
                // Nothing goes to Gemini without the user's yes (see privacy/AiConsent).
                .addInterceptor(new AiConsentInterceptor(() -> AiConsent.isAllowed(context)))
                .connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build();

        return new Retrofit.Builder()
                .baseUrl("https://generativelanguage.googleapis.com/")
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(GeminiApiService.class);
    }
}