package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry;
import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.RunManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 结算画面（参考明日方舟危机合约）。
 *
 * 左：阵营徽章 / 危机等级 / 剩余生命 / 已处理合约网格
 * 右：参战玩家面板
 */
public final class ResultScreen extends Screen {

    private static final org.slf4j.Logger LOG = com.dsh.cc.ContingencyContract.LOG;

    private final List<Contract> chosen = new ArrayList<>();
    private int totalScore = 0;
    private int survivors = 1;
    private int totalMembers = 1;
    private int stage = 1;

    /** 入场动画进度 0..1 */
    private float reveal = 0f;

    public ResultScreen(List<Contract> chosen) {
        super(Component.literal("\u884c\u52a8\u7ed3\u7b97"));
        this.chosen.addAll(chosen);
        for (Contract c : chosen) totalScore += c.score();

        this.minecraft = Minecraft.getInstance();
        this.reveal = 0f;
    }

    public ResultScreen withMembers(int survivors, int total) {
        this.survivors = Math.max(0, survivors);
        this.totalMembers = Math.max(1, total);
        return this;
    }

    public ResultScreen withStage(int stage) {
        this.stage = Math.max(1, stage);
        return this;
    }

    // ======================= 生命周期 =======================

    @Override
    protected void init() {
        this.minecraft = Minecraft.getInstance();
    }

    public boolean shouldRunNarration() {
        return false;
    }

    protected void handleDelayedNarration() {
    }

    public void rebuildWidgets() {
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    // ======================= 渲染 =======================

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        reveal = Math.min(1f, reveal + 0.04f);

        var font = mc.font;
        int alpha = (int) (reveal * 255) << 24;
        int W = this.width, H = this.height;

        // 背景
        g.fill(0, 0, W, H, 0xF0080605);

        // 中央面板
        int pw = Math.min(640, W - 40);
        int ph = Math.min(400, H - 40);
        int px = (W - pw) / 2;
        int py = (H - ph) / 2;

        g.fill(px, py, px + pw, py + ph, 0xF0161311);
        outline(g, px, py, pw, ph, 0xFF3A2C24);
        g.fill(px, py, px + pw, py + 1, 0xFFE8B04B);

        int leftW = pw / 2;

        renderLeft(g, font, px, py, leftW, ph);
        renderRight(g, font, px + leftW, py, pw - leftW, ph);

        // 底部按钮
        int bw = 120, bh = 22;
        int bx = (W - bw) / 2, by = py + ph - bh - 10;
        boolean hover = inRect(mx, my, bx, by, bw, bh);
        g.fill(bx, by, bx + bw, by + bh, hover ? 0xFFE8B04B : 0xFF4A3628);
        outline(g, bx, by, bw, bh, 0xFFE8B04B);
        String t = "\u9000\u51fa";
        g.drawString(font, t, bx + (bw - font.width(t)) / 2, by + 7, 0xFF10100C, false);
    }

    // ---- 左半边 ----

