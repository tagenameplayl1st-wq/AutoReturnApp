package com.example.autoreturn

object GameConfig {
    const val OVERLAY_CHANNEL_ID = "autoreturn_channel"
    const val OVERLAY_NOTIFICATION_ID = 1001
    const val PREFS_NAME = "autoreturn_prefs"
    const val DEFAULT_CHECK_INTERVAL_MS = 1500L
    const val SCAN_INTERVAL_MS = 1200L
    const val MAX_MISS_BEFORE_RESET = 8

    // Thời gian chờ sau khi hồi sinh & chu kỳ hậu kỳ
    const val POST_REVIVE_DELAY_MS = 3500L
    const val ZONE_OPEN_DELAY_MS = 1200L
    const val ZONE_SELECT_DELAY_MS = 1200L
    const val CONFIRM_ZONE_DELAY_MS = 450L
    const val AUTO_COMBAT_DELAY_MS = 1800L

    // Tọa độ tương đối (0f..1f) — chỉnh theo độ phân giải thực tế của Spirit Qi: Immortal Road
    const val JOYSTICK_CENTER_X_RATIO = 0.16f
    const val JOYSTICK_CENTER_Y_RATIO = 0.76f
    const val JOYSTICK_DRAG_X_RATIO = 0.24f
    const val JOYSTICK_DRAG_Y_RATIO = 0.70f

    const val ZONE_BUTTON_X_RATIO = 0.88f
    const val ZONE_BUTTON_Y_RATIO = 0.12f
    const val LOW_POP_ZONE_SLOT_X_RATIO = 0.32f
    const val LOW_POP_ZONE_SLOT_Y_RATIO = 0.38f
    const val CONFIRM_ZONE_X_RATIO = 0.62f
    const val CONFIRM_ZONE_Y_RATIO = 0.72f

    const val AUTO_COMBAT_X_RATIO = 0.86f
    const val AUTO_COMBAT_Y_RATIO = 0.68f

    const val EXTRA_RESULT_CODE = "extra_result_code"
    const val EXTRA_RESULT_DATA = "extra_result_data"

    val REVIVE_KEYWORDS = listOf("hồi sinh", "revive", "về miếu", "trọng thương")

    // Tên file đúng với app/src/main/assets/
    const val ASSET_VE_MIEU = "btn_ve_mieu.png"
    const val ASSET_TRONG_THUONG = "btn_trong_thuong.png"

    // Cấu hình so khớp ảnh
    const val MATCH_THRESHOLD = 0.78f
    const val MATCH_STEP = 4
    const val SCAN_TARGET_WIDTH = 540
}
