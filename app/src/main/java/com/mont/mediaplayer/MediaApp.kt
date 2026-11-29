package com.mont.mediaplayer

import android.app.Application

class MediaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Covers.init(this)
        Store.init(this)
    }
}
