package com.luoluo.health;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.util.TypedValue;

/** 外观：六套配色、深浅两套、四档字号。设置页改完存进 Store，Activity 起来时照着套。 */
public final class Appearance {

    /** 六套配色，顺序和主题表一致。 */
    public static final int[] SCHEME_ACCENTS = {
            R.color.accent_lime, R.color.accent_sky, R.color.accent_peach,
            R.color.accent_oat, R.color.accent_mint, R.color.accent_lilac
    };

    /** 色块外圈用的底色，让色块能看出整套配色长什么样。 */
    public static final int[] SCHEME_BGS = {
            R.color.bg_lime_l, R.color.bg_sky_l, R.color.bg_peach_l,
            R.color.bg_oat_l, R.color.bg_mint_l, R.color.bg_lilac_l
    };

    public static final int[] SCHEME_NAMES = {
            R.string.scheme_lime, R.string.scheme_sky, R.string.scheme_peach,
            R.string.scheme_oat, R.string.scheme_mint, R.string.scheme_lilac
    };

    /** 前六个浅色，后六个深色；下标 = 深浅 * 6 + 配色。 */
    private static final int[] THEMES = {
            R.style.Theme_Health_Light_lime, R.style.Theme_Health_Light_sky,
            R.style.Theme_Health_Light_peach, R.style.Theme_Health_Light_oat,
            R.style.Theme_Health_Light_mint, R.style.Theme_Health_Light_lilac,
            R.style.Theme_Health_Dark_lime, R.style.Theme_Health_Dark_sky,
            R.style.Theme_Health_Dark_peach, R.style.Theme_Health_Dark_oat,
            R.style.Theme_Health_Dark_mint, R.style.Theme_Health_Dark_lilac
    };

    public static final int SCHEME_COUNT = 6;

    /** 四档字号：标准、大、特大、超大。 */
    public static final float[] FONT_SCALES = {1.0f, 1.15f, 1.3f, 1.45f};

    private Appearance() {}

    public static int themeRes(Context c) {
        int mode = Store.themeMode(c);
        int scheme = Store.accent(c);
        if (mode < 0 || mode > 1) mode = 0;
        if (scheme < 0 || scheme >= SCHEME_COUNT) scheme = 0;
        return THEMES[mode * SCHEME_COUNT + scheme];
    }

    /** 给 Activity 换个字号环境，全局所有 sp 文字一起放大或缩小。 */
    public static Context wrap(Context base) {
        int index = Store.fontScale(base);
        if (index < 0 || index >= FONT_SCALES.length) index = 1;
        float scale = FONT_SCALES[index];
        if (scale == 1.0f) return base;
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.fontScale = scale;
        return base.createConfigurationContext(cfg);
    }

    /** 按主题属性取色，深浅模式自动跟着变。 */
    public static int color(Context c, int attr) {
        TypedValue v = new TypedValue();
        if (c.getTheme().resolveAttribute(attr, v, true)) {
            if (v.resourceId != 0) {
                return androidx.core.content.ContextCompat.getColor(c, v.resourceId);
            }
            return v.data;
        }
        return Color.GRAY;
    }
}
