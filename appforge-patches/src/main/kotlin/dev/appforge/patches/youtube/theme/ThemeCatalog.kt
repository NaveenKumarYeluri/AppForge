package dev.appforge.patches.youtube.theme

/**
 * Source of truth for the AppForge theme catalog.
 *
 * The same definitions drive:
 *  - the extra `resources.arsc` color configurations injected at patch time,
 *  - the `assets/appforge_themes.json` catalog loaded by the in-app settings UI.
 */
internal enum class ThemeGroup(val jsonName: String) {
    NORMAL("normal"),
    MATERIAL_YOU("material_you")
}

internal enum class ThemeBackground(val jsonName: String) {
    WHITE("white"),
    BLACK("black"),
    GREY("grey"),
    WALLPAPER("wallpaper")
}

internal enum class ThemeMode(val jsonName: String) {
    LIGHT("light"),
    DARK("dark"),
    SYSTEM("system")
}

internal data class ThemeSpec(
    val id: Int,
    val key: String,
    val name: String,
    val group: ThemeGroup,
    val background: ThemeBackground,
    val mode: ThemeMode,
    val bg: Int,
    val surface: Int,
    val text: Int,
    val accent: Int,
    val subtle: Int,
    val description: String,
    val dynamicAccent: Boolean = false,
    /** Stock YouTube theme: no AppForge colour overrides are injected. */
    val stock: Boolean = false
) {
    /** Encoded into the Android `Configuration.mnc` field to select this theme. */
    val selector: Int get() = ThemeCatalog.SELECTOR_BASE + id
}

/** Result of an ARSC color override: literal ARGB or an Android framework color reference. */
internal sealed class ThemeColor {
    data class Argb(val value: Int) : ThemeColor()
    data class Reference(val resId: Int) : ThemeColor()
}

internal data class ThemeArscChunk(
    val selector: Int,
    val uiModeNight: Boolean,
    val sdkVersion: Int,
    val overrides: Map<String, ThemeColor>,
    val accent: ThemeColor,
    val accentInverse: ThemeColor,
    val bg: ThemeColor,
    val surface: ThemeColor,
    val text: ThemeColor,
    val subtle: ThemeColor
)

internal object ThemeCatalog {

    const val SELECTOR_BASE = 0xF000
    const val PREF_THEME_ID = "appforge_theme_id"
    const val PREF_THEME_KEY = "appforge_theme_key"
    const val DEFAULT_THEME_ID = 1 // Chandan White (white + saffron)

    // Android 12 framework dynamic color resources (public since API 31).
    const val ANDROID_SYSTEM_ACCENT1_200 = 0x0106003b
    const val ANDROID_SYSTEM_ACCENT1_600 = 0x0106003f
    const val ANDROID_SYSTEM_NEUTRAL1_50 = 0x0106001f
    const val ANDROID_SYSTEM_NEUTRAL1_100 = 0x01060020
    const val ANDROID_SYSTEM_NEUTRAL1_800 = 0x01060027
    const val ANDROID_SYSTEM_NEUTRAL1_900 = 0x01060028

