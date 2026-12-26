package com.frederikberg.pai.kit.time

import java.time.Instant

/** A time of day as the person reads it. Whether that is 12 or 24 hours is the phone's setting, which only the app knows. */
interface ClockWords {
    /** "17:12" or "5:12 PM". */
    fun time(at: Instant): String

    /** The hour alone, under a bar or a column: "17" or "5 PM". */
    fun hour(at: Instant): String
}
