package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry;
import com.dsh.cc.ContractRegistry.Effect;
import com.dsh.cc.ContractRegistry.Contract;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * 敌方情报页：列出全部敌人与当前数值（随合约实时变化）。
 *
 * 数据分三类：
 *   HOSTILE  敌对生物（受全部敌人强化影响）
 *   NEUTRAL  中立生物（受"愤怒"影响才敌对）
 *   BOSS     首领（只受对应终局词条影响）
 */
public class EnemyIntelScreen extends Screen {

    /** 敌人类型：决定受哪些词条影响 */
    enum Kind {
        HOSTILE("敌对"),
        NEUTRAL("中立"),
        BOSS("首领");
        final String label;
        Kind(String label) { this.label = label; }
    }

    /**
     * 基础数值。atk 用 String 是因为部分敌人攻击是"箭 1-4"这类描述。
     * baseArmor 是原版护甲值，会被"重甲"叠加。
     */
    private record Enemy(String name, String dim, Kind kind,
                         int hp, String atk, int baseArmor, String note) {}

    private static final List<Enemy> ENEMIES = List.of(
            // ================= 主世界 · 敌对 =================
            new Enemy("僵尸",       "主世界", Kind.HOSTILE, 20,  "3",      2, "基础近战"),
            new Enemy("尸壳",       "主世界", Kind.HOSTILE, 20,  "3",      2, "攻击带饥饿"),
            new Enemy("溺尸",       "主世界", Kind.HOSTILE, 20,  "3",      2, "水陆两栖，可能持三叉戟"),
            new Enemy("骷髅",       "主世界", Kind.HOSTILE, 20,  "箭 1-4", 0, "远程弓箭"),
            new Enemy("流浪者",     "主世界", Kind.HOSTILE, 20,  "箭 1-4", 0, "箭矢带缓慢"),
            new Enemy("沼骸",       "主世界", Kind.HOSTILE, 20,  "箭 1-4", 0, "箭矢带中毒"),
            new Enemy("蜘蛛",       "主世界", Kind.HOSTILE, 16,  "2",      0, "可爬墙"),
            new Enemy("洞穴蜘蛛",   "主世界", Kind.HOSTILE, 12,  "2",      0, "攻击带中毒"),
            new Enemy("苦力怕",     "主世界", Kind.HOSTILE, 20,  "爆炸 49", 0, "自爆拆家"),
            new Enemy("女巫",       "主世界", Kind.HOSTILE, 26,  "药水",   0, "中毒/虚弱/缓慢"),
            new Enemy("史莱姆",     "主世界", Kind.HOSTILE, 16,  "2",      0, "分裂"),
            new Enemy("恶魂",       "主世界", Kind.HOSTILE, 10,  "火球 17", 0, "远程火球"),
            new Enemy("幻翼",       "主世界", Kind.HOSTILE, 20,  "2",      0, "夜行，会俯冲"),
            new Enemy("蠹虫",       "主世界", Kind.HOSTILE, 8,   "1",      0, "成群，破坏方块"),
            new Enemy("末影螨",     "主世界", Kind.HOSTILE, 8,   "2",      0, "投掷末影珍珠产生"),
            new Enemy("掠夺者",     "主世界", Kind.HOSTILE, 24,  "弩 4",   0, "远程弩箭"),
            new Enemy("卫道士",     "主世界", Kind.HOSTILE, 24,  "13",     0, "破盾，高伤"),
            new Enemy("唤魔者",     "主世界", Kind.HOSTILE, 24,  "尖牙 6", 0, "召唤卫道士/尖牙"),
            new Enemy("劫掠兽",     "主世界", Kind.HOSTILE, 100, "12",     0, "冲锋击退，破盾"),
            new Enemy("幻术师",     "主世界", Kind.HOSTILE, 32,  "箭 2-3", 0, "隐身分身"),
            new Enemy("溺尸·三叉戟","主世界", Kind.HOSTILE, 20,  "8",      2, "投掷三叉戟"),

            // ================= 下界 · 敌对 =================
            new Enemy("烈焰人",     "下界",   Kind.HOSTILE, 20,  "火球 5", 0, "点燃"),
            new Enemy("僵尸猪灵",   "下界",   Kind.HOSTILE, 20,  "8",      2, "群体仇恨"),
            new Enemy("凋灵骷髅",   "下界",   Kind.HOSTILE, 20,  "8",      0, "攻击带凋零"),
            new Enemy("猪灵",       "下界",   Kind.HOSTILE, 16,  "5",      0, "弩/剑"),
            new Enemy("猪灵蛮兵",   "下界",   Kind.HOSTILE, 50,  "7",      0, "金甲加成，高耐久"),
            new Enemy("恶魂",       "下界",   Kind.HOSTILE, 10,  "火球 17", 0, "远程火球"),
            new Enemy("疣猪兽",     "下界",   Kind.HOSTILE, 40,  "5",      0, "撞飞"),
            new Enemy("僵尸疣猪兽", "下界",   Kind.HOSTILE, 40,  "9",      0, "高伤，无群"),
            new Enemy("岩浆怪",     "下界",   Kind.HOSTILE, 16,  "4",      0, "分裂"),
            new Enemy("凋灵骷髅",   "下界",   Kind.HOSTILE, 20,  "8",      0, "凋零"),

            // ================= 末地 · 敌对 =================
            new Enemy("末影人",     "末地",   Kind.HOSTILE, 40,  "7",      0, "受击瞬移"),
            new Enemy("末影螨",     "末地",   Kind.HOSTILE, 8,   "2",      0, "投掷生成"),
            new Enemy("潜影贝",     "末地",   Kind.HOSTILE, 30,  "导弹 4", 0, "追踪导弹，漂浮"),
            new Enemy("末影龙",     "末地",   Kind.BOSS,    200, "头撞 15", 0, "终局首领"),

            // ================= 中立 =================
            new Enemy("铁傀儡",     "主世界", Kind.NEUTRAL, 100, "15",    0, "愤怒后敌对"),
            new Enemy("雪傀儡",     "主世界", Kind.NEUTRAL, 4,   "雪球",    0, "攻击无伤害"),
            new Enemy("狼",         "主世界", Kind.NEUTRAL, 8,   "3",      0, "狼群，可驯服"),
            new Enemy("狐狸",       "主世界", Kind.NEUTRAL, 10,  "3",      0, "会偷物品"),
            new Enemy("蜜蜂",       "主世界", Kind.NEUTRAL, 10,  "2",      0, "群攻，中毒"),
            new Enemy("熊猫",       "主世界", Kind.NEUTRAL, 20,  "6",      0, "主要靠坐"),
            new Enemy("羊驼",       "主世界", Kind.NEUTRAL, 15,  "3",      0, "吐口水"),
            new Enemy("流浪商人",   "主世界", Kind.NEUTRAL, 20,  "0",      0, "逃跑"),
            new Enemy("羊",         "主世界", Kind.NEUTRAL, 8,   "0",      0, "被动"),
            new Enemy("牛",         "主世界", Kind.NEUTRAL, 10,  "0",      0, "被动"),
            new Enemy("猪",         "主世界", Kind.NEUTRAL, 10,  "0",      0, "被动"),
            new Enemy("鸡",         "主世界", Kind.NEUTRAL, 4,   "0",      0, "被动"),
            new Enemy("马",         "主世界", Kind.NEUTRAL, 20,  "0",      0, "被动"),
            new Enemy("村民",       "主世界", Kind.NEUTRAL, 20,  "0",      0, "逃跑"),
            new Enemy("行商羊驼",   "主世界", Kind.NEUTRAL, 30,  "3",      0, "吐口水")
    );

