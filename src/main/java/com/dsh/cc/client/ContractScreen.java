package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry;
import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.RunManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 合约选择界面。
 * 布局：左侧行动地点面板 + 右侧 3 行卡片（1分/2分/3分）+ 底部已选与总计。
 * 每行横向 8 张，超出部分靠横向滚动（拖动或滚轮）。
 */
public class ContractScreen extends Screen {

    /** 一行 = 一个分值档 */
    private static final class Row {
        final int score;
        final List<Contract> items = new ArrayList<>();
        float scroll = 0f;        // 横向滚动偏移（像素，负数向左）
        int contentWidth = 0;     // 这一行总宽，用于限制滚动
        Row(int score) { this.score = score; }
    }

    private final List<Row> rows = new ArrayList<>();
    private int pageX, pageY, pageW, pageH;
    private int cardAreaX, cardAreaY, cardAreaW, cardAreaH;
    private int leftX, leftY, leftW, leftH;
    private int bottomY;

    private boolean dragging = false;
    private float dragStartX = 0f;
    private float dragStartScroll = 0f;
    private int dragRow = -1;

    private boolean mouseReleasedOnce = false;

    private int hoveredRow = -1;
    private int hoveredIndex = -1;

    public ContractScreen() {
        super(Component.literal("危机合约"));
    }

    // ======================= 布局 =======================

    @Override
    protected void init() {
        // 兜底：某些情况下 Screen.minecraft 未被外部赋值，这里手动补上
        if (this.minecraft == null) {
            this.minecraft = Minecraft.getInstance();
        }
        super.init();

        // super.init() 之后 MC 可能又抓取了鼠标，这里强制释放
        Minecraft mc2 = Minecraft.getInstance();
        try {
            var mh = mc2.mouseHandler;
            for (var m : mh.getClass().getDeclaredMethods()) {
                if (m.getName().equals("releaseMouse") && m.getParameterCount() == 0) {
                    m.setAccessible(true);
                    m.invoke(mh);
                    break;
                }
            }
        } catch (Throwable ignored) {
        }

        rows.clear();
        Map<Integer, Row> byScore = new LinkedHashMap<>();
        for (int s = 1; s <= 3; s++) {
            Row r = new Row(s);
            byScore.put(s, r);
            rows.add(r);
        }
        for (Contract c : ContractRegistry.all()) {
            int s = Math.max(1, Math.min(3, c.score()));
            byScore.get(s).items.add(c);
        }

        pageX = GuiTheme.MARGIN;
        pageY = GuiTheme.MARGIN;
        pageW = this.width - GuiTheme.MARGIN * 2;
        pageH = this.height - GuiTheme.MARGIN * 2;

        leftX = pageX;
        leftY = pageY + GuiTheme.TITLE_H;
        leftW = GuiTheme.LEFT_W;
        leftH = pageH - GuiTheme.TITLE_H;

        cardAreaX = pageX + leftW + 6;
        cardAreaY = pageY + GuiTheme.TITLE_H + 4;
        cardAreaW = pageX + pageW - cardAreaX - 4;
        bottomY = pageY + pageH - GuiTheme.BOTTOM_H;
        cardAreaH = bottomY - cardAreaY - 4;

        // 计算每行内容宽度
        int perCard = GuiTheme.CARD_W + GuiTheme.GAP;
        for (Row r : rows) {
            r.contentWidth = r.items.size() * perCard;
            r.scroll = clampScroll(r, r.scroll);
        }
    }

    private float clampScroll(Row r, float v) {
        float visible = cardAreaW - GuiTheme.LABEL_W - 4;
        float maxScroll = Math.min(0f, visible - r.contentWidth);
        return Math.max(maxScroll, Math.min(0f, v));
    }

    // ======================= 渲染 =======================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // 每帧强制切到 GUI 光标模式（= 系统桌面光标，释放鼠标）
        MouseGrabHelper.ensureGuiCursor(mc);
        var run = RunManager.get(mc.player);
        var font = mc.font;

