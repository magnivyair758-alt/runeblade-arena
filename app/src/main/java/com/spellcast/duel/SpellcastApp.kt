package com.spellcast.duel

import android.app.Application

/** Sets the language before any text is built. */
class SpellcastApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Lang.init(this)
    }
}