    private final Screen parent;
    private int pageX, pageY, pageW, pageH;
    private int hoveredIndex = -1;
    private float scrollY = 0f;

    public EnemyIntelScreen(Screen parent) {
        super(Component.literal("敌方情报"));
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
        if (mc == null) return;
        var font = mc.font;
        Player player = mc.player;

        g.fill(0, 0, this.width, this.height, 0x99000000);
        g.fill(pageX, pageY, pageX + pageW, pageY + pageH, GuiTheme.C_PANEL);
        outline(g, pageX, pageY, pageW, pageH, GuiTheme.C_PANEL_EDGE);

        g.fill(pageX, pageY, pageX + pageW, pageY + GuiTheme.TITLE_H, 0xFF241A15);
        g.drawString(font, "敌 方 情 报", pageX + 8, pageY + 7, GuiTheme.C_TEXT, false);
        g.drawString(font, "共 " + ENEMIES.size() + " 种", pageX + 100, pageY + 7, GuiTheme.C_TEXT_MUTED, false);

        // 诊断行：直接暴露客户端镜像的真实状态（排查用，确认后就删）
        String diag = "同步:" + ClientRunState.ids().size() + "条"
                + (ClientRunState.inGrace() ? " 发育期" : " 生效中")
                + " | 精英倍率×" + ClientRunState.multiplier(Effect.ENEMY_HP);
        g.drawString(font, diag, pageX + 150, pageY + 7, 0xFF8FBF8F, false);

        int bx = pageX + pageW - 50;
        boolean backHover = ContractScreen.inRect(mouseX, mouseY, bx, pageY + 3, 42, 16);
        g.fill(bx, pageY + 3, bx + 42, pageY + 19, backHover ? 0xFF5A2A22 : 0xFF2A2119);
        outline(g, bx, pageY + 3, 42, 16, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "返回", bx + 12, pageY + 7, backHover ? 0xFFFF9C8F : GuiTheme.C_TEXT_MUTED, false);

        int cy = pageY + GuiTheme.TITLE_H + 6;

        // ================= 当前生效的敌人强化 =================
        cy = drawActiveEffects(g, font, player, cy);

        // ================= 敌人卡片网格（可滚动） =================
        hoveredIndex = -1;
        listTop = cy;
        listBottom = pageY + pageH - 6;

        // 裁剪，避免卡片画到标题栏/面板外
        g.enableScissor(pageX + 1, listTop, pageX + pageW - 1, listBottom);
        drawGrid(g, font, player, cy, mouseX, mouseY);
        g.disableScissor();

        // 滚动条
        drawScrollbar(g);
    }

