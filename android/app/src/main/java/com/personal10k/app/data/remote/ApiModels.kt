package com.personal10k.app.data.remote

import kotlinx.serialization.Serializable

@Serializable
data class QrPairPayload(
    val v: Int = 1,
    val url: String = "",
    val code: String = ""
)

@Serializable
data class HealthResponse(
    val ok: Boolean = false,
    val version: String = "",
    val authEnabled: Boolean = false
)

@Serializable
data class LoginDeviceRequest(
    val password: String,
    val mode: String = "device",
    val deviceName: String
)

@Serializable
data class RedeemPairRequest(
    val code: String,
    val deviceName: String
)

@Serializable
data class PairResultResponse(
    val ok: Boolean = false,
    val deviceId: String = "",
    val token: String = "",
    val name: String = "",
    val version: String = "",
    val error: String? = null
)

@Serializable
data class SyncEntryDto(
    val clientId: String,
    val date: String,
    val type: String,
    val payee: String = "",
    val memo: String = "",
    val amount: Double,
    val category: String = "",
    val payAccount: String = ""
)

@Serializable
data class SyncRequestDto(
    val entries: List<SyncEntryDto>,
    val period: String? = null
)

@Serializable
data class MobilePeriodDto(
    val key: String = "LIVE",
    val label: String = "本期实时",
    val prevDate: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val kind: String = "live",
    val locked: Boolean = false
)

@Serializable
data class ClosePeriodRequestDto(
    val endDate: String,
    val label: String = ""
)

@Serializable
data class UpdateTxRequestDto(
    val id: String,
    val clientId: String? = null,
    val period: String? = null,
    val date: String,
    val type: String,
    val payee: String = "",
    val memo: String = "",
    val amount: Double,
    val category: String = "",
    val payAccount: String = ""
)

@Serializable
data class DeleteTxRequestDto(
    val id: String,
    val clientId: String? = null,
    val period: String? = null
)

@Serializable
data class MutationResponseDto(
    val ok: Boolean = false,
    val error: String? = null,
    val snapshot: MobileSnapshotDto? = null
)

@Serializable
data class RejectedEntryDto(
    val clientId: String = "",
    val error: String = ""
)

@Serializable
data class MobileStatementRowDto(
    val labelStd: String = "",
    val labelPlain: String = "",
    val value: Double? = null,
    val kind: String = "item"
)

@Serializable
data class MobileDiagramDto(
    val periodLabel: String = "FY2026",
    val bsDate: String = "",
    val begEquity: Double = 0.0,
    val ociMtm: Double = 0.0,
    val opRev: Double = 0.0,
    val finRev: Double = 0.0,
    val totalOutflow: Double = 0.0,
    val netIncome: Double = 0.0,
    val compIncome: Double = 0.0,
    val begCash: Double = 0.0,
    val endCash: Double = 0.0,
    val nonCashDelta: Double = 0.0,
    val endEquity: Double = 0.0,
    val totalAssets: Double = 0.0,
    val totalLiab: Double = 0.0,
    val cfo: Double = 0.0,
    val cfi: Double = 0.0,
    val cff: Double = 0.0,
    val fcf: Double = 0.0
)

@Serializable
data class MobileStatementsDto(
    val IS: List<MobileStatementRowDto> = emptyList(),
    val CI: List<MobileStatementRowDto> = emptyList(),
    val BS: List<MobileStatementRowDto> = emptyList(),
    val NW: List<MobileStatementRowDto> = emptyList(),
    val CF: List<MobileStatementRowDto> = emptyList()
)

@Serializable
data class MobileKpisDto(
    val totalAssets: Double = 0.0,
    val currAssets: Double = 0.0,
    val nonCurrAssets: Double = 0.0,
    val cashTotal: Double = 0.0,
    val cashLiquid: Double = 0.0,
    val cashEquiv: Double = 0.0,
    val shortTermInv: Double = 0.0,
    val quasiLiquidCash: Double = 0.0,
    val freelyDeployableAssets: Double = 0.0,
    val receivables: Double = 0.0,
    val equityFmv: Double = 0.0,
    val insurance: Double = 0.0,
    val retirement: Double = 0.0,
    val totalLiab: Double = 0.0,
    val currLiab: Double = 0.0,
    val nonCurrLiab: Double = 0.0,
    val totalEquity: Double = 0.0,
    val liquidNetFinancial: Double = 0.0,
    val debtRatio: Double = 0.0,
    val liquidDebtRatio: Double = 0.0,
    val currentRatio: Double? = null,
    val quickCashRatio: Double? = null,
    val periodDays: Int = 0,
    val mtdIncome: Double = 0.0,
    val mtdExpense: Double = 0.0,
    val mtdNetIncome: Double = 0.0,
    val ytdIncome: Double = 0.0,
    val ytdExpense: Double = 0.0,
    val ytdNetIncome: Double = 0.0,
    val ytdOci: Double = 0.0,
    val ytdFcf: Double = 0.0
)

@Serializable
data class MobileAccountDto(
    val account: String,
    val name: String,
    val root: String,
    val row: String,
    val balance: Double = 0.0
)

@Serializable
data class MobilePostingDto(
    val account: String = "",
    val name: String = "",
    val amount: Double = 0.0,
    val side: String = "DR",
    val currency: String = "CNY"
)

@Serializable
data class MobileTxDto(
    val id: String,
    val clientId: String? = null,
    val date: String,
    val payee: String = "",
    val narration: String = "",
    val amount: Double = 0.0,
    val direction: String = "transfer",
    val txType: String = "transfer",
    val locked: Boolean = false,
    val editable: Boolean = false,
    val deletable: Boolean = false,
    val primaryAccount: String = "",
    val primaryName: String = "",
    val counterAccount: String = "",
    val counterName: String = "",
    val postings: List<MobilePostingDto> = emptyList()
)

@Serializable
data class MobileSnapshotDto(
    val book: String = "real",
    val serverTime: String = "",
    val openingDate: String = "",
    val asOfDate: String = "",
    val isFreshStart: Boolean = false,
    val txCount: Int = 0,
    val valid: Boolean = true,
    val maxDiff: Double = 0.0,
    val closedThrough: String? = null,
    val activePeriodKey: String = "LIVE",
    val activePeriodLabel: String = "本期实时",
    val periods: List<MobilePeriodDto> = emptyList(),
    val diagram: MobileDiagramDto = MobileDiagramDto(),
    val statements: MobileStatementsDto = MobileStatementsDto(),
    val kpis: MobileKpisDto = MobileKpisDto(),
    val accounts: List<MobileAccountDto> = emptyList(),
    val recentTxs: List<MobileTxDto> = emptyList()
)

@Serializable
data class SyncResponseDto(
    val ok: Boolean = false,
    val syncedIds: List<String> = emptyList(),
    val duplicateIds: List<String> = emptyList(),
    val rejected: List<RejectedEntryDto> = emptyList(),
    val snapshot: MobileSnapshotDto? = null,
    val error: String? = null
)

@Serializable
data class ErrorPayload(
    val ok: Boolean = false,
    val error: String? = null,
    val code: String? = null
)
