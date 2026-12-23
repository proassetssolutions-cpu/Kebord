package com.example.typepaste

/** Curated keyboard palettes surfaced in both the app's settings and the keyboard itself. */
object KeyboardThemes {
    data class Palette(
        val name: String,
        val bg: String,
        val bgEnd: String,
        val key: String,
        val accent: String,
        val text: String,
        val muted: String
    )

    val all = listOf(
        Palette("ليلي", "#111827", "#1E293B", "#263449", "#14B8A6", "#F8FAFC", "#94A3B8"),
        Palette("محيط", "#082F49", "#0E7490", "#164E63", "#38BDF8", "#F0F9FF", "#BAE6FD"),
        Palette("بنفسجي", "#24143D", "#4C1D95", "#46316A", "#C084FC", "#FAF5FF", "#D8B4FE"),
        Palette("غابة", "#092B22", "#166534", "#245640", "#34D399", "#F0FDF4", "#A7F3D0"),
        Palette("وردي", "#3B1027", "#831843", "#7B3054", "#FB7185", "#FFF1F2", "#FECDD3"),
        Palette("فاتح", "#F3F6FA", "#E8EEF5", "#FFFFFF", "#138A83", "#17364D", "#62788A"),
        Palette("رملي", "#FFF8EF", "#F2E2CE", "#FFFFFF", "#C26A32", "#44352A", "#8A7464"),
        Palette("نعناعي", "#EAF8F5", "#D4F0E9", "#FFFFFF", "#169B8F", "#164E63", "#638A86")
    )
}