    /** 面板内的列表可视区域 */
    private int listTop, listBottom;

    /** 内容总高度（渲染时计算，用于滚动） */
    private int contentHeight;

    private void drawScrollbar(GuiGraphics g) {
        if (contentHeight <= listBottom - listTop) return;
        int trackX = pageX + pageW - 5;
        int trackY = listTop;
        int trackH = listBottom - listTop;
        g.fill(trackX, trackY, trackX + 3, trackY + trackH, 0x40FFFFFF);

        float visible = listBottom - listTop;
        float ratio = visible / (float) contentHeight;
        int thumbH = Math.max(16, (int) (trackH * ratio));
        float maxScroll = Math.max(1, contentHeight - visible);
        int thumbY = trackY + (int) ((trackH - thumbH) * Math.min(1f, scrollY / maxScroll));
        g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFFE8B04B);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        int visible = listBottom - listTop;
        float maxScroll = Math.max(0, contentHeight - visible);
        this.scrollY = (float) Math.max(0, Math.min(maxScroll, this.scrollY - scrollY * 24));
        return true;
    }

    /**
     * 顶部横幅：列出当前生效的敌人强化，并给出实际叠乘后的数值。
     * 这里必须用 ClientRunState 的真实查询结果（服务端已同步过来），不能写死。
     */
    private int drawActiveEffects(GuiGraphics g, net.minecraft.client.gui.Font font, Player player, int cy) {
        if (player == null) {
            return cy;   // 主菜单里没有玩家，不显示
        }

        List<String> tags = new ArrayList<>();
        double hpMul = ClientRunState.multiplier(Effect.ENEMY_HP);
        double atkMul = ClientRunState.multiplier(Effect.ENEMY_ATK);
        double spdMul = ClientRunState.multiplier(Effect.ENEMY_SPD);
        Contract armor = ClientRunState.firstOf(Effect.ENEMY_ARMOR);

        if (hpMul != 1.0)  tags.add("生命 ×" + fmt(hpMul));
        if (atkMul != 1.0) tags.add("攻击 ×" + fmt(atkMul));
        if (spdMul != 1.0) tags.add("移速 ×" + fmt(spdMul));
        if (armor != null) tags.add("护甲 +" + (int) armor.value());
        if (ClientRunState.has(Effect.ADV_HP_ATK)) tags.add("进阶：生命/攻击 ×2");
        if (ClientRunState.has(Effect.ELITE))      tags.add("精英");
        if (ClientRunState.has(Effect.HUNTER))     tags.add("猎手");
        if (ClientRunState.has(Effect.HIGH_PRESSURE)) tags.add("高压");
        if (ClientRunState.has(Effect.REGEN))      tags.add("充血");

        if (tags.isEmpty()) {
            g.drawString(font, "当前无敌人强化词条", pageX + 6, cy + 1, GuiTheme.C_TEXT_DIM, false);
            return cy + 14;
        }

        int bx0 = pageX + 6;
        for (String tag : tags) {
            int w = font.width(tag) + 12;
            if (bx0 + w > pageX + pageW - 6) break;
            g.fill(bx0, cy, bx0 + w, cy + 12, 0xFF2A1512);
            outline(g, bx0, cy, w, 12, 0xFF5A2A2A);
            g.drawString(font, tag, bx0 + 6, cy + 3, 0xFFFFB3AA, false);
            bx0 += w + 4;
        }
        return cy + 16;
    }

    /** 敌人卡片网格：按 敌方/中立/首领 分节显示，支持纵向滚动 */
    private void drawGrid(GuiGraphics g, net.minecraft.client.gui.Font font, Player player,
                          int startY, int mouseX, int mouseY) {
        int cols = Math.max(2, Math.min(4, (pageW - 12) / 130));
        int cardW = (pageW - 12 - (cols - 1) * 6) / cols;
        int cardH = 34;

        // 真实生效倍率（一次算好，避免每张卡重复查询）
        double hpMul  = ClientRunState.multiplier(Effect.ENEMY_HP);
        double atkMul = ClientRunState.multiplier(Effect.ENEMY_ATK);
        double spdMul = ClientRunState.multiplier(Effect.ENEMY_SPD);
        int armorAdd  = 0;
        if (player != null) {
            Contract ac = ClientRunState.firstOf(Effect.ENEMY_ARMOR);
            if (ac != null) armorAdd = (int) ac.value();
        }
        boolean hunter = ClientRunState.has(Effect.HUNTER);

        int y = startY - (int) scrollY;   // 滚动偏移
        int idx = 0;
        for (Kind kind : Kind.values()) {
            // 分节标题
            g.drawString(font, "— " + kind.label + " —", pageX + 6, y, sectionColor(kind), false);
            y += 12;

            int col = 0;
            for (Enemy e : ENEMIES) {
                if (e.kind() != kind) continue;

                int x = pageX + 6 + col * (cardW + 6);

                // 只画可见范围内的卡（避免越界绘制）
                if (y + cardH >= listTop - 40 && y <= listBottom + 40) {
                    boolean hover = ContractScreen.inRect(mouseX, mouseY, x, y, cardW, cardH)
                            && mouseY >= listTop && mouseY <= listBottom;
                    if (hover) hoveredIndex = idx;
                    drawCard(g, font, e, x, y, cardW, cardH, hover,
                             hpMul, atkMul, spdMul, armorAdd, hunter);
                }

                idx++;
                col++;
                if (col >= cols) {
                    col = 0;
                    y += cardH + 5;
                }
            }
            if (col != 0) y += cardH + 5;   // 本节余下的半行
            y += 6;
        }

        // 记录内容总高度（供滚动条使用）
        contentHeight = (y + (int) scrollY) - startY;
    }

    private void drawCard(GuiGraphics g, net.minecraft.client.gui.Font font, Enemy e,
                          int x, int y, int w, int h, boolean hover,
                          double hpMul, double atkMul, double spdMul, int armorAdd, boolean hunter) {
        g.fill(x, y, x + w, y + h, hover ? 0xFF1A1410 : 0xFF120E0B);
        outline(g, x, y, w, h, hover ? 0xFF5A4A3A : 0xFF2E231C);

        // 标题行：名字 + 维度
        g.drawString(font, e.name(), x + 4, y + 3, GuiTheme.C_TEXT, false);
        g.drawString(font, e.dim(), x + w - font.width(e.dim()) - 4, y + 3, GuiTheme.C_TEXT_DIM, false);

        // 数值行 1：生命 / 攻击
        boolean bossOrNeutral = e.kind() != Kind.HOSTILE;

        String hpTxt;
        int hpColor;
        if (bossOrNeutral) {
            // 中立/首领不显示敌人强化折算（避免误导）
            hpTxt = String.valueOf(e.hp());
            hpColor = GuiTheme.C_TEXT_MUTED;
        } else if (hpMul > 1.0) {
            hpTxt = e.hp() + " → " + Math.round(e.hp() * hpMul);
            hpColor = 0xFFFF7A6B;
        } else {
            hpTxt = String.valueOf(e.hp());
            hpColor = GuiTheme.C_TEXT_MUTED;
        }
        g.drawString(font, "生命 " + hpTxt, x + 4, y + 15, hpColor, false);

        String atkTxt;
        int atkColor = GuiTheme.C_TEXT_MUTED;
        if (!bossOrNeutral && atkMul > 1.0 && e.atk().matches("\\d+")) {
            atkTxt = "攻 " + e.atk() + " → " + Math.round(Integer.parseInt(e.atk()) * atkMul);
            atkColor = 0xFFFF7A6B;
        } else {
            atkTxt = "攻 " + e.atk();
        }
        g.drawString(font, atkTxt, x + 4, y + 25, atkColor, false);

        // 数值行 2（右侧）：护甲 / 移速 / 猎手
        int rx = x + Math.max(70, w / 2);
        if (!bossOrNeutral && armorAdd > 0) {
            int total = e.baseArmor() + armorAdd;
            g.drawString(font, "甲 " + e.baseArmor() + " → " + total, rx, y + 15, 0xFFFF7A6B, false);
        } else {
            g.drawString(font, "甲 " + e.baseArmor(), rx, y + 15, GuiTheme.C_TEXT_DIM, false);
        }

        if (!bossOrNeutral && spdMul > 1.0) {
            g.drawString(font, "速 ×" + fmt(spdMul), rx, y + 25, 0xFFFF7A6B, false);
        } else if (!bossOrNeutral && hunter) {
            g.drawString(font, "索敌 +50%", rx, y + 25, 0xFFFF7A6B, false);
        }
    }

    private static int sectionColor(Kind kind) {
        return switch (kind) {
            case HOSTILE -> 0xFFFF9C8F;
            case NEUTRAL -> 0xFF9FD4FF;
            case BOSS -> 0xFFE8B04B;
        };
    }

    private static String fmt(double v) {
        return String.format("%.2f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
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

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        ContractScreen.outline(g, x, y, w, h, color);
    }
}
