package com.vitalflow.app.di;

import android.os.SystemClock;

import com.vitalflow.app.security.AppLock;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;
import dagger.hilt.InstallIn;
import dagger.hilt.components.SingletonComponent;

@Module
@InstallIn(SingletonComponent.class)
public class SecurityModule {

    @Provides
    @Singleton
    public AppLock provideAppLock() {
        // elapsedRealtime cannot be moved by changing the device date, and it counts time asleep.
        return new AppLock(SystemClock::elapsedRealtime);
    }
}