    /**
     * Material You entries resolve the accent at runtime; ARSC entries initially
     * point to the corresponding system accent roles.
     */
    val themes: List<ThemeSpec> = listOf(
        // ── Stock YouTube themes: no colour overrides ───────────────────────
        ThemeSpec(
            28, "default_white", "Default White", ThemeGroup.NORMAL,
            ThemeBackground.WHITE, ThemeMode.LIGHT,
            0xFFFFFFFF.toInt(), 0xFFF2F2F2.toInt(), 0xFF0F0F0F.toInt(),
            0xFFFF0000.toInt(), 0xFF606060.toInt(),
            "YouTube's original white theme without AppForge colour overrides",
            stock = true
        ),
        ThemeSpec(
            29, "default_dark", "Default Dark", ThemeGroup.NORMAL,
            ThemeBackground.BLACK, ThemeMode.DARK,
            0xFF0F0F0F.toInt(), 0xFF212121.toInt(), 0xFFFFFFFF.toInt(),
            0xFFFF0000.toInt(), 0xFFAAAAAA.toInt(),
            "YouTube's original dark theme without AppForge colour overrides",
            stock = true
        ),

        // ── Normal themes: white backgrounds ────────────────────────────────
        ThemeSpec(
            1, "chandan_white", "Chandan White", ThemeGroup.NORMAL,
            ThemeBackground.WHITE, ThemeMode.LIGHT,
            0xFFFFFFFF.toInt(), 0xFFF6F2E8.toInt(), 0xFF1C1A14.toInt(),
            0xFFE07B00.toInt(), 0xFF6B6255.toInt(),
            "Sandal white background with saffron accent"
        ),
        ThemeSpec(
            2, "lotus_white", "Lotus White", ThemeGroup.NORMAL,
            ThemeBackground.WHITE, ThemeMode.LIGHT,
            0xFFFFFFFF.toInt(), 0xFFFFF1F6.toInt(), 0xFF24141B.toInt(),
            0xFFC2185B.toInt(), 0xFF7A5865.toInt(),
            "Lotus white background with Gulabi rose accent"
        ),
        ThemeSpec(
            3, "neelkanth_white", "Neelkanth White", ThemeGroup.NORMAL,
            ThemeBackground.WHITE, ThemeMode.LIGHT,
            0xFFFFFFFF.toInt(), 0xFFF0F6FF.toInt(), 0xFF101A2A.toInt(),
            0xFF1565C0.toInt(), 0xFF56667E.toInt(),
            "Neelkanth blue background with indigo accent"
        ),
        ThemeSpec(
            4, "mehndi_white", "Mehndi White", ThemeGroup.NORMAL,
            ThemeBackground.WHITE, ThemeMode.LIGHT,
            0xFFFFFFFF.toInt(), 0xFFF0F8F0.toInt(), 0xFF102014.toInt(),
            0xFF2E7D32.toInt(), 0xFF5A6E5D.toInt(),
            "Henna white background with Mehndi green accent"
        ),
        ThemeSpec(
            5, "haldi_white", "Haldi White", ThemeGroup.NORMAL,
            ThemeBackground.WHITE, ThemeMode.LIGHT,
            0xFFFFFFFF.toInt(), 0xFFFFF8E6.toInt(), 0xFF221B0A.toInt(),
            0xFFB26A00.toInt(), 0xFF77694B.toInt(),
            "Turmeric white background with Haldi gold accent"
        ),

        // ── Normal themes: black backgrounds ───────────────────────────────
        ThemeSpec(
            6, "kajal_black", "Kajal Black", ThemeGroup.NORMAL,
            ThemeBackground.BLACK, ThemeMode.DARK,
            0xFF000000.toInt(), 0xFF121212.toInt(), 0xFFFFFFFF.toInt(),
            0xFFFF8A3D.toInt(), 0xFFB0B0B0.toInt(),
            "Pure Kajal black background with Marigold accent"
        ),
        ThemeSpec(
            7, "sindoor_black", "Sindoor Black", ThemeGroup.NORMAL,
            ThemeBackground.BLACK, ThemeMode.DARK,
            0xFF000000.toInt(), 0xFF1A0E0E.toInt(), 0xFFFFFFFF.toInt(),
            0xFFFF5252.toInt(), 0xFFB8A0A0.toInt(),
            "Pure black background with Sindoor red accent"
        ),
        ThemeSpec(
            8, "neel_black", "Neel Black", ThemeGroup.NORMAL,
            ThemeBackground.BLACK, ThemeMode.DARK,
            0xFF000000.toInt(), 0xFF0F1424.toInt(), 0xFFFFFFFF.toInt(),
            0xFF7C9CFF.toInt(), 0xFFA7B0C8.toInt(),
            "Pure black background with Neel indigo accent"
        ),
        ThemeSpec(
            9, "panna_black", "Panna Black", ThemeGroup.NORMAL,
            ThemeBackground.BLACK, ThemeMode.DARK,
            0xFF000000.toInt(), 0xFF0F1A12.toInt(), 0xFFFFFFFF.toInt(),
            0xFF66BB6A.toInt(), 0xFFA3B8A6.toInt(),
            "Pure black background with Panna emerald accent"
        ),
        ThemeSpec(
            10, "gulabi_black", "Gulabi Black", ThemeGroup.NORMAL,
            ThemeBackground.BLACK, ThemeMode.DARK,
            0xFF000000.toInt(), 0xFF1E1017.toInt(), 0xFFFFFFFF.toInt(),
            0xFFFF80AB.toInt(), 0xFFC3A5B5.toInt(),
            "Pure black background with Gulabi pink accent"
        ),
        ThemeSpec(
            11, "sona_black", "Sona Black", ThemeGroup.NORMAL,
            ThemeBackground.BLACK, ThemeMode.DARK,
            0xFF000000.toInt(), 0xFF1F1908.toInt(), 0xFFFFFFFF.toInt(),
            0xFFFFD54F.toInt(), 0xFFC2B58A.toInt(),
            "Pure black background with Sona gold accent"
        ),

        // ── Normal themes: grey backgrounds ────────────────────────────────
        ThemeSpec(
            12, "badal_grey", "Badal Grey", ThemeGroup.NORMAL,
            ThemeBackground.GREY, ThemeMode.DARK,
            0xFF1E1F22.toInt(), 0xFF2A2C30.toInt(), 0xFFF2F2F2.toInt(),
            0xFF3EA6FF.toInt(), 0xFFAEB2BC.toInt(),
            "Cloud grey background with Chakra blue accent"
        ),
        ThemeSpec(
            13, "kesar_grey", "Kesar Grey", ThemeGroup.NORMAL,
            ThemeBackground.GREY, ThemeMode.DARK,
            0xFF1E1F22.toInt(), 0xFF2A2722.toInt(), 0xFFF2F2F2.toInt(),
            0xFFFF9E42.toInt(), 0xFFBEB6A8.toInt(),
            "Cloud grey background with Kesar saffron accent"
        ),
        ThemeSpec(
            14, "panna_grey", "Panna Grey", ThemeGroup.NORMAL,
            ThemeBackground.GREY, ThemeMode.DARK,
            0xFF1E1F22.toInt(), 0xFF222C24.toInt(), 0xFFF2F2F2.toInt(),
            0xFF4CAF50.toInt(), 0xFFAAB9AD.toInt(),
            "Cloud grey background with Panna emerald accent"
        ),
        ThemeSpec(
            15, "rani_grey", "Rani Grey", ThemeGroup.NORMAL,
            ThemeBackground.GREY, ThemeMode.DARK,
            0xFF1E1F22.toInt(), 0xFF2A2029.toInt(), 0xFFF2F2F2.toInt(),
            0xFFE040FB.toInt(), 0xFFBFB0BC.toInt(),
            "Cloud grey background with Rani magenta accent"
        ),
        ThemeSpec(
            16, "chakra_grey", "Chakra Grey", ThemeGroup.NORMAL,
            ThemeBackground.GREY, ThemeMode.DARK,
            0xFF1E1F22.toInt(), 0xFF202733.toInt(), 0xFFF2F2F2.toInt(),
            0xFF64B5F6.toInt(), 0xFFADB8C8.toInt(),
            "Cloud grey background with Chakra blue accent"
        ),

        // ── Material You themes (Android 12+) ──────────────────────────────
        ThemeSpec(
            17, "indraprastha_you", "Indraprastha Material You", ThemeGroup.MATERIAL_YOU,
            ThemeBackground.WALLPAPER, ThemeMode.SYSTEM,
            0xFFFEF7FF.toInt(), 0xFFF3EDF7.toInt(), 0xFF1D1B20.toInt(),
            0xFF6750A4.toInt(), 0xFF625B71.toInt(),
            "Wallpaper based Material You colors from your system",
            dynamicAccent = true
        ),
        ThemeSpec(
            18, "chandan_you", "Chandan Material You", ThemeGroup.MATERIAL_YOU,
            ThemeBackground.WHITE, ThemeMode.LIGHT,
            0xFFFFFFFF.toInt(), 0xFFF5F5F5.toInt(), 0xFF111111.toInt(),
            0xFF6750A4.toInt(), 0xFF5F6368.toInt(),
            "White background with system wallpaper accent color",
            dynamicAccent = true
        ),
        ThemeSpec(
            19, "badal_you", "Badal Material You", ThemeGroup.MATERIAL_YOU,
            ThemeBackground.GREY, ThemeMode.DARK,
            0xFF1E1F22.toInt(), 0xFF2A2C30.toInt(), 0xFFF2F2F2.toInt(),
            0xFFD0BCFF.toInt(), 0xFFCAC4D0.toInt(),
            "Grey background with system wallpaper accent color",
            dynamicAccent = true
        ),
        ThemeSpec(
            20, "kajal_you", "Kajal Material You", ThemeGroup.MATERIAL_YOU,
            ThemeBackground.BLACK, ThemeMode.DARK,
            0xFF000000.toInt(), 0xFF121212.toInt(), 0xFFFFFFFF.toInt(),
            0xFFD0BCFF.toInt(), 0xFFCAC4D0.toInt(),
            "Pure black background with system wallpaper accent color",
            dynamicAccent = true
        ),
        ThemeSpec(
            21, "kumkum_white", "Kumkum White", ThemeGroup.NORMAL,
            ThemeBackground.WHITE, ThemeMode.LIGHT,
            0xFFFFFFFF.toInt(), 0xFFFFF3F1.toInt(), 0xFF2A1414.toInt(),
            0xFFB3261E.toInt(), 0xFF7A5B58.toInt(),
            "Kumkum white background with deep crimson accent"
        ),
        ThemeSpec(
            22, "jamun_white", "Jamun White", ThemeGroup.NORMAL,
            ThemeBackground.WHITE, ThemeMode.LIGHT,
            0xFFFFFFFF.toInt(), 0xFFF5F0FF.toInt(), 0xFF1D1230.toInt(),
            0xFF5E35B1.toInt(), 0xFF665A7A.toInt(),
            "Jamun white background with royal purple accent"
        ),
        ThemeSpec(
            23, "morpankh_black", "Morpankh Black", ThemeGroup.NORMAL,
            ThemeBackground.BLACK, ThemeMode.DARK,
            0xFF000000.toInt(), 0xFF0A1A1D.toInt(), 0xFFFFFFFF.toInt(),
            0xFF26C6DA.toInt(), 0xFFA8C7CC.toInt(),
            "Pure black background with Morpankh teal accent"
        ),
        ThemeSpec(
            24, "kumkum_grey", "Kumkum Grey", ThemeGroup.NORMAL,
            ThemeBackground.GREY, ThemeMode.DARK,
            0xFF1E1F22.toInt(), 0xFF2A1D1D.toInt(), 0xFFF2F2F2.toInt(),
            0xFFEF5350.toInt(), 0xFFC2A8A8.toInt(),
            "Cloud grey background with Kumkum red accent"
        ),
        ThemeSpec(
            25, "lotus_you", "Lotus Material You", ThemeGroup.MATERIAL_YOU,
            ThemeBackground.WHITE, ThemeMode.LIGHT,
            0xFFFFFFFF.toInt(), 0xFFFFF1F6.toInt(), 0xFF24141B.toInt(),
            0xFFC2185B.toInt(), 0xFF7A5865.toInt(),
            "Lotus white background with system wallpaper accent color",
            dynamicAccent = true
        ),
        ThemeSpec(
            26, "morpankh_you", "Morpankh Material You", ThemeGroup.MATERIAL_YOU,
            ThemeBackground.GREY, ThemeMode.DARK,
            0xFF172426.toInt(), 0xFF203133.toInt(), 0xFFEAF5F5.toInt(),
            0xFF26C6DA.toInt(), 0xFFA9C4C7.toInt(),
            "Teal grey background with system wallpaper accent color",
            dynamicAccent = true
        ),
        ThemeSpec(
            27, "jamun_you", "Jamun Material You", ThemeGroup.MATERIAL_YOU,
            ThemeBackground.BLACK, ThemeMode.DARK,
            0xFF000000.toInt(), 0xFF140F1B.toInt(), 0xFFFFFFFF.toInt(),
            0xFFD0BCFF.toInt(), 0xFFC9BFD8.toInt(),
            "Deep black background with system wallpaper accent color",
            dynamicAccent = true
        )
    )

