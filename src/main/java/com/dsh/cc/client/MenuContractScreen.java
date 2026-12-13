package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry;
import com.dsh.cc.ContractRegistry.Contract;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 合约选择界面（主菜单可用版，不依赖 mc.player）。
 *
 * 布局参考明日方舟危机合约：
 *   左侧  行动地点（地图图标 / 敌方情报 / 说明）
 *   右上  标签页（全部 / 支援 / 危机）+ 卡片网格
 *   右下  已选中合约 + 合约影响列表
 *   底部  总计 + 开始/返回
 */
public class MenuContractScreen extends Screen {

    // ======================= 数据 =======================

    private static final class Row {
        final int score;
        final int tier;
        final List<Contract> fallback = new ArrayList<>();
        Row(int score) {
            this.score = score;
            this.tier = (score <= 0) ? 0 : Math.max(1, Math.min(3, score / 10));
        }
    }

    private static final class Slot {
        final String group;
        final Contract[] byScore = new Contract[4];
        /** 堆叠列：同一列同一行最多放 2 个词条，这是第二个 */
        final Contract[] stackSecond = new Contract[4];
        Slot(String group) { this.group = group; }
        boolean isStack() { return group == null; }
    }

    private static final String[] ALIGN_GROUPS =
            {"flesh", "fatigue", "regen", "hunger", "wear", "adapt", "suppress", "naked",
             "vuln", "earmor", "ehp", "swarm", "elite", "tough",
             "nighttime", "sight", "immortal"};

    private static final String[] TABS = {"全部", "危机", "支援"};

    private final List<Slot> slots = new ArrayList<>();
    /** 单档词条：tier(0~3) → 该档位的词条列表（第 k 个固定在第 k 列） */
    private final java.util.Map<Integer, List<Contract>> singleByTier = new java.util.LinkedHashMap<>();
    /** 单档词条占用的列数 */
    private int maxSingleCols = 0;
    private final List<Row> rows = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    /** 进阶词条（0 分，显示在 2 分行末尾） */
    private final List<Contract> advContracts = new ArrayList<>();
    /** 扩展词条：每条一列，key = group + "@" + 序号（同 group 连续排列，各自占用独立列） */
    private final List<String> extGroups = new ArrayList<>();
    private final java.util.Map<String, Contract> extByGroup = new java.util.LinkedHashMap<>();

    private int tabIdx = 0;

    /** 保存回调（由调用方提供） */
    private final java.util.function.Consumer<List<String>> onDone;
    private final Screen parent;

    // ======================= 布局 =======================

    private int pageX, pageY, pageW, pageH;
    private int leftX, leftY, leftW, leftH;
    private int gridX, gridY, gridW, gridH;
    private int infoX, infoY, infoW, infoH;
    private int bottomY;

    private float scrollX = 0f;
    private float scrollY = 0f;
    private int contentW = 0;
    private int contentH = 0;

    private boolean dragging = false;
    private float dragStartX = 0f, dragStartY = 0f;
    private float dragStartScrollX = 0f, dragStartScrollY = 0f;

    private int hoveredRow = -1;
    private int hoveredCol = -1;

    public MenuContractScreen(Screen parent, java.util.function.Consumer<List<String>> onDone) {
        super(Component.literal("危机合约"));
        this.parent = parent;
        this.onDone = onDone;
    }

    // ======================= 初始化 =======================

