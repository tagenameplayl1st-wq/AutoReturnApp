package com.example.autoreturn

object GameConfig {
    const val OVERLAY_CHANNEL_ID = "autoreturn_channel"
    const val OVERLAY_NOTIFICATION_ID = 1001
    const val PREFS_NAME = "autoreturn_prefs"
    const val DEFAULT_CHECK_INTERVAL_MS = 1500L
    val REVIVE_KEYWORDS = listOf("hồi sinh", "revive", "về miếu", "trọng thương")

    // Tên file đúng với app/src/main/assets/
    const val ASSET_VE_MIEU = "btn_ve_mieu.png"
    const val ASSET_TRONG_THUONG = "btn_trong_thuong.png"

    // Cấu hình so khớp ảnh
    const val MATCH_THRESHOLD = 0.78f
    const val MATCH_STEP = 4
    const val SCAN_TARGET_WIDTH = 540
}
