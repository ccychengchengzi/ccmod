package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 「开始行动」后的选择界面。
 */
public class ActionChoiceScreen extends Screen {

    private int hover = -1;

    public ActionChoiceScreen() {
        super(Component.literal("开始行动"));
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

        int w = Math.min(280, this.width - 20);
        int h = 130;
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        g.fill(0, 0, this.width, this.height, 0xFF15100C);
        g.fill(x, y, x + w, y + h, GuiTheme.C_PANEL);
        outline(g, x, y, w, h, GuiTheme.C_PANEL_EDGE);

        g.fill(x, y, x + w, y + 18, 0xFF241A15);
        g.drawString(font, "开 始 行 动", x + 8, y + 5, GuiTheme.C_TEXT, false);

        // 风险分摘要
        int score = 0;
        int count = 0;
        try {
            var ids = com.dsh.cc.PendingContracts.get();
            count = ids.size();
            for (String id : ids) {
                var c = com.dsh.cc.ContractRegistry.byId(id);
                if (c != null) score += c.score();
            }
        } catch (Throwable ignored) {
        }
        String info = "已选 " + count + " 条 · 风险分 " + score;
        g.drawString(font, info, x + (w - font.width(info)) / 2, y + 26, GuiTheme.C_TEXT_MUTED, false);

        hover = -1;

        // 创建新世界
        int bw = w - 40;
        int bx = x + 20;
        int by = y + 48;
        boolean h1 = inRect(mouseX, mouseY, bx, by, bw, 22);
        if (h1) hover = 0;
        g.fill(bx, by, bx + bw, by + 22, h1 ? 0xFFE85C00 : 0xFF8A5320);
        outline(g, bx, by, bw, 22, h1 ? 0xFFFF9D4D : 0xFF6B4318);
        String t1 = "创建新世界";
        g.drawString(font, t1, bx + (bw - font.width(t1)) / 2, by + 7, 0xFF1A0F04, false);

        // 返回
        int by2 = by + 30;
        boolean h2 = inRect(mouseX, mouseY, bx, by2, bw, 22);
        if (h2) hover = 1;
        g.fill(bx, by2, bx + bw, by2 + 22, h2 ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, bx, by2, bw, 22, GuiTheme.C_PANEL_EDGE);
        String t2 = "返回";
        g.drawString(font, t2, bx + (bw - font.width(t2)) / 2, by2 + 7,
                h2 ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.minecraft == null) return false;

        if (hover == 0) {
            // 创建新世界 → 打开原版界面
            WorldLauncher.openVanillaCreateWorld(this.minecraft);
            return true;
        }
        if (hover == 1) {
            this.minecraft.setScreen(null);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) this.minecraft.setScreen(null);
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
