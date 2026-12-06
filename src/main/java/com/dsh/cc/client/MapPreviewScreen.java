package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 地图参数：世界名 / 种子可输入，可选游戏模式、难度、结构、作弊。
 * 不依赖 EditBox，自绘输入框（用键盘事件处理）。
 */
public class MapPreviewScreen extends Screen {

    private final Screen parent;

    private String worldName = "新的世界";
    private String seed = "";
    private int gameModeIdx = 0;
    private int difficultyIdx = 2;
    private boolean structures = true;
    private boolean cheats = false;

    private static final String[] GAME_MODES = {"生存", "创造", "生存（硬核）"};
    private static final String[] DIFFICULTIES = {"和平", "简单", "普通", "困难"};

    private static final int CHUNKS = 17;
    private static final int BLOCKS = CHUNKS * 16;

    /** 当前获得焦点的输入框：0=无 1=世界名 2=种子 */
    private int focus = 0;

    private int hoverIdx = -1;

    // 布局缓存（render 时更新，click 时复用）
    private int lx, ly, lw, lh;
    private int nameW, nameH, nameY;
    private int seedW, seedY;

    public MapPreviewScreen(Screen parent) {
        super(Component.literal("地图参数"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (this.minecraft == null) this.minecraft = Minecraft.getInstance();
        super.init();
        try { MouseGrabHelper.ensureGuiCursor(Minecraft.getInstance()); } catch (Throwable ignored) {}
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        var font = mc.font;

        int w = Math.min(380, this.width - 16);
        int h = Math.min(300, this.height - 16);
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        // 缓存布局
        lx = x + 10;
        ly = y;
        lw = w;
        lh = h;
        nameW = w / 2 - 20;

        g.fill(0, 0, this.width, this.height, 0xFF15100C);
        g.fill(x, y, x + w, y + h, GuiTheme.C_PANEL);
        outline(g, x, y, w, h, GuiTheme.C_PANEL_EDGE);

        g.fill(x, y, x + w, y + 18, 0xFF241A15);
        g.drawString(font, "地 图 参 数", x + 8, y + 5, GuiTheme.C_TEXT, false);

        // ---- 世界名输入框 ----
        g.drawString(font, "世界名（点击输入）", lx, y + 22, GuiTheme.C_TEXT_MUTED, false);
        nameY = y + 32;
        drawInput(g, font, lx, nameY, nameW, 16, worldName, focus == 1);

        // ---- 种子输入框 ----
        g.drawString(font, "种子（留空 = 随机）", lx, y + 54, GuiTheme.C_TEXT_MUTED, false);
        seedY = y + 64;
        drawInput(g, font, lx, seedY, nameW, 16, seed.isEmpty() ? "" : seed, focus == 2);

        // ---- 右侧选项 ----
        int rx = x + w / 2 + 4;
        int cy = y + 32;
        hoverIdx = -1;

        cy = row(g, font, rx, x + w - 10, cy, 2, "游戏模式", GAME_MODES[gameModeIdx], mouseX, mouseY);
        cy = row(g, font, rx, x + w - 10, cy, 3, "难度", DIFFICULTIES[difficultyIdx], mouseX, mouseY);
        cy = row(g, font, rx, x + w - 10, cy, 5, "生成结构", structures ? "开" : "关", mouseX, mouseY);
        cy = row(g, font, rx, x + w - 10, cy, 6, "允许作弊", cheats ? "开" : "关", mouseX, mouseY);

        // ---- 17x17 区块预览 ----
        int py = y + 110;
        if (py + 80 < y + h - 30) {
            renderChunkMap(g, font, lx, py, w - 20, 78);
        }

        g.drawString(font, "示例：种子 2024 → 固定地形",
                lx, y + h - 24, GuiTheme.C_TEXT_DIM, false);

        // 返回
        boolean hBack = inRect(mouseX, mouseY, x + w - 60, y + h - 22, 52, 16);
        g.fill(x + w - 60, y + h - 22, x + w - 8, y + h - 6, hBack ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, x + w - 60, y + h - 22, 52, 16, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "返回", x + w - 44, y + h - 18,
                hBack ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);

        // 确认
        boolean hOk = inRect(mouseX, mouseY, x + w - 136, y + h - 22, 72, 16);
        g.fill(x + w - 136, y + h - 22, x + w - 64, y + h - 6, hOk ? 0xFFE85C00 : 0xFF8A5320);
        outline(g, x + w - 136, y + h - 22, 72, 16, hOk ? 0xFFFF9D4D : 0xFF6B4318);
        g.drawString(font, "开始行动", x + w - 116, y + h - 18, 0xFF1A0F04, false);
    }

    private void drawInput(GuiGraphics g, net.minecraft.client.gui.Font font,
                           int x, int y, int w, int h, String text, boolean focused) {
        g.fill(x, y, x + w, y + h, focused ? 0xFF2A2A2A : 0xFF1A1A1A);
        outline(g, x, y, w, h, focused ? 0xFFFFD86B : GuiTheme.C_PANEL_EDGE);
        String show = text;
        int maxW = w - 6;
        if (font.width(show) > maxW) {
            show = font.plainSubstrByWidth(show, maxW - 6);
        }
        g.drawString(font, show, x + 3, y + 4, GuiTheme.C_TEXT, false);
        if (focused && (System.currentTimeMillis() / 500) % 2 == 0) {
            int cx = x + 3 + font.width(show);
            g.fill(cx, y + 3, cx + 1, y + h - 3, 0xFFFFD86B);
        }
    }

    private void renderChunkMap(GuiGraphics g, net.minecraft.client.gui.Font font,
                                int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF1A1410);
        outline(g, x, y, w, h, GuiTheme.C_PANEL_EDGE);

        int cell = Math.max(2, Math.min(w / CHUNKS, h / CHUNKS));
        int total = cell * CHUNKS;
        int ox = x + (w - total) / 2;
        int oy = y + (h - total) / 2;

        // 用种子算出每个区块的"高度"，画成不同的绿色深浅
        long seedVal = seedHash();
        for (int cy = 0; cy < CHUNKS; cy++) {
            for (int cx = 0; cx < CHUNKS; cx++) {
                int hh = chunkHeight(seedVal, cx - CHUNKS / 2, cy - CHUNKS / 2);
                int color = heightColor(hh);
                g.fill(ox + cx * cell, oy + cy * cell,
                        ox + (cx + 1) * cell, oy + (cy + 1) * cell, color);
            }
        }

        int mid = CHUNKS / 2;
        g.fill(ox + mid * cell, oy + mid * cell,
                ox + (mid + 1) * cell, oy + (mid + 1) * cell, 0xFFFFD86B);
        outline(g, ox, oy, total, total, 0xFFFF9D4D);

        g.drawString(font, "17×17 区块", ox + total + 3, oy, GuiTheme.C_TEXT_DIM, false);
        g.drawString(font, BLOCKS + "×" + BLOCKS + " 格", ox + total + 3, oy + 10, GuiTheme.C_TEXT_DIM, false);
    }

    /** 种子哈希（留空则用随机） */
    private long seedHash() {
        if (seed == null || seed.trim().isEmpty()) return 0L;
        String s = seed.trim();
        try {
            return Long.parseLong(s);
        } catch (Throwable ignored) {
        }
        return s.hashCode();
    }

    /** 模拟某区块的地形高度（0-255） */
    private static int chunkHeight(long seed, int cx, int cz) {
        long n = seed;
        n ^= (long) cx * 0x9E3779B97F4A7C15L;
        n ^= (long) cz * 0xC2B2AE3D27D4EB4FL;
        n = (n ^ (n >>> 33)) * 0xFF51AFD7ED558CCDL;
        n = (n ^ (n >>> 33)) * 0xC4CEB9FE1A85EC53L;
        n = n ^ (n >>> 33);
        int v = (int) ((n & 0xFFFFFFFFL) % 1000);
        // 用几个正弦叠加出"地形感"
        double a = Math.sin(v * 0.031) * 20;
        double b = Math.sin(v * 0.107 + cx * 0.6) * 12;
        double d = Math.sin(v * 0.019 + cz * 0.4) * 25;
        return (int) Math.max(0, Math.min(255, 64 + a + b + d));
    }

    /** 高度 → 颜色（低=水 中=绿 高=灰白） */
    private static int heightColor(int h) {
        if (h < 62)  return 0xFF1E3A5F;   // 水
        if (h < 64)  return 0xFF2E5A7A;   // 浅水
        if (h < 70)  return 0xFFB8A878;   // 沙滩
        if (h < 110) return 0xFF3A7A3A;   // 平原
        if (h < 150) return 0xFF2E6B2E;   // 森林
        if (h < 190) return 0xFF5A5A5A;   // 山地
        return 0xFFE8E8F0;                // 雪顶
    }
    private int row(GuiGraphics g, net.minecraft.client.gui.Font font,
                    int lxx, int rxx, int cy, int idx, String label, String value,
                    int mouseX, int mouseY) {
        boolean hover = inRect(mouseX, mouseY, lxx, cy, rxx - lxx, 14);
        if (hover) hoverIdx = idx;
        g.fill(lxx, cy, rxx, cy + 14, hover ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, lxx, cy, rxx - lxx, 14, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, label, lxx + 4, cy + 3, GuiTheme.C_TEXT_MUTED, false);
        String v = value;
        int maxW = rxx - (lxx + 62) - 4;
        if (font.width(v) > maxW) v = font.plainSubstrByWidth(v, maxW);
        g.drawString(font, v, lxx + 62, cy + 3, GuiTheme.C_TEXT, false);
        return cy + 17;
    }

    // ======================= 交互 =======================

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.minecraft == null) return false;

