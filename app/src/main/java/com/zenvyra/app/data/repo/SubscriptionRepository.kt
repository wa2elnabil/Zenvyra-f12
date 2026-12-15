package com.zenvyra.app.data.repo

import android.content.Context
import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.Subscription
import com.zenvyra.app.data.net.HeaderText
import com.zenvyra.app.data.net.SubscriptionFetcher
import com.zenvyra.app.data.store.AppStore
import com.zenvyra.app.parser.ShareLinkParser
import com.zenvyra.app.parser.SubscriptionParser
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SubscriptionRepository(
    private val store: AppStore,
    private val appContext: Context? = null,
    private val fetcher: SubscriptionFetcher = SubscriptionFetcher(),
    private val parser: SubscriptionParser = SubscriptionParser()
) {
    private fun headersFor(raw: String): Map<String, String> =
        HeaderText.parseForFetch(raw, appContext, ensureDefaults = false)
    data class ImportResult(
        val subscription: Subscription,
        val profiles: List<ProxyProfile>,
        val skippedLines: Int,
        val addedCount: Int = 0,
        val removedCount: Int = 0,
        val retainedCount: Int = 0
    )

    /** Fetched but unapplied update. Keeping this separate prevents a preview from mutating live data. */
    data class RefreshPreview(
        val subscriptionId: String,
        val baseUpdatedAt: Long,
        val updatedSubscription: Subscription,
        val profiles: List<ProxyProfile>,
        val skippedLines: Int,
        val addedCount: Int,
        val removedCount: Int,
        val retainedCount: Int
    )

    suspend fun addSubscription(remark: String, url: String, headers: String = ""): ImportResult = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val fetched = fetcher.fetch(url, headersFor(headers))
        val parsed = parser.parse(fetched.content, id)
        if (parsed.profiles.isEmpty()) {
            throw IllegalStateException("No supported servers were found in this subscription")
        }
        val now = System.currentTimeMillis()
        val subscription = Subscription(
            id = id,
            remark = remark.trim().ifBlank { defaultRemark(url) },
            url = url.trim(),
            createdAt = now,
            updatedAt = now,
            isManual = false,
            uploadBytes = fetched.userInfo?.uploadBytes ?: 0L,
            downloadBytes = fetched.userInfo?.downloadBytes ?: 0L,
            totalBytes = fetched.userInfo?.totalBytes ?: 0L,
            expireAtEpochSeconds = fetched.userInfo?.expireAtEpochSeconds ?: 0L,
            updateIntervalHours = fetched.updateIntervalHours,
            lastError = null,
            hasUserInfo = fetched.userInfo != null,
            customHeaders = headers.trim()
        )
        store.upsertSubscription(subscription, parsed.profiles)
        ImportResult(subscription, parsed.profiles, parsed.skippedLines)
    }

    fun editSubscription(subscriptionId: String, remark: String, url: String, headers: String) {
        val existing = store.subscriptions.value.firstOrNull { it.id == subscriptionId } ?: return
        store.updateSubscription(
            existing.copy(
                remark = remark.trim().ifBlank { existing.remark },
                url = url.trim().ifBlank { existing.url },
                customHeaders = headers.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun prepareRefresh(subscriptionId: String): RefreshPreview = withContext(Dispatchers.IO) {
        val existing = store.subscriptions.value.firstOrNull { it.id == subscriptionId }
            ?: throw IllegalArgumentException("Subscription no longer exists")
        if (existing.isManual || existing.url.isBlank()) {
            throw IllegalArgumentException("Manual imports cannot be refreshed from a URL")
        }
        try {
            val fetched = fetcher.fetch(existing.url, headersFor(existing.customHeaders))
            val parsed = parser.parse(fetched.content, subscriptionId)
            if (parsed.profiles.isEmpty()) {
                throw IllegalStateException("The subscription returned no supported servers; the existing list was preserved")
            }
            val previousProfiles = store.profiles.value.filter { it.subscriptionId == subscriptionId }
            val previousCount = previousProfiles.size
            if (previousCount >= 6 && parsed.profiles.size * 2 < previousCount) {
                throw IllegalStateException(
                    "Update rejected: provider returned ${parsed.profiles.size} servers, down from $previousCount. " +
                        "The existing list was preserved. Retry later or inspect the provider response."
                )
            }
            val updated = existing.copy(
                updatedAt = System.currentTimeMillis(),
                uploadBytes = fetched.userInfo?.uploadBytes ?: existing.uploadBytes,
                downloadBytes = fetched.userInfo?.downloadBytes ?: existing.downloadBytes,
                totalBytes = fetched.userInfo?.totalBytes ?: existing.totalBytes,
                expireAtEpochSeconds = fetched.userInfo?.expireAtEpochSeconds ?: existing.expireAtEpochSeconds,
                updateIntervalHours = fetched.updateIntervalHours.takeIf { it > 0 } ?: existing.updateIntervalHours,
                lastError = null,
                hasUserInfo = existing.hasUserInfo || fetched.userInfo != null
            )
            val previousIds = previousProfiles.map { it.id }.toSet()
            val incomingIds = parsed.profiles.map { it.id }.toSet()
            RefreshPreview(
                subscriptionId = subscriptionId,
                baseUpdatedAt = existing.updatedAt,
                updatedSubscription = updated,
                profiles = parsed.profiles,
                skippedLines = parsed.skippedLines,
                addedCount = (incomingIds - previousIds).size,
                removedCount = (previousIds - incomingIds).size,
                retainedCount = (previousIds intersect incomingIds).size
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            store.updateSubscription(existing.copy(lastError = error.message ?: "Update failed"))
            throw error
        }
    }

    fun applyRefresh(preview: RefreshPreview): ImportResult {
        val current = store.subscriptions.value.firstOrNull { it.id == preview.subscriptionId }
            ?: throw IllegalStateException("Subscription was deleted while the preview was open")
        if (current.updatedAt != preview.baseUpdatedAt) {
            throw IllegalStateException("Subscription changed after this preview was created. Fetch it again before applying.")
        }
        store.upsertSubscription(preview.updatedSubscription, preview.profiles)
        return ImportResult(
            preview.updatedSubscription, preview.profiles, preview.skippedLines,
            preview.addedCount, preview.removedCount, preview.retainedCount
        )
    }

    suspend fun refreshSubscription(subscriptionId: String): ImportResult =
        applyRefresh(prepareRefresh(subscriptionId))

    fun deleteSubscription(subscriptionId: String) {
        store.deleteSubscription(subscriptionId)
    }

    /**
     * Import a pasted subscription body (share-link list, SIP008, Clash YAML, or Xray JSON)
     * as a manual subscription that cannot be refreshed from a URL.
     */
    fun importDocumentContent(content: String, remark: String = "Imported list"): ImportResult {
        val id = UUID.randomUUID().toString()
        val parsed = parser.parse(content, id)
        if (parsed.profiles.isEmpty()) {
            throw IllegalStateException("No supported servers were found in this document")
        }
        val now = System.currentTimeMillis()
        val subscription = Subscription(
            id = id,
            remark = remark.trim().ifBlank { "Imported list" },
            url = "",
            createdAt = now,
            updatedAt = now,
            isManual = true
        )
        store.upsertSubscription(subscription, parsed.profiles)
        return ImportResult(subscription, parsed.profiles, parsed.skippedLines, addedCount = parsed.profiles.size)
    }

    fun importManualLink(rawLink: String): ProxyProfile {
        val parsed = ShareLinkParser().parse(
            rawLink = rawLink.trim(),
            subscriptionId = AppStore.MANUAL_SUBSCRIPTION_ID,
            sortOrder = 0
        ) ?: throw IllegalArgumentException("Unsupported or malformed share link")
        val manual = store.subscriptions.value.firstOrNull {
            it.id == AppStore.MANUAL_SUBSCRIPTION_ID
        }
        if (manual != null) {
            store.addProfile(parsed)
            store.updateSubscription(manual.copy(updatedAt = System.currentTimeMillis()))
        } else {
            val now = System.currentTimeMillis()
            val subscription = Subscription(
                id = AppStore.MANUAL_SUBSCRIPTION_ID,
                remark = "Manual imports",
                url = "",
                createdAt = now,
                updatedAt = now,
                isManual = true
            )
            store.upsertSubscription(subscription, listOf(parsed))
        }
        return parsed
    }

    private fun defaultRemark(url: String): String {
        val host = url.substringAfter("://", url).substringBefore('/').substringBefore(':')
        return host.ifBlank { "Subscription" }
    }
}