    fun themeById(id: Int): ThemeSpec? = themes.firstOrNull { it.id == id }

    fun defaultThemeId(): Int = DEFAULT_THEME_ID

    fun chunksFor(theme: ThemeSpec): List<ThemeArscChunk> {
        if (theme.stock) return emptyList()
        return when {
            theme.group == ThemeGroup.MATERIAL_YOU &&
                theme.background == ThemeBackground.WALLPAPER -> listOf(
                wallpaperChunk(theme, light = true),
                wallpaperChunk(theme, light = false)
            )
            theme.group == ThemeGroup.MATERIAL_YOU -> listOf(
                materialYouChunk(theme)
            )
            else -> listOf(normalChunk(theme))
        }
    }

    private fun normalChunk(theme: ThemeSpec): ThemeArscChunk {
        val light = theme.mode == ThemeMode.LIGHT
        val bg = ThemeColor.Argb(theme.bg)
        val surface = ThemeColor.Argb(theme.surface)
        val text = ThemeColor.Argb(theme.text)
        val accent = ThemeColor.Argb(theme.accent)
        val accentInverse = accent
        return ThemeArscChunk(
            selector = theme.selector,
            uiModeNight = !light,
            sdkVersion = 0,
            overrides = buildOverrides(light, bg, surface, text, accent, accentInverse, ThemeColor.Argb(theme.subtle)),
            accent = accent,
            accentInverse = accentInverse,
            bg = bg,
            surface = surface,
            text = text,
            subtle = ThemeColor.Argb(theme.subtle)
        )
    }

