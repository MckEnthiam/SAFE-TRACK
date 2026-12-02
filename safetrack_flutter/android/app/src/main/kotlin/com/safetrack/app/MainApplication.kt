package com.safetrack.app

import android.app.Application
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.embedding.engine.FlutterEngineCache
import io.flutter.embedding.engine.dart.DartExecutor

/**
 * Le moteur Flutter est créé une seule fois pour tout le processus et survit à la fermeture
 * de l'écran : ainsi l'alerte (GPS, SMS, audio) continue tant que le service de premier plan tourne,
 * même si l'utilisateur ferme l'application.
 */
class MainApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        engine()
    }

    @Synchronized
    fun engine(): FlutterEngine {
        FlutterEngineCache.getInstance().get(ENGINE_ID)?.let { return it }
        val engine = FlutterEngine(this)
        NativeChannel.attach(this, engine)
        engine.dartExecutor.executeDartEntrypoint(DartExecutor.DartEntrypoint.createDefault())
        FlutterEngineCache.getInstance().put(ENGINE_ID, engine)
        return engine
    }

    companion object {
        const val ENGINE_ID = "safetrack_main"
    }
}
