package com.vitalflow.app.widget;

import com.vitalflow.app.data.dao.AppDao;

import dagger.hilt.EntryPoint;
import dagger.hilt.InstallIn;
import dagger.hilt.components.SingletonComponent;

/** How widgets reach the database (Hilt can't inject an AppWidgetProvider). */
@EntryPoint
@InstallIn(SingletonComponent.class)
public interface WidgetEntryPoint {
    AppDao getAppDao();
}