    private fun materialYouChunk(theme: ThemeSpec): ThemeArscChunk {
        val light = theme.mode == ThemeMode.LIGHT
        val accentRef = ThemeColor.Reference(
            if (light) ANDROID_SYSTEM_ACCENT1_600 else ANDROID_SYSTEM_ACCENT1_200
        )
        val accentInverse = ThemeColor.Reference(
            if (light) ANDROID_SYSTEM_ACCENT1_200 else ANDROID_SYSTEM_ACCENT1_600
        )
        val bg = ThemeColor.Argb(theme.bg)
        val surface = ThemeColor.Argb(theme.surface)
        val text = ThemeColor.Argb(theme.text)
        return ThemeArscChunk(
            selector = theme.selector,
            uiModeNight = !light,
            // Material You visibility is enforced in AppForgeTheme (Android
            // 12+). Keeping the chunk unversioned avoids version-qualifier
            // mismatches on newer Android releases such as API 36.
            sdkVersion = 0,
            overrides = buildOverrides(
                light,
                bg,
                surface,
                text,
                accentRef,
                accentInverse,
                ThemeColor.Argb(theme.subtle)
            ),
            accent = accentRef,
            accentInverse = accentInverse,
            bg = bg,
            surface = surface,
            text = text,
            subtle = ThemeColor.Argb(theme.subtle)
        )
    }