        // 整屏压暗
        g.fill(0, 0, this.width, this.height, 0x99000000);

        // 面板底
        g.fill(pageX, pageY, pageX + pageW, pageY + pageH, GuiTheme.C_PANEL);
        outline(g, pageX, pageY, pageW, pageH, GuiTheme.C_PANEL_EDGE);

        // 标题栏
        g.fill(pageX, pageY, pageX + pageW, pageY + GuiTheme.TITLE_H, 0xFF241A15);
        g.drawString(font, "危 机 合 约", pageX + 8, pageY + 7, GuiTheme.C_TEXT, false);

        int tier = GuiTheme.scoreTier(run.score());
        String mid = "已选 " + run.ids.size() + " 条 · 风险分 " + run.score();
        g.drawString(font, mid, pageX + 110, pageY + 7, GuiTheme.C_TEXT_MUTED, false);
        g.drawString(font, String.valueOf(run.score()),
                pageX + pageW - 44, pageY + 7, GuiTheme.tierColor(tier), true);

        // 左侧面板
        renderLeftPanel(g, mouseX, mouseY, font, run);

        // 卡片区
        hoveredRow = -1;
        hoveredIndex = -1;
        renderRows(g, mouseX, mouseY, font, run);

        // 底部
        renderBottom(g, mouseX, mouseY, font, run);

