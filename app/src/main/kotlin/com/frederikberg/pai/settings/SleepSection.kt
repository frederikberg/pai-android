package com.frederikberg.pai.settings

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.settings.SleepState
import com.frederikberg.pai.kit.settings.SleepStore
import com.frederikberg.pai.kit.settings.SleepWindow
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.PaiTimeInput
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.theme.PaiHue
import java.time.LocalDate
import java.time.ZoneId

object SleepTags {
    const val SWITCH = "sleep-switch"
    const val FROM = "sleep-from"
    const val UNTIL = "sleep-until"
    const val CHANGE_PIN = "sleep-change-pin"
    const val PIN = "sleep-pin"
    const val PIN_AGAIN = "sleep-pin-again"
    const val PIN_DONE = "sleep-pin-done"
    const val TIME_DONE = "sleep-time-done"
    const val REFUSAL = "sleep-refusal"
}

/** What the sleep group asks before it goes on. */
private enum class Ask { TurnOn, TurnOff, From, Until, OldPin, NewPin }

/** What can be done with sleep mode; the PIN is asked here, before any of them. */
data class SleepActions(
    val check: (String) -> Boolean,
    val enable: (SleepWindow, String) -> Unit,
    val disable: () -> Unit,
    val setWindow: (SleepWindow) -> Unit,
    val setPin: (String) -> Unit,
)

/**
 * Sleep mode on this phone: the switch, its hours and its PIN. Turning it on sets a PIN; changing or turning it off
 * asks for it.
 */
@Composable
fun SleepSection(
    state: SleepState,
    actions: SleepActions,
) {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableStateOf<Ask?>(null) }
    var picking by rememberSaveable { mutableStateOf<Ask?>(null) }
    // The hours chosen before sleep mode is turned on.
    var chosenStart by rememberSaveable { mutableStateOf<Int?>(null) }
    var chosenEnd by rememberSaveable { mutableStateOf<Int?>(null) }
    val stored = state.settings.window
    val enabled = state.settings.enabled
    val window =
        if (enabled) stored else SleepWindow(chosenStart ?: stored.start, chosenEnd ?: stored.end)

    fun time(minute: Int): String = sleepClock(context, minute)

    PageIntro(stringResource(R.string.settings_sleep_intro))
    PageSection(null) {
        PaiSwitchRow(
            stringResource(R.string.settings_sleep_switch),
            enabled,
            { asking = if (it) Ask.TurnOn else Ask.TurnOff },
            Modifier.testTag(SleepTags.SWITCH),
            enabled = window.isValid,
        )
        PaiRow(
            title = stringResource(R.string.settings_sleep_from),
            modifier = Modifier.testTag(SleepTags.FROM),
            value = time(window.start),
            opens = RowOpens.Place,
            onClick = { if (enabled) asking = Ask.From else picking = Ask.From },
        )
        PaiRow(
            title = stringResource(R.string.settings_sleep_until),
            modifier = Modifier.testTag(SleepTags.UNTIL),
            value = time(window.end),
            opens = RowOpens.Place,
            onClick = { if (enabled) asking = Ask.Until else picking = Ask.Until },
        )
        if (enabled) {
            PaiRow(
                title = stringResource(R.string.settings_sleep_change_pin),
                modifier = Modifier.testTag(SleepTags.CHANGE_PIN),
                second = stringResource(R.string.settings_sleep_change_pin_help),
                opens = RowOpens.Place,
                onClick = { asking = Ask.OldPin },
            )
        }
    }
    if (state.refusal != null) {
        NoticeCard(
            stringResource(R.string.settings_sleep_refused),
            Modifier.padding(top = 8.dp).testTag(SleepTags.REFUSAL),
            hue = PaiHue.Red,
        )
    }

    when (val ask = asking) {
        null -> Unit
        Ask.TurnOn, Ask.NewPin ->
            NewPinSheet(
                title =
                    stringResource(
                        if (ask ==
                            Ask.TurnOn
                        ) {
                            R.string.settings_sleep_turn_on
                        } else {
                            R.string.settings_sleep_new_pin
                        },
                    ),
                onDismiss = { asking = null },
            ) { pin ->
                if (ask == Ask.TurnOn) actions.enable(window, pin) else actions.setPin(pin)
            }
        else ->
            PinSheet(
                title =
                    stringResource(
                        when (ask) {
                            Ask.TurnOff -> R.string.settings_sleep_turn_off
                            Ask.OldPin -> R.string.settings_sleep_change_pin
                            else -> R.string.settings_sleep_change_hours
                        },
                    ),
                check = actions.check,
                onDismiss = { if (asking == ask) asking = null },
            ) {
                asking = null
                when (ask) {
                    Ask.TurnOff -> actions.disable()
                    Ask.OldPin -> asking = Ask.NewPin
                    else -> picking = ask
                }
            }
    }

    picking?.let { which ->
        TimeSheet(
            title =
                stringResource(
                    if (which ==
                        Ask.From
                    ) {
                        R.string.settings_sleep_from
                    } else {
                        R.string.settings_sleep_until
                    },
                ),
            minute = if (which == Ask.From) window.start else window.end,
            onDismiss = { picking = null },
        ) { minute ->
            val next = if (which == Ask.From) window.copy(start = minute) else window.copy(end = minute)
            if (enabled) {
                actions.setWindow(next)
            } else {
                chosenStart = next.start
                chosenEnd = next.end
            }
        }
    }
}

