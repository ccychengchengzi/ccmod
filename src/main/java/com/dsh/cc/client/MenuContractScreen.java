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
            // 0=支援行  1..4 = 10/20/30/40 分档
            this.tier = (score <= 0) ? 0 : Math.max(1, Math.min(3, score / 10));
        }
    }

    private static final class Slot {
        final String group;
        /**
         * 每个档位可以有多个词条（同分数互斥组，如 np20 = 肌无力I/神射手/护盾I）。
         * 下标 0 = 支援行，1..3 = 10/20/30 分档。
         */
        final List<Contract>[] byScore;

        @SuppressWarnings("unchecked")
        Slot(String group) {
            this.group = group;
            this.byScore = new List[4];
            for (int i = 0; i < 4; i++) this.byScore[i] = new ArrayList<>();
        }

        /** 该档位的主词条（第一个），没有返回 null */
        Contract primary(int tier) {
            List<Contract> l = byScore[tier];
            return l.isEmpty() ? null : l.get(0);
        }

        /** 该档位有几个词条 */
        int count(int tier) {
            return byScore[tier].size();
        }

        /** 整组是否为空 */
        boolean isEmpty() {
            for (List<Contract> l : byScore) if (!l.isEmpty()) return false;
            return true;
        }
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
    /** 互斥组占用的总列数（每组按"同档最多成员数"累加） */
    private int groupCols = 0;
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
    /** 当前鼠标悬停的合约（比 (row,col) 更精确，支持同组并排多张卡） */
    private Contract hoveredContract = null;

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
        // 顺序：10 / 20 / 30 / 40 分档，最后是支援行（tier=0）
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

        // ---- 列顺序 ----
        // 核心目标：让每一行都"没有大片空白"。
        //
        // 分三类：
        //   A. 纯支援组（只有负分成员）→ 只在第 4 行(支援行)出现，应集中放在最右
        //   B. 混合组（既有正分又有负分，如 nighttime）→ 正常参与 3 档排序
        //   C. 普通组 → 按最高档位降序，再按最低档位降序
        List<Map.Entry<String, List<Contract>>> orderedGroups = new ArrayList<>(byGroup.entrySet());
        orderedGroups.sort((a, b) -> {
            boolean supOnlyA = isPureSupportGroup(a.getValue());
            boolean supOnlyB = isPureSupportGroup(b.getValue());
            if (supOnlyA != supOnlyB) return supOnlyA ? 1 : -1;     // 纯支援组排最后

            int ta = maxTierOf(a.getValue());
            int tb = maxTierOf(b.getValue());
            if (ta != tb) return Integer.compare(tb, ta);           // 档位高的在前

            // 同最高档位：最低档位高的在前（2~3 档组 排在 1~3 档组 之前），
            // 让"缺低档"的组集中在左侧，"满 3 档"的组集中在右侧，减少行内空洞
            int minTierA = minTierOf(a.getValue());
            int minTierB = minTierOf(b.getValue());
            if (minTierA != minTierB) return Integer.compare(minTierB, minTierA);

            int na = a.getValue().size();
            int nb = b.getValue().size();
            if (na != nb) return Integer.compare(nb, na);

            int minA = a.getValue().stream().mapToInt(Contract::score).min().orElse(0);
            int minB = b.getValue().stream().mapToInt(Contract::score).min().orElse(0);
            return Integer.compare(minA, minB);
        });

        // ---- 2. 为每个互斥组建列（一列 = 一个 group）----
        for (Map.Entry<String, List<Contract>> en : orderedGroups) {
            Slot s = new Slot(en.getKey());
            for (Contract c : en.getValue()) {
                int sc = (c.score() < 0) ? 0 : Math.max(1, Math.min(3, c.score() / 10));
                s.byScore[sc].add(c);          // 同档多位成员都放进去，不再互相覆盖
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

        // 互斥组总列宽：每组占"同档最多成员数"列
        groupCols = 0;
        for (Slot s : slots) groupCols += slotColSpan(s);

        // ---- 4. 扩展词条：||| 右侧，按【固定顺序】排列 ----
        // 顺序（左 → 右）：
        //   1. np20   肌无力I / 神射手        （20 分互斥，横向并排）
        //   2. npshield 护盾I / 护盾II         （上下对齐同一列）
        //   3. np30   肌无力II / 缩小 / 乏力 / 复活（30 分互斥，复活在最右）
        advList.sort((a, b) -> {
            int oa = newPactOrder(a);
            int ob = newPactOrder(b);
            if (oa != ob) return Integer.compare(oa, ob);
            // 同组内按分数升序（上/左 = 低分）
            return Integer.compare(a.score(), b.score());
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

        // 列数 = 互斥组总列宽 + 单档词条列 + (||| 1 列) + 扩展区列宽
        int perCard = GuiTheme.CARD_W + GuiTheme.GAP;
        int maxCols = groupCols + maxSingleCols;
        if (!advContracts.isEmpty()) {
            maxCols += 1 + extCols();   // ||| 分隔 + 扩展区
        }
        contentW = maxCols * perCard;
        com.dsh.cc.ContingencyContract.LOG.info("[CC] groups={} groupCols={} singles={} ext={} maxCols={} contentW={} gridW={}",
                slots.size(), groupCols, maxSingleCols, extCols(), maxCols, contentW, gridW);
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

        // 每帧重置悬停状态，避免鼠标移开后仍"记住"上一次的卡片
        hoveredRow = -1;
        hoveredCol = -1;
        hoveredContract = null;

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
                g.blit(GuiTheme.tierDiamond(row.tier), gridX + 2, y + 14, 0, 0, 16, 16, 16, 16);
                String lab = String.valueOf(row.score);
                g.drawString(font, lab, gridX + 4 + (16 - font.width(lab)) / 2, y + 18, 0xFF04121C, false);
            }

            // ===== 1) 互斥组列 =====
            // 一个组占的列宽 = 该组内「同一档位最多有几个词条」
            int col = 0;
            for (Slot slot : slots) {
                List<Contract> list = slot.byScore[row.tier];
                int span = slotColSpan(slot);          // 本组需要几列（最多同档成员数）
                if (!list.isEmpty()) {
                    if (list.size() == 1) {
                        // 单个词条：占满整组宽度
                        int w = span * perCard - GuiTheme.GAP;
                        drawCardSized(g, font, list.get(0), baseX + col * perCard, y,
                                w, GuiTheme.CARD_H, mx, my, ri, col);
                    } else {
                        // 多个同档词条：横向平分
                        int cw = (span * perCard - GuiTheme.GAP - (list.size() - 1) * 2) / list.size();
                        for (int i = 0; i < list.size(); i++) {
                            drawCardSized(g, font, list.get(i),
                                    baseX + col * perCard + i * (cw + 2), y,
                                    cw, GuiTheme.CARD_H, mx, my, ri, col);
                        }
                    }
                }
                col += span;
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

            // ===== 3) 扩展区 =====
            // 布局规则：
            //   · 同一互斥组占「该组在同档位的成员数」列宽，多个成员横向并排
            //   · 护盾 I / II 这种跨档位的组，纵向对齐在同一列
            //   · 组顺序：进阶 → np20 → npshield → np30
            if (!extGroups.isEmpty()) {
                int extBase = groupCols + maxSingleCols;

                // 分隔符竖排（20 分行 + 30 分行）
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

                // 按"组"聚合：LinkedHashMap 保持 newPactOrder 的顺序
                List<String> groupOrder = new ArrayList<>();
                Map<String, List<Contract>> byEg = new LinkedHashMap<>();
                for (String key : extGroups) {
                    Contract ac = extByGroup.get(key);
                    if (ac == null) continue;
                    String eg = ac.group() != null ? ac.group() : ac.id();
                    if (!byEg.containsKey(eg)) {
                        byEg.put(eg, new ArrayList<>());
                        groupOrder.add(eg);
                    }
                    byEg.get(eg).add(ac);
                }

                int c2idx = extBase + 1;   // 跳过 ||| 的 1 列
                for (String eg : groupOrder) {
                    List<Contract> members = byEg.get(eg);

                    // 本行属于这个组的成员
                    List<Contract> rowMembers = new ArrayList<>();
                    for (Contract m : members) {
                        if (advRowOf(m) == ri) rowMembers.add(m);
                    }

                    // 组占几列 = 该组在"任意一行"中最多的成员数
                    int span = 1;
                    for (int r = 0; r <= 4; r++) {
                        int n = 0;
                        for (Contract m : members) if (advRowOf(m) == r) n++;
                        span = Math.max(span, n);
                    }

                    // 本行没有该组的成员 → 只推进列号，不绘制（避免空组参与后续计算）
                    if (rowMembers.isEmpty()) {
                        c2idx += span;
                        continue;
                    }

                    if (rowMembers.size() == 1) {
                        // 单个成员：占满组宽
                        int w = span * perCard - GuiTheme.GAP;
                        drawCardSized(g, font, rowMembers.get(0), baseX + c2idx * perCard, y,
                                w, GuiTheme.CARD_H, mx, my, ri, c2idx);
                    } else {
                        // 多个同档成员：横向平分
                        int cw = Math.max(8,
                                (span * perCard - GuiTheme.GAP - (rowMembers.size() - 1) * 2)
                                        / rowMembers.size());
                        for (int i = 0; i < rowMembers.size(); i++) {
                            drawCardSized(g, font, rowMembers.get(i),
                                    baseX + c2idx * perCard + i * (cw + 2), y,
                                    cw, GuiTheme.CARD_H, mx, my, ri, c2idx);
                        }
                    }
                    c2idx += span;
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
        // 直接记住被悬停的合约本身，避免"同组并排多张卡共用同一列号"导致永远只能选中第一个
        if (hover) { hoveredRow = ri; hoveredCol = col; hoveredContract = c; }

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

        // 统一的分数来源：总分（含支援负分）
        int total = score();
        int cur = ContractRegistry.mainScore(selected);     // 主词条分（进阶解锁判断用）
        int cap = ContractRegistry.SCORE_CAP;
        boolean atCap = total >= cap;

        g.drawString(font, "总计", pageX + 8, bottomY + 10, GuiTheme.C_TEXT_MUTED, false);
        // 达到上限时显示 "980+" 并变红
        String scoreTxt = atCap ? (cap + "+") : String.valueOf(total);
        g.drawString(font, scoreTxt, pageX + 32, bottomY + 8,
                atCap ? 0xFFFF6B6B : GuiTheme.tierColor(GuiTheme.scoreTier(total)), true);

        // 清空
        int cx = pageX + 70;
        int cy = bottomY + (GuiTheme.BOTTOM_H - 16) / 2;
        boolean hClear = inRect(mx, my, cx, cy, 40, 16);
        g.fill(cx, cy, cx + 40, cy + 16, hClear ? 0xFF4A1F18 : 0xFF2A2119);
        outline(g, cx, cy, 40, 16, hClear ? 0xFF8A3B32 : GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "清空", cx + 10, cy + 4, hClear ? 0xFFFF9C8F : GuiTheme.C_TEXT_MUTED, false);

        // 分数上限进度条：显示【总分】，达到 980 变红
        int barX = pageX + 118;
        int barY = bottomY + 6;
        int barW = 120;
        g.fill(barX, barY, barX + barW, barY + 5, 0xFF2A2119);
        int fillW = (int) (barW * Math.min(1.0, Math.max(0, total) / (double) cap));
        g.fill(barX, barY, barX + fillW, barY + 5,
                atCap ? 0xFFFF6B6B
                        : cur >= ContractRegistry.ADV_UNLOCK_SCORE ? 0xFFE8B04B : 0xFF6BA8E8);
        outline(g, barX, barY, barW, 5, 0xFF3A2E24);
        g.drawString(font, total + " / " + cap, barX + barW + 6, barY - 2,
                atCap ? 0xFFFF6B6B : GuiTheme.C_TEXT_MUTED, false);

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
        } else if (total >= cap) {
            hint = "已达上限 " + cap + " · 只能选支援（负分）";
            hintColor = 0xFFFF6B6B;
        } else {
            hint = "新约已开放 · 还可加 " + (cap - total) + " 分";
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

        // 1) 互斥组列：按每组的列宽（span）推进
        int c = col;
        for (Slot slot : slots) {
            int span = slotColSpan(slot);
            if (c < span) {
                List<Contract> list = slot.byScore[row.tier];
                if (list.isEmpty()) return null;
                if (list.size() == 1) return list.get(0);
                // 多成员：按列内偏移定位
                return slotAt(slot, row.tier, Math.min(c, list.size() - 1));
            }
            c -= span;
        }
        int idx = c;

        // 2) 单档词条列
        if (idx < maxSingleCols) {
            return singleAt(row.tier, idx);
        }
        idx -= maxSingleCols;

        // 3) 扩展区：按组的 span 递进
        if (!extGroups.isEmpty()) {
            if (idx == 0) return null;                      // ||| 占位
            int ec = idx - 1;
            for (List<Contract> members : extGroupsOf().values()) {
                int span = 1;
                for (int r = 0; r <= 4; r++) {
                    int n = 0;
                    for (Contract m : members) if (advRowOf(m) == r) n++;
                    span = Math.max(span, n);
                }
                if (ec < span) {
                    List<Contract> rowMembers = new ArrayList<>();
                    for (Contract m : members) if (advRowOf(m) == ri) rowMembers.add(m);
                    if (rowMembers.isEmpty()) return null;
                    if (rowMembers.size() == 1) return rowMembers.get(0);
                    return rowMembers.get(Math.min(ec, rowMembers.size() - 1));
                }
                ec -= span;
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

    /** 扩展区需要的总列数：每组的列宽 = 该组任意一行最多的成员数 */
    private int extCols() {
        int total = 0;
        for (List<Contract> members : extGroupsOf().values()) {
            int span = 1;
            for (int r = 0; r <= 4; r++) {
                int n = 0;
                for (Contract m : members) if (advRowOf(m) == r) n++;
                span = Math.max(span, n);
            }
            total += span;
        }
        return total;
    }

    /** 扩展词条按 group 聚合，保持 newPactOrder 的顺序 */
    private Map<String, List<Contract>> extGroupsOf() {
        Map<String, List<Contract>> out = new LinkedHashMap<>();
        for (String key : extGroups) {
            Contract ac = extByGroup.get(key);
            if (ac == null) continue;
            String eg = ac.group() != null ? ac.group() : ac.id();
            out.computeIfAbsent(eg, k -> new ArrayList<>()).add(ac);
        }
        return out;
    }

    /**
     * 扩展词条的显示顺序（左 → 右）。每个组占一列，互斥成员同列上下排列。
     *   0 = 进阶 I / II
     *   1 = 肌无力 I / II（同列）
     *   2 = 神射手
     *   3 = 护盾 I / II（同列）
     *   4 = 缩小
     *   5 = 乏力
     *   6 = 复活
     */
    private static int newPactOrder(Contract c) {
        if (c.effect() == ContractRegistry.Effect.ADV_HP_ATK
                || c.effect() == ContractRegistry.Effect.ADV_PLAYER) return 0;
        String g = c.group();
        if ("np_weakbag".equals(g)) return 1;
        if ("np_sniper".equals(g)) return 2;
        if ("npshield".equals(g)) return 3;
        if ("np_smallzombie".equals(g)) return 4;
        if ("np_fatiguew".equals(g)) return 5;
        if ("np_drevive".equals(g)) return 6;
        return 9;
    }

    /** 该组最低档位（1=10分, 2=20分, 3=30分）；支援组返回 0 */
    private static int minTierOf(List<Contract> group) {
        int min = Integer.MAX_VALUE;
        for (Contract c : group) {
            if (c.score() <= 0) continue;
            int t = Math.max(1, Math.min(3, c.score() / 10));
            min = Math.min(min, t);
        }
        return (min == Integer.MAX_VALUE) ? 0 : min;
    }

    /** 该组最高档位（1=10分, 2=20分, 3=30分）；支援组返回 0 */
    private static int maxTierOf(List<Contract> group) {
        int max = 0;
        for (Contract c : group) {
            if (c.score() <= 0) continue;
            int t = Math.max(1, Math.min(3, c.score() / 10));
            max = Math.max(max, t);
        }
        return max;
    }

    /**
     * 纯支援组：所有成员都是负分（只在第 4 行支援行出现）。
     * 这类组排在最右，避免第 1~3 行出现大片空白。
     */
    private static boolean isPureSupportGroup(List<Contract> group) {
        for (Contract c : group) {
            if (c.score() > 0) return false;   // 有正分成员 → 不是纯支援组
        }
        return !group.isEmpty();
    }

    /** 该组是否包含支援词条（负分或支援类效果） */
    private static boolean isSupportGroup(List<Contract> group) {
        for (Contract c : group) {
            if (c.isSupport() || c.score() < 0) return true;
        }
        return false;
    }

    /** 一个互斥组需要占几列：等于该组内"同一档位最多有几个词条" */
    private static int slotColSpan(Slot s) {
        int max = 1;
        for (int t = 0; t <= 3; t++) {
            max = Math.max(max, s.byScore[t].size());
        }
        return max;
    }

    /** 该组在某档位下的第 i 个词条（用于 hover 查询） */
    private static Contract slotAt(Slot s, int tier, int i) {
        if (tier < 0 || tier > 3) return null;
        List<Contract> l = s.byScore[tier];
        return (i >= 0 && i < l.size()) ? l.get(i) : null;
    }

    /** 取某 tier 的第 k 个单档词条（可能为 null） */
    private Contract singleAt(int tier, int k) {
        List<Contract> list = singleByTier.get(tier);
        if (list == null || k < 0 || k >= list.size()) return null;
        return list.get(k);
    }

    /**
     * 扩展词条应该显示在哪一行（ri）。
     *
     * rows 顺序（4 档后）：ri 0=10分, 1=20分, 2=30分, 3=40分, 4=支援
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

        // 卡片：优先用 render 时记录的确切合约（支持同组并排多张卡）
        Contract clicked = hoveredContract;
        if (clicked == null && hoveredRow >= 0 && hoveredCol >= 0) {
            clicked = contractAt(hoveredRow, hoveredCol);
        }
        if (clicked != null) {
            Contract c = clicked;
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

                // ---- 规则 1：加入后总分不能超过 980（负分不受限制）----
                if (adding && ContractRegistry.scoreAfterAdd(selected, c) < 0) {
                    flash("风险分已达上限 " + ContractRegistry.SCORE_CAP + "，无法再加 " + c.score() + " 分");
                    return true;
                }

                if (!selected.add(c.id())) selected.remove(c.id());
            } else if (button == 1) {
                selected.remove(c.id());
            }
            return true;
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
