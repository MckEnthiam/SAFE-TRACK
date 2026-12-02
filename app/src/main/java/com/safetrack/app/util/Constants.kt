package com.safetrack.app.util

object Constants {
    const val CHANNEL_ID_ALERT = "safetrack_alert_channel"
    const val CHANNEL_ID_SERVICE = "safetrack_service_channel"
    const val CHANNEL_ID_TRACKER = "safetrack_tracker_channel"
    const val NOTIFICATION_ID_ALERT = 1001
    const val NOTIFICATION_ID_SERVICE = 1002
    const val NOTIFICATION_ID_TRACKER_BASE = 2000
    const val ALERT_ACTION_END = "com.safetrack.app.ACTION_END_ALERT"
    const val PREFS_NAME = "safetrack_prefs"
    const val KEY_USER_ID = "user_id"
    const val KEY_DB_PASSPHRASE = "db_passphrase"
    const val KEY_SHAKE_ENABLED = "shake_enabled"
    const val KEY_FALL_ENABLED = "fall_enabled"
    const val KEY_SMS_INTERVAL = "sms_interval_minutes"
    const val KEY_CONSENT_DONE = "consent_done_"
    const val KEY_GUARD_ENABLED = "guard_enabled"
    const val KEY_EMERGENCY_NUMBER = "emergency_number"
    const val KEY_SOUND_EFFECTS = "sound_effects"
    const val KEY_FAILURES = "failures_"
    const val KEY_LOCK_UNTIL = "lock_until_"
    const val MAX_FAILED_ATTEMPTS = 5
    const val DEFAULT_EMERGENCY_NUMBER = "117"
    const val AUTO_COUNTDOWN_SECONDS = 10
    const val NOTIFICATION_ID_COUNTDOWN = 1003
    const val NOTIFICATION_ID_RESUME = 1004
    const val ACTION_CANCEL_COUNTDOWN = "com.safetrack.app.ACTION_CANCEL_COUNTDOWN"
    const val ACTION_SOS_FROM_NOTIFICATION = "com.safetrack.app.ACTION_SOS"
    const val ACTION_SMS_SENT = "com.safetrack.app.ACTION_SMS_SENT"
    const val EXTRA_NOTIFICATION_ID = "notification_id"
    const val BLE_SCAN_PERIOD_MS = 60_000L
    const val BLE_SCAN_DURATION_MS = 12_000L
    const val BLE_LOST_AFTER_MS = 3 * 60_000L
    const val MIN_FREE_SPACE_BYTES = 20L * 1024 * 1024
    const val DATABASE_NAME = "safetrack_local.db"
    const val LOCATION_INTERVAL_MS = 5000L
    const val LOCATION_FASTEST_INTERVAL_MS = 2000L
    const val FIRST_FIX_TIMEOUT_MS = 15_000L
    const val AUDIO_SEGMENT_DURATION_MS = 30_000L
    const val DEFAULT_SMS_UPDATE_MINUTES = 2
    const val SMS_MIN_MOVE_METERS = 30.0
    const val SMS_FORCE_UPDATE_MINUTES = 10
    const val FALL_FREEFALL_THRESHOLD = 2.0f    // m/s² - below this = freefall
    const val FALL_IMPACT_THRESHOLD = 25.0f     // m/s² - above this = impact
    const val FALL_IMMOBILITY_THRESHOLD = 2.0f  // m/s² std deviation - below this = immobile
    const val FALL_FREEFALL_WINDOW_MS = 500L
    const val FALL_IMMOBILITY_WINDOW_MS = 2000L
    const val SHAKE_THRESHOLD_G = 2.5f          // g force for shake detection
    const val SHAKE_SLOP_TIME_MS = 500L
    const val SHAKE_COUNT_THRESHOLD = 3
    const val SOS_COUNTDOWN_SECONDS = 5
    const val HAVERSINE_EARTH_RADIUS_KM = 6371.0
    const val DEFAULT_TRACKER_RADIUS_M = 100.0
    const val MIN_PASSWORD_LENGTH = 8

    /** Centre par défaut de la carte : Lomé */
    const val DEFAULT_MAP_LAT = 6.1319
    const val DEFAULT_MAP_LON = 1.2228

    // Types d'alerte
    const val TYPE_MANUEL = "manuel"
    const val TYPE_SECOUSSE = "secousse"
    const val TYPE_CHUTE = "chute"
    const val TYPE_DEPLACEMENT = "deplacement_suspect"
}
