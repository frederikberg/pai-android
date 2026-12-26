package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind

/** Which actions a session's menu offers. The server refuses what does not apply; offering only what can work spares the person the refusal. */
object SessionActionRules {
    /** A live conversation has a process to stop. */
    fun isOpen(session: Session): Boolean = SessionRows.isDrivable(session)

    private fun isPodResident(kind: SessionKind?) = kind == SessionKind.Ultrafast

    /** Any session can be taken out of the list and put back, except one that belongs to an app of its own. */
    fun canHide(session: Session): Boolean = session.app == null

    fun canClose(session: Session): Boolean = isOpen(session)

    /** A live conversation with a Claude process of its own that is worth keeping: a no-memory one is deleted on close, so compacting it is pointless. */
    fun canCompactAndClose(session: Session): Boolean =
        isOpen(session) && !isPodResident(session.kind) && !session.noMemory

    /** Closing a no-memory session deletes the whole conversation, so it is confirmed as what it is. */
    fun closeDeletes(session: Session): Boolean = isOpen(session) && session.noMemory

    /** An open no-memory session is ended through "Close & delete" only. */
    fun canDelete(session: Session): Boolean = !closeDeletes(session)

    /** A session PAI is not driving, with a conversation of its own to continue; a no-memory one that closed on purpose is gone. */
    fun canResume(session: Session): Boolean =
        !isOpen(session) &&
            !SessionRows.hasNoProcess(session.kind) &&
            !isPodResident(session.kind) &&
            session.transferredToSessionId == null &&
            (!session.noMemory || session.closedUnexpectedly)
}
