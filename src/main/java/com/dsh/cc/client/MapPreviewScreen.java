package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 地图选择：可调参数 + 17×17 区块范围预览。
 */
public class MapPreviewScreen extends Screen {

    private final Screen parent;

    private EditBox seedBox;
    private EditBox nameBox;

    private int gameModeIdx = 0;
    private int difficultyIdx = 2;
    private boolean structures = true;
    private boolean cheats = false;

    private static final String[] GAME_MODES = {"生存", "创造", "生存（硬核）"};
    private static final String[] DIFFICULTIES = {"和平", "简单", "普通", "困难"};

    /** 17x17 区块 = 272x272 格 */
    private static final int CHUNKS = 17;
    private static final int BLOCKS = CHUNKS * 16;

    private int hoverIdx = -1;

    public MapPreviewScreen(Screen parent) {
        super(Component.literal("地图参数"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (this.minecraft == null) this.minecraft = Minecraft.getInstance();
        super.init();
        try { MouseGrabHelper.ensureGuiCursor(Minecraft.getInstance()); } catch (Throwable ignored) {}

        // 输入框放左侧
        int w = Math.min(380, this.width - 16);
        int h = Math.min(300, this.height - 16);
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        int boxW = w / 2 - 20;

        nameBox = new EditBox(this.font, x + 10, y + 30, boxW, 14, Component.literal("世界名"));
        nameBox.setMaxLength(32);
        nameBox.setValue("新的世界");
        addRenderableWidget(nameBox);

        seedBox = new EditBox(this.font, x + 10, y + 64, boxW, 14, Component.literal("种子"));
        seedBox.setMaxLength(64);
        seedBox.setValue("");
        addRenderableWidget(seedBox);
    }

    public String seed() { return seedBox.getValue().trim(); }
    public String worldName() {
        String s = nameBox.getValue().trim();
        return s.isEmpty() ? "新的世界" : s;
    }
    public int gameMode() { return gameModeIdx; }
    public int difficulty() { return difficultyIdx; }
    public boolean structures() { return structures; }
    public boolean cheats() { return cheats; }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        var font = mc.font;

        int w = Math.min(380, this.width - 16);
        int h = Math.min(300, this.height - 16);
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        g.fill(0, 0, this.width, this.height, 0xFF15100C);
        g.fill(x, y, x + w, y + h, GuiTheme.C_PANEL);
        outline(g, x, y, w, h, GuiTheme.C_PANEL_EDGE);

        g.fill(x, y, x + w, y + 18, 0xFF241A15);
        g.drawString(font, "地 图 参 数", x + 8, y + 5, GuiTheme.C_TEXT, false);

        int lx = x + 10;
        int halfW = w / 2 - 14;

        // 标签（输入框由 widget 渲染）
        g.drawString(font, "世界名", lx, y + 20, GuiTheme.C_TEXT_MUTED, false);
        g.drawString(font, "种子（留空 = 随机）", lx, y + 54, GuiTheme.C_TEXT_MUTED, false);

        // 右侧选项
        int rx = x + w / 2 + 4;
        int cy = y + 30;
        hoverIdx = -1;

        cy = row(g, font, rx, x + w - 10, cy, 2, "游戏模式", GAME_MODES[gameModeIdx], mouseX, mouseY);
        cy = row(g, font, rx, x + w - 10, cy, 3, "难度", DIFFICULTIES[difficultyIdx], mouseX, mouseY);
        cy = row(g, font, rx, x + w - 10, cy, 5, "生成结构", structures ? "开" : "关", mouseX, mouseY);
        cy = row(g, font, rx, x + w - 10, cy, 6, "允许作弊", cheats ? "开" : "关", mouseX, mouseY);

        // 17x17 区块预览
        int py = y + h - 120;
        if (py > cy + 6) {
            renderChunkMap(g, font, lx, py, w - 20, 90);
        }

        // 底部说明
        g.drawString(font, "预览范围：17×17 区块（" + BLOCKS + "×" + BLOCKS + " 格）",
                lx, y + h - 26, GuiTheme.C_TEXT_DIM, false);

        // 返回
        boolean hBack = inRect(mouseX, mouseY, x + w - 60, y + h - 24, 52, 18);
        g.fill(x + w - 60, y + h - 24, x + w - 8, y + h - 6, hBack ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, x + w - 60, y + h - 24, 52, 18, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "返回", x + w - 44, y + h - 19,
                hBack ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);

        nameBox.render(g, mouseX, mouseY, delta);
        seedBox.render(g, mouseX, mouseY, delta);
    }

    /** 画 17x17 区块示意图 */
    private void renderChunkMap(GuiGraphics g, net.minecraft.client.gui.Font font,
                                int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF1A1410);
        outline(g, x, y, w, h, GuiTheme.C_PANEL_EDGE);

        int cell = Math.max(2, Math.min(w / CHUNKS, h / CHUNKS));
        int total = cell * CHUNKS;
        int ox = x + (w - total) / 2;
        int oy = y + (h - total) / 2;

        // 棋盘格
        for (int cy = 0; cy < CHUNKS; cy++) {
            for (int cx = 0; cx < CHUNKS; cx++) {
                boolean even = ((cx + cy) & 1) == 0;
                int color = even ? 0xFF2E5A2E : 0xFF264A26;
                g.fill(ox + cx * cell, oy + cy * cell,
                        ox + (cx + 1) * cell, oy + (cy + 1) * cell, color);
            }
        }

        // 中心高亮（出生点）
        int mid = CHUNKS / 2;
        g.fill(ox + mid * cell, oy + mid * cell,
                ox + (mid + 1) * cell, oy + (mid + 1) * cell, 0xFFFFD86B);

        // 外框
        outline(g, ox, oy, total, total, 0xFFFF9D4D);

        // 标尺
        g.drawString(font, "17×17", ox + total + 2, oy, GuiTheme.C_TEXT_DIM, false);
    }