    private fun wallpaperChunk(theme: ThemeSpec, light: Boolean): ThemeArscChunk {
        val backgroundSide = ThemeColor.Reference(ANDROID_SYSTEM_NEUTRAL1_50)
        val foregroundSide = ThemeColor.Reference(ANDROID_SYSTEM_NEUTRAL1_900)
        val accent = ThemeColor.Reference(
            if (light) ANDROID_SYSTEM_ACCENT1_600 else ANDROID_SYSTEM_ACCENT1_200
        )
        val accentInverse = ThemeColor.Reference(
            if (light) ANDROID_SYSTEM_ACCENT1_200 else ANDROID_SYSTEM_ACCENT1_600
        )
        val surf = ThemeColor.Reference(ANDROID_SYSTEM_NEUTRAL1_100)
        val surfDark = ThemeColor.Reference(ANDROID_SYSTEM_NEUTRAL1_800)
        val subtleSide = ThemeColor.Reference(ANDROID_SYSTEM_NEUTRAL1_100)
        val overrides = if (light) {
            buildOverrides(
                light = true,
                bg = backgroundSide,
                surface = surf,
                text = foregroundSide,
                accent = accent,
                accentInverse = accentInverse,
                subtle = subtleSide
            )
        } else {
            buildOverrides(
                light = false,
                bg = foregroundSide,
                surface = surfDark,
                text = backgroundSide,
                accent = accent,
                accentInverse = accentInverse,
                subtle = subtleSide
            )
        }
        return ThemeArscChunk(
            selector = theme.selector,
            uiModeNight = !light,
            sdkVersion = 0,
            overrides = overrides,
            accent = accent,
            accentInverse = accentInverse,
            bg = if (light) backgroundSide else foregroundSide,
            surface = if (light) surf else surfDark,
            text = if (light) foregroundSide else backgroundSide,
            subtle = ThemeColor.Reference(ANDROID_SYSTEM_NEUTRAL1_100)
        )
    }

