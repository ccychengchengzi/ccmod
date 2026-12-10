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
    public static final ResourceLocation DIAMOND_PURPLE = tex("diamond_purple.png");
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
    public static final int CARD_W   = 40;
    public static final int CARD_H   = 44;
    public static final int GAP      = 4;
    public static final int LABEL_W  = 26;   // 行标签（◈1 / ◈2 / ◈3）
    public static final int LEFT_W   = 86;  // 左侧面板宽度
    public static final int TITLE_H  = 18;
    public static final int BOTTOM_H = 30;
    public static final int MARGIN   = 5;

    /** 分数对应的颜色档位：0=白,1=金,2=橙,3=红 */
    /**
     * 建议人数（含自己）。
     *   0-10 → 1 人
     *   11-20 → 2 人
     *   21-30 → 3 人
     *   31-45 → 4 人
     *   46-60 → 5 人
     *   61+  → 6 人
     */
    public static int suggestedPlayers(int score) {
        if (score <= 100) return 1;
        if (score <= 200) return 2;
        if (score <= 300) return 3;
        if (score <= 450) return 4;
        if (score <= 600) return 5;
        return 6;
    }

    /** 难度描述 */
    public static String difficultyLabel(int score) {
        if (score <= 100) return "轻松";
        if (score <= 200) return "正常";
        if (score <= 300) return "困难";
        if (score <= 450) return "极难";
        if (score <= 600) return "专家";
        return "地狱";
    }
    public static int scoreTier(int score) {
        if (score >= 350) return 3;
        if (score >= 250) return 2;
        if (score >= 150) return 1;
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
