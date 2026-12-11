package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.OpenItemReport
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.contract.OpenItemsResponse

const val SESSION_A = "00000000-0000-4000-8000-0000000000a1"
const val SESSION_B = "00000000-0000-4000-8000-0000000000a2"

fun sessionOwner(
    id: String = SESSION_A,
    state: String = "ready",
    taskName: String? = null,
) = OpenItemOwner(OpenItemOwnerKind.Session, id, "Session $id", state, taskName, "2026-11-20T09:30:00+00:00")

fun decision(
    number: Int,
    owner: OpenItemOwner = sessionOwner(),
    options: List<String> = listOf("yes", "no"),
    recommendation: String = "yes",
    pick: String? = null,
    state: OpenItemState = OpenItemState.Open,
    report: OpenItemReport? = null,
    blocks: Boolean = false,
) = OpenItem(
    id = "d$number-${owner.sessionId ?: owner.kind.raw}",
    kind = OpenItemKind.Decision,
    label = "D$number",
    number = number,
    title = "Decision $number",
    options = options,
    recommendation = recommendation,
    pick = pick,
    state = state,
    owner = owner,
    report = report,
    blocks = blocks,
    createdAt = "2026-11-20T09:00:00+00:00",
)

fun suggestion(
    number: Int,
    owner: OpenItemOwner = sessionOwner(),
    pick: String? = null,
    report: OpenItemReport? = null,
) = OpenItem(
    id = "s$number-${owner.sessionId ?: owner.kind.raw}",
    kind = OpenItemKind.Act,
    label = "S$number",
    number = number,
    title = "Suggestion $number",
    options = listOf("Do it"),
    pick = pick,
    owner = owner,
    report = report,
    createdAt = "2026-11-20T09:00:00+00:00",
)

fun response(vararg items: OpenItem) = OpenItemsResponse(items.toList())
