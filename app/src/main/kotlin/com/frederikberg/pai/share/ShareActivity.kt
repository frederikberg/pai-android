package com.frederikberg.pai.share

import android.os.Bundle
import androidx.activity.ComponentActivity

/** Receives what another app shares into PAI. Takes nothing and closes. */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
    }
}
