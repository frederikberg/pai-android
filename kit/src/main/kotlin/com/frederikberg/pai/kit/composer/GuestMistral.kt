package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.MistralOffer
import com.frederikberg.pai.contract.MistralOfferReason
import com.frederikberg.pai.contract.SessionBilling
import com.frederikberg.pai.contract.SessionModelsResponse

/** What a guest's Mistral chats do once the guests' share of the Mistral week is used up. */
object GuestMistral {
    /** The guests' share is what keeps Mistral from being offered. */
    fun isUsedUp(offer: MistralOffer?): Boolean {
        val unavailable = offer?.available == false
        return unavailable && offer.reason == MistralOfferReason.GuestShareUsedUp
    }

    /** Whether a chat on [model] says it is stopped: it is on the Mistral plan, and the share is used up. */
    fun bannerShows(
        catalog: SessionModelsResponse?,
        model: String?,
    ): Boolean = ModelCatalog.billing(catalog, model) == SessionBilling.MistralPlan && isUsedUp(catalog?.mistralOffer)

    /**
     * The Claude model a stopped chat is switched to: the person's start model when it is a Claude one and can start,
     * else the server's default, else the first Claude model; null when there is none.
     */
    fun claudeToSwitchTo(catalog: SessionModelsResponse?): String? {
        val claude = ModelCatalog.claudeEntries(catalog).map { it.id }
        val start = catalog?.start?.takeIf { it.available }?.model
        return listOfNotNull(start, catalog?.defaultModel).firstOrNull { it in claude } ?: claude.firstOrNull()
    }
}
