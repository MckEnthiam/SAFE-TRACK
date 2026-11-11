package com.safetrack.app.util

object Constants {
    const val BASE_URL_DEFAULT = "http://10.150.5.140:3000"
    const val CHANNEL_ID_ALERT = "safetrack_alert_channel"
    const val CHANNEL_ID_SERVICE = "safetrack_service_channel"
    const val NOTIFICATION_ID_ALERT = 1001
    const val NOTIFICATION_ID_SERVICE = 1002
    const val ALERT_ACTION_END = "com.safetrack.app.ACTION_END_ALERT"
    const val PREFS_NAME = "safetrack_prefs"
    const val KEY_AUTH_TOKEN = "auth_token"
    const val KEY_REFRESH_TOKEN = "refresh_token"
    const val KEY_USER_ID = "user_id"
    const val KEY_API_URL = "api_url"
    const val LOCATION_INTERVAL_MS = 5000L
    const val LOCATION_FASTEST_INTERVAL_MS = 2000L
    const val AUDIO_SEGMENT_DURATION_MS = 30_000L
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
    const val SYNC_WORK_TAG = "safetrack_sync"
}
