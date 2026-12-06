package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 「开始行动」后的提示界面：提示玩家回主菜单创建世界。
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

        int w = Math.min(300, this.width - 20);
        int h = 150;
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
        String info = "已选 " + count + " 条 · 风险分 " + score
                + " · 建议 " + GuiTheme.suggestedPlayers(score) + " 人";
        g.drawString(font, info, x + (w - font.width(info)) / 2, y + 26, GuiTheme.C_TEXT_MUTED, false);

        hover = -1;

        // 开始行动按钮
        int bw = w - 40;
        int bx = x + 20;
        int by = y + 48;
        boolean h1 = inRect(mouseX, mouseY, bx, by, bw, 24);
        if (h1) hover = 0;
        g.fill(bx, by, bx + bw, by + 24, h1 ? 0xFFE85C00 : 0xFF8A5320);
        outline(g, bx, by, bw, 24, h1 ? 0xFFFF9D4D : 0xFF6B4318);
        String t1 = "开始行动";
        g.drawString(font, t1, bx + (bw - font.width(t1)) / 2, by + 8, 0xFF1A0F04, false);

        // 小字说明
        String tip1 = "点击后返回主界面";
        String tip2 = "再次点击「创建新世界」即可开始";
        g.drawString(font, tip1, x + (w - font.width(tip1)) / 2, by + 30, GuiTheme.C_TEXT_DIM, false);
        g.drawString(font, tip2, x + (w - font.width(tip2)) / 2, by + 42, GuiTheme.C_TEXT_DIM, false);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.minecraft == null) return false;

        int w = Math.min(300, this.width - 20);
        int h = 150;
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;
        int bx = x + 20;
        int by = y + 48;

        if (inRect(mx, my, bx, by, w - 40, 24)) {
            // 标记：已选过合约，下次点「创建新世界」不再拦截
            try {
                Class<?> hook = Class.forName("com.dsh.cc.client.CreateWorldHook");
                hook.getMethod("markInvoked").invoke(null);
            } catch (Throwable ignored) {
            }
            // 回主菜单
            this.minecraft.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
        }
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