    @Override
    protected void init() {
        if (this.minecraft == null) this.minecraft = Minecraft.getInstance();
        super.init();

        try { MouseGrabHelper.ensureGuiCursor(Minecraft.getInstance()); } catch (Throwable ignored) {}

        advContracts.clear();
        extGroups.clear();
        extByGroup.clear();
        slots.clear();
        singleByTier.clear();
        rows.clear();
        for (int s = 1; s <= 3; s++) rows.add(new Row(s * 10));
        rows.add(new Row(0));

        Map<String, Slot> groupSlots = new LinkedHashMap<>();

        // =====================================================================
        // 布局规则：
        //   1. 互斥组（同一 group）：整组占一列，成员按分数从上到下排列
        //   2. 无 group 的单档词条：按分数进对应行，同一列纵向最多堆 2 个
        //   3. 进阶（ADV_*）：特殊处理，放 ||| 右侧
        // =====================================================================

        // ---- 1. 收集互斥组（group 非空、且不是进阶）----
        Map<String, List<Contract>> byGroup = new LinkedHashMap<>();
        List<Contract> singles = new ArrayList<>();          // 单档词条（含支援）
        List<Contract> advList = new ArrayList<>();          // 进阶

        for (Contract c : ContractRegistry.all()) {
            // ||| 右侧的所有扩展词条（进阶 + 新词条）统一收集，用 isExt 判断，
            // 不要只认 ADV_* —— WEAK_BAG / SHIELD / SNIPER 等也必须在右侧
            if (isExt(c.effect())) {
                advList.add(c);
                continue;
            }
            String g = c.group();
            if (g != null) {
                byGroup.computeIfAbsent(g, k -> new ArrayList<>()).add(c);
            } else {
                singles.add(c);
            }
        }

        // 互斥组内按分数升序（I → II → III）
        for (List<Contract> list : byGroup.values()) {
            list.sort((a, b) -> Integer.compare(a.score(), b.score()));
        }

        // ---- 列顺序：先按"组内档位数"降序（3 档组 → 2 档组 → 1 档组），
        //      同档位数的组内部再按最低分升序。
        //      这样 3 档互斥（I/II/III）的组全部相邻，2 档互斥（I/II）的组也全部相邻。
        List<Map.Entry<String, List<Contract>>> orderedGroups = new ArrayList<>(byGroup.entrySet());
        orderedGroups.sort((a, b) -> {
            int na = a.getValue().size();
            int nb = b.getValue().size();
            if (na != nb) return Integer.compare(nb, na);          // 档位多的排前面（降序）
            int minA = a.getValue().stream().mapToInt(Contract::score).min().orElse(0);
            int minB = b.getValue().stream().mapToInt(Contract::score).min().orElse(0);
            return Integer.compare(minA, minB);                    // 同档位数按最低分升序
        });

        // ---- 2. 为每个互斥组建列（一列 = 一个 group）----
        for (Map.Entry<String, List<Contract>> en : orderedGroups) {
            Slot s = new Slot(en.getKey());
            for (Contract c : en.getValue()) {
                int sc = (c.score() < 0) ? 0 : Math.max(1, Math.min(3, c.score() / 10));
                s.byScore[sc] = c;
            }
            groupSlots.put(en.getKey(), s);
            slots.add(s);
        }

        // ---- 3. 单档词条：按 tier 分组，每个 tier 一个列表（列内纵向排列）----
        // 规则：同样的 tier，第 k 个词条固定在第 k 列，保证跨行严格对齐
        singleByTier.clear();
        for (int tier = 0; tier <= 3; tier++) singleByTier.put(tier, new ArrayList<>());
        for (Contract c : singles) {
            int sc = (c.isSupport() || c.score() < 0) ? 0
                    : Math.max(1, Math.min(3, c.score() / 10));
            singleByTier.get(sc).add(c);
        }

        // 单档词条需要的最大列数
        maxSingleCols = 0;
        for (int tier = 0; tier <= 3; tier++) {
            maxSingleCols = Math.max(maxSingleCols, singleByTier.get(tier).size());
        }

        // ---- 4. 进阶：||| 右侧，按 group 聚合，每条占一列 ----
        advList.sort((a, b) -> {
            String ga = a.group() != null ? a.group() : a.id();
            String gb = b.group() != null ? b.group() : b.id();
            int c = ga.compareTo(gb);
            return (c != 0) ? c : Integer.compare(a.score(), b.score());
        });
        for (Contract c : advList) {
            advContracts.add(c);
            String eg = c.group() != null ? c.group() : c.id();
            int sameCount = 0;
            for (String exist : extGroups) if (exist.startsWith(eg + "@")) sameCount++;
            String key = eg + "@" + sameCount;
            extGroups.add(key);
            extByGroup.put(key, c);
        }

        // ---- 几何 ----
        pageX = GuiTheme.MARGIN;
        pageY = GuiTheme.MARGIN;
        pageW = this.width - GuiTheme.MARGIN * 2;
        pageH = this.height - GuiTheme.MARGIN * 2;

        bottomY = pageY + pageH - GuiTheme.BOTTOM_H;

        leftW = Math.max(104, pageW / 4);
        leftX = pageX;
        leftY = pageY + GuiTheme.TITLE_H;
        leftH = bottomY - leftY;

        int rightX = leftX + leftW + 4;
        int rightW = pageX + pageW - rightX;

        // 右侧上部：网格
        int tabH = 16;
        gridX = rightX;
        gridY = leftY + tabH;
        gridW = rightW;
        gridH = (leftH - tabH) * 3 / 5;

        // 右侧下部：已选 + 影响
        infoX = rightX;
        infoY = gridY + gridH + 2;
        infoW = rightW;
        infoH = leftY + leftH - infoY;

        // 列数 = 互斥组列 + 单档词条列 + (||| 1 列) + 进阶列
        int perCard = GuiTheme.CARD_W + GuiTheme.GAP;
        int maxCols = slots.size() + maxSingleCols;
        if (!advContracts.isEmpty()) {
            maxCols += 1 + extGroups.size();   // ||| 分隔 + 进阶各列
        }
        contentW = maxCols * perCard;
        com.dsh.cc.ContingencyContract.LOG.info("[CC] groups={} singles={} adv={} maxCols={} contentW={} gridW={}",
                slots.size(), maxSingleCols, advContracts.size(), maxCols, contentW, gridW);
        contentH = rows.size() * (GuiTheme.CARD_H + GuiTheme.GAP);

        scrollX = clampX(scrollX);
        scrollY = clampY(scrollY);
    }

