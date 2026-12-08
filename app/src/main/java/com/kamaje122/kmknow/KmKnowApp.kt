package com.kamaje122.kmknow

import android.app.Application
import android.content.Context
import com.kamaje122.kmknow.data.KmRepository
import com.kamaje122.kmknow.engine.LookUpEngine

class KmKnowApp : Application() {

    lateinit var repository: KmRepository
        private set

    lateinit var lookUpEngine: LookUpEngine
        private set

    override fun onCreate() {
        super.onCreate()
        repository = KmRepository(this)
        lookUpEngine = LookUpEngine()
    }
}

val Context.kmApp: KmKnowApp
    get() = applicationContext as KmKnowApp