        g.drawString(font, "左键选 / 右键撤 · 滚轮翻行 · Esc 关闭",
                pageX + 6, pageY + pageH - 10, GuiTheme.C_TEXT_DIM, false);
    }

    private void renderLeftPanel(GuiGraphics g, int mx, int my,
                                 net.minecraft.client.gui.Font font, RunManager.Run run) {
        g.fill(leftX, leftY, leftX + leftW, leftY + leftH, 0xFF231B16);
        outline(g, leftX, leftY, leftW, leftH, GuiTheme.C_PANEL_EDGE);

        int cy = leftY + 8;
        g.drawString(font, "行动地点", leftX + 34, cy, GuiTheme.C_TEXT_MUTED, false);
        cy += 14;

        // 历史最高徽章
        int tier = GuiTheme.scoreTier(run.score());
        g.blit(GuiTheme.tierDiamond(tier), leftX + 48, cy, 0, 0, 16, 16, 16, 16);
        String sc = String.valueOf(run.score());
        g.drawString(font, sc, leftX + 50 + (16 - font.width(sc)) / 2, cy + 4, 0xFF04121C, false);
        cy += 20;
        g.drawString(font, "历史最高", leftX + 40, cy, GuiTheme.C_TEXT_DIM, false);
        cy += 18;

        int btnX = leftX + 8;
        int btnW = leftW - 16;
        boolean hEnemy = inRect(mx, my, btnX, cy, btnW, 18);
        g.fill(btnX, cy, btnX + btnW, cy + 18, hEnemy ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, btnX, cy, btnW, 18, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "◈ 敌方情报", btnX + 6, cy + 5, hEnemy ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);
        cy += 22;

        boolean hMap = inRect(mx, my, btnX, cy, btnW, 18);
        g.fill(btnX, cy, btnX + btnW, cy + 18, hMap ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, btnX, cy, btnW, 18, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "▣ 地图预览", btnX + 6, cy + 5, hMap ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);

        // 底部清空按钮
        int cby = leftY + leftH - 26;
        boolean hClear = inRect(mx, my, btnX, cby, btnW, 18);
        g.fill(btnX, cby, btnX + btnW, cby + 18, hClear ? 0xFF4A1F18 : 0xFF2A2119);
        outline(g, btnX, cby, btnW, 18, hClear ? 0xFF8A3B32 : GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "清空合约", btnX + 26, cby + 5, hClear ? 0xFFFF9C8F : GuiTheme.C_TEXT_MUTED, false);
    }

    private void renderRows(GuiGraphics g, int mx, int my,
                            net.minecraft.client.gui.Font font, RunManager.Run run) {
        int y = cardAreaY;
        int perCard = GuiTheme.CARD_W + GuiTheme.GAP;

        for (int ri = 0; ri < rows.size(); ri++) {
            Row row = rows.get(ri);

            // 行标签（菱形 + 分值）
            g.blit(GuiTheme.tierDiamond(ri), cardAreaX, y + 16, 0, 0, 16, 16, 16, 16);
            String lab = String.valueOf(row.score);
            g.drawString(font, lab, cardAreaX + 2 + (16 - font.width(lab)) / 2, y + 20, 0xFF04121C, false);
            g.drawString(font, "分", cardAreaX + 19, y + 21, GuiTheme.C_TEXT_DIM, false);

            for (int i = 0; i < row.items.size(); i++) {
                Contract c = row.items.get(i);
                int x = cardAreaX + GuiTheme.LABEL_W + (int) row.scroll + i * perCard;

                if (x + GuiTheme.CARD_W < cardAreaX + GuiTheme.LABEL_W) continue;
                if (x > cardAreaX + cardAreaW) continue;

                boolean selected = run.ids.contains(c.id());
                boolean locked = !selected && isGroupLocked(run, c);
                boolean hover = !locked && inRect(mx, my, x, y, GuiTheme.CARD_W, GuiTheme.CARD_H);
                if (hover) { hoveredRow = ri; hoveredIndex = i; }

                var texture = selected ? GuiTheme.CARD_SELECTED
                        : locked ? GuiTheme.CARD_LOCKED
                        : GuiTheme.CARD_NORMAL;

                var pose = g.pose();
                if (hover) {
                    pose.pushPose();
                    pose.translate(x + GuiTheme.CARD_W / 2f, y + GuiTheme.CARD_H / 2f, 0);
                    pose.scale(1.06f, 1.06f, 1f);
                    pose.translate(-(x + GuiTheme.CARD_W / 2f), -(y + GuiTheme.CARD_H / 2f), 0);
                }
                g.blit(texture, x, y, 0, 0, GuiTheme.CARD_W, GuiTheme.CARD_H, GuiTheme.CARD_W, GuiTheme.CARD_H);
                if (hover) pose.popPose();

                // 名字（最多 4 个汉字 = 8 个半角宽度）
                String name = c.name();
                if (font.width(name) > GuiTheme.CARD_W - 6) {
                    name = font.plainSubstrByWidth(name, GuiTheme.CARD_W - 8) + "..";
                }
                int color = selected ? 0xFFFFD39A
                        : locked ? GuiTheme.C_TEXT_DIM
                        : GuiTheme.C_TEXT;
                int nx = x + (GuiTheme.CARD_W - font.width(name)) / 2;
                g.drawString(font, name, nx, y + GuiTheme.CARD_H - 13, color, false);
            }

            y += GuiTheme.CARD_H + 6;
        }

        // 悬停提示
        if (hoveredRow >= 0 && hoveredIndex >= 0) {
            Row r = rows.get(hoveredRow);
            if (hoveredIndex < r.items.size()) {
                Contract c = r.items.get(hoveredIndex);
                List<Component> tip = new ArrayList<>();
                tip.add(Component.literal(c.name() + "  +" + c.score() + " 分"));
                tip.add(Component.literal(descOf(c)));
                g.renderTooltip(font, tip, java.util.Optional.empty(), mx, my);
            }
        }
    }

    private void renderBottom(GuiGraphics g, int mx, int my,
                              net.minecraft.client.gui.Font font, RunManager.Run run) {
        int bx = cardAreaX;
        int bw = cardAreaW;
        g.fill(bx, bottomY, bx + bw, bottomY + GuiTheme.BOTTOM_H, 0xFF1A1310);
        outline(g, bx, bottomY, bw, GuiTheme.BOTTOM_H, GuiTheme.C_PANEL_EDGE);

        g.drawString(font, "已选", bx + 6, bottomY + 6, GuiTheme.C_TEXT_MUTED, false);
        int hx = bx + 28;
        int shown = 0;
        for (String id : run.ids) {
            if (shown >= 10) { g.drawString(font, "...", hx, bottomY + 7, GuiTheme.C_TEXT_DIM, false); break; }
            g.blit(GuiTheme.HEX_SMALL, hx, bottomY + 3, 0, 0, 20, 22, 20, 22);
            Contract c = ContractRegistry.byId(id);
            if (c != null) {
                String s = String.valueOf(c.score());
                g.drawString(font, s, hx + 7, bottomY + 9, 0xFFBFE7FF, false);
            }
            hx += 22;
            shown++;
        }
        if (run.ids.isEmpty()) {
            g.drawString(font, "尚未选择", hx, bottomY + 7, GuiTheme.C_TEXT_DIM, false);
        }

        int tier = GuiTheme.scoreTier(run.score());
        String total = "总计";
        int tx = bx + bw - 132;
        g.drawString(font, total, tx, bottomY + 12, GuiTheme.C_TEXT_MUTED, false);
        g.drawString(font, String.valueOf(run.score()), tx + 26, bottomY + 8,
                GuiTheme.tierColor(tier), true);

        // 开始行动（阶段 1：暂时只是提示）
        int gx = bx + bw - 78;
        boolean hGo = inRect(mx, my, gx, bottomY + 12, 72, 18);
        g.fill(gx, bottomY + 12, gx + 72, bottomY + 30, hGo ? 0xFFE85C00 : 0xFF8A5320);
        outline(g, gx, bottomY + 12, 72, 18, hGo ? 0xFFFF9D4D : 0xFF6B4318);
        g.drawString(font, "开始行动", gx + 12, bottomY + 17, 0xFF1A0F04, false);
    }

    // ======================= 交互 =======================

    private boolean isGroupLocked(RunManager.Run run, Contract c) {
        if (c.group() == null) return false;
        for (String id : run.ids) {
            Contract o = ContractRegistry.byId(id);
            if (o != null && c.group().equals(o.group())) return true;
        }
        return false;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        var run = RunManager.get(mc.player);

        // 左侧按钮
        int btnX = leftX + 8;
        int btnW = leftW - 16;
        int cy = leftY + 42;
        if (inRect(mx, my, btnX, cy, btnW, 18)) {
            mc.setScreen(new EnemyIntelScreen(this));
            return true;
        }
        cy += 22;
        if (inRect(mx, my, btnX, cy, btnW, 18)) {
            mc.setScreen(new MapScreen(this));
            return true;
        }
        int cby = leftY + leftH - 26;
        if (inRect(mx, my, btnX, cby, btnW, 18)) {
            RunManager.clear(mc.player);
            init();
            return true;
        }

        // 卡片
        if (hoveredRow >= 0 && hoveredIndex >= 0) {
            Row r = rows.get(hoveredRow);
            if (hoveredIndex < r.items.size()) {
                Contract c = r.items.get(hoveredIndex);
                if (button == 0) {
                    String err = RunManager.select(mc.player, c.id());
                    if (err != null && mc.player != null) {
                        mc.player.displayClientMessage(Component.literal("§c" + err), true);
                    }
                } else if (button == 1) {
                    if (run.ids.contains(c.id())) {
                        var keep = new ArrayList<>(run.ids);
                        RunManager.clear(mc.player);
                        for (String id : keep) {
                            if (!id.equals(c.id())) RunManager.select(mc.player, id);
                        }
                        init();
                    }
                }
                return true;
            }
        }

        // 开始行动
        int gx = cardAreaX + cardAreaW - 78;
        if (inRect(mx, my, gx, bottomY + 12, 72, 18)) {
            run.active = true;
            mc.player.displayClientMessage(
                    Component.literal("§6行动开始！风险分 " + run.score()), true);
            this.onClose();
            return true;
        }

        // 开始拖动
        for (int ri = 0; ri < rows.size(); ri++) {
            int y = cardAreaY + ri * (GuiTheme.CARD_H + 6);
            if (inRect(mx, my, cardAreaX + GuiTheme.LABEL_W, y, cardAreaW - GuiTheme.LABEL_W, GuiTheme.CARD_H)) {
                dragging = true;
                dragRow = ri;
                dragStartX = (float) mx;
                dragStartScroll = rows.get(ri).scroll;
                return true;
            }
        }

        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging && dragRow >= 0 && dragRow < rows.size()) {
            Row r = rows.get(dragRow);
            float delta = (float) mx - dragStartX;
            if (Math.abs(delta) > 3) {
                r.scroll = clampScroll(r, dragStartScroll + delta);
            }
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        dragRow = -1;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        for (int ri = 0; ri < rows.size(); ri++) {
            int y = cardAreaY + ri * (GuiTheme.CARD_H + 6);
            if (inRect(mx, my, cardAreaX, y, cardAreaW, GuiTheme.CARD_H)) {
                Row r = rows.get(ri);
                r.scroll = clampScroll(r, r.scroll + (float) sy * 20f);
                return true;
            }
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    /** 鼠标移动：必须显式转发给父类，否则某些环境下光标会被重置 */
    @Override
    public void mouseMoved(double mx, double my) {
        super.mouseMoved(mx, my);
    }

    @Override
    public void removed() {
        dragging = false;
        dragRow = -1;
        super.removed();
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

    /** 合约说明文字（阶段 1 先用简短描述） */
    static String descOf(Contract c) {
        return switch (c.effect()) {
            case FLESH -> "我方最大生命值减少 " + Math.round((1 - c.value()) * 100) + "%";
            case BLUNT -> "我方造成的伤害减少 " + Math.round((1 - c.value()) * 100) + "%";
            case VULNERABLE -> "我方受到的伤害增加 " + Math.round((c.value() - 1) * 100) + "%";
            case SLOW -> "我方移动速度减少 " + Math.round((1 - c.value()) * 100) + "%";
            case MINE -> "我方挖掘速度减少 " + Math.round((1 - c.value()) * 100) + "%";
            case HEAL -> "我方回血效率减少 " + Math.round((1 - c.value()) * 100) + "%";
            case HUNGER -> "饥饿消耗提升至 " + Math.round(c.value() * 100) + "%";
            case NAKED -> "禁止穿戴护甲";
            case BAN_CONSUME -> "禁止食用金苹果与饮用药水";
            case RAW_ONLY -> "禁止食用熟食";
            case POISON_HIT -> "受伤后获得中毒效果";
            case ENEMY_HP -> "所有敌人生命值提升 " + Math.round((c.value() - 1) * 100) + "%";
            case ENEMY_ARMOR -> "所有敌人防御力 +" + (int) c.value();
            case ENEMY_ATK -> "所有敌人攻击力提升 " + Math.round((c.value() - 1) * 100) + "%";
            case ENEMY_SPD -> "所有敌人移动速度提升 " + Math.round((c.value() - 1) * 100) + "%";
            case SWARM -> "敌人刷新数量提升 " + Math.round((c.value() - 1) * 100) + "%";
            case ELITE -> "约 " + Math.round(c.value() * 100) + "% 敌人成为精英";
            case NIGHT -> "世界时间永久锁定为夜晚";
            case FOG -> "视野距离压缩至 " + (int) c.value() + " 格";
            case ORE -> "矿物掉落数量减半";
            case NO_ENCHANT -> "禁止使用附魔台与铁砧";
            case DRAGON_HP -> "末影龙生命值提升 " + Math.round((c.value() - 1) * 100) + "%";
            case HARDCORE -> "一命通关，死亡即行动失败";
            default -> "";
        };
    }
}
