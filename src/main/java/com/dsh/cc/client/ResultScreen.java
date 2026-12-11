package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.RunStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 结算画面（参考明日方舟危机合约）。
 *
 * 左：徽章 / 危机等级 / 剩余生命 / 已处理合约网格
 * 右：参战玩家（按造成伤害排名，显示皮肤头像）
 */
public final class ResultScreen extends Screen {

    /** 右侧参战者信息 */
    public static final class Fighter {
        public final UUID uuid;
        public final String name;
        public final float damage;
        public final int deaths;

        public Fighter(UUID uuid, String name, float damage, int deaths) {
            this.uuid = uuid;
            this.name = name;
            this.damage = damage;
            this.deaths = deaths;
        }
    }

    private final List<Contract> chosen = new ArrayList<>();
    private final List<Fighter> fighters = new ArrayList<>();

    private int totalScore = 0;
    private int survivors = 1;
    private int stage = 1;

    private float reveal = 0f;

    public ResultScreen(List<Contract> chosen) {
        super(Component.literal("\u884c\u52a8\u7ed3\u7b97"));
        this.chosen.addAll(chosen);
        for (Contract c : chosen) this.totalScore += c.score();
        this.minecraft = Minecraft.getInstance();
    }

    public ResultScreen withFighters(List<Fighter> list) {
        this.fighters.clear();
        this.fighters.addAll(list);
        // 存活人数：死亡次数为 0 的玩家
        this.survivors = 0;
        for (Fighter f : fighters) {
            if (f.deaths == 0) survivors++;
        }
        if (survivors > 10) survivors = 10;   // 生命图标最多画 10 个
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

    public void handleDelayedNarration() {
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
        int W = this.width, H = this.height;

        g.fill(0, 0, W, H, 0xF0080605);

        int pw = Math.min(660, W - 40);
        int ph = Math.min(420, H - 40);
        int px = (W - pw) / 2;
        int py = (H - ph) / 2;

        g.fill(px, py, px + pw, py + ph, 0xF0161311);
        outline(g, px, py, pw, ph, 0xFF3A2C24);
        g.fill(px, py, px + pw, py + 1, 0xFFE8B04B);

        int leftW = pw * 2 / 5;
        renderLeft(g, font, px, py, leftW, ph);
        renderRight(g, font, px + leftW, py, pw - leftW, ph);

        // 退出按钮
        int bw = 120, bh = 22;
        int bx = (W - bw) / 2, by = py + ph - bh - 8;
        boolean hover = inRect(mx, my, bx, by, bw, bh);
        g.fill(bx, by, bx + bw, by + bh, hover ? 0xFFE8B04B : 0xFF4A3628);
        outline(g, bx, by, bw, bh, 0xFFE8B04B);
        String t = "\u9000\u51fa";
        g.drawString(font, t, bx + (bw - font.width(t)) / 2, by + 7, 0xFF10100C, false);

        // 底部总分
        String sc = "\u98ce\u9669\u5206 " + totalScore;
        g.drawString(font, sc, px + 8, py + ph - 16, 0xFFE8B04B, false);
    }

    // ---- 左：合约信息 ----

    private void renderLeft(GuiGraphics g, net.minecraft.client.gui.Font font,
                            int px, int py, int w, int h) {
        int cx = px + w / 2;

        int by = py + 20;
        g.blit(GuiTheme.DIAMOND_RED, cx - 8, by, 0, 0, 16, 16, 16, 16);
        g.fill(cx - 28, by + 7, cx - 10, by + 9, 0xFFE8B04B);
        g.fill(cx + 10, by + 7, cx + 28, by + 9, 0xFFE8B04B);

        int ty = by + 22;
        String name = "\u5371 \u673a \u5408 \u7ea6";
        g.drawString(font, name, cx - font.width(name) / 2, ty, 0xFFE8B04B, false);

        int ly = ty + 20;
        String stageTxt = "\u5371\u673a\u7b49\u7ea7";
        g.drawString(font, stageTxt, cx - font.width(stageTxt) / 2, ly, GuiTheme.C_TEXT_MUTED, false);
        String lv = String.valueOf(stage);
        g.drawString(font, lv, cx - font.width(lv) / 2, ly + 11, 0xFFE8B04B, true);

        int sy = ly + 34;
        String sTxt = "\u5269\u4f59 \u751f \u547d";
        g.drawString(font, sTxt, cx - font.width(sTxt) / 2, sy, GuiTheme.C_TEXT_MUTED, false);

        int hpX = cx - (survivors * 10) / 2;
        for (int i = 0; i < survivors; i++) {
            g.fill(hpX + i * 10, sy + 13, hpX + i * 10 + 6, sy + 21, 0xFFE0574A);
        }
        if (survivors == 0) {
            String dead = "\u5168\u706d";
            g.drawString(font, dead, cx - font.width(dead) / 2, sy + 13, 0xFF6D6055, false);
        }

        int gy = sy + 32;
        String gTxt = "\u5df2\u5904\u7406\u5408\u7ea6";
        g.drawString(font, gTxt, px + 10, gy, GuiTheme.C_TEXT_MUTED, false);

        int cell = 18, gap = 3;
        int cols = Math.max(1, (w - 20) / (cell + gap));
        int gridY = gy + 13;
        for (int i = 0; i < chosen.size(); i++) {
            int r = i / cols, c = i % cols;
            int x = px + 10 + c * (cell + gap);
            int y = gridY + r * (cell + gap);
            if (y + cell > py + h - 30) break;

            Contract ct = chosen.get(i);
            boolean red = isExt(ct.effect());
            g.fill(x, y, x + cell, y + cell, red ? 0xFF3A1512 : 0xFF1E2A33);
            outline(g, x, y, cell, cell, red ? 0xFFE0574A : 0xFF3D9FE0);

            String n = ct.name().substring(0, 1);
            g.drawString(font, n, x + (cell - font.width(n)) / 2, y + 5, 0xFFE8DCC8, false);
        }
    }

    // ---- 右：参战者（按伤害排名）----

    private void renderRight(GuiGraphics g, net.minecraft.client.gui.Font font,
                             int px, int py, int w, int h) {
        String title = "\u6218 \u65f7 \u7edf \u8ba1";
        g.drawString(font, title, px + (w - font.width(title)) / 2, py + 8, 0xFFE8B04B, false);

        int rowH = 34;
        int startY = py + 26;

        for (int i = 0; i < fighters.size(); i++) {
            Fighter f = fighters.get(i);
            int y = startY + i * rowH;
            if (y + rowH > py + h - 34) break;

            int x = px + 8;

            // 排名
            String rank = String.valueOf(i + 1);
            int rankColor = switch (i) {
                case 0 -> 0xFFE8B04B;
                case 1 -> 0xFFC8C8D0;
                case 2 -> 0xFFC08A5A;
                default -> GuiTheme.C_TEXT_MUTED;
            };
            g.drawString(font, rank, x, y + 10, rankColor, false);

            // 皮肤头像
            int headX = x + 14;
            drawHead(g, f, headX, y + 3, 24);

            // 名字
            String nm = f.name;
            if (font.width(nm) > 90) nm = font.plainSubstrByWidth(nm, 88);
            g.drawString(font, nm, headX + 30, y + 5,
                    f.deaths == 0 ? 0xFFE8DCC8 : 0xFF6D6055, false);

            // 伤害
            String dmg = String.format("%.0f", f.damage);
            g.drawString(font, dmg, headX + 30, y + 17, 0xFFE0574A, false);

            // 阵亡标记
            if (f.deaths > 0) {
                String dead = "\u00d7" + f.deaths;
                g.drawString(font, dead, px + w - font.width(dead) - 8, y + 10, 0xFF6D6055, false);
            }
        }

        if (fighters.isEmpty()) {
            String none = "\u65e0 \u53c2 \u6218 \u8bb0 \u5f55";
            g.drawString(font, none, px + (w - font.width(none)) / 2, py + h / 2,
                    GuiTheme.C_TEXT_DIM, false);
        }
    }

    /** 画玩家皮肤头（通过反射取皮肤纹理，兼容各版本 API 差异） */
    private void drawHead(GuiGraphics g, Fighter f, int x, int y, int size) {
        try {
            if (this.minecraft == null) {
                g.fill(x, y, x + size, y + size, 0xFF2A3A45);
                return;
            }

            net.minecraft.resources.ResourceLocation skin = null;

            // 本地玩家
            if (this.minecraft.player != null
                    && this.minecraft.player.getUUID().equals(f.uuid)) {
                skin = reflectSkin(this.minecraft.player);
            }

            // 其他玩家
            if (skin == null && this.minecraft.getConnection() != null) {
                var entry = this.minecraft.getConnection().getPlayerInfo(f.uuid);
                if (entry != null) skin = reflectSkin(entry);
            }

            if (skin == null) {
                g.fill(x, y, x + size, y + size, 0xFF2A3A45);
                return;
            }
            drawFace(g, skin, x, y, size);
        } catch (Throwable ignored) {
            g.fill(x, y, x + size, y + size, 0xFF2A3A45);
        }
    }

    /** 反射调用 getSkinTextureLocation / getSkinLocation */
    private static net.minecraft.resources.ResourceLocation reflectSkin(Object obj) {
        if (obj == null) return null;
        for (String mn : new String[]{"getSkinTextureLocation", "getSkinLocation", "skinLocation"}) {
            try {
                var m = obj.getClass().getMethod(mn);
                Object r = m.invoke(obj);
                if (r instanceof net.minecraft.resources.ResourceLocation rl) return rl;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** 画 8x8 脸 + 帽子层（缩放到 size） */
    private static void drawFace(GuiGraphics g, net.minecraft.resources.ResourceLocation skin,
                                 int x, int y, int size) {
        g.blit(skin, x, y, size, size, 8f, 8f, 8, 8, 64, 64);
        g.blit(skin, x, y, size, size, 40f, 8f, 8, 8, 64, 64);
    }

    // ======================= 输入 =======================

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        if (this.minecraft == null) return false;

        int W = this.width, H = this.height;
        int pw = Math.min(660, W - 40);
        int ph = Math.min(420, H - 40);
        int px = (W - pw) / 2;
        int py = (H - ph) / 2;

        int bw = 120, bh = 22;
        int bx = (W - bw) / 2, by = py + ph - bh - 8;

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

    private static boolean isExt(com.dsh.cc.ContractRegistry.Effect e) {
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
}
