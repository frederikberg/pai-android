package com.frederikberg.pai.kit.usage

import com.frederikberg.pai.contract.GuestShare
import com.frederikberg.pai.contract.ScopedUsageWindow
import com.frederikberg.pai.contract.Usage
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.contract.UsageWindow
import com.frederikberg.pai.kit.api.getUsage
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.settings.parseIsoInstant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import kotlin.math.roundToInt

/** One plan window as the Usage screen shows it. */
data class UsageRow(
    val window: Window,
    /** The model a scoped weekly cap is for; null for the plan-wide windows. */
    val model: String?,
    /** 0 to 100, the share of the window used; the bar's fill. */
    val percent: Double,
    /** Where a steady pace through the window would stand now; null when the server gave none. */
    val linePercent: Double?,
    /** Points above (positive) or below (negative) that steady pace. */
    val deltaPoints: Double?,
    val level: UsagePaceLevel?,
    val resetsAt: Instant?,
) {
    enum class Window { FiveHour, SevenDay, SevenDayModel }

    val percentText: String get() = "${percent.roundToInt()}%"
}

/** What a guest's pages say: one number, in the colour of its forecast, and a warning when the plan itself is nearly full. */
data class GuestUsageView(
    val share: GuestShare?,
    /** `five_hour` and `seven_day`, the plan's windows nearly full for everybody. */
    val planAlert: List<String>,
) {
    /** Neither a number nor a warning: the badge draws nothing. */
    val isEmpty: Boolean get() = share == null && planAlert.isEmpty()
    val showsPlanAlert: Boolean get() = planAlert.isNotEmpty()
    val percent: Int? get() = share?.percent?.roundToInt()
    val forecast: Int? get() = share?.forecastPercent?.roundToInt()
    val level: UsagePaceLevel? get() = share?.level
}

/** The plan-wide windows first, then each per-model weekly cap. A window the agent did not report has no row. */
fun usageRows(usage: Usage): List<UsageRow> =
    listOfNotNull(
        usage.fiveHour?.let { row(UsageRow.Window.FiveHour, null, it) },
        usage.sevenDay?.let { row(UsageRow.Window.SevenDay, null, it) },
    ) + usage.sevenDayModels.map(::scopedRow)

private fun row(
    window: UsageRow.Window,
    model: String?,
    from: UsageWindow,
) = UsageRow(
    window,
    model,
    from.utilization.coerceIn(0.0, 100.0),
    from.pace?.linePercent,
    from.pace?.deltaPoints,
    from.pace?.level,
    parseIsoInstant(from.resetsAt),
)

private fun scopedRow(from: ScopedUsageWindow) =
    row(UsageRow.Window.SevenDayModel, from.model, UsageWindow(from.utilization, from.resetsAt, from.pace))

fun guestView(usage: Usage): GuestUsageView? = usage.guest?.let { GuestUsageView(it.share, it.planAlert) }

/** The account's plan usage, shared by the Usage app and every badge. */
data class UsageState(
    val usage: Usage? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
) {
    val rows: List<UsageRow> get() = usage?.let(::usageRows).orEmpty()
    val guest: GuestUsageView? get() = usage?.let(::guestView)
}

class UsageStore(
    private val api: ApiClient,
) {
    private val _state = MutableStateFlow(UsageState())
    val state: StateFlow<UsageState> = _state.asStateFlow()

    /** The Usage screen's read: shows a loading state until the first answer, an error only while there is nothing to show. */
    suspend fun load() {
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            _state.value = UsageState(api.getUsage(), isLoading = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.value =
                _state.value.copy(isLoading = false, error = e.userMessage.takeIf { _state.value.usage == null })
        }
    }

    /** A quiet read for a badge: no loading state, and a failed read keeps the last figures, since stale beats none. */
    suspend fun refresh() {
        try {
            _state.value = UsageState(api.getUsage(), isLoading = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.value = _state.value.copy(isLoading = false)
        }
    }

    /** Reads quietly every [intervalMs] until the calling coroutine is cancelled; the first read is [intervalMs] away. */
    suspend fun poll(intervalMs: Long = POLL_MS) {
        while (true) {
            delay(intervalMs)
            refresh()
        }
    }

    private companion object {
        const val POLL_MS = 30_000L
    }
}