    private fun buildOverrides(
        light: Boolean,
        bg: ThemeColor,
        surface: ThemeColor,
        text: ThemeColor,
        accent: ThemeColor,
        accentInverse: ThemeColor,
        subtle: ThemeColor
    ): Map<String, ThemeColor> {
        val result = linkedMapOf<String, ThemeColor>()
        fun put(name: String, color: ThemeColor) {
            result[name] = color
        }
        fun withAlpha(color: ThemeColor, alpha: Int): ThemeColor = when (color) {
            is ThemeColor.Argb ->
                ThemeColor.Argb((color.value and 0x00FFFFFF) or ((alpha and 0xFF) shl 24))
            is ThemeColor.Reference -> color
        }

        fun putWithOpacityVariants(prefix: String, color: ThemeColor) {
            put(prefix, color)
            put(prefix + "_opacity95", withAlpha(color, 0xF2))
            put(prefix + "_opacity98", withAlpha(color, 0xFA))
        }
        fun blend(fg: ThemeColor, back: ThemeColor, amount: Float): ThemeColor {
            if (fg !is ThemeColor.Argb || back !is ThemeColor.Argb) return back
            val inv = 1f - amount
            val a = (((fg.value ushr 24) and 0xFF) * amount + ((back.value ushr 24) and 0xFF) * inv)
                .toInt().coerceIn(0, 255)
            val r = (((fg.value shr 16) and 0xFF) * amount + ((back.value shr 16) and 0xFF) * inv)
                .toInt().coerceIn(0, 255)
            val g = (((fg.value shr 8) and 0xFF) * amount + ((back.value shr 8) and 0xFF) * inv)
                .toInt().coerceIn(0, 255)
            val b = ((fg.value and 0xFF) * amount + (back.value and 0xFF) * inv)
                .toInt().coerceIn(0, 255)
            return ThemeColor.Argb((a shl 24) or (r shl 16) or (g shl 8) or b)
        }
        // In light mode white* are backgrounds and black* are foreground text.
        // In dark mode black* are backgrounds and white* are foreground text.
        if (light) {
            putWithOpacityVariants("yt_white1", bg)
            put("yt_white2", bg)
            put("yt_white3", bg)
            put("yt_white4", bg)
            // Keep dark neutral roles neutral: yt_black1 / material_grey_850/900
            // are used by default profile placeholders, image placeholders and
            // neutral icons as well as filled buttons. Accent is applied to
            // Subscribe buttons/selected controls at runtime instead of here.
            put("yt_black1", text)
            put("yt_black1_opacity95", withAlpha(text, 0xF2))
            put("yt_black1_opacity98", withAlpha(text, 0xFA))
            put("yt_black0", text)
            put("yt_black2", text)
            put("yt_black3", text)
            put("yt_black4", text)
            put("material_grey_850", text)
            put("material_grey_900", text)
        } else {
            putWithOpacityVariants("yt_black1", bg)
            put("yt_black0", bg)
            put("yt_black2", bg)
            put("yt_black3", bg)
            put("yt_black4", bg)
            putWithOpacityVariants("yt_white1", text)
            put("yt_white2", text)
            put("yt_white3", text)
            put("yt_white4", text)
            put("material_grey_850", bg)
            put("material_grey_900", bg)
        }
        // Core YouTube background/surface resources. YouTube aliases these to
        // yt_sys_color_baseline_mobile_* resources, which are also overridden
        // by pattern in colorForResource() so both the settings page and the
        // home/watch UI use the selected palette.
        put("yt_sys_color_baseline_mobile_light_default_base_background", bg)
        put("yt_sys_color_baseline_mobile_dark_default_base_background", bg)
        put("yt_sys_color_baseline_mobile_light_default_default_base_background", bg)
        put("yt_sys_color_baseline_mobile_dark_default_default_base_background", bg)
        put("yt_sys_color_baseline_mobile_light_default_raised_background", surface)
        put("yt_sys_color_baseline_mobile_dark_default_raised_background", surface)
        put("yt_sys_color_baseline_light_menu_background", surface)
        put("yt_sys_color_baseline_dark_menu_background", surface)
        // Selected filter chips and inverted filled controls follow the accent.
        put("yt_sys_color_baseline_light_inverted_background", accent)
        put("yt_sys_color_baseline_dark_inverted_background", accent)
        put("yt_separator_light", withAlpha(text, 0x33))
        put("yt_separator_dark", withAlpha(text, 0x33))
        put("yt_status_bar_background_dark", bg)
        put("navigation_bar_background_light", bg)
        put("navigation_bar_background_dark", bg)

        // Hardcoded Litho/chip surfaces follow the active palette. Additive
        // backgrounds (unselected filter chips, Explore/sidebar button) get a
        // subtle accent tint; selected controls use the accent above.
        val softAccentBg = blend(accent, bg, 0.12f)
        put("yt_sys_color_baseline_light_additive_background", softAccentBg)
        put("yt_sys_color_baseline_dark_additive_background", softAccentBg)
        put("yt_chip_background_light", softAccentBg)
        put("yt_chip_background_dark", softAccentBg)
        put("inline_survey_background_color", surface)
        put("reel_player_survey_background", surface)
        put("survey_smiley", accent)
        put("yt_header_icon_light", text)
        put("yt_sys_color_baseline_light_text_secondary", subtle)
        put("yt_sys_color_baseline_dark_text_secondary", subtle)
        put("yt_sys_color_baseline_mobile_light_default_text_secondary_inverse", subtle)
        put("yt_sys_color_baseline_mobile_dark_default_text_secondary_inverse", subtle)

        // Accent colors used by YouTube buttons, links, progress, switches,
        // selected tabs/navigation, settings controls and tinted icons.
        // Override both the public aliases and the raw baseline color constants
        // (21.23 uses "lightblue", 21.47 uses "light_blue").
        put("yt_light_blue", accent)
        put("yt_dark_blue", accent)
        put("yt_material_blue_500", accent)
        put("yt_ref_color_constants_baseline_blue_lightblue", accent)
        put("yt_ref_color_constants_baseline_blue_darkblue", accent)
        put("yt_ref_color_constants_baseline_blue_light_blue", accent)
        put("yt_ref_color_constants_baseline_blue_dark_blue", accent)
        put("progress_bar_color", accent)
        put("progress_bar_v2_color", accent)
        put("buffering_progress_color", accent)
        put("yt_selected_nav_label_light", accent)
        put("yt_selected_nav_label_dark", accent)

        // YouTube's newer "yt.sys.color.baseline" theme overlay resolves the
        // raw baseline colour constants directly instead of the public
        // aliases above. Override them per light/dark mode so subscribe,
        // comments sort, channel tabs and community buttons remain readable.
        put("yt_ref_color_constants_baseline_black_black0", if (light) text else bg)
        put("yt_ref_color_constants_baseline_black_black1", if (light) text else bg)
        put("yt_ref_color_constants_baseline_black_black2", if (light) text else bg)
        put("yt_ref_color_constants_baseline_black_black3", if (light) text else bg)
        put("yt_ref_color_constants_baseline_black_black4", if (light) text else bg)
        put("yt_ref_color_constants_baseline_white_white1", if (light) bg else text)
        put("yt_ref_color_constants_baseline_white_white2", if (light) bg else text)
        put("yt_ref_color_constants_baseline_white_white3", if (light) bg else text)
        put("yt_ref_color_constants_baseline_white_white4", if (light) bg else text)
        if (light) {
            put("yt_ref_color_constants_baseline_grey_grey5", subtle)
        } else {
            put("yt_ref_color_constants_baseline_grey_grey2", subtle)
        }
        put("yt_ref_color_constants_baseline_blue_darkblue", accent)
        put("yt_ref_color_constants_baseline_blue_lightblue", accent)
        put("yt_ref_color_constants_baseline_opaque_darkblue_overlay10", accent)
        put("yt_ref_color_constants_baseline_opaque_lightblue_overlay10", accent)
        val softAccent = if (accent is ThemeColor.Argb) {
            blend(accent, surface, 0.45f)
        } else {
            accent
        }
        put("yt_ref_color_constants_baseline_blue_paleblue", softAccent)
        put("yt_ref_color_constants_baseline_blue_navyblue", softAccent)
        return result
    }