    private float clampX(float v) {
        float visible = gridW - GuiTheme.LABEL_W - 4;
        float max = Math.min(0f, visible - contentW);
        return Math.max(max, Math.min(0f, v));
    }

    private float clampY(float v) {
        float visible = gridH - 4;
        float max = Math.min(0f, visible - contentH);
        return Math.max(max, Math.min(0f, v));
    }

    // ======================= 渲染 =======================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        var font = mc.font;

        g.fill(0, 0, this.width, this.height, 0xFF15100C);

        // 面板
        g.fill(pageX, pageY, pageX + pageW, pageY + pageH, GuiTheme.C_PANEL);
        outline(g, pageX, pageY, pageW, pageH, GuiTheme.C_PANEL_EDGE);

        // 标题栏
        g.fill(pageX, pageY, pageX + pageW, pageY + GuiTheme.TITLE_H, 0xFF241A15);
        g.drawString(font, "危 机 合 约", pageX + 8, pageY + 7, GuiTheme.C_TEXT, false);

        int score = score();
        String mid = "已选 " + selected.size() + " · 风险分 " + score
                + " · " + GuiTheme.suggestedPlayers(score) + "人 · "
                + GuiTheme.difficultyLabel(score);
        g.drawString(font, mid, pageX + 100, pageY + 7, GuiTheme.C_TEXT_MUTED, false);

