package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/** Who is signed in. */
object CoreContract : ContractArea {
    override val file = "core"

    override val models: Map<String, KSerializer<*>> =
        mapOf(
            "MeResponse" to MeResponse.serializer(),
            "NamespaceSummary" to NamespaceSummary.serializer(),
        )

    override val enums: Map<String, Set<String>> =
        mapOf(
            "UserRole" to UserRole.known,
        )
}