    /**
     * Applies pattern-based overrides for color resource names that vary
     * between YouTube releases (for example, the `_default_` segment added in
     * 21.47, and accent/background baseline names).
     */
    fun colorForResource(
        name: String,
        chunk: ThemeArscChunk
    ): ThemeColor? {
        chunk.overrides[name]?.let { return it }
        if (name.startsWith("yt_sys_color_baseline")) {
            return when {
                name.endsWith("_call_to_action") -> chunk.accent
                name.endsWith("_overlay_call_to_action") -> chunk.accent
                name.endsWith("_call_to_action_hover") -> chunk.accent
                name.endsWith("_overlay_call_to_action_hover") -> chunk.accent
                name.endsWith("_call_to_action_inverse") -> chunk.accentInverse
                name.endsWith("_suggested_action") -> chunk.accent
                name.endsWith("_suggested_action_hover") -> chunk.accent
                name.endsWith("_suggested_action_inverse") -> chunk.accentInverse
                name.endsWith("_menu_background") -> chunk.surface
                name.endsWith("_raised_background") -> chunk.surface
                name.contains("_default_base_background") &&
                    !name.contains("_add_on_") -> chunk.bg
                name.endsWith("_inverted_background") -> chunk.accent
                name.endsWith("_text_secondary") -> chunk.subtle
                else -> null
            }
        }
        return null
    }