        // 不依赖 render 缓存的布局，直接算
        int w = Math.min(380, this.width - 16);
        int h = Math.min(300, this.height - 16);
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;
        int lx = x + 10;
        int ly2 = y;
        int nameY = y + 32;
        int seedY = y + 64;
        int nameW = w / 2 - 20;

        // 输入框
        if (inRect(mx, my, lx, nameY, nameW, 16)) {
            focus = 1;
            return true;
        }
        if (inRect(mx, my, lx, seedY, nameW, 16)) {
            focus = 2;
            return true;
        }

        // 底部按钮
        if (inRect(mx, my, x + w - 60, y + h - 22, 52, 16)) {
            save();
            this.minecraft.setScreen(parent);
            return true;
        }
        if (inRect(mx, my, x + w - 136, y + h - 22, 72, 16)) {
            save();
            WorldLauncher.create(this.minecraft);
            return true;
        }

        focus = 0;

        switch (hoverIdx) {
            case 2 -> gameModeIdx = (gameModeIdx + 1) % GAME_MODES.length;
            case 3 -> difficultyIdx = (difficultyIdx + 1) % DIFFICULTIES.length;
            case 5 -> structures = !structures;
            case 6 -> cheats = !cheats;
            default -> { }
        }
        return true;
    }

    @Override
    public boolean charTyped(char ch, int mods) {
        if (focus == 0) return super.charTyped(ch, mods);
        if (ch < ' ' || ch == 127) return false;

        if (focus == 1 && worldName.length() < 32) {
            worldName += ch;
        } else if (focus == 2 && seed.length() < 64) {
            seed += ch;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (focus != 0) {
            if (keyCode == 259) {            // BACKSPACE
                if (focus == 1 && !worldName.isEmpty()) {
                    worldName = worldName.substring(0, worldName.length() - 1);
                } else if (focus == 2 && !seed.isEmpty()) {
                    seed = seed.substring(0, seed.length() - 1);
                }
                return true;
            }
            if (keyCode == 257 || keyCode == 335) {   // ENTER / NUMPAD_ENTER
                focus = 0;
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void save() {
        try {
            com.dsh.cc.WorldOptions.worldName = worldName().isEmpty() ? "新的世界" : worldName();
            com.dsh.cc.WorldOptions.seed = seed;
            com.dsh.cc.WorldOptions.gameMode = gameModeIdx;
            com.dsh.cc.WorldOptions.difficulty = difficultyIdx;
            com.dsh.cc.WorldOptions.structures = structures;
            com.dsh.cc.WorldOptions.cheats = cheats;
        } catch (Throwable ignored) {
        }
    }

    public String worldName() { return worldName; }
    public String seed() { return seed; }
    public int gameMode() { return gameModeIdx; }
    public int difficulty() { return difficultyIdx; }

    @Override
    public void onClose() {
        save();
        if (this.minecraft != null) this.minecraft.setScreen(parent);
    }

    protected void rebuildWidgets() {}
    public boolean shouldRunNarration() { return false; }
    public void handleDelayedNarration() {}

    static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }
}
