package com.example.minimalphone.data.repository

import com.example.minimalphone.data.datasource.InstalledAppsDataSource
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.domain.repository.AppsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [AppsRepository] on top of Android's package manager. */
class AppsRepositoryImpl(
    private val installedAppsDataSource: InstalledAppsDataSource,
) : AppsRepository {
    override fun observeLaunchableApps(): Flow<List<InstalledApp>> =
        installedAppsDataSource.generation.map { getLaunchableApps() }

    override suspend fun getLaunchableApps(): List<InstalledApp> =
        installedAppsDataSource.getLaunchableApps()

    override suspend fun getBlockableApps(): List<InstalledApp> {
        val essential = installedAppsDataSource.getEssentialPackages().all
        return getLaunchableApps().filter { it.packageName !in essential }
    }

    override suspend fun isBlockable(packageName: String): Boolean =
        getBlockableApps().any { it.packageName == packageName }

    override suspend fun isHomeApp(packageName: String): Boolean =
        packageName in installedAppsDataSource.getEssentialPackages().homeApps

    override suspend fun isOtherHomeScreen(packageName: String, screenName: String): Boolean =
        packageName to screenName in installedAppsDataSource.getEssentialPackages().otherHomeScreens

    override suspend fun isCallApp(packageName: String): Boolean =
        packageName in installedAppsDataSource.getEssentialPackages().callApps

    override suspend fun defaultBrowser(): String? = installedAppsDataSource.defaultBrowser()

    override suspend fun suggestFavourites(): List<String> = installedAppsDataSource.suggestFavourites()
}
