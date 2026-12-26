package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.SessionType

/** A namespace a guest keeps chats in; others read what is kept there when it is [shared]. */
data class GuestSpace(
    val slug: String,
    val name: String,
    val shared: Boolean,
)

/** The namespace last picked on this phone for an ultra-fast chat. */
interface SpaceMemory {
    var slug: String?
}

class InMemorySpaceMemory(
    override var slug: String? = null,
) : SpaceMemory

/** Where a guest's ultra-fast chat is kept: a type beside their own namespace ones, filed in one of them. */
object GuestSpaces {
    const val ULTRAFAST_TYPE = "ultrafast"
    private const val TYPE_PREFIX = "ns-"

    /** The namespaces a guest can start in, read off the types they are offered. */
    fun of(types: List<SessionType>): List<GuestSpace> =
        types
            .filter { it.id.startsWith(TYPE_PREFIX) }
            .map { GuestSpace(it.id.removePrefix(TYPE_PREFIX), it.name, it.shared) }

    /**
     * Where the next chat is kept: the chosen namespace while the guest still has it, else their only one, else the
     * first nobody else reads. Null when all of several are shared: that is theirs to say.
     */
    fun resolve(
        chosen: String?,
        spaces: List<GuestSpace>,
    ): GuestSpace? {
        val own = spaces.singleOrNull() ?: spaces.firstOrNull { !it.shared }
        return spaces.firstOrNull { it.slug == chosen } ?: own
    }
}
