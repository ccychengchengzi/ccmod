package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 地图选择（主菜单可用）：可调参数。
 */
public class MapPreviewScreen extends Screen {

    private final Screen parent;

    // ---- 可调参数 ----
    private String worldName = "新的世界";
    private String seed = "";
    private int gameModeIdx = 0;      // 0生存 1创造 2硬核
    private int difficultyIdx = 2;    // 0和平 1简单 2普通 3困难
    private int worldTypeIdx = 0;     // 0默认 1超平坦 2放大化
    private boolean structures = true;
    private boolean cheats = false;

    private static final String[] GAME_MODES = {"生存", "创造", "生存（硬核）"};
    private static final String[] DIFFICULTIES = {"和平", "简单", "普通", "困难"};
    private static final String[] WORLD_TYPES = {"默认", "超平坦", "放大化"};

    private int hoverIdx = -1;

    public MapPreviewScreen(Screen parent) {
        super(Component.literal("地图选择"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (this.minecraft == null) this.minecraft = Minecraft.getInstance();
        super.init();
        try { MouseGrabHelper.ensureGuiCursor(Minecraft.getInstance()); } catch (Throwable ignored) {}
    }

    /** 当前配置摘要（给外部读取） */
    public String summary() {
        return worldName + " | 种子:" + (seed.isEmpty() ? "随机" : seed)
                + " | " + GAME_MODES[gameModeIdx]
                + " | " + DIFFICULTIES[difficultyIdx]
                + " | " + WORLD_TYPES[worldTypeIdx];
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        var font = mc.font;

        int w = Math.min(320, this.width - 16);
        int h = Math.min(300, this.height - 16);
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        g.fill(0, 0, this.width, this.height, 0xFF15100C);
        g.fill(x, y, x + w, y + h, GuiTheme.C_PANEL);
        outline(g, x, y, w, h, GuiTheme.C_PANEL_EDGE);

        // 标题
        g.fill(x, y, x + w, y + 18, 0xFF241A15);
        g.drawString(font, "地 图 参 数", x + 8, y + 5, GuiTheme.C_TEXT, false);

        int lx = x + 8;
        int rx = x + w - 8;
        int cy = y + 24;
        hoverIdx = -1;

        // 世界名
        cy = row(g, font, lx, rx, cy, 0, "世界名", worldName, mouseX, mouseY);
        // 种子
        cy = row(g, font, lx, rx, cy, 1, "种子", seed.isEmpty() ? "（随机）" : seed, mouseX, mouseY);
        // 游戏模式
        cy = row(g, font, lx, rx, cy, 2, "游戏模式", GAME_MODES[gameModeIdx], mouseX, mouseY);
        // 难度
        cy = row(g, font, lx, rx, cy, 3, "难度", DIFFICULTIES[difficultyIdx], mouseX, mouseY);
        // 地形
        cy = row(g, font, lx, rx, cy, 4, "地形", WORLD_TYPES[worldTypeIdx], mouseX, mouseY);
        // 结构
        cy = row(g, font, lx, rx, cy, 5, "生成结构", structures ? "开" : "关", mouseX, mouseY);
        // 作弊
        cy = row(g, font, lx, rx, cy, 6, "允许作弊", cheats ? "开" : "关", mouseX, mouseY);

        g.drawString(font, "点击左列循环切换 · 输入需在创建界面完成",
                x + 8, y + h - 30, GuiTheme.C_TEXT_DIM, false);

        // 返回
        boolean hBack = inRect(mouseX, mouseY, x + w - 60, y + h - 24, 52, 18);
        g.fill(x + w - 60, y + h - 24, x + w - 8, y + h - 6, hBack ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, x + w - 60, y + h - 24, 52, 18, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "返回", x + w - 44, y + h - 19,
                hBack ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);
    }

    private int row(GuiGraphics g, net.minecraft.client.gui.Font font,
                    int lx, int rx, int cy, int idx, String label, String value,
                    int mouseX, int mouseY) {
        boolean hover = inRect(mouseX, mouseY, lx, cy, rx - lx, 16);
        if (hover) hoverIdx = idx;
        g.fill(lx, cy, rx, cy + 16, hover ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, lx, cy, rx - lx, 16, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, label, lx + 4, cy + 4, GuiTheme.C_TEXT_MUTED, false);
        g.drawString(font, value, lx + 90, cy + 4,
                hover ? GuiTheme.C_TEXT : GuiTheme.C_TEXT, false);
        return cy + 19;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.minecraft == null) return false;

        int w = Math.min(320, this.width - 16);
        int h = Math.min(300, this.height - 16);
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        // 返回
        if (inRect(mx, my, x + w - 60, y + h - 24, 52, 18)) {
            this.minecraft.setScreen(parent);
            return true;
        }

        switch (hoverIdx) {
            case 2 -> gameModeIdx = (gameModeIdx + 1) % GAME_MODES.length;
            case 3 -> difficultyIdx = (difficultyIdx + 1) % DIFFICULTIES.length;
            case 4 -> worldTypeIdx = (worldTypeIdx + 1) % WORLD_TYPES.length;
            case 5 -> structures = !structures;
            case 6 -> cheats = !cheats;
            default -> { }
        }
        return true;
    }

    @Override
    public void onClose() {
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
