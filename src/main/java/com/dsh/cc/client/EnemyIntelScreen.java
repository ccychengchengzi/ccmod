package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry.Effect;
import com.dsh.cc.RunManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 敌方情报页：列出全部敌人与当前数值（随合约实时变化）。
 */
public class EnemyIntelScreen extends Screen {

    private record Enemy(String name, String dim, int hp, String atk, int armor, String note) {}

    private static final List<Enemy> ENEMIES = List.of(
            new Enemy("僵尸",     "主世界", 20,  "3",      2, ""),
            new Enemy("骷髅",     "主世界", 20,  "箭 1-4", 0, "远程"),
            new Enemy("苦力怕",   "主世界", 20,  "爆炸 49", 0, "自爆拆家"),
            new Enemy("蜘蛛",     "主世界", 16,  "2",      0, "可爬墙"),
            new Enemy("末影人",   "末地",   40,  "7",      0, "受击瞬移"),
            new Enemy("女巫",     "主世界", 26,  "药水",   0, "中毒/虚弱/缓慢"),
            new Enemy("烈焰人",   "下界",   20,  "火球 5", 0, "点燃"),
            new Enemy("僵尸猪灵", "下界",   20,  "8",      0, "群体仇恨"),
            new Enemy("凋灵骷髅", "下界",   20,  "8",      0, "凋零"),
            new Enemy("猪灵",     "下界",   16,  "5",      0, ""),
            new Enemy("掠夺者",   "主世界", 24,  "弩 4",   0, "远程"),
            new Enemy("卫道士",   "主世界", 24,  "13",     0, "破盾"),
            new Enemy("唤魔者",   "主世界", 24,  "尖牙 6", 0, "召唤卫道士"),
            new Enemy("恶魂",     "下界",   10,  "火球 17", 0, "远程"),
            new Enemy("幻翼",     "主世界", 20,  "2",      0, "夜行"),
            new Enemy("铁傀儡",   "主世界", 100, "15",     0, "愤怒后敌对")
    );

    private final Screen parent;
    private int pageX, pageY, pageW, pageH;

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
        var player = mc.player;          // 主菜单里为 null，下面全部空安全

        g.fill(0, 0, this.width, this.height, 0x99000000);
        g.fill(pageX, pageY, pageX + pageW, pageY + pageH, GuiTheme.C_PANEL);
        outline(g, pageX, pageY, pageW, pageH, GuiTheme.C_PANEL_EDGE);

        g.fill(pageX, pageY, pageX + pageW, pageY + GuiTheme.TITLE_H, 0xFF241A15);
        g.drawString(font, "敌 方 情 报", pageX + 8, pageY + 7, GuiTheme.C_TEXT, false);
        g.drawString(font, "共 " + ENEMIES.size() + " 种", pageX + 100, pageY + 7, GuiTheme.C_TEXT_MUTED, false);

        int bx = pageX + pageW - 50;
        boolean backHover = ContractScreen.inRect(mouseX, mouseY, bx, pageY + 3, 42, 16);
        g.fill(bx, pageY + 3, bx + 42, pageY + 19, backHover ? 0xFF5A2A22 : 0xFF2A2119);
        outline(g, bx, pageY + 3, 42, 16, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "返回", bx + 12, pageY + 7, backHover ? 0xFFFF9C8F : GuiTheme.C_TEXT_MUTED, false);

        int cy = pageY + GuiTheme.TITLE_H + 6;

        // 当前生效的敌人强化
        int bx0 = pageX + 6;
        boolean any = false;
        for (Effect e : new Effect[]{Effect.ENEMY_HP, Effect.ENEMY_ARMOR, Effect.ENEMY_ATK, Effect.ENEMY_SPD}) {
            if (player == null || !RunManager.has(player, e)) continue;
            any = true;
            double mul = player == null ? 1.0 : RunManager.multiplier(player, e);
            String tag = switch (e) {
                case ENEMY_HP -> "生命 +" + Math.round((mul - 1) * 100) + "%";
                case ENEMY_ARMOR -> "护甲 +" + (int) mul;
                case ENEMY_ATK -> "攻击 +" + Math.round((mul - 1) * 100) + "%";
                default -> "移速 +" + Math.round((mul - 1) * 100) + "%";
            };
            int w = font.width(tag) + 12;
            g.fill(bx0, cy, bx0 + w, cy + 12, 0xFF2A1512);
            outline(g, bx0, cy, w, 12, 0xFF5A2A2A);
            g.drawString(font, tag, bx0 + 6, cy + 3, 0xFFFFB3AA, false);
            bx0 += w + 4;
        }
        if (any) cy += 16;

        // 敌人卡片网格
        int cols = Math.max(2, Math.min(4, (pageW - 12) / 130));
        int cardW = (pageW - 12 - (cols - 1) * 6) / cols;
        int cardH = 30;
        double hpMul = player == null ? 1.0 : RunManager.multiplier(player, Effect.ENEMY_HP);
        int armorAdd = (player != null && RunManager.has(player, Effect.ENEMY_ARMOR)) ? 8 : 0;
        double atkMul = player == null ? 1.0 : RunManager.multiplier(player, Effect.ENEMY_ATK);
        double spdMul = player == null ? 1.0 : RunManager.multiplier(player, Effect.ENEMY_SPD);

        for (int i = 0; i < ENEMIES.size(); i++) {
            Enemy e = ENEMIES.get(i);
            int col = i % cols;
            int row = i / cols;
            int x = pageX + 6 + col * (cardW + 6);
            int y = cy + row * (cardH + 5);

            if (y + cardH > pageY + pageH - 8) break;

            g.fill(x, y, x + cardW, y + cardH, 0xFF120E0B);
            outline(g, x, y, cardW, cardH, 0xFF2E231C);

            g.drawString(font, e.name(), x + 4, y + 3, GuiTheme.C_TEXT, false);
            g.drawString(font, e.dim(), x + cardW - font.width(e.dim()) - 4, y + 3, GuiTheme.C_TEXT_DIM, false);

            String hpTxt = hpMul > 1.0
                    ? e.hp() + "->" + Math.round(e.hp() * hpMul)
                    : String.valueOf(e.hp());
            int hpColor = hpMul > 1.0 ? 0xFFFF7A6B : GuiTheme.C_TEXT_MUTED;
            g.drawString(font, "生命 " + hpTxt, x + 4, y + 14, hpColor, false);

            String atkTxt = atkMul > 1.0 && e.atk().matches("\\d+")
                    ? e.atk() + "->" + Math.round(Integer.parseInt(e.atk()) * atkMul)
                    : e.atk();
            g.drawString(font, "攻 " + atkTxt, x + 4, y + 22, GuiTheme.C_TEXT_MUTED, false);

            if (armorAdd > 0) {
                g.drawString(font, "甲 " + armorAdd, x + 60, y + 22, 0xFFFF7A6B, false);
            } else if (spdMul > 1.0) {
                g.drawString(font, "速 +" + Math.round((spdMul - 1) * 100) + "%", x + 60, y + 22, 0xFFFF7A6B, false);
            }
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

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        ContractScreen.outline(g, x, y, w, h, color);
    }
}