        renderLeft(g, mouseX, mouseY, font);
        renderTabs(g, mouseX, mouseY, font);
        renderGrid(g, mouseX, mouseY, font);
        renderInfo(g, mouseX, mouseY, font);
        renderBottom(g, mouseX, mouseY, font);
    }

    private void renderLeft(GuiGraphics g, int mx, int my, net.minecraft.client.gui.Font font) {
        g.fill(leftX, leftY, leftX + leftW, leftY + leftH, 0xFF231B16);
        outline(g, leftX, leftY, leftW, leftH, GuiTheme.C_PANEL_EDGE);

        int cx = leftX + leftW / 2;
        int y = leftY + 6;

        // 标题
        String t = "行动地点";
        g.drawString(font, t, cx - font.width(t) / 2, y, GuiTheme.C_TEXT, false);
        y += 14;

        // 徽章
        int score = score();
        int tier = GuiTheme.scoreTier(score);
        g.blit(GuiTheme.tierDiamond(tier), cx - 8, y, 0, 0, 16, 16, 16, 16);
        String sc = String.valueOf(score);
        g.drawString(font, sc, cx - font.width(sc) / 2, y + 4, 0xFF04121C, false);
        y += 22;

        // 难度
        String diff = GuiTheme.suggestedPlayers(score) + " 人 · " + GuiTheme.difficultyLabel(score);
        g.drawString(font, diff, cx - font.width(diff) / 2, y,
                score >= 46 ? 0xFFFF6B6B : score >= 31 ? 0xFFFFB347 : GuiTheme.C_TEXT_MUTED, false);
        y += 16;

        // 两个按钮
        int bx = leftX + 6;
        int bw = leftW - 12;

        boolean hMap = inRect(mx, my, bx, y, bw, 16);
        g.fill(bx, y, bx + bw, y + 16, hMap ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, bx, y, bw, 16, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, leftW > 116 ? "▣ 地图选择" : "▣ 地图", bx + 4, y + 4,
                hMap ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);
        y += 18;

        boolean hEnemy = inRect(mx, my, bx, y, bw, 16);
        g.fill(bx, y, bx + bw, y + 16, hEnemy ? 0xFF3A2C24 : 0xFF2A2119);
        outline(g, bx, y, bw, 16, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, leftW > 116 ? "◈ 敌方情报" : "◈ 敌方", bx + 4, y + 4,
                hEnemy ? GuiTheme.C_TEXT : GuiTheme.C_TEXT_MUTED, false);
        y += 22;

        // 说明文字
        String[] desc = {
                "选择危机词条会提升",
                "风险分，同时让这一",
                "局更困难。",
                "",
                "支援词条降低难度，",
                "但会扣分。"
        };
        for (String line : desc) {
            if (y > leftY + leftH - 8) break;
            g.drawString(font, line, bx, y, GuiTheme.C_TEXT_DIM, false);
            y += 10;
        }
    }

    private void renderTabs(GuiGraphics g, int mx, int my, net.minecraft.client.gui.Font font) {
        int x = gridX;
        int y = leftY;
        for (int i = 0; i < TABS.length; i++) {
            int w = 40;
            boolean active = (i == tabIdx);
            boolean hover = inRect(mx, my, x, y, w, 14);
            int bg = active ? 0xFF3D6A9E : hover ? 0xFF3A2C24 : 0xFF2A2119;
            g.fill(x, y, x + w, y + 14, bg);
            outline(g, x, y, w, 14, active ? 0xFF7EC8FF : GuiTheme.C_PANEL_EDGE);
            int color = active ? 0xFFFFFFFF : GuiTheme.C_TEXT_MUTED;
            g.drawString(font, TABS[i], x + (w - font.width(TABS[i])) / 2, y + 3, color, false);
            x += w + 2;
        }
    }

    private void renderGrid(GuiGraphics g, int mx, int my, net.minecraft.client.gui.Font font) {
        g.fill(gridX, gridY, gridX + gridW, gridY + gridH, 0xFF1E1712);
        outline(g, gridX, gridY, gridW, gridH, GuiTheme.C_PANEL_EDGE);

        // 裁剪：卡片不允许画到网格区域外
        g.enableScissor(gridX + 1, gridY + 1, gridX + gridW - 1, gridY + gridH - 1);

        int perCard = GuiTheme.CARD_W + GuiTheme.GAP;
        int baseX = gridX + GuiTheme.LABEL_W + (int) scrollX;
        int baseY = gridY + 2 + (int) scrollY;

        for (int ri = 0; ri < rows.size(); ri++) {
            Row row = rows.get(ri);
            int y = baseY + ri * (GuiTheme.CARD_H + GuiTheme.GAP);

            // 标签
            if (row.score == 0) {
                g.blit(GuiTheme.DIAMOND_BLUE, gridX + 2, y + 14, 0, 0, 16, 16, 16, 16);
                g.drawString(font, "援", gridX + 6, y + 18, 0xFFB9F0D5, false);
            } else {
                g.blit(GuiTheme.tierDiamond(ri), gridX + 2, y + 14, 0, 0, 16, 16, 16, 16);
                String lab = String.valueOf(row.score);
                g.drawString(font, lab, gridX + 4 + (16 - font.width(lab)) / 2, y + 18, 0xFF04121C, false);
            }

            // ===== 1) 互斥组列：整组占一列，成员按分数对齐到各自行 =====
            int col = 0;
            for (Slot slot : slots) {
                Contract c = slot.byScore[row.tier];
                int cx = baseX + col * perCard;
                if (c != null) {
                    drawCard(g, font, c, cx, y, mx, my, ri, col);
                } else if (isColumnHead(slot, ri)) {
                    // 这一列在此行没有词条，但它是该组的第一张卡所在行：
                    // 画一个占位框，表示"这一组只提供低档位，高档位空缺"
                    drawGhost(g, cx, y);
                }
                col++;
            }

            // ===== 2) 单档词条列 =====
            // 第 k 列固定存放各 tier 的第 k 个词条，保证跨行严格对齐
            for (int k = 0; k < maxSingleCols; k++) {
                Contract c = singleAt(row.tier, k);
                int cx = baseX + col * perCard;
                if (c != null) {
                    drawCard(g, font, c, cx, y, mx, my, ri, col);
                }
                col++;
            }

            // ===== 3) 扩展区：||| 分隔 + 紫色徽章，之后每条各占一列 =====
            if (!extGroups.isEmpty()) {
                // 用恒定值而不是 col：col 在不同行的终值虽然相同，
                // 但显式计算更不容易在后续改动中出错
                int extBase = slots.size() + maxSingleCols;

                // 分隔符竖排两行（20 分行 + 30 分行），形成完整的分界线
                if (ri == 1 || ri == 2) {
                    int sepX2 = baseX + extBase * perCard;
                    if (ri == 1) {
                        g.drawString(font, "|||",
                                sepX2 + (GuiTheme.CARD_W - font.width("|||")) / 2, y + 4, 0xFF9B7BD4, false);
                    }
                    g.blit(GuiTheme.DIAMOND_PURPLE,
                            sepX2 + (GuiTheme.CARD_W - 16) / 2, y + GuiTheme.CARD_H / 2 - 4,
                            0, 0, 16, 16, 16, 16);
                }

                int c2idx = extBase + 1;   // 跳过 ||| 占的 1 列
                for (String key : extGroups) {
                    Contract ac = extByGroup.get(key);
                    if (ac != null) {
                        int targetRi = advRowOf(ac);
                        if (ri == targetRi) {
                            drawCard(g, font, ac, baseX + c2idx * perCard, y, mx, my, ri, c2idx);
                        }
                    }
                    c2idx++;
                }
            }
        }

        // 横向滚动条
        {
            float visible = gridW - GuiTheme.LABEL_W - 4;
            if (contentW > visible) {
                int barY = gridY + gridH - 4;
                int barX = gridX + GuiTheme.LABEL_W;
                int barW = (int) visible - 2;
                g.fill(barX, barY, barX + barW, barY + 3, 0x40FFFFFF);
                float ratio = visible / (float) contentW;
                int thumbW = Math.max(16, (int) (barW * ratio));
                float maxScr = Math.min(0f, visible - contentW);
                float p = (maxScr == 0f) ? 0f : (scrollX / maxScr);
                int thumbX = barX + (int) ((barW - thumbW) * p);
                g.fill(thumbX, barY, thumbX + thumbW, barY + 3, 0xFFE8B04B);
            }
        }

        g.disableScissor();

        // 悬停提示
        if (hoveredRow >= 0 && hoveredCol >= 0) {
            Contract c = contractAt(hoveredRow, hoveredCol);
            if (c != null) {
                List<Component> tip = new ArrayList<>();
                tip.add(Component.literal(c.name() + "  " + (c.score() >= 0 ? "+" : "") + c.score() + " 分"));
                tip.add(Component.literal(ContractScreen.descOf(c)));
                g.renderTooltip(font, tip, java.util.Optional.empty(), mx, my);
            }
        }
    }

    private void drawCard(GuiGraphics g, net.minecraft.client.gui.Font font, Contract c,
                          int x, int y, int mx, int my, int ri, int col) {
        drawCardSized(g, font, c, x, y, GuiTheme.CARD_W, GuiTheme.CARD_H, mx, my, ri, col);
    }

    /** 可指定宽高的卡片（堆叠列用半高卡片） */
    private void drawCardSized(GuiGraphics g, net.minecraft.client.gui.Font font, Contract c,
                               int x, int y, int w, int h, int mx, int my, int ri, int col) {
        // 标签页过滤
        if (tabIdx == 1 && (c.isSupport() || c.score() < 0)) return;
        if (tabIdx == 2 && !c.isSupport()) return;

        if (y + h < gridY || y > gridY + gridH) return;
        if (x + w <= gridX + GuiTheme.LABEL_W) return;
        // 横向裁剪：只要还露出一部分就画
        if (x >= gridX + gridW) return;

        boolean sel = selected.contains(c.id());
        boolean locked = !sel && (isGroupLocked(c) || isRuleLocked(c));
        boolean hover = !locked && inRect(mx, my, x, y, w, h);
        if (hover) { hoveredRow = ri; hoveredCol = col; }

        var tex = sel ? GuiTheme.CARD_SELECTED : locked ? GuiTheme.CARD_LOCKED : GuiTheme.CARD_NORMAL;
        g.blit(tex, x, y, 0, 0, w, h, GuiTheme.CARD_W, GuiTheme.CARD_H);

        boolean ext = isExt(c.effect());
        String name = c.name();
        if (font.width(name) > w - 4) {
            name = font.plainSubstrByWidth(name, w - 6);
        }
        int color = sel ? 0xFFFFD39A
                : locked ? GuiTheme.C_TEXT_DIM
                : c.isSupport() ? 0xFFB9F0D5
                : isExt(c.effect()) ? 0xFFFF6B6B
                : GuiTheme.C_TEXT;

        boolean compact = h < GuiTheme.CARD_H;      // 半高卡片：只画名字
        if (ext && !compact) {
            String sc = "(" + c.score() + ")";
            g.drawString(font, sc, x + (w - font.width(sc)) / 2, y + 3, 0xFFFF6B6B, false);
        }
        int nameY = compact ? y + (h - 8) / 2 : y + GuiTheme.CARD_H - 13;
        g.drawString(font, name, x + (w - font.width(name)) / 2, nameY, color, false);
    }

    private void renderInfo(GuiGraphics g, int mx, int my, net.minecraft.client.gui.Font font) {
        if (infoH < 24 || infoW < 80) return;

        int half = infoW / 2;
        // 左：已选中
        g.fill(infoX, infoY, infoX + half - 2, infoY + infoH, 0xFF231B16);
        outline(g, infoX, infoY, half - 2, infoH, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "已选中合约", infoX + 4, infoY + 4, GuiTheme.C_TEXT_MUTED, false);

        int hx = infoX + 4;
        int hy = infoY + 16;
        for (String id : selected) {
            Contract c = ContractRegistry.byId(id);
            if (c == null) continue;
            String s = c.name() + " " + (c.score() >= 0 ? "+" : "") + c.score();
            if (hy > infoY + infoH - 10) {
                g.drawString(font, "...", hx, hy, GuiTheme.C_TEXT_DIM, false);
                break;
            }
            if (font.width(s) > half - 8) s = font.plainSubstrByWidth(s, half - 10);
            g.drawString(font, s, hx, hy, c.isSupport() ? 0xFFB9F0D5 : GuiTheme.C_TEXT, false);
            hy += 10;
        }
        if (selected.isEmpty()) {
            g.drawString(font, "（无）", hx, hy, GuiTheme.C_TEXT_DIM, false);
        }

        // 右：合约影响
        int rx = infoX + half + 2;
        g.fill(rx, infoY, infoX + infoW, infoY + infoH, 0xFF231B16);
        outline(g, rx, infoY, half - 2, infoH, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "合约影响", rx + 4, infoY + 4, GuiTheme.C_TEXT_MUTED, false);

        int iy = infoY + 16;
        for (String id : selected) {
            Contract c = ContractRegistry.byId(id);
            if (c == null) continue;
            String line = "■ " + ContractScreen.descOf(c);
            if (font.width(line) > half - 8) line = font.plainSubstrByWidth(line, half - 12);
            if (iy > infoY + infoH - 10) break;
            g.drawString(font, line, rx + 4, iy, 0xFFFF9C8F, false);
            iy += 10;
        }
    }

    private void renderBottom(GuiGraphics g, int mx, int my, net.minecraft.client.gui.Font font) {
        g.fill(pageX, bottomY, pageX + pageW, bottomY + GuiTheme.BOTTOM_H, 0xFF1A1310);
        outline(g, pageX, bottomY, pageW, GuiTheme.BOTTOM_H, GuiTheme.C_PANEL_EDGE);

        int score = score();
        g.drawString(font, "总计", pageX + 8, bottomY + 10, GuiTheme.C_TEXT_MUTED, false);
        g.drawString(font, String.valueOf(score), pageX + 32, bottomY + 8,
                GuiTheme.tierColor(GuiTheme.scoreTier(score)), true);

        // 清空
        int cx = pageX + 70;
        int cy = bottomY + (GuiTheme.BOTTOM_H - 16) / 2;
        boolean hClear = inRect(mx, my, cx, cy, 40, 16);
        g.fill(cx, cy, cx + 40, cy + 16, hClear ? 0xFF4A1F18 : 0xFF2A2119);
        outline(g, cx, cy, 40, 16, hClear ? 0xFF8A3B32 : GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "清空", cx + 10, cy + 4, hClear ? 0xFFFF9C8F : GuiTheme.C_TEXT_MUTED, false);

        // 左下角：主词条分数上限进度 + 解锁提示
        int cur = ContractRegistry.mainScore(selected);   // 只算主词条
        int cap = ContractRegistry.SCORE_CAP;

        // 分数上限进度条
        int barX = pageX + 118;
        int barY = bottomY + 6;
        int barW = 120;
        g.fill(barX, barY, barX + barW, barY + 5, 0xFF2A2119);
        int fillW = (int) (barW * Math.min(1.0, Math.max(0, cur) / (double) cap));
        g.fill(barX, barY, barX + fillW, barY + 5,
                cur >= cap - 30 ? 0xFFFF6B6B : cur >= ContractRegistry.ADV_UNLOCK_SCORE ? 0xFFE8B04B : 0xFF6BA8E8);
        outline(g, barX, barY, barW, 5, 0xFF3A2E24);
        g.drawString(font, cur + " / " + cap, barX + barW + 6, barY - 2, GuiTheme.C_TEXT_MUTED, false);

        // 提示行：优先显示临时 flash，否则显示当前解锁状态
        String hint;
        int hintColor;
        if (flashMsg != null && System.currentTimeMillis() < flashUntil) {
            hint = flashMsg;
            hintColor = 0xFFFF6B6B;
        } else if (!ContractRegistry.advUnlocked(cur)) {
            hint = "进阶系统：" + (ContractRegistry.ADV_UNLOCK_SCORE - cur) + " 分后解锁";
            hintColor = GuiTheme.C_TEXT_DIM;
        } else if (!ContractRegistry.newPactUnlocked(selected)) {
            hint = "进阶已解锁 · 选择一个进阶词条后开放新约";
            hintColor = 0xFFE8B04B;
        } else {
            int newPactCur = score() - cur;   // 新约额外分
            hint = "新约已开放 " + newPactCur + " / " + ContractRegistry.newPactMaxScore();
            hintColor = 0xFF7EC8FF;
        }
        g.drawString(font, hint, barX, barY + 9, hintColor, false);

        // 确认
        int gx = pageX + pageW - 76;
        boolean hGo = inRect(mx, my, gx, cy, 72, 16);
        g.fill(gx, cy, gx + 72, cy + 16, hGo ? 0xFFE85C00 : 0xFF8A5320);
        outline(g, gx, cy, 72, 16, hGo ? 0xFFFF9D4D : 0xFF6B4318);
        g.drawString(font, "确认", gx + 24, cy + 4, 0xFF1A0F04, false);
    }

    // ======================= 交互 =======================

    private int score() {
        int s = 0;
        for (String id : selected) {
            Contract c = ContractRegistry.byId(id);
            if (c != null) s += c.score();
        }
        return s;
    }

    private boolean isGroupLocked(Contract c) {
        if (c.group() == null) return false;
        for (String id : selected) {
            Contract o = ContractRegistry.byId(id);
            if (o != null && c.group().equals(o.group())) return true;
        }
        return false;
    }

    private Contract contractAt(int ri, int col) {
        Row row = rows.get(ri);

        // 1) 互斥组列：每组一列
        if (col < slots.size()) {
            return slots.get(col).byScore[row.tier];
        }
        int idx = col - slots.size();

        // 2) 单档词条列：第 k 列对应各 tier 的第 k 个
        if (idx < maxSingleCols) {
            return singleAt(row.tier, idx);
        }
        idx -= maxSingleCols;

        // 3) 进阶区
        if (!extGroups.isEmpty()) {
            if (idx == 0) return null;                      // ||| 占位
            int gi = idx - 1;
            if (gi >= 0 && gi < extGroups.size()) {
                Contract ac = extByGroup.get(extGroups.get(gi));
                if (ac == null) return null;
                return (advRowOf(ac) == ri) ? ac : null;    // 与绘制保持一致
            }
        }
        return null;
    }

    /** 当前已选风险分（正负都算，支援扣分） */
    private int currentScore() {
        int s = 0;
        for (String id : selected) {
            Contract c = ContractRegistry.byId(id);
            if (c != null) s += c.score();
        }
        return s;
    }

    /**
     * 规则锁：进阶未解锁 / 新约未解锁 → 卡片变灰不可选。
     * 分数上限不参与"变灰"，因为那只影响能否加上去，卡片本身还是可点的（会弹提示）。
     */
    private boolean isRuleLocked(Contract c) {
        if (selected.contains(c.id())) return false;
        if (ContractRegistry.isAdv(c.effect())
                && !ContractRegistry.advUnlocked(ContractRegistry.mainScore(selected))) return true;
        if (ContractRegistry.isNewPact(c.effect())
                && !ContractRegistry.newPactUnlocked(selected)) return true;
        return false;
    }

    /** 底部临时提示（2 秒后消失） */
    private String flashMsg = null;
    private long flashUntil = 0L;

    private void flash(String msg) {
        flashMsg = msg;
        flashUntil = System.currentTimeMillis() + 2000L;
    }

    /** 取某 tier 的第 k 个单档词条（可能为 null） */
    private Contract singleAt(int tier, int k) {
        List<Contract> list = singleByTier.get(tier);
        if (list == null || k < 0 || k >= list.size()) return null;
        return list.get(k);
    }

    /**
     * 这一列是否应该画"占位框"。
     *
     * 只在"第一个有空缺的行"画一次，避免整列都是虚线框显得杂乱。
     * 例如某个组只有 I 和 III 档（中间缺 II），就在 II 那行画占位框，
     * 提示"这一组在这里没有可选档位"。
     */
    private boolean isColumnHead(Slot slot, int ri) {
        // 当前行没有词条；检查上一行是否有 —— 只有"第一次断开"才画
        int tier = rows.get(ri).tier;
        if (slot.byScore[tier] != null) return false;
        for (int t = 1; t < tier; t++) {
            if (slot.byScore[t] != null) return false;   // 上面还有词条，不是第一处空缺
        }
        // 整列一个都没有（空组）不画
        for (int t = 0; t <= 3; t++) {
            if (slot.byScore[t] != null) return true;
        }
        return false;
    }

    /** 画一个半透明占位框，表示"这个位置本应有一张卡，但该组没有这个档位" */
    private void drawGhost(GuiGraphics g, int x, int y) {
        if (y + GuiTheme.CARD_H < gridY || y > gridY + gridH) return;
        if (x + GuiTheme.CARD_W <= gridX + GuiTheme.LABEL_W) return;
        if (x >= gridX + gridW) return;
        outline(g, x + 6, y + 6, GuiTheme.CARD_W - 12, GuiTheme.CARD_H - 12, 0x30FFFFFF);
    }

    /**
     * 扩展词条应该显示在哪一行（ri）。
     *   rows 顺序：ri 0 = 10 分，ri 1 = 20 分，ri 2 = 30 分，ri 3 = 支援
     *   进阶（0 分）和 20 分扩展 → ri 1
     *   30 分、50 分扩展      → ri 2
     */
    private static int advRowOf(Contract c) {
        int s = c.score();
        if (s >= 30) return 2;
        return 1;
    }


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

    @Override
        public boolean mouseClicked(double mx, double my, int button) {
        // —— 底部按钮优先处理（避免被卡片/拖动抢走）——
        int cyBtn = bottomY + (GuiTheme.BOTTOM_H - 16) / 2;

        if (inRect(mx, my, pageX + 70, cyBtn, 40, 16)) {
            selected.clear();
            return true;
        }
        if (inRect(mx, my, pageX + pageW - 76, cyBtn, 72, 16)) {
            confirm();
            return true;
        }

        // 标签页
        int tx = gridX;
        for (int i = 0; i < TABS.length; i++) {
            if (inRect(mx, my, tx, leftY, 40, 14)) {
                tabIdx = i;
                return true;
            }
            tx += 42;
        }

        // 左侧按钮
        int bx = leftX + 6;
        int bw = leftW - 12;
        int by = leftY + 6 + 14 + 22 + 16;
        if (inRect(mx, my, bx, by, bw, 16)) {
            if (this.minecraft != null) this.minecraft.setScreen(new MapPreviewScreen(this));
            return true;
        }
        by += 18;
        if (inRect(mx, my, bx, by, bw, 16)) {
            if (this.minecraft != null) this.minecraft.setScreen(new EnemyIntelScreen(this));
            return true;
        }

        // 卡片
        if (hoveredRow >= 0 && hoveredCol >= 0) {
            Contract c = contractAt(hoveredRow, hoveredCol);
            if (c != null) {
                if (button == 0) {
                    if (isGroupLocked(c)) return true;

                    boolean adding = !selected.contains(c.id());

                    // ---- 规则 2：进阶系统需要 520 分才能选择 ----
                    if (adding && ContractRegistry.isAdv(c.effect())
                            && !ContractRegistry.advUnlocked(ContractRegistry.mainScore(selected))) {
                        flash("需要 " + ContractRegistry.ADV_UNLOCK_SCORE + " 分才能解锁进阶系统");
                        return true;
                    }

                    // ---- 规则 3：选了任意进阶词条，才开放新约 ----
                    if (adding && ContractRegistry.isNewPact(c.effect())
                            && !ContractRegistry.newPactUnlocked(selected)) {
                        flash("请先选择一个进阶词条");
                        return true;
                    }

                    // ---- 规则 1：主词条总分不能超过 980（新约是额外加分，不占额度）----
                    if (adding && ContractRegistry.isMainContract(c.effect())
                            && ContractRegistry.mainScore(selected) + c.score() > ContractRegistry.SCORE_CAP) {
                        flash("风险分已达上限 " + ContractRegistry.SCORE_CAP);
                        return true;
                    }

                    if (!selected.add(c.id())) selected.remove(c.id());
                } else if (button == 1) {
                    selected.remove(c.id());
                }
                return true;
            }
        }

        int cy = bottomY + (GuiTheme.BOTTOM_H - 16) / 2;

        // 清空
        if (inRect(mx, my, pageX + 70, cy, 40, 16)) {
            selected.clear();
            return true;
        }

        // 确认
        if (inRect(mx, my, pageX + pageW - 76, cy, 72, 16)) {
            if (onDone != null) onDone.accept(new ArrayList<>(selected));
            if (this.minecraft != null) this.minecraft.setScreen(parent);
            return true;
        }

        // 拖动
        if (inRect(mx, my, gridX, gridY, gridW, gridH)) {
            dragging = true;
            dragStartX = (float) mx;
            dragStartY = (float) my;
            dragStartScrollX = scrollX;
            dragStartScrollY = scrollY;
            return true;
        }

        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            // 用增量累加，避免"鼠标拖到屏幕边缘就拉不动"的问题：
            // 直接对 scroll 做累加，而不是用绝对位移（绝对位移的最大值受屏幕宽度限制）
            scrollX = clampX(scrollX + (float) dx);
            scrollY = clampY(scrollY + (float) dy);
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
    public boolean mouseScrolled(double mx, double my, double scrollXParam, double scrollYParam) {
        if (inRect(mx, my, gridX, gridY, gridW, gridH)) {
            // 滚轮：默认横向滚动（内容宽度远大于可视宽度，横向才是主要需求）
            // 按住 Ctrl 时改纵向
            boolean ctrl = net.minecraft.client.gui.screens.Screen.hasControlDown();
            double amount = (scrollYParam != 0) ? scrollYParam : scrollXParam;
            if (ctrl) {
                scrollY = clampY(scrollY - (float) amount * 20f);
            } else {
                scrollX = clampX(scrollX - (float) amount * 40f);
            }
            return true;
        }
        return super.mouseScrolled(mx, my, scrollXParam, scrollYParam);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // ← → 横向滚动
        if (keyCode == 263) {          // LEFT
            scrollX = clampX(scrollX + 24f);
            return true;
        }
        if (keyCode == 262) {          // RIGHT
            scrollX = clampX(scrollX - 24f);
            return true;
        }
        if (keyCode == 265) {          // UP
            scrollY = clampY(scrollY + 16f);
            return true;
        }
        if (keyCode == 264) {          // DOWN
            scrollY = clampY(scrollY - 16f);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    /** 确认：保存合约，然后进入地图参数界面 */
    private void confirm() {
        if (onDone != null) onDone.accept(new ArrayList<>(selected));
        if (this.minecraft != null) {
            this.minecraft.setScreen(new MapPreviewScreen(this));
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) this.minecraft.setScreen(parent);
    }

    protected void rebuildWidgets() {}
    public boolean shouldRunNarration() { return false; }
    public void handleDelayedNarration() {}
    @Override public boolean isPauseScreen() { return true; }

    /** 已选中的合约（供外部读取） */
    public List<String> selectedIds() {
        return new ArrayList<>(selected);
    }
}
