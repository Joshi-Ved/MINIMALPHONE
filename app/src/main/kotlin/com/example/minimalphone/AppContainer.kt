package com.example.minimalphone

import android.content.Context
import com.example.minimalphone.data.datasource.HistoryDataSource
import com.example.minimalphone.data.datasource.InstalledAppsDataSource
import com.example.minimalphone.data.datasource.SettingsDataSource
import com.example.minimalphone.data.datasource.UsageStatsDataSource
import com.example.minimalphone.data.repository.AppsRepositoryImpl
import com.example.minimalphone.data.repository.SettingsRepositoryImpl
import com.example.minimalphone.data.repository.StatsRepositoryImpl
import com.example.minimalphone.data.repository.UsageRepositoryImpl
import com.example.minimalphone.domain.repository.AppsRepository
import com.example.minimalphone.domain.repository.SettingsRepository
import com.example.minimalphone.domain.repository.StatsRepository
import com.example.minimalphone.domain.repository.UsageRepository
import com.example.minimalphone.service.FocusGuard
import com.example.minimalphone.service.HomeKeeper
import com.example.minimalphone.service.PausePasses
import com.example.minimalphone.service.RemovalGuard

/** Builds and holds the objects the whole app shares. Each one is created on first use. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val settingsDataSource by lazy { SettingsDataSource(appContext) }
    private val installedAppsDataSource by lazy { InstalledAppsDataSource(appContext) }
    private val usageStatsDataSource by lazy { UsageStatsDataSource(appContext) }
    private val historyDataSource by lazy { HistoryDataSource(appContext) }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepositoryImpl(settingsDataSource)
    }

    val usageRepository: UsageRepository by lazy {
        UsageRepositoryImpl(usageStatsDataSource, installedAppsDataSource)
    }

    val appsRepository: AppsRepository by lazy {
        AppsRepositoryImpl(installedAppsDataSource)
    }

    val statsRepository: StatsRepository by lazy {
        StatsRepositoryImpl(historyDataSource, usageRepository)
    }

    val pausePasses = PausePasses()

    val focusGuard by lazy {
        FocusGuard(settingsRepository, usageRepository, appsRepository, pausePasses)
    }

    val homeKeeper by lazy { HomeKeeper(appContext, settingsRepository) }

    val removalGuard by lazy { RemovalGuard(appContext, settingsRepository, appsRepository) }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as FocusLiteApplication).appContainer
