package com.example

import android.app.Application
import com.example.core.automation.AndroidDeviceAutomationController
import com.example.core.network.ConnectionTester
import com.example.core.network.ModelDiscoveryService
import com.example.core.network.UniversalAiClient
import com.example.core.security.CryptoVault
import com.example.data.HomaRepository
import com.example.data.db.HomaDatabase
import com.example.data.prefs.SettingsDataStore

class HomaApplication : Application() {
    val database: HomaDatabase by lazy { HomaDatabase.getInstance(this) }
    val settingsStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val cryptoVault: CryptoVault by lazy { CryptoVault(this) }
    val repository: HomaRepository by lazy {
        HomaRepository(database, settingsStore, cryptoVault)
    }
    val aiClient: UniversalAiClient by lazy { UniversalAiClient() }
    val connectionTester: ConnectionTester by lazy { ConnectionTester() }
    val modelDiscoveryService: ModelDiscoveryService by lazy { ModelDiscoveryService() }
    val automationController: AndroidDeviceAutomationController by lazy {
        AndroidDeviceAutomationController(this)
    }
}
