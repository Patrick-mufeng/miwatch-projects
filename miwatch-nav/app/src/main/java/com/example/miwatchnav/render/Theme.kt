package com.example.miwatchnav.render

import com.example.miwatchnav.core.blend565
import com.example.miwatchnav.core.rgb565

/**
 * One map palette (block, road, park, water, route, route2, hud, blip, done, done2), the
 * firmware's MapTheme. Colours are kept both as RGB565 (for firmware-style blending) and ARGB.
 */
class MapTheme(raw: IntArray) {
    val raw = raw.copyOf(10)
    val block = rgb565(raw[0])
    val road = rgb565(raw[1])
    val park = rgb565(raw[2])
    val water = rgb565(raw[3])
    val route = rgb565(raw[4])
    val route2 = rgb565(raw[5])
    val hud = rgb565(raw[6])
    val blip = rgb565(raw[7])
    val done = rgb565(raw[8])
    val done2 = rgb565(raw[9])
}

object Theme {
    // Style ids (theme index) with special drawing rules.
    const val ST_NEON = 3
    const val ST_PAPER = 4
    const val ST_MINIMAL = 5
    const val ST_BLUEPRINT = 6
    const val ST_PIXEL = 7
    const val ST_RADAR = 8
    const val ST_COMPASS = 9
    const val ST_DRAGON = 11
    const val ST_MARAUDER = 12

    // Fixed colours (RGB565), GlobalConfig.h.
    const val C_BLACK = 0x0000
    const val C_WHITE = 0xFFFF
    const val C_GREEN = 0x07E0
    const val C_GREY = 0x7BEF
    const val C_CYAN = 0x07FF
    const val C_RED = 0xF800
    const val C_DIM = 0x6B4D
    const val C_TRACK = 0x2945
    const val C_YELLOW = 0xF623
    const val C_ORANGE = 0xFBC3
    const val C_SEP = 0x31A6
    const val C_SIGNRED = 0xE104
    const val TRIP_DONE = 0x5AEB
    const val TRIP_LEFT = 0x26E8
    const val GHOST = 0xFD20
    const val GHOST_MINIMAL = 0x8410
    const val MINIMAL_MAJOR_DAY = 0x4A8C
    const val MINIMAL_MAJOR_NIGHT = 0x94D6

    private const val DRAGON_DAY = 0x36C7      // DragonRadar::DayBackground
    private const val DRAGON_NIGHT = 0x1384    // DragonRadar::NightBackground

    private val DAY = arrayOf(
        intArrayOf(0xDEFB, 0x3186, 0x5DEB, 0x4C9B, 0x249F, 0xFFFF, 0xFFFF, 0xFE80, 0x94B3, 0x5AEC), // 0 原版
        intArrayOf(0xE6D9, 0x3187, 0x760D, 0x4E3B, 0xF258, 0x78EC, 0x6F5F, 0xF258, 0xA4B4, 0x62CC), // 1 罪恶都市
        intArrayOf(0x3A08, 0x9D15, 0x4327, 0x2A8F, 0xA2DF, 0x38EC, 0xFFFF, 0xFE87, 0x738F, 0x18E4), // 2 GTA5
        intArrayOf(0x0021, 0x04B6, 0x0103, 0x1847, 0xF815, 0x5007, 0xB7FF, 0xFF20, 0x39EA, 0x10A3), // 3 赛博霓虹
        intArrayOf(0xEF18, 0xF5CD, 0xC6B3, 0x9E3A, 0xB0A3, 0x5841, 0xFFFF, 0x298F, 0xA490, 0x6B0A), // 4 复古纸地图
        intArrayOf(0xF7DF, 0xC67B, 0xE77E, 0xDF3E, 0x0B3F, 0x0236, 0xFFFF, 0x0B3F, 0x8D5A, 0x5B93), // 5 极简·日
        intArrayOf(0x094B, 0xDF5F, 0x1A50, 0x2B35, 0xFE87, 0x08E8, 0xFFFF, 0xFE87, 0x6C76, 0x116B), // 6 蓝图
        intArrayOf(0x8E0E, 0xE7DA, 0x334A, 0x08C4, 0x08C4, 0xE7DA, 0xE7DA, 0x08C4, 0x334A, 0x8E0E), // 7 掌机像素
        intArrayOf(0x00C1, 0x0B46, 0x0183, 0x0084, 0x57F0, 0x01C2, 0x97F5, 0xCFF9, 0x1AC6, 0x0101), // 8 雷达
        intArrayOf(0x0863, 0x29AA, 0x08C4, 0x08A6, 0xFD80, 0x3940, 0xFF35, 0xFD80, 0x6AC7, 0x18A1), // 9 寻宝罗盘
        intArrayOf(0x5B08, 0x8C50, 0x3285, 0x29E8, 0x073F, 0x0188, 0xFFFF, 0xF9E7, 0xA514, 0x3186), // 10 卫星图
        intArrayOf(DRAGON_DAY, 0, 0, 0, 0xFFF0, 0x0941, 0xFFFF, 0xFDC4, 0x7D69, 0x1283), // 11 龙珠雷达
        intArrayOf(0xE6D3, 0x5A03, 0xE671, 0xC58D, 0x8164, 0x28E1, 0x28E1, 0x8164, 0xB50B, 0x9C68), // 12 活点地图
    )

