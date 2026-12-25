package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.SessionModelInfo
import com.frederikberg.pai.contract.SessionModelsResponse

/** How the model pickers word a name and the version it means now; every wording comes from the server's labels. */
object ModelLabels {
    const val DEFAULT = "Default"

    /** The row of a picker: `Opus · 5.6`; without a version label, the server's own label. */
    fun pickerLabel(info: SessionModelInfo): String {
        val version = info.versionLabel?.takeIf { it.isNotEmpty() } ?: return info.label
        return if (version.startsWith(
                info.label + " ",
            )
        ) {
            "${info.label} · ${version.removePrefix(info.label + " ")}"
        } else {
            version
        }
    }

    /** The Default row of a Claude session's picker: `Default · Opus 5.6` once the server names the version it starts on. */
    fun defaultRowLabel(models: SessionModelsResponse?): String {
        val version = models?.defaultModel?.let { name -> models.models.firstOrNull { it.id == name }?.versionLabel }
        return if (version.isNullOrEmpty()) DEFAULT else "$DEFAULT · $version"
    }
}