/** A minute of the day as the phone writes a clock. */
fun sleepClock(
    context: Context,
    minute: Int,
): String {
    val today = LocalDate.now().atTime(minute / 60, minute % 60)
    return PaiTime.clock(context, today.atZone(ZoneId.systemDefault()).toInstant())
}

private val PIN_KEYS = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, autoCorrectEnabled = false)

/** Asks for the PIN; [onRight] runs once it is the one, after the sheet has left. */
@Composable
fun PinSheet(
    title: String,
    check: (String) -> Boolean,
    onDismiss: () -> Unit,
    onRight: () -> Unit,
) {
    val pin = remember { TextFieldState() }
    var wrong by remember { mutableStateOf(false) }
    PaiSheet(
        onDismiss = onDismiss,
        title = title,
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.settings_sleep_ok),
                {
                    if (check(pin.text.toString())) sheet.close(onRight) else wrong = true
                },
                Modifier.fillMaxWidth().testTag(SleepTags.PIN_DONE),
                enabled = SleepStore.isPin(pin.text.toString()),
            )
        },
    ) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            PaiField(
                state = pin,
                placeholder = stringResource(R.string.settings_sleep_pin),
                modifier = Modifier.focusWhenShown().testTag(SleepTags.PIN),
                error = if (wrong) stringResource(R.string.settings_sleep_wrong_pin) else null,
                secure = true,
                keyboardOptions = PIN_KEYS,
            )
        }
    }
}

/** A new PIN, typed twice. */
@Composable
private fun NewPinSheet(
    title: String,
    onDismiss: () -> Unit,
    onPin: (String) -> Unit,
) {
    val first = remember { TextFieldState() }
    val second = remember { TextFieldState() }
    val pin = first.text.toString()
    val again = second.text.toString()
    PaiSheet(
        onDismiss = onDismiss,
        title = title,
        subtitle = stringResource(R.string.settings_sleep_pin_rule),
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.settings_sleep_ok),
                { sheet.close { onPin(pin) } },
                Modifier.fillMaxWidth().testTag(SleepTags.PIN_DONE),
                enabled = SleepStore.isPin(pin) && pin == again,
            )
        },
    ) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PaiField(
                state = first,
                placeholder = stringResource(R.string.settings_sleep_pin),
                modifier = Modifier.focusWhenShown().testTag(SleepTags.PIN),
                secure = true,
                keyboardOptions = PIN_KEYS,
            )
            PaiField(
                state = second,
                placeholder = stringResource(R.string.settings_sleep_pin_again),
                modifier = Modifier.testTag(SleepTags.PIN_AGAIN),
                error =
                    if (again.length >= pin.length && again.isNotEmpty() && again != pin) {
                        stringResource(R.string.settings_sleep_pins_differ)
                    } else {
                        null
                    },
                secure = true,
                keyboardOptions = PIN_KEYS,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeSheet(
    title: String,
    minute: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    val context = LocalContext.current
    val picker = rememberTimePickerState(minute / 60, minute % 60, is24Hour = DateFormat.is24HourFormat(context))
    PaiSheet(
        onDismiss = onDismiss,
        title = title,
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.settings_sleep_ok),
                { sheet.close { onPick(picker.hour * 60 + picker.minute) } },
                Modifier.fillMaxWidth().testTag(SleepTags.TIME_DONE),
            )
        },
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { PaiTimeInput(picker) }
    }
}