    private val NIGHT = arrayOf(
        intArrayOf(0xDEFB, 0x3186, 0x5DEB, 0x4C9B, 0x249F, 0xFFFF, 0xFFFF, 0xFE80, 0x4A8B, 0x0862), // 0 原版·夜
        intArrayOf(0x20C7, 0x6271, 0x1207, 0x0A2B, 0xF258, 0x5047, 0x6F5F, 0xF258, 0x7370, 0x1063), // 1 罪恶都市·夜
        intArrayOf(0x10C3, 0x5AED, 0x1163, 0x1107, 0xAB3F, 0x30AB, 0xEF5D, 0xFE87, 0x4229, 0x0841), // 2 GTA5·夜
        intArrayOf(0x0021, 0x04B6, 0x0103, 0x1847, 0xF815, 0x5007, 0xB7FF, 0xFF20, 0x39EA, 0x10A3), // 3 赛博霓虹·夜
        intArrayOf(0x0021, 0x04B6, 0x0103, 0x1847, 0xF815, 0x5007, 0xB7FF, 0xFF20, 0x39EA, 0x10A3), // 4 复古纸地图·夜 = 霓虹
        intArrayOf(0x10A3, 0x3A2B, 0x18E5, 0x1926, 0x0B3F, 0x01B2, 0xFFFF, 0x0B3F, 0x3A8F, 0x1948), // 5 极简·夜
        intArrayOf(0x00C7, 0xAE3D, 0x118B, 0x1A50, 0xFE87, 0x00A5, 0xFFFF, 0xFE87, 0x4B52, 0x08E7), // 6 蓝图·夜
        intArrayOf(0x334A, 0x8E0E, 0x08C4, 0x08C4, 0xE7DA, 0x08C4, 0xE7DA, 0xE7DA, 0x334A, 0x08C4), // 7 掌机像素·夜
        intArrayOf(0x00C1, 0x0B46, 0x0183, 0x0084, 0x57F0, 0x01C2, 0x97F5, 0xCFF9, 0x1AC6, 0x0101), // 8 雷达·夜
        intArrayOf(0x0863, 0x29AA, 0x08C4, 0x08A6, 0xFD80, 0x3940, 0xFF35, 0xFD80, 0x6AC7, 0x18A1), // 9 寻宝罗盘·夜
        intArrayOf(0x5B08, 0x8C50, 0x3285, 0x29E8, 0x073F, 0x0188, 0xFFFF, 0xF9E7, 0xA514, 0x3186), // 10 卫星图·夜
        intArrayOf(DRAGON_NIGHT, 0, 0, 0, 0xFFF0, 0x0941, 0xFFFF, 0xFDC4, 0x7D69, 0x1283), // 11 龙珠雷达·夜
        intArrayOf(0xC56C, 0x5A03, 0xA488, 0x8366, 0xB9E4, 0x28E1, 0xF6F3, 0xE587, 0x8AA7, 0x5184), // 12 活点地图·夜
    )

    private val day = Array(13) { MapTheme(DAY[it]) }
    private val night = Array(13) { MapTheme(NIGHT[it]) }

    val themes get() = day.size

    fun get(idx: Int, isNight: Boolean): MapTheme =
        (if (isNight) night else day)[idx.coerceIn(0, themes - 1)]

    /** Style index actually drawn: the paper map becomes neon at night. */
    fun style(idx: Int, isNight: Boolean): Int =
        if (isNight && idx == ST_PAPER) ST_NEON else idx.coerceIn(0, themes - 1)

    /** Minimal-style major road colour for class ≤ 2. */
    fun minimalMajor(isNight: Boolean) = rgb565(if (isNight) MINIMAL_MAJOR_NIGHT else MINIMAL_MAJOR_DAY)

    /** Satellite palette darkened at night: blendF(pal, C_BLACK, 110). */
    fun darken565(c: Int) = blend565(c, C_BLACK, 110)
}
