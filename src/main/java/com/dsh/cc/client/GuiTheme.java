package com.dsh.cc.client;

import net.minecraft.resources.ResourceLocation;

/**
 * 危机合约 GUI 主题：贴图路径 + 配色 + 尺寸常量。
 * 所有尺寸都是逻辑像素（MC GUI 坐标系）。
 */
public final class GuiTheme {

    private GuiTheme() {}

    // ---------- 贴图 ----------
    /** 1.20.4 用 new ResourceLocation(ns, path)；1.21+ 才改成 fromNamespaceAndPath */
    @SuppressWarnings("deprecation")
    private static ResourceLocation tex(String name) {
        return ResourceLocation.tryBuild("ccmod", "textures/gui/" + name);
    }

    public static final ResourceLocation CARD_NORMAL   = tex("card_normal.png");
    public static final ResourceLocation CARD_SELECTED = tex("card_selected.png");
    public static final ResourceLocation CARD_LOCKED   = tex("card_locked.png");
    public static final ResourceLocation HEX_SMALL     = tex("hex_small.png");
    public static final ResourceLocation DIAMOND_BLUE  = tex("diamond_blue.png");
    public static final ResourceLocation DIAMOND_GOLD  = tex("diamond_gold.png");
    public static final ResourceLocation DIAMOND_RED   = tex("diamond_red.png");
    public static final ResourceLocation PANEL         = tex("panel.png");
    public static final ResourceLocation DIVIDER       = tex("divider.png");
    public static final ResourceLocation BTN_START     = tex("btn_start.png");
    public static final ResourceLocation ARROW_LEFT    = tex("arrow_left.png");
    public static final ResourceLocation ARROW_RIGHT   = tex("arrow_right.png");

    // ---------- 配色 ----------
    public static final int C_BG_DIM      = 0xD8100C0A;
    public static final int C_PANEL       = 0xF01B1512;
    public static final int C_PANEL_EDGE  = 0xFF3A2C24;
    public static final int C_TEXT        = 0xFFE8DCC8;
    public static final int C_TEXT_MUTED  = 0xFF8A7A66;
    public static final int C_TEXT_DIM    = 0xFF6D6055;
    public static final int C_GOLD        = 0xFFE8B04B;
    public static final int C_BLUE        = 0xFF3D9FE0;
    public static final int C_RED         = 0xFFE0574A;
    public static final int C_GREEN       = 0xFF5FBF8F;

    // ---------- 尺寸 ----------
    public static final int CARD_W   = 48;
    public static final int CARD_H   = 52;
    public static final int GAP      = 6;
    public static final int LABEL_W  = 34;   // 行标签（◈1 / ◈2 / ◈3）
    public static final int LEFT_W   = 118;  // 左侧面板宽度
    public static final int TITLE_H  = 22;
    public static final int BOTTOM_H = 42;
    public static final int MARGIN   = 8;

    /** 分数对应的颜色档位：0=白,1=金,2=橙,3=红 */
    public static int scoreTier(int score) {
        if (score >= 35) return 3;
        if (score >= 25) return 2;
        if (score >= 15) return 1;
        return 0;
    }

    public static int tierColor(int tier) {
        return switch (tier) {
            case 3 -> 0xFFFF4D4D;
            case 2 -> 0xFFFF8B3D;
            case 1 -> C_GOLD;
            default -> 0xFFFFFFFF;
        };
    }

    public static ResourceLocation tierDiamond(int tier) {
        return switch (tier) {
            case 3 -> DIAMOND_RED;
            case 2 -> DIAMOND_GOLD;
            case 1 -> DIAMOND_GOLD;
            default -> DIAMOND_BLUE;
        };
    }
}
