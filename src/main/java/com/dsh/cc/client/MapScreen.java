package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 地图预览页（第一批：占位版）。
 * 显示种子 / 出生点 / 说明；真实生物群系渲染在第二批接入。
 */
public class MapScreen extends Screen {

    private final Screen parent;
    private int pageX, pageY, pageW, pageH;

    public MapScreen(Screen parent) {
        super(Component.literal("地图预览"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (this.minecraft == null) {
            this.minecraft = Minecraft.getInstance();
        }
        super.init();
        pageX = GuiTheme.MARGIN;
        pageY = GuiTheme.MARGIN;
        pageW = this.width - GuiTheme.MARGIN * 2;
        pageH = this.height - GuiTheme.MARGIN * 2;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        var mc = Minecraft.getInstance();
        var font = mc.font;

        g.fill(0, 0, this.width, this.height, 0x99000000);
        g.fill(pageX, pageY, pageX + pageW, pageY + pageH, GuiTheme.C_PANEL);
        ContractScreen.outline(g, pageX, pageY, pageW, pageH, GuiTheme.C_PANEL_EDGE);

        g.fill(pageX, pageY, pageX + pageW, pageY + GuiTheme.TITLE_H, 0xFF241A15);
        g.drawString(font, "地 图 预 览", pageX + 8, pageY + 7, GuiTheme.C_TEXT, false);

        int bx = pageX + pageW - 50;
        boolean backHover = ContractScreen.inRect(mouseX, mouseY, bx, pageY + 3, 42, 16);
        g.fill(bx, pageY + 3, bx + 42, pageY + 19, backHover ? 0xFF5A2A22 : 0xFF2A2119);
        ContractScreen.outline(g, bx, pageY + 3, 42, 16, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "返回", bx + 12, pageY + 7, backHover ? 0xFFFF9C8F : GuiTheme.C_TEXT_MUTED, false);

        int cy = pageY + GuiTheme.TITLE_H + 12;

        if (mc.level != null) {
            g.drawString(font, "种子：服务端同步中（下一版本接入）", pageX + 10, cy, GuiTheme.C_TEXT, false);
            cy += 14;
        }
        if (mc.player != null) {
            var p = mc.player;
            g.drawString(font, String.format("出生点附近坐标：%d, %d, %d",
                    p.blockPosition().getX(), p.blockPosition().getY(), p.blockPosition().getZ()),
                    pageX + 10, cy, GuiTheme.C_TEXT_MUTED, false);
            cy += 14;
            g.drawString(font, "当前维度：" + p.level().dimension().location(),
                    pageX + 10, cy, GuiTheme.C_TEXT_MUTED, false);
            cy += 20;
        }

        // 占位提示框
        int boxX = pageX + 10;
        int boxW = pageW - 20;
        int boxH = 90;
        g.fill(boxX, cy, boxX + boxW, cy + boxH, 0xFF0B0806);
        ContractScreen.outline(g, boxX, cy, boxW, boxH, GuiTheme.C_PANEL_EDGE);

        String[] lines = {
                "生物群系预览将在下一版本接入：",
                "· 服务端按 4 格间隔采样 17×17 区块",
                "· 生成 68×68 的颜色数组并同步到客户端",
                "· 客户端放大 8 倍渲染成地形图",
                "",
                "当前版本占位显示，不影响合约功能。"
        };
        int ly = cy + 10;
        for (String s : lines) {
            g.drawString(font, s, boxX + 8, ly, s.startsWith("生物群系") ? GuiTheme.C_GOLD : GuiTheme.C_TEXT_MUTED, false);
            ly += 12;
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int bx = pageX + pageW - 50;
        if (ContractScreen.inRect(mx, my, bx, pageY + 3, 42, 16)) {
            Minecraft.getInstance().setScreen(parent);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

        protected void rebuildWidgets() {
        // 不需要原版控件，跳过
    }

        public boolean shouldRunNarration() {
        return false;
    }
    /** 旁白系统会访问私有的 minecraft 字段，这里直接禁用，避免 NPE */
        public void handleDelayedNarration() {
        // no-op
    }
    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
