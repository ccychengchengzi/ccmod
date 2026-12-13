package com.dsh.cc.client;

import com.dsh.cc.AdaptEvents;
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
 *
 * 布局：
 *   左侧：行动地点面板
 *   右侧：3 行卡片（1 分 / 2 分 / 3 分），多档系列（血肉/疲劳/充血）纵向对齐成列
 *   底部：已选图标 + 总计 + 开始行动
 *
 * 三行共用同一个横向滚动位置，拖动任意一行三行一起动。
 */
public class ContractScreen extends Screen {

    /** 一列 = 一个「槽位」，可能是某个多档系列的某一档，也可能是单档词条 */
    private static final class Slot {
        final String group;          // 多档系列的 group（单档为 null）
        final Contract[] byScore = new Contract[4];  // 0=支援, 1..3 = 10/20/30
        Slot(String group) { this.group = group; }
    }

    private static final class Row {
        final int score;
        final int tier;
        final List<Contract> fallback = new ArrayList<>();
        Row(int score) {
            this.score = score;
            this.tier = (score <= 0) ? 0 : Math.max(1, Math.min(3, score / 10));
        }
    }

    /** 对齐系列（顺序即列顺序） */
    private static final String[] ALIGN_GROUPS = {
            "flesh", "fatigue", "regen", "hunger", "wear", "adapt", "suppress", "naked",
            "vuln", "earmor", "ehp", "swarm", "elite", "tough",
            "nighttime", "sight", "immortal"};

    private final List<Slot> slots = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();

    /** 进阶词条（0 分，显示在 2 分行末尾） */
    private final List<Contract> advContracts = new ArrayList<>();
    private final List<String> extGroups = new ArrayList<>();
    private final java.util.Map<String, Contract> extByGroup = new java.util.LinkedHashMap<>();

    private float scrollX = 0f;      // 三行共用的横向滚动
    private int contentWidth = 0;

    private int pageX, pageY, pageW, pageH;
    private int cardAreaX, cardAreaY, cardAreaW, cardAreaH;
    private int leftX, leftY, leftW, leftH;
    private int bottomY;

    private boolean dragging = false;
    private float dragStartX = 0f;
    private float dragStartScroll = 0f;

    private int hoveredRow = -1;
    private int hoveredCol = -1;

    /** 左侧按钮的绘制坐标缓存（render 时写入，mouseClicked 复用） */
    private int leftBtnX, leftBtnY, leftBtnW = 0, leftBtnH = 14;

    /** 临时提示（规则拦截时显示 2 秒） */
    private String hintMsg = null;
    private long hintUntil = 0L;

    public ContractScreen() {
        super(Component.literal("危机合约"));
    }

    // ======================= 布局 =======================

    @Override
    protected void init() {
        if (this.minecraft == null) {
            this.minecraft = Minecraft.getInstance();
        }
        super.init();

        releaseMouseSafely();

        // ---- 构建列与行 ----
        advContracts.clear();
        extGroups.clear();
        extByGroup.clear();
        slots.clear();
        rows.clear();
        for (int s = 1; s <= 3; s++) rows.add(new Row(s * 10));
        rows.add(new Row(0));   // 支援行

        // 1) 先放对齐系列：每个 group 一列
        Map<String, Slot> groupSlots = new LinkedHashMap<>();
        for (String g : ALIGN_GROUPS) {
            Slot s = new Slot(g);
            groupSlots.put(g, s);
            slots.add(s);
        }
        for (Contract c : ContractRegistry.all()) {
            if (isExt(c.effect())) continue;          // 扩展词条不单独占列
            String g = c.group();
            if (g != null && !groupSlots.containsKey(g)) {
                Slot s = new Slot(g);
                groupSlots.put(g, s);
                slots.add(s);
            }
        }

        // 2) 填充：有 group 的进对应列（支援进 score=0 行）
        for (Contract c : ContractRegistry.all()) {
            String g = c.group();
            int sc = (c.score() < 0) ? 0 : Math.max(1, Math.min(3, c.score() / 10));
            boolean isSup = c.isSupport() || c.score() < 0;

            if (isExt(c.effect())) {
                advContracts.add(c);
                // 同一 group 的不同档位各占一列（用序号区分，避免 0 分档互相覆盖）
                String eg = c.group();
                if (eg == null) eg = c.id();
                int sameCount = 0;
                for (String exist : extGroups) if (exist.startsWith(eg + "@")) sameCount++;
                String key = eg + "@" + sameCount;
                extGroups.add(key);
                extByGroup.put(key, c);
                continue;
            }

            if (g != null && groupSlots.containsKey(g)) {
                if (isSup) {
                    groupSlots.get(g).byScore[0] = c;
                } else {
                    groupSlots.get(g).byScore[sc] = c;
                }
            } else {
                if (isSup) {
                    rows.get(3).fallback.add(c);
                } else {
                    rows.get(sc - 1).fallback.add(c);
                }
            }
        }

        // 3) 剩余单档词条平均分到三行


        // ---- 几何 ----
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

        // 内容宽度 = max(对齐列数 + 每行剩余数)
        int perCard = GuiTheme.CARD_W + GuiTheme.GAP;
        int maxCols = slots.size();
        for (Row r : rows) {
            maxCols = Math.max(maxCols, slots.size() + r.fallback.size());
        }
        // 2 分行末尾：1 列 ||| + 徽章，再 + 进阶词条
        if (!advContracts.isEmpty()) {
            maxCols = Math.max(maxCols, slots.size() + 1 + extGroups.size());
        }
        contentWidth = maxCols * perCard;
        scrollX = clampScroll(scrollX);
    }