    private void renderLeft(GuiGraphics g, net.minecraft.client.gui.Font font,
                            int px, int py, int w, int h) {
        int cx = px + w / 2;

        // 徽章：菱形 + 翅膀
        int by = py + 26;
        g.blit(GuiTheme.DIAMOND_RED, cx - 8, by, 0, 0, 16, 16, 16, 16);
        g.fill(cx - 30, by + 7, cx - 10, by + 9, 0xFFE8B04B);
        g.fill(cx + 10, by + 7, cx + 30, by + 9, 0xFFE8B04B);

        int ty = by + 22;
        String name = "\u5a01\u80c1\u5408\u7ea6";
        g.drawString(font, name, cx - font.width(name) / 2, ty, 0xFFE8B04B, false);

        // 危机等级
        int ly = ty + 22;
        String stageTxt = "\u5371 \u673a \u7b49 \u7ea7";
        g.drawString(font, stageTxt, cx - font.width(stageTxt) / 2, ly, GuiTheme.C_TEXT_MUTED, false);

        String lv = String.valueOf(stage);
        int lvW = font.width(lv) * 2;
        g.drawString(font, lv, cx - lvW / 2, ly + 12, 0xFFE8B04B, true);

        // 剩余生命
        int sy = ly + 40;
        String sTxt = "\u5269\u4f59 \u751f \u547d";
        g.drawString(font, sTxt, cx - font.width(sTxt) / 2, sy, GuiTheme.C_TEXT_MUTED, false);

        int hpX = cx - (survivors * 10) / 2;
        for (int i = 0; i < survivors; i++) {
            g.fill(hpX + i * 10, sy + 14, hpX + i * 10 + 6, sy + 22, 0xFFE0574A);
        }
        if (survivors == 0) {
            String dead = "\u5168 \u706d";
            g.drawString(font, dead, cx - font.width(dead) / 2, sy + 13, 0xFF6D6055, false);
        }

        // 已处理合约网格
        int gy = sy + 34;
        String gTxt = "\u5df2 \u5904\u7406 \u5408 \u7ea6";
        g.drawString(font, gTxt, px + 16, gy, GuiTheme.C_TEXT_MUTED, false);

        int cell = 20, gap = 4, cols = Math.max(1, (w - 40) / (cell + gap));
        int gridY = gy + 14;
        for (int i = 0; i < chosen.size(); i++) {
            int r = i / cols, c = i % cols;
            int x = px + 16 + c * (cell + gap);
            int y = gridY + r * (cell + gap);
            if (y + cell > py + h - 40) break;

            Contract ct = chosen.get(i);
            boolean red = ct.score() >= 30;
            g.fill(x, y, x + cell, y + cell, red ? 0xFF3A1512 : 0xFF1E2A33);
            outline(g, x, y, cell, cell, red ? 0xFFE0574A : 0xFF3D9FE0);

            String n = ct.name().length() > 3 ? ct.name().substring(0, 3) : ct.name();
            g.drawString(font, n, x + (cell - font.width(n)) / 2, y + 6, 0xFFE8DCC8, false);
        }
    }

    // ---- 右半边 ----

    private void renderRight(GuiGraphics g, net.minecraft.client.gui.Font font,
                             int px, int py, int w, int h) {
        int cardW = 56, cardH = 64, gap = 4;
        int cols = Math.max(1, (w - 20) / (cardW + gap));

        for (int i = 0; i < totalMembers; i++) {
            int r = i / cols, c = i % cols;
            int x = px + 10 + c * (cardW + gap);
            int y = py + 10 + r * (cardH + gap);
            if (y + cardH > py + h - 40) break;

            boolean alive = i < survivors;
            g.fill(x, y, x + cardW, y + cardH, alive ? 0xFF1E2A33 : 0xFF2A1A18);
            outline(g, x, y, cardW, cardH, alive ? 0xFF3D9FE0 : 0xFF6D3A32);

            // 头像占位
            g.fill(x + 4, y + 4, x + cardW - 4, y + 34, alive ? 0xFF2A3A45 : 0xFF3A2020);

            String nm = "\u5e72\u5458 " + (i + 1);
            g.drawString(font, nm, x + 4, y + 38, alive ? 0xFFE8DCC8 : 0xFF6D6055, false);

            String st = alive ? "\u751f\u5b58" : "\u9635\u4ea1";
            g.drawString(font, st, x + 4, y + 50, alive ? 0xFF5FBF8F : 0xFFE0574A, false);
        }
    }

    // ======================= 输入 =======================

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (this.minecraft == null) return false;

        int W = this.width, H = this.height;
        int pw = Math.min(640, W - 40);
        int ph = Math.min(400, H - 40);
        int px = (W - pw) / 2;
        int py = (H - ph) / 2;

        int bw = 120, bh = 22;
        int bx = (W - bw) / 2, by = py + ph - bh - 10;

        if (inRect(mx, my, bx, by, bw, bh)) {
            close();
            return true;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 256 || key == 257) {   // ESC / Enter
            close();
            return true;
        }
        return true;
    }

    private void close() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) mc.setScreen(null);
        } catch (Throwable ignored) {
        }
    }

    // ======================= 工具 =======================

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
