package com.watchringer.core

enum class WearState {
    WORN,
    OFF_WRIST,
    UNKNOWN
}

object ProtocolConstants {
    const val PROTOCOL_VERSION: Int = 1
    const val CAPABILITY_WATCH_SENSOR: String = "watch_ringer_sensor_v1"
    const val CAPABILITY_PHONE_CONTROLLER: String = "watch_ringer_controller_v1"
}