    private int row(GuiGraphics g, net.minecraft.client.gui.Font font,
                    int lx, int rx, int cy, int idx, String label, String value,
                    int mouseX, int mouseY) {
        boolean hover = inRect(mouseX, mouseY, lx, cy, rx - lx, 14);
        if (hover) hoverIdx = idx;
        g.fill(lx, cy, rx, cy + 14, hover ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, lx, cy, rx - lx, 14, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, label, lx + 4, cy + 3, GuiTheme.C_TEXT_MUTED, false);
        String v = value;
        int maxW = rx - (lx + 70) - 4;
        if (font.width(v) > maxW) v = font.plainSubstrByWidth(v, maxW);
        g.drawString(font, v, lx + 70, cy + 3, GuiTheme.C_TEXT, false);
        return cy + 17;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.minecraft == null) return false;

        if (nameBox.mouseClicked(mx, my, button)) return true;
        if (seedBox.mouseClicked(mx, my, button)) return true;

        int w = Math.min(380, this.width - 16);
        int h = Math.min(300, this.height - 16);
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        if (inRect(mx, my, x + w - 60, y + h - 24, 52, 18)) {
            save();
            this.minecraft.setScreen(parent);
            return true;
        }

        switch (hoverIdx) {
            case 2 -> gameModeIdx = (gameModeIdx + 1) % GAME_MODES.length;
            case 3 -> difficultyIdx = (difficultyIdx + 1) % DIFFICULTIES.length;
            case 5 -> structures = !structures;
            case 6 -> cheats = !cheats;
            default -> { }
        }
        return true;
    }

    /** 把当前设置写入全局 WorldOptions */
    private void save() {
        try {
            com.dsh.cc.WorldOptions.worldName = worldName();
            com.dsh.cc.WorldOptions.seed = seed();
            com.dsh.cc.WorldOptions.gameMode = gameModeIdx;
            com.dsh.cc.WorldOptions.difficulty = difficultyIdx;
            com.dsh.cc.WorldOptions.structures = structures;
            com.dsh.cc.WorldOptions.cheats = cheats;
        } catch (Throwable ignored) {
        }
    }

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
