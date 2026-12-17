package com.automsg.simple

import com.automsg.simple.data.AppDatabase
import com.highcapable.yukihookapi.hook.xposed.application.ModuleApplication

class App : ModuleApplication() {

    lateinit var db: AppDatabase
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        db = AppDatabase.getInstance(this)
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
