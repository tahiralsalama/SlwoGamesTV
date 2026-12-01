package com.slwogames.tv

import android.app.Application

class SlwoTvApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
    }
    companion object { lateinit var instance: SlwoTvApp; private set }
}
