package com.safetrack.app

import android.content.Context
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine

class MainActivity : FlutterActivity() {

    /** Réutilise le moteur du processus (il continue de tourner quand l'écran est fermé). */
    override fun provideFlutterEngine(context: Context): FlutterEngine =
        (application as MainApplication).engine()

    override fun shouldDestroyEngineWithHost(): Boolean = false
}
