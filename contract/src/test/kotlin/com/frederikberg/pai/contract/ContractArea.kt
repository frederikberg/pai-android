package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/**
 * One area's share of the contract: the models and wire enums it registers, held equal to the
 * declarations its own `interfaces/<file>.txt` names. Each area has its own object and its own file,
 * so adding a model touches nothing another area owns.
 */
interface ContractArea {
    /** The name of the area's file under `api-contract/interfaces/`, without `.txt`. */
    val file: String

    /** Kotlin model by the interface it mirrors; `Interface.field` names an inline object type. */
    val models: Map<String, KSerializer<*>> get() = emptyMap()

    /** The known values of each wire enum by the union that holds them: an alias name, or `Interface.field`. */
    val enums: Map<String, Set<String>> get() = emptyMap()

    /** Interfaces whose model carries only what they add to the interface they extend. */
    val addsToBase: Set<String> get() = emptySet()

    /**
     * Fields a model reads that the server's declaration does not name yet, by interface. The test holds each one
     * to being absent from the declaration, so an entry goes the day a sync brings the field in.
     */
    val undeclared: Map<String, Set<String>> get() = emptyMap()
}
