package com.skonester.shiira.browser.data

import androidx.compose.ui.graphics.Color

enum class TvPointerStyle(val label: String, val description: String) {
    ARROW("Arrow", "Classic high-contrast TV pointer"),
    RING("Precision Ring", "Hollow target ring with center dot"),
    DOT("Glowing Orb", "Smooth modern cursor dot"),
    CROSSHAIR("Crosshair", "Pinpoint crosshair for small links")
}

enum class TvPointerSize(val label: String, val sizeDp: Float) {
    SMALL("Small", 22f),
    MEDIUM("Medium", 30f),
    LARGE("Large", 40f),
    EXTRA_LARGE("Extra Large", 50f)
}

enum class TvPointerColor(val label: String, val fillColor: Color, val strokeColor: Color) {
    INDIGO("Indigo", Color(0xFF5B4BDB), Color(0xFFFFFFFF)),
    CYAN("Cyan", Color(0xFF00BCD4), Color(0xFF062329)),
    ROSE("Rose", Color(0xFFE91E63), Color(0xFFFFFFFF)),
    MINT("Mint", Color(0xFF10B981), Color(0xFF04291C)),
    AMBER("Amber", Color(0xFFFFB300), Color(0xFF2B1B00)),
    WHITE("Pure White", Color(0xFFFFFFFF), Color(0xFF111318))
}
