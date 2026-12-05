package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 地图选择界面（主菜单可用）。
 * 显示常用种子/地图类型供选择，选定后记录世界名和种子。
 */
public class MapPreviewScreen extends Screen {

    private final Screen parent;

    /** 预设地图 */
    private static final String[][] PRESETS = {
            {"普通世界", ""},
            {"超平坦", "0"},
            {"放大化", "amplified"},
            {"经典种子 2024", "2024"},
            {"孤岛", "1"},
    };

    /** 已选“下界/末地”等，暂时只记录选择 */
    private final List<String> selected = new ArrayList<>();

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

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        var font = mc.font;

        int w = Math.min(360, this.width - 20);
        int h = Math.min(260, this.height - 20);
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        g.fill(0, 0, this.width, this.height, 0xFF15100C);
        g.fill(x, y, x + w, y + h, GuiTheme.C_PANEL);
        outline(g, x, y, w, h, GuiTheme.C_PANEL_EDGE);

        g.fill(x, y, x + w, y + 18, 0xFF241A15);
        g.drawString(font, "地 图 选 择", x + 8, y + 5, GuiTheme.C_TEXT, false);

        int ly = y + 26;
        for (String[] p : PRESETS) {
            boolean hover = inRect(mouseX, mouseY, x + 10, ly, w - 20, 18);
            g.fill(x + 10, ly, x + w - 10, ly + 18, hover ? 0xFF3A2C24 : 0xFF2A2119);
            outline(g, x + 10, ly, w - 20, 18, GuiTheme.C_PANEL_EDGE);
            g.drawString(font, p[0], x + 16, ly + 5,
                    hover ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);
            if (!p[1].isEmpty()) {
                g.drawString(font, "§8种子: " + p[1], x + 120, ly + 5, GuiTheme.C_TEXT_DIM, false);
            }
            ly += 22;
        }

        g.drawString(font, "地图类型需要在创建世界界面设置", x + 10, y + h - 34,
                GuiTheme.C_TEXT_DIM, false);

        // 返回
        boolean hBack = inRect(mouseX, mouseY, x + w / 2 - 40, y + h - 26, 80, 18);
        g.fill(x + w / 2 - 40, y + h - 26, x + w / 2 + 40, y + h - 8,
                hBack ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, x + w / 2 - 40, y + h - 26, 80, 18, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "返回", x + w / 2 - 12, y + h - 21,
                hBack ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.minecraft == null) return false;
        this.minecraft.setScreen(parent);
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