    private void releaseMouseSafely() {
        try {
            MouseGrabHelper.ensureGuiCursor(Minecraft.getInstance());
        } catch (Throwable ignored) {
        }
    }

    private float clampScroll(float v) {
        float visible = cardAreaW - GuiTheme.LABEL_W - 4;
        float maxScroll = Math.min(0f, visible - contentWidth);
        return Math.max(maxScroll, Math.min(0f, v));
    }

    // ======================= 渲染 =======================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // 顺便刷新渲染距离
        RenderDistanceCtl.tick();

        var run = ClientRunState.view();
        var font = mc.font;

        g.fill(0, 0, this.width, this.height, 0x99000000);

        g.fill(pageX, pageY, pageX + pageW, pageY + pageH, GuiTheme.C_PANEL);
        outline(g, pageX, pageY, pageW, pageH, GuiTheme.C_PANEL_EDGE);

        g.fill(pageX, pageY, pageX + pageW, pageY + GuiTheme.TITLE_H, 0xFF241A15);
        g.drawString(font, "危 机 合 约", pageX + 8, pageY + 7, GuiTheme.C_TEXT, false);

        int tier = GuiTheme.scoreTier(run.score());
        String mid = "已选 " + run.ids.size() + " 条 · 风险分 " + run.score();
        g.drawString(font, mid, pageX + 110, pageY + 7, GuiTheme.C_TEXT_MUTED, false);

        // 建议人数 + 难度
        int need = GuiTheme.suggestedPlayers(run.score());
        String diff = GuiTheme.difficultyLabel(run.score());
        String tip = need + "人 · " + diff;
        int tipColor = run.score() >= 46 ? 0xFFFF6B6B
                : run.score() >= 31 ? 0xFFFFB347
                : run.score() >= 21 ? 0xFFFFD86B
                : GuiTheme.C_TEXT_MUTED;
        g.drawString(font, tip, pageX + pageW - 100, pageY + 7, tipColor, false);

        g.drawString(font, String.valueOf(run.score()),
                pageX + pageW - 24, pageY + 7, GuiTheme.tierColor(tier), true);

        renderLeftPanel(g, mouseX, mouseY, font, run);

        hoveredRow = -1;
        hoveredCol = -1;
        renderRows(g, mouseX, mouseY, font, run);

        renderBottom(g, mouseX, mouseY, font, run);

