package com.personal10k.app.data

import android.os.Build
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.local.AppDatabase
import com.personal10k.app.data.local.EntrySyncStatus
import com.personal10k.app.data.local.PendingEntryEntity
import com.personal10k.app.data.local.SnapshotCacheEntity
import com.personal10k.app.data.local.SyncedTxEntity
import com.personal10k.app.data.remote.ApiClient
import com.personal10k.app.data.remote.DeleteTxRequestDto
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.data.remote.QrPairPayload
import com.personal10k.app.data.remote.SyncEntryDto
import com.personal10k.app.data.remote.UpdateTxRequestDto
import com.personal10k.app.data.security.CredentialStore
import com.personal10k.app.data.security.PairedCredentials
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import java.util.Locale
import java.util.UUID

data class SyncOutcome(
    val syncedCount: Int,
    val duplicateCount: Int,
    val rejectedCount: Int,
    val serverTime: String
)

class LedgerRepository(
    private val db: AppDatabase,
    private val api: ApiClient,
    val creds: CredentialStore
) {
    val unsyncedEntries: Flow<List<PendingEntryEntity>> = db.pendingEntryDao().observeUnsynced()
    val cachedAccounts: Flow<List<AccountCacheEntity>> = db.accountCacheDao().observeAll()
    val syncedTxs: Flow<List<SyncedTxEntity>> = db.syncedTxDao().observeAll()
    val cachedSnapshot: Flow<MobileSnapshotDto?> = db.snapshotCacheDao().observe().map { entity ->
        entity?.let {
            runCatching { api.json.decodeFromString<MobileSnapshotDto>(it.json) }.getOrNull()
        }
    }

    private fun deviceLabel(): String {
        val brand = Build.BRAND?.replaceFirstChar { it.uppercase(Locale.US) }.orEmpty()
        val model = Build.MODEL.orEmpty()
        return if (model.startsWith(brand, ignoreCase = true)) model else "$brand $model".trim().ifEmpty { "Android" }
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        return "https://$trimmed"
    }

    suspend fun pairByPassword(serverUrl: String, password: String): SyncOutcome {
        val normalized = normalizeUrl(serverUrl)
        val res = api.loginWithPassword(normalized, password, deviceLabel())
        creds.saveCredentials(
            PairedCredentials(
                serverUrl = normalized,
                deviceToken = res.token,
                deviceId = res.deviceId,
                deviceName = res.name
            )
        )
        return syncNow()
    }

    suspend fun pairByQrRaw(rawQr: String): SyncOutcome {
        val payload = runCatching { api.json.decodeFromString<QrPairPayload>(rawQr.trim()) }
            .getOrElse { throw IllegalArgumentException("无法识别配对二维码，请扫描个人财报网页端生成的二维码") }
        if (payload.url.isBlank() || payload.code.isBlank()) {
            throw IllegalArgumentException("二维码缺少服务器地址或配对码")
        }
        val normalized = normalizeUrl(payload.url)
        val res = api.redeemPairingCode(normalized, payload.code, deviceLabel())
        creds.saveCredentials(
            PairedCredentials(
                serverUrl = normalized,
                deviceToken = res.token,
                deviceId = res.deviceId,
                deviceName = res.name
            )
        )
        return syncNow()
    }

    suspend fun saveEntryLocally(
        date: String,
        type: String,
        payee: String,
        memo: String,
        amount: Double,
        category: String,
        payAccount: String
    ): PendingEntryEntity {
        val entity = PendingEntryEntity(
            clientId = UUID.randomUUID().toString(),
            date = date,
            type = type,
            payee = payee.trim(),
            memo = memo.trim().ifEmpty { defaultMemoForType(type) },
            amount = amount,
            category = category,
            payAccount = payAccount,
            status = EntrySyncStatus.PENDING
        )
        db.pendingEntryDao().upsert(entity)
        return entity
    }

    suspend fun updatePendingEntry(entry: PendingEntryEntity) {
        db.pendingEntryDao().upsert(
            entry.copy(
                payee = entry.payee.trim(),
                memo = entry.memo.trim().ifEmpty { defaultMemoForType(entry.type) },
                status = EntrySyncStatus.PENDING,
                errorMessage = null
            )
        )
    }

    suspend fun deleteUnsynced(clientId: String) {
        db.pendingEntryDao().deleteUnsynced(clientId)
    }

    suspend fun retryEntry(clientId: String) {
        db.pendingEntryDao().retryRejected(clientId)
    }

    suspend fun syncNow(periodKey: String? = null): SyncOutcome {
        val c = creds.getCredentials() ?: throw IllegalStateException("尚未绑定服务器")
        val pending = db.pendingEntryDao().getPending()
        val dtos = pending.map { e ->
            SyncEntryDto(
                clientId = e.clientId,
                date = e.date,
                type = e.type,
                payee = e.payee,
                memo = e.memo,
                amount = e.amount,
                category = e.category,
                payAccount = e.payAccount
            )
        }

        val resp = api.sync(c.serverUrl, c.deviceToken, dtos, period = periodKey)
        val acked = (resp.syncedIds + resp.duplicateIds).distinct()
        if (acked.isNotEmpty()) {
            db.pendingEntryDao().markSynced(acked)
        }
        for (rej in resp.rejected) {
            if (rej.clientId.isNotBlank()) {
                db.pendingEntryDao().markRejected(rej.clientId, rej.error.ifBlank { "校验失败" })
            }
        }
        // Keep synced local history for 30 days as safety buffer
        db.pendingEntryDao().pruneOldSynced(System.currentTimeMillis() - 30L * 24 * 3600 * 1000)

        resp.snapshot?.let { snap ->
            persistSnapshot(snap)
            creds.setLastSyncTime(snap.serverTime)
        }

        return SyncOutcome(
            syncedCount = resp.syncedIds.size,
            duplicateCount = resp.duplicateIds.size,
            rejectedCount = resp.rejected.size,
            serverTime = resp.snapshot?.serverTime ?: ""
        )
    }

    suspend fun switchPeriod(periodKey: String): MobileSnapshotDto {
        val c = creds.getCredentials() ?: throw IllegalStateException("尚未绑定服务器")
        val snap = api.fetchSnapshot(c.serverUrl, c.deviceToken, period = periodKey)
        persistSnapshot(snap)
        creds.setSelectedPeriodKey(snap.activePeriodKey)
        creds.setLastSyncTime(snap.serverTime)
        return snap
    }

    suspend fun closePeriod(endDate: String, label: String): MobileSnapshotDto {
        val c = creds.getCredentials() ?: throw IllegalStateException("尚未绑定服务器")
        val snap = api.closePeriod(c.serverUrl, c.deviceToken, endDate = endDate, label = label)
        persistSnapshot(snap)
        creds.setSelectedPeriodKey(snap.activePeriodKey)
        creds.setLastSyncTime(snap.serverTime)
        return snap
    }

    suspend fun reopenLastPeriod(): MobileSnapshotDto {
        val c = creds.getCredentials() ?: throw IllegalStateException("尚未绑定服务器")
        val snap = api.reopenLastPeriod(c.serverUrl, c.deviceToken)
        persistSnapshot(snap)
        creds.setSelectedPeriodKey(snap.activePeriodKey)
        creds.setLastSyncTime(snap.serverTime)
        return snap
    }

    suspend fun updateSyncedTransaction(
        id: String,
        clientId: String?,
        periodKey: String?,
        date: String,
        type: String,
        payee: String,
        memo: String,
        amount: Double,
        category: String,
        payAccount: String
    ): MobileSnapshotDto {
        val c = creds.getCredentials() ?: throw IllegalStateException("尚未绑定服务器")
        val snap = api.updateTransaction(
            baseUrl = c.serverUrl,
            deviceToken = c.deviceToken,
            request = UpdateTxRequestDto(
                id = id,
                clientId = clientId,
                period = periodKey,
                date = date,
                type = type,
                payee = payee.trim(),
                memo = memo.trim().ifEmpty { defaultMemoForType(type) },
                amount = amount,
                category = category,
                payAccount = payAccount
            )
        )
        persistSnapshot(snap)
        creds.setLastSyncTime(snap.serverTime)
        return snap
    }

    suspend fun deleteSyncedTransaction(
        id: String,
        clientId: String?,
        periodKey: String?
    ): MobileSnapshotDto {
        val c = creds.getCredentials() ?: throw IllegalStateException("尚未绑定服务器")
        val snap = api.deleteTransaction(
            baseUrl = c.serverUrl,
            deviceToken = c.deviceToken,
            request = DeleteTxRequestDto(id = id, clientId = clientId, period = periodKey)
        )
        persistSnapshot(snap)
        creds.setLastSyncTime(snap.serverTime)
        return snap
    }

    private suspend fun persistSnapshot(snap: MobileSnapshotDto) {
        db.snapshotCacheDao().save(
            SnapshotCacheEntity(
                id = 1,
                json = api.json.encodeToString(snap),
                updatedAt = System.currentTimeMillis()
            )
        )
        db.accountCacheDao().replaceAll(
            snap.accounts.mapIndexed { idx, a ->
                AccountCacheEntity(
                    account = a.account,
                    name = a.name,
                    root = a.root,
                    row = a.row,
                    balance = a.balance,
                    sortOrder = idx
                )
            }
        )
        db.syncedTxDao().replaceAll(
            snap.recentTxs.mapIndexed { idx, t ->
                SyncedTxEntity(
                    id = t.id,
                    clientId = t.clientId,
                    date = t.date,
                    payee = t.payee,
                    narration = t.narration,
                    amount = t.amount,
                    direction = t.direction,
                    txType = t.txType,
                    locked = t.locked,
                    editable = t.editable,
                    deletable = t.deletable,
                    primaryAccount = t.primaryAccount,
                    primaryName = t.primaryName,
                    counterAccount = t.counterAccount,
                    counterName = t.counterName,
                    postingsJson = api.json.encodeToString(t.postings),
                    sortOrder = idx
                )
            }
        )
    }

    suspend fun unbindDevice() {
        creds.clearCredentials()
        // Keep unsynced local entries intact so user never loses offline work on accidental unbind
        db.snapshotCacheDao().clear()
        db.syncedTxDao().clear()
    }

    suspend fun buildLocalBeancountExport(): String {
        val entries = db.pendingEntryDao().getAllForExport()
        val sb = StringBuilder()
        sb.appendLine("; Personal 10-K Mobile Local Backup")
        sb.appendLine("; Exported entries: ${entries.size}")
        sb.appendLine()
        for (e in entries) {
            val payeePart = if (e.payee.isNotBlank()) " \"${esc(e.payee)}\"" else ""
            sb.appendLine("; status=${e.status}")
            sb.appendLine("${e.date} *${payeePart} \"${esc(e.memo)}\"")
            sb.appendLine("  client_id: \"${e.clientId}\"")
            val absAmt = kotlin.math.abs(e.amount)
            when (e.type) {
                "income" -> {
                    sb.appendLine("  ${e.payAccount.padEnd(36)} ${fmt2(absAmt)} CNY")
                    sb.appendLine("  ${e.category.padEnd(36)} -${fmt2(absAmt)} CNY")
                }
                "reimburse_pay" -> {
                    sb.appendLine("  ${"Assets:Receivables:Company".padEnd(36)} ${fmt2(absAmt)} CNY")
                    sb.appendLine("  ${e.payAccount.padEnd(36)} -${fmt2(absAmt)} CNY")
                }
                "reimburse_get" -> {
                    sb.appendLine("  ${e.payAccount.padEnd(36)} ${fmt2(absAmt)} CNY")
                    sb.appendLine("  ${"Assets:Receivables:Company".padEnd(36)} -${fmt2(absAmt)} CNY")
                }
                "mtm_stock", "mtm_ins" -> {
                    val acc = if (e.type == "mtm_stock") "Assets:Broker:Stocks"
                    else e.category.ifBlank { "Assets:Invest:Insurance:WholeLife" }
                    val s1 = if (e.amount >= 0) fmt2(absAmt) else "-${fmt2(absAmt)}"
                    val s2 = if (e.amount >= 0) "-${fmt2(absAmt)}" else fmt2(absAmt)
                    sb.appendLine("  ${acc.padEnd(36)} $s1 CNY")
                    sb.appendLine("  ${"Equity:OCI:Manual".padEnd(36)} $s2 CNY")
                }
                else -> {
                    sb.appendLine("  ${e.category.padEnd(36)} ${fmt2(absAmt)} CNY")
                    sb.appendLine("  ${e.payAccount.padEnd(36)} -${fmt2(absAmt)} CNY")
                }
            }
            sb.appendLine()
        }
        return sb.toString()
    }

    private fun esc(s: String): String = s.replace("\\", "\\\\").replace("\"", "'")
    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)

    private fun defaultMemoForType(type: String): String = when (type) {
        "expense" -> "日常消费"
        "income" -> "收入入账"
        "transfer" -> "账户互转"
        "debt_repay" -> "偿还账单"
        "reimburse_pay" -> "公司垫付报销"
        "reimburse_get" -> "报销回款"
        "mtm_stock" -> "股票市值重估"
        "mtm_ins" -> "保单现金价值重估"
        else -> "手动录入"
    }
}
