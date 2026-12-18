package io.github.ih8legal.openfreebuds.device

/** Huawei SPP command ids (two bytes, big endian). */
object Cmd {
    const val INFO = 0x0107
    const val BATTERY_READ = 0x0108
    const val BATTERY_NOTIFY = 0x0127
    const val DUAL_TAP_READ = 0x0120
    const val DUAL_TAP_WRITE = 0x011F
    const val TRIPLE_TAP_READ = 0x0126
    const val TRIPLE_TAP_WRITE = 0x0125
    const val VOICE_LANGUAGE_SET = 0x0C01
    const val VOICE_LANGUAGE_READ = 0x0C02
    const val LOGS = 0x0A0D

    const val ANC_LEGACY_EVENT = 0x2B03
    const val ANC_WRITE = 0x2B04
    const val ANC_READ = 0x2B2A
    const val IN_EAR_EVENT = 0x2B03
    const val IN_EAR_EVENT_2 = 0x2B25

    const val AUTO_PAUSE_WRITE = 0x2B10
    const val AUTO_PAUSE_READ = 0x2B11

    const val LONG_TAP_SPLIT_WRITE_BASE = 0x2B16
    const val LONG_TAP_SPLIT_READ_BASE = 0x2B17
    const val LONG_TAP_SPLIT_WRITE_ANC = 0x2B18
    const val LONG_TAP_SPLIT_READ_ANC = 0x2B19
    const val LONG_TAP_LEGACY_WRITE = 0x2B16
    const val LONG_TAP_LEGACY_READ = 0x2B17

    const val SWIPE_WRITE = 0x2B1E
    const val SWIPE_READ = 0x2B1F

    const val DUAL_CONNECT_ENABLED_WRITE = 0x2B2E
    const val DUAL_CONNECT_ENABLED_READ = 0x2B2F
    const val DUAL_CONNECT_ENUMERATE = 0x2B31
    const val DUAL_CONNECT_PREFERRED_WRITE = 0x2B32
    const val DUAL_CONNECT_EXECUTE = 0x2B33
    const val DUAL_CONNECT_CHANGE_EVENT = 0x2B36

    const val PINCH_WRITE = 0x2B92
    const val PINCH_READ = 0x2B93

    const val EQ_WRITE = 0x2B49
    const val EQ_READ = 0x2B4A
    const val LOW_LATENCY = 0x2B6C
    const val SOUND_QUALITY_WRITE = 0x2BA2
    const val SOUND_QUALITY_READ = 0x2BA3
}