        g.drawString(font, "左键选 / 右键撤 · 拖动或滚轮横向滚动 · Esc 关闭",
                pageX + 6, pageY + pageH - 10, GuiTheme.C_TEXT_DIM, false);
    }

    private void renderLeftPanel(GuiGraphics g, int mx, int my,
                                 net.minecraft.client.gui.Font font, RunManager.Run run) {
        g.fill(leftX, leftY, leftX + leftW, leftY + leftH, 0xFF231B16);
        outline(g, leftX, leftY, leftW, leftH, GuiTheme.C_PANEL_EDGE);

        int cx = leftX + leftW / 2;
        int cy = leftY + 4;

        // 标题
        String t = "行动地点";
        g.drawString(font, t, cx - font.width(t) / 2, cy, GuiTheme.C_TEXT_MUTED, false);
        cy += 12;

        // 风险分徽章
        int tier = GuiTheme.scoreTier(run.score());
        g.blit(GuiTheme.tierDiamond(tier), cx - 8, cy, 0, 0, 16, 16, 16, 16);
        String sc = String.valueOf(run.score());
        g.drawString(font, sc, cx - font.width(sc) / 2, cy + 4, 0xFF04121C, false);
        cy += 20;

        // 建议人数 + 难度
        int need = GuiTheme.suggestedPlayers(run.score());
        String needStr = need + " 人 · " + GuiTheme.difficultyLabel(run.score());
        int needColor = run.score() >= 46 ? 0xFFFF6B6B
                : run.score() >= 31 ? 0xFFFFB347
                : run.score() >= 21 ? 0xFFFFD86B
                : GuiTheme.C_TEXT_MUTED;
        g.drawString(font, needStr, cx - font.width(needStr) / 2, cy, needColor, false);
        cy += 12;

        // 按钮（14px 高，间距 2）
        int btnX = leftX + 6;
        int btnW = leftW - 12;
        int btnH = 14;

        // 缓存给 mouseClicked 用，保证点击区域与绘制完全一致
        leftBtnX = btnX;
        leftBtnW = btnW;
        leftBtnH = btnH;
        leftBtnY = cy;

        boolean hEnemy = inRect(mx, my, btnX, cy, btnW, btnH);
        g.fill(btnX, cy, btnX + btnW, cy + btnH, hEnemy ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, btnX, cy, btnW, btnH, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "敌方情报", btnX + 4, cy + 3, hEnemy ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);
        cy += btnH + 2;

        boolean hMap = inRect(mx, my, btnX, cy, btnW, btnH);
        g.fill(btnX, cy, btnX + btnW, cy + btnH, hMap ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, btnX, cy, btnW, btnH, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "地图", btnX + 4, cy + 3, hMap ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);

        // 底部清空
        int cby = leftY + leftH - btnH - 4;
        boolean hClear = inRect(mx, my, btnX, cby, btnW, btnH);
        g.fill(btnX, cby, btnX + btnW, cby + btnH, hClear ? 0xFF4A1F18 : 0xFF2A2119);
        outline(g, btnX, cby, btnW, btnH, hClear ? 0xFF8A3B32 : GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "清空", btnX + btnW / 2 - 8, cby + 3, hClear ? 0xFFFF9C8F : GuiTheme.C_TEXT_MUTED, false);
    }
    private void renderRows(GuiGraphics g, int mx, int my,
                            net.minecraft.client.gui.Font font, RunManager.Run run) {
        // 裁剪：卡片不允许画到网格区域外
        g.enableScissor(cardAreaX + 1, cardAreaY + 1, cardAreaX + cardAreaW - 1, cardAreaY + cardAreaH - 1);

        int perCard = GuiTheme.CARD_W + GuiTheme.GAP;
        int baseX = cardAreaX + GuiTheme.LABEL_W + (int) scrollX;

        for (int ri = 0; ri < rows.size(); ri++) {
            Row row = rows.get(ri);
            int y = cardAreaY + ri * (GuiTheme.CARD_H + GuiTheme.GAP);

            // 行标签
            if (row.score == 0) {
                // 支援行：绿色菱形 + "援"
                g.blit(GuiTheme.DIAMOND_BLUE, cardAreaX, y + 14, 0, 0, 16, 16, 16, 16);
                g.drawString(font, "援", cardAreaX + 4, y + 18, 0xFFB9F0D5, false);
            } else {
                g.blit(GuiTheme.tierDiamond(ri - 1), cardAreaX, y + 14, 0, 0, 16, 16, 16, 16);
                String lab = String.valueOf(row.score);
                g.drawString(font, lab, cardAreaX + 2 + (16 - font.width(lab)) / 2, y + 18, 0xFF04121C, false);
            }

            int col = 0;
            // 1) 对齐槽位：空槽不占位
            for (Slot slot : slots) {
                Contract sc = slot.byScore[row.tier];
                if (sc != null) {
                    int x = baseX + col * perCard;
                    drawCard(g, font, run, sc, x, y, mx, my, ri, col);
                }
                col++;   // 空槽也占列
            }
            // 2) 该行的单档词条
            for (Contract c : row.fallback) {
                int x = baseX + col * perCard;
                drawCard(g, font, run, c, x, y, mx, my, ri, col);
                col++;
            }

            // 3) 扩展词条区：||| + 紫色徽章，之后每条各占一列（同 group 连续）
            if (ri >= 1 && !extGroups.isEmpty()) {
                int extBase = slots.size() + row.fallback.size();

                if (ri == 1) {
                    int sepX = baseX + extBase * perCard;
                    g.drawString(font, "|||", sepX + (GuiTheme.CARD_W - font.width("|||")) / 2, y + 4, 0xFF9B7BD4, false);
                    g.blit(GuiTheme.DIAMOND_PURPLE, sepX + (GuiTheme.CARD_W - 16) / 2, y + GuiTheme.CARD_H / 2 - 4,
                            0, 0, 16, 16, 16, 16);
                }

                // 每个扩展词条一条独立列，只在其自身档位的行显示
                int c2 = extBase + 1;
                for (String key : extGroups) {
                    Contract ac = extByGroup.get(key);
                    if (ac != null) {
                        int cardTier = Math.max(1, Math.min(3, ac.score() / 10));
                        if (cardTier == ri) {
                            int x = baseX + c2 * perCard;
                            drawCard(g, font, run, ac, x, y, mx, my, ri, c2);
                        }
                    }
                    c2++;
                }
            }
        }

        g.disableScissor();

        // 悬停提示
        if (hoveredRow >= 0 && hoveredCol >= 0) {
            Contract c = contractAt(hoveredRow, hoveredCol);
            if (c != null) {
                List<Component> tip = new ArrayList<>();
                tip.add(Component.literal(c.name() + "  +" + c.score() + " 分"));
                tip.add(Component.literal(descOf(c)));
                g.renderTooltip(font, tip, java.util.Optional.empty(), mx, my);
            }
        }
    }

    /** 取第 ri 行、第 col 列的合约（可能为 null） */
    private Contract contractAt(int ri, int col) {
        Row row = rows.get(ri);
        if (col < slots.size()) return slots.get(col).byScore[row.tier];

        int fbIdx = col - slots.size();
        if (fbIdx < row.fallback.size()) return row.fallback.get(fbIdx);

        if (ri >= 1 && !extGroups.isEmpty()) {
            int extBase = slots.size() + row.fallback.size();
            if (col == extBase) return null;
            int gi = col - extBase - 1;
            if (gi >= 0 && gi < extGroups.size()) {
                Contract ac = extByGroup.get(extGroups.get(gi));
                if (ac != null) {
                    int cardTier = Math.max(1, Math.min(3, ac.score() / 10));
                    return (cardTier == ri) ? ac : null;
                }
            }
        }
        return null;
    }

    private void drawCard(GuiGraphics g, net.minecraft.client.gui.Font font, RunManager.Run run,
                          Contract c, int x, int y, int mx, int my, int ri, int col) {
        int leftBound = cardAreaX + GuiTheme.LABEL_W;
        int rightBound = cardAreaX + cardAreaW;
        if (x + GuiTheme.CARD_W <= leftBound || x >= rightBound) return;

        boolean selected = run.ids.contains(c.id());
        boolean locked = !selected && isGroupLocked(run, c);
        boolean hover = !locked && inRect(mx, my, x, y, GuiTheme.CARD_W, GuiTheme.CARD_H);
        if (hover) { hoveredRow = ri; hoveredCol = col; }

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

        boolean ext = isExt(c.effect());
        String name = c.name();
        if (font.width(name) > GuiTheme.CARD_W - 4) {
            name = font.plainSubstrByWidth(name, GuiTheme.CARD_W - 6);
        }
        int color = selected ? 0xFFFFD39A
                : locked ? GuiTheme.C_TEXT_DIM
                : c.isSupport() ? 0xFFB9F0D5
                : isExt(c.effect()) ? 0xFFFF6B6B
                : GuiTheme.C_TEXT;
        // 扩展词条：顶部显示 (分数)
        if (ext) {
            String sc = "(" + c.score() + ")";
            g.drawString(font, sc, x + (GuiTheme.CARD_W - font.width(sc)) / 2,
                    y + 3, 0xFFFF6B6B, false);
        }
        int nx = x + (GuiTheme.CARD_W - font.width(name)) / 2;
        g.drawString(font, name, nx, y + GuiTheme.CARD_H - 13, color, false);
    }

    private void renderBottom(GuiGraphics g, int mx, int my,
                              net.minecraft.client.gui.Font font, RunManager.Run run) {
        int bx = cardAreaX;
        int bw = cardAreaW;
        g.fill(bx, bottomY, bx + bw, bottomY + GuiTheme.BOTTOM_H, 0xFF1A1310);
        outline(g, bx, bottomY, bw, GuiTheme.BOTTOM_H, GuiTheme.C_PANEL_EDGE);

        // 已选图标（12px 高小格）
        int hx = bx + 4;
        int shown = 0;
        for (String id : run.ids) {
            if (shown >= 8) break;
            g.blit(GuiTheme.HEX_SMALL, hx, bottomY + 7, 0, 0, 16, 18, 16, 18);
            hx += 18;
            shown++;
        }
        if (run.ids.isEmpty()) {
            g.drawString(font, "尚未选择", hx, bottomY + 10, GuiTheme.C_TEXT_DIM, false);
        }

        // 规则提示 / 解锁状态（画在已选图标右侧，总计左侧）
        int tier = GuiTheme.scoreTier(run.score());
        int capNow = ContractRegistry.SCORE_CAP;
        boolean atCap = run.score() >= capNow;
        String sc = atCap ? (capNow + "+") : String.valueOf(run.score());
        int tx = bx + bw - 76;

        String hint = null;
        int hintColor = GuiTheme.C_TEXT_DIM;
        if (hintMsg != null && System.currentTimeMillis() < hintUntil) {
            hint = hintMsg;
            hintColor = 0xFFFF6B6B;
        } else {
            int mainCur = ContractRegistry.mainScore(run.ids);
            if (!ContractRegistry.advUnlocked(mainCur)) {
                hint = "进阶 " + (ContractRegistry.ADV_UNLOCK_SCORE - mainCur) + " 分后解锁";
            } else if (!ContractRegistry.newPactUnlocked(run.ids)) {
                hint = "进阶已解锁 · 选一个进阶词条开放新约";
                hintColor = 0xFFE8B04B;
            } else if (atCap) {
                hint = "已达上限 " + capNow + " · 只能选支援";
                hintColor = 0xFFFF6B6B;
            } else {
                hint = "还可加 " + (capNow - run.score()) + " 分";
                hintColor = 0xFF7EC8FF;
            }
        }
        if (hint != null) {
            int hx2 = bx + 4 + 8 * 18 + 6;
            int avail = tx - hx2 - 4;
            if (avail > 30) {
                if (font.width(hint) > avail) hint = font.plainSubstrByWidth(hint, avail);
                g.drawString(font, hint, hx2, bottomY + 10, hintColor, false);
            }
        }

        g.drawString(font, sc, tx, bottomY + 8,
                atCap ? 0xFFFF6B6B : GuiTheme.tierColor(tier), true);

        // 开始行动（小按钮）
        int gx = bx + bw - 48;
        int gh = 16;
        int gy = bottomY + (GuiTheme.BOTTOM_H - gh) / 2;
        boolean hGo = inRect(mx, my, gx, gy, 44, gh);
        g.fill(gx, gy, gx + 44, gy + gh, hGo ? 0xFFE85C00 : 0xFF8A5320);
        outline(g, gx, gy, 44, gh, hGo ? 0xFFFF9D4D : 0xFF6B4318);
        g.drawString(font, "开始", gx + 12, gy + 4, 0xFF1A0F04, false);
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
        var run = ClientRunState.view();

        // 左侧按钮（使用绘制时缓存的坐标，避免两边算错）
        int btnX = leftBtnX;
        int btnW = leftBtnW;
        int btnH = leftBtnH;
        int cy = leftBtnY;
        if (inRect(mx, my, btnX, cy, btnW, btnH)) {
            mc.setScreen(new EnemyIntelScreen(this));
            return true;
        }
        cy += btnH + 2;
        if (inRect(mx, my, btnX, cy, btnW, btnH)) {
            mc.setScreen(new MapScreen(this));
            return true;
        }
        int cby = leftY + leftH - btnH - 4;
        if (inRect(mx, my, btnX, cby, btnW, btnH)) {
            sendCommand(mc, "cc clear");
            RunManager.clear(mc.player);
            init();
            return true;
        }

        // 卡片
        if (hoveredRow >= 0 && hoveredCol >= 0) {
            Contract c = contractAt(hoveredRow, hoveredCol);
            if (c != null) {
                if (button == 0) {
                    boolean adding = !run.ids.contains(c.id());
                    int mainCur = ContractRegistry.mainScore(run.ids);   // 只算主词条

                    // 规则 2：主词条积分达 520 才解锁进阶
                    if (adding && ContractRegistry.isAdv(c.effect())
                            && !ContractRegistry.advUnlocked(mainCur)) {
                        hintMsg = "需要 " + ContractRegistry.ADV_UNLOCK_SCORE + " 分才能解锁进阶系统";
                        hintUntil = System.currentTimeMillis() + 2000L;
                        return true;
                    }
                    // 规则 3：选中任意一个进阶词条，即开放新约
                    if (adding && ContractRegistry.isNewPact(c.effect())
                            && !ContractRegistry.newPactUnlocked(run.ids)) {
                        hintMsg = "请先选择一个进阶词条";
                        hintUntil = System.currentTimeMillis() + 2000L;
                        return true;
                    }
                    // 规则 1：加入后总分不能超过 980（负分不受限制）
                    if (adding && ContractRegistry.scoreAfterAdd(run.ids, c) < 0) {
                        hintMsg = "风险分已达上限 " + ContractRegistry.SCORE_CAP + "，无法再加 " + c.score() + " 分";
                        hintUntil = System.currentTimeMillis() + 2000L;
                        return true;
                    }

                    // 通过命令让服务端真正应用效果（客户端改属性是无效的）
                    sendCommand(mc, "cc select " + c.id());
                    RunManager.select(mc.player, c.id());
                } else if (button == 1 && run.ids.contains(c.id())) {
                    sendCommand(mc, "cc clear");
                    RunManager.clear(mc.player);
                    init();
                }
                return true;
            }
        }

        // 开始行动
        int gx = cardAreaX + cardAreaW - 48;
        if (inRect(mx, my, gx, bottomY + (GuiTheme.BOTTOM_H - 16) / 2, 44, 16)) {
            sendCommand(mc, "cc start");
            run.active = true;
            mc.player.displayClientMessage(
                    Component.literal("§6行动开始！风险分 " + run.score()), true);
            this.onClose();
            return true;
        }

        // 开始拖动（任意行都能拖，三行一起动）
        for (int ri = 0; ri < rows.size(); ri++) {
            int y = cardAreaY + ri * (GuiTheme.CARD_H + GuiTheme.GAP);
            if (inRect(mx, my, cardAreaX + GuiTheme.LABEL_W, y,
                    cardAreaW - GuiTheme.LABEL_W, GuiTheme.CARD_H)) {
                dragging = true;
                dragStartX = (float) mx;
                dragStartScroll = scrollX;
                return true;
            }
        }

        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            float delta = (float) mx - dragStartX;
            if (Math.abs(delta) > 3) {
                scrollX = clampScroll(dragStartScroll + delta);
            }
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        for (int ri = 0; ri < rows.size(); ri++) {
            int y = cardAreaY + ri * (GuiTheme.CARD_H + GuiTheme.GAP);
            if (inRect(mx, my, cardAreaX, y, cardAreaW, GuiTheme.CARD_H)) {
                scrollX = clampScroll(scrollX + (float) sy * 20f);
                return true;
            }
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        super.mouseMoved(mx, my);
    }

    @Override
    public void removed() {
        dragging = false;
        super.removed();
    }

    // 注意：这几个方法在 1.20.4 里的可见性/存在性不确定，
    // 不加 @Override，签名一致时 JVM 仍会覆盖父类实现。
    protected void rebuildWidgets() {
    }

    public boolean shouldRunNarration() {
        return false;
    }

    public void handleDelayedNarration() {
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    /**
     * 给服务端发命令。
     * 1.20.4 里 Connection 的方法名不稳定，这里用反射逐个尝试，最后退回到 ChatScreen。
     */
    static void sendCommand(Minecraft mc, String cmd) {
        if (mc.player == null) return;
        Object conn = mc.player.connection;
        if (conn != null) {
            String[] names = {"sendCommand", "sendUnsignedCommand", "sendChat"};
            for (String name : names) {
                try {
                    var m = conn.getClass().getDeclaredMethod(name, String.class);
                    m.setAccessible(true);
                    m.invoke(conn, cmd);
                    return;
                } catch (Throwable ignored) {
                }
            }
        }
        // 兜底：打开聊天框并预填命令，让玩家回车
        try {
            mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("/" + cmd));
        } catch (Throwable ignored) {
        }
    }
    // ======================= 工具 =======================

    /** ||| 右侧的扩展词条（含进阶） */
    static boolean isExt(ContractRegistry.Effect e) {
        return switch (e) {
            case ADV_HP_ATK, ADV_PLAYER, WEAK_BAG, SMALL_ZOMBIE,
                 SNIPER, FATIGUE_WEAPON, DRAGON_REVIVE, SHIELD -> true;
            default -> false;
        };
    }
    static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    /** tick 转成 "X分Y秒" 的描述 */
    private static String fmtMinutes(double ticks) {
        int totalSec = (int) Math.round(ticks / 20.0);
        int m = totalSec / 60;
        int s = totalSec % 60;
        return s == 0 ? (m + " 分钟") : (m + " 分 " + s + " 秒");
    }

    /** 充血各档的脱战秒数：I(10分)20秒 / II(20分)14秒 / III(30分)10秒 */
    private static int regenDelaySeconds(Contract c) {
        int score = c.score();
        if (score >= 30) return 10;    // III
        if (score >= 20) return 14;    // II
        return 20;                     // I
    }

    static String descOf(Contract c) {
        return switch (c.effect()) {
            case FLESH -> "我方最大生命值减少 " + Math.round((1 - c.value()) * 100) + "%";
            case BLUNT -> "我方造成的伤害减少 " + Math.round((1 - c.value()) * 100) + "%";
            case VULNERABLE -> "我方受到的伤害增加 " + Math.round((c.value() - 1) * 100) + "%";
            case SLOW -> "我方移动速度减少 " + Math.round((1 - c.value()) * 100) + "%";
            case MINE -> "我方挖掘速度减少 " + Math.round((1 - c.value()) * 100) + "%";
            case HEAL -> "我方回血效率减少 " + Math.round((1 - c.value()) * 100) + "%";
            case HUNGER -> "饥饿消耗提升至 " + Math.round(c.value() * 100) + "%";
            case NAKED -> switch ((int) c.value()) {
                case 1 -> "禁止穿戴头盔";
                case 2 -> "禁止穿戴头盔与护腿";
                default -> "禁止穿戴任何护甲";
            };
            case BAN_CONSUME -> "禁止食用金苹果与饮用药水";
            case RAW_ONLY -> "禁止食用熟食";
            case POISON_HIT -> "受伤后获得中毒效果";
            case ENEMY_HP -> "所有敌人生命值提升 " + Math.round((c.value() - 1) * 100) + "%";
            case ENEMY_ARMOR -> "所有敌人防御力 +" + (int) c.value();
            case ENEMY_ATK -> "所有敌人攻击力提升 " + Math.round((c.value() - 1) * 100) + "%";
            case ENEMY_SPD -> "所有敌人移动速度提升 " + Math.round((c.value() - 1) * 100) + "%";
            case SWARM -> "敌人刷新数量提升 " + Math.round((c.value() - 1) * 100) + "%";
            case ELITE -> "约 " + Math.round(c.value() * 100) + "% 敌人成为精英";
            case TOUGH -> "敌人血量低于 " + Math.round(c.value() * 100) + "% 时，其伤害翻倍";
            case NIGHT -> c.value() < 0
                    ? "白天时间延长（支援，扣 3 分）"
                    : c.value() >= 1.0
                    ? "世界时间永久锁定为夜晚"
                    : "夜晚时间延长 " + Math.round(c.value() * 100) + "%"
                      + "（夜晚 " + fmtMinutes(12000 * (1.0 + c.value())) + "）";
            case FOG -> "视野雾距离压缩至 " + (int) c.value() + " 格";
            case ORE -> "矿物掉落数量减半";
            case NO_ENCHANT -> "禁止使用附魔台与铁砧";
            case DRAGON_HP -> "末影龙生命值提升 " + Math.round((c.value() - 1) * 100) + "%";
            case DRAGON_CRYSTAL -> "末影龙回血速度翻倍";
            case ADV_HP_ATK -> "所有敌人生命值 +100%，攻击力 +100%";
            case ADV_PLAYER -> "我方最大生命值 -50%，敌方移动速度 +10%";
            case WEAK_BAG -> "背包可用格子减少 " + (int) c.value() + " 行";
            case SMALL_ZOMBIE -> "所有僵尸变为小僵尸，攻击力 +50%";
            case SNIPER -> "骷髅每次射击额外射出 2 根箭";
            case FATIGUE_WEAPON -> "每 " + (int) c.value() + " 次攻击后武器脱手并损失 10% 耐久";
            case DRAGON_REVIVE -> "末影龙首次被击败后复活并召唤凋零（凋零 -70% 生命且每秒 -5 生命）";
            case SHIELD -> "敌方生物获得 " + (int) c.value() + " 层护盾，每层减伤 "
                    + Math.round((c.value() >= 10 ? 80 : 90)) + "%，受击减 1 层";
            case SUPPRESS -> "敌方攻击间隔 -" + Math.round(c.value() * 100) + "%";
            case ADAPT -> "敌人每次受伤后对该类伤害抗性 +5%，上限 "
                    + Math.round(c.value() * 100) + "%；该抗性叠满后，"
                    + "受到其他类型伤害 +" + Math.round((AdaptEvents.adaptBonus(c.value()) - 1.0) * 100) + "%";
            case DURABILITY -> "工具/武器耐久消耗 ×" + String.format("%.1f", c.value());
            case HIGH_PRESSURE -> "敌人随机携带灼烧 / 中毒 / 击退词缀";
            case HUNTER -> "敌人索敌范围提升 50%，会主动追人";
            case REGEN -> "敌人 " + regenDelaySeconds(c) + " 秒未受伤后，每秒回复 "
                    + Math.round(c.value() * 100) + "% 生命";
            case ANGER -> "所有中立与友方生物转为敌对";
            case BREAK_BLOCK -> "敌人可破坏阻挡路径的方块";
            case DARK -> "视野雾距离压缩至 " + (int) c.value() + " 格";
            case SEAL -> "进入下界后每 60 秒封印一格物品";
            case DRAGON_ADDS -> "末影龙附带小怪增援";
            case HARDCORE -> "一命通关，死亡即行动失败";
            case SUP_FOOD -> "开局获得 " + (int) c.value() + " 个面包";
            case SUP_GEAR -> "开局获得铁镐 / 铁剑 / 铁甲各一件";
            case SUP_NIGHTVISION -> "永久夜视";
            case SUP_TORCH -> "开局获得 " + (int) c.value() + " 个火把";
            case SUP_REVIVE -> "死亡后原地复活一次";
            case SUP_DAY -> "白天时间延长，夜晚更短（支援技能）";
            // ---- 支援（第二批）----
            case SUP_BLADE -> "自身攻击力 +200%";
            case SUP_GUARD -> "自身护甲 +20，受到伤害 -50%";
            case SUP_HASTE -> "自身移速 +100%，且免疫掉落伤害";
            case SUP_FORTITUDE -> "生命低于 50% 时获得额外免伤，最多 30%（生命越低免伤越高）";
            default -> "";
        };
    }
}
