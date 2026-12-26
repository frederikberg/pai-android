package com.frederikberg.pai.sessions

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.ApiSessionGroup
import com.frederikberg.pai.contract.ApiSessionModelInfo
import com.frederikberg.pai.contract.MistralOffer
import com.frederikberg.pai.contract.MistralOfferReason
import com.frederikberg.pai.contract.SessionModelGroup
import com.frederikberg.pai.contract.SessionModelInfo
import com.frederikberg.pai.kit.composer.ModelAbout
import com.frederikberg.pai.kit.composer.ModelLabels
import com.frederikberg.pai.kit.composer.ModelPicker
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.ui.kit.PaiTime

/** What a picker says around the server's own names: where a model runs and who pays, and why a group cannot be picked from. */
fun aboutWords(
    context: Context,
    about: ModelAbout,
): String? {
    val base =
        when {
            about.payerLabel == null -> null
            about.groupLabel != null ->
                context.getString(R.string.mistral_about_runs_in, about.label, about.groupLabel, about.payerLabel)
            else -> context.getString(R.string.mistral_about_paid_by, about.label, about.payerLabel)
        }
    return listOfNotNull(base, about.previewNote).reduceOrNull { first, note ->
        context.getString(R.string.mistral_about_with_note, first, note)
    }
}

/** The one line a Mistral group shows in place of models it cannot offer right now. */
fun offerWords(
    context: Context,
    offer: MistralOffer,
): String {
    val until = offer.until?.let(::momentOf)
    return when (offer.reason) {
        MistralOfferReason.GuestShareUsedUp ->
            if (until == null) {
                context.getString(R.string.mistral_offer_used_up)
            } else {
                context.getString(R.string.mistral_offer_used_up_until, PaiTime.inSentence(context, until))
            }
        MistralOfferReason.PlanUsedUp ->
            if (until == null) {
                context.getString(R.string.mistral_offer_plan_used_up)
            } else {
                context.getString(R.string.mistral_offer_plan_used_up_until, PaiTime.inSentence(context, until))
            }
        MistralOfferReason.SignedOut -> context.getString(R.string.mistral_offer_signed_out)
        MistralOfferReason.NotInstalled -> context.getString(R.string.mistral_offer_not_installed)
        else -> context.getString(R.string.mistral_offer_unavailable)
    }
}

/** One catalogue entry as a row of a picker. */
fun choiceOf(
    context: Context,
    info: SessionModelInfo,
    groups: List<SessionModelGroup>,
    offer: MistralOffer?,
    label: String = ModelLabels.pickerLabel(info),
): ModelChoice =
    ModelChoice(
        id = info.id,
        label = label,
        chip = info.payerTag,
        about = ModelPicker.about(info, groups)?.let { aboutWords(context, it) },
        unavailable = !ModelPicker.isOnOffer(info, offer),
    )

/** The models of a catalogue in the server's groups, each group under its heading and the words beside it. */
@Composable
fun modelSections(
    entries: List<SessionModelInfo>,
    groups: List<SessionModelGroup>,
    offer: MistralOffer?,
    labelOf: (SessionModelInfo) -> String = ModelLabels::pickerLabel,
): List<ChoiceSection> {
    val context = LocalContext.current
    return ModelPicker.sections(entries, { it.engine }, groups, offer).map { section ->
        ChoiceSection(
            choices = section.items.map { choiceOf(context, it, groups, offer, labelOf(it)) },
            heading = section.group?.label,
            caption = section.group?.caption,
            note = section.offerNote?.let { offerWords(context, it) },
        )
    }
}

/** The ultra-fast models, one group for each payer that answers with them. */
fun apiSections(
    models: List<ApiSessionModelInfo>,
    groups: List<ApiSessionGroup>,
): List<ChoiceSection> =
    ModelPicker.byPayer(models, { it.payer }, groups).map { (group, items) ->
        ChoiceSection(
            choices =
                items.map {
                    ModelChoice(
                        it.id,
                        it.label.ifEmpty { NewSessionRules.apiModelLabel(it.id) },
                        it.hint,
                        about = it.previewNote,
                    )
                },
            heading = group?.label,
        )
    }