    fun accentForOverride(
        theme: ThemeSpec,
        light: Boolean
    ): ThemeColor {
        return if (theme.group == ThemeGroup.MATERIAL_YOU) {
            ThemeColor.Reference(
                if (light) ANDROID_SYSTEM_ACCENT1_600 else ANDROID_SYSTEM_ACCENT1_200
            )
        } else {
            ThemeColor.Argb(theme.accent)
        }
    }

    fun accentInverseForOverride(theme: ThemeSpec, light: Boolean): ThemeColor {
        return if (theme.group == ThemeGroup.MATERIAL_YOU) {
            ThemeColor.Reference(
                if (light) ANDROID_SYSTEM_ACCENT1_200 else ANDROID_SYSTEM_ACCENT1_600
            )
        } else {
            ThemeColor.Argb(theme.accent)
        }
    }

    fun catalogJson(): String = buildString {
        append("{\"themes\":[")
        themes.forEachIndexed { index, theme ->
            if (index > 0) append(',')
            append('{')
            append("\"id\":").append(theme.id).append(',')
            append("\"key\":").append(theme.key.json()).append(',')
            append("\"name\":").append(theme.name.json()).append(',')
            append("\"group\":").append(theme.group.jsonName.json()).append(',')
            append("\"background\":").append(theme.background.jsonName.json()).append(',')
            append("\"mode\":").append(theme.mode.jsonName.json()).append(',')
            append("\"bg\":").append(theme.bg).append(',')
            append("\"surface\":").append(theme.surface).append(',')
            append("\"text\":").append(theme.text).append(',')
            append("\"accent\":").append(theme.accent).append(',')
            append("\"subtle\":").append(theme.subtle).append(',')
            append("\"dynamicAccent\":").append(theme.dynamicAccent).append(',')
            append("\"stock\":").append(theme.stock).append(',')
            append("\"description\":").append(theme.description.json())
            append('}')
        }
        append("]}")
    }

    private fun String.json(): String = buildString {
        append('"')
        for (char in this@json) {
            when (char) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(char)
            }
        }
        append('"')
    }
}
