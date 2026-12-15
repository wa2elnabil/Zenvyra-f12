package com.zenvyra.app.di

import android.content.Context
import com.zenvyra.app.data.net.LatencyTester
import com.zenvyra.app.data.net.SubscriptionFetcher
import com.zenvyra.app.data.repo.ProfileRepository
import com.zenvyra.app.data.repo.SubscriptionRepository
import com.zenvyra.app.data.store.AppStore
import com.zenvyra.app.parser.SubscriptionParser
import com.zenvyra.app.service.VpnController

class AppContainer(context: Context) {
    val appContext = context.applicationContext
    val store = AppStore()
    val subscriptionRepository = SubscriptionRepository(
        store = store,
        appContext = appContext,
        fetcher = SubscriptionFetcher(),
        parser = SubscriptionParser()
    )
    val profileRepository = ProfileRepository(
        store = store,
        latencyTester = LatencyTester()
    )
    val vpnController = VpnController(appContext)
    val postUpdatePipeline = com.zenvyra.app.data.repo.PostUpdatePipeline(store, profileRepository)
    val pendingImport = kotlinx.coroutines.flow.MutableStateFlow<com.zenvyra.app.data.model.ImportRequest?>(null)
}
