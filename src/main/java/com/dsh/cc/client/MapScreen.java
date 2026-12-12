package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;

import java.util.ArrayList;
import java.util.List;

/**
 * 游戏内地图（实时）。
 *
 * 显示内容：
 *   - 以玩家为中心的区域生物群系俯视图（按 BlockPos 采样 surface 高度对应的群系颜色）
 *   - 玩家位置（白点，带朝向）
 *   - 周围敌对生物（红点）/ 中立（黄点）/ 其他玩家（绿点）
 *   - 坐标、维度、生物群系名称、当前生效词条摘要
 *
 * 性能：每帧不重新采样，采样结果缓存，只在玩家移动超过阈值或手动刷新时重算。
 */
public class MapScreen extends Screen {

    /** 采样半径（方块） */
    private static final int RADIUS = 96;
    /** 每个采样点代表的方块数（越大越粗糙，但更快） */
    private static final int SAMPLE_STEP = 4;
    /** 采样网格边长 = RADIUS*2/SAMPLE_STEP */
    private static final int GRID = RADIUS * 2 / SAMPLE_STEP;

    /** 群系颜色缓存：key = biome ResourceLocation */
    private static final java.util.Map<ResourceLocation, Integer> BIOME_COLORS = new java.util.HashMap<>();

    private final Screen parent;

    private int pageX, pageY, pageW, pageH;
    private int mapX, mapY, mapW, mapH;

    /** 群系颜色网格（GRID x GRID），null 表示该格无数据 */
    private final int[] biomeGrid = new int[GRID * GRID];
    private boolean gridReady = false;
    /** 上次采样时的玩家位置 */
    private BlockPos lastSamplePos = null;

    /** 实体列表缓存（每 10 tick 刷新） */
    private final List<Entity> nearby = new ArrayList<>();
    private int entRefreshCounter = 0;

    /** 悬停提示用 */
    private String hoverBiome = null;

    public MapScreen(Screen parent) {
        super(Component.literal("地图"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (this.minecraft == null) this.minecraft = Minecraft.getInstance();
        super.init();
        gridReady = false;
        lastSamplePos = null;
    }

    // ======================= 渲染 =======================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        var font = mc.font;
        Player player = mc.player;

        // 面板几何
        pageX = GuiTheme.MARGIN;
        pageY = GuiTheme.MARGIN;
        pageW = this.width - GuiTheme.MARGIN * 2;
        pageH = this.height - GuiTheme.MARGIN * 2;

        g.fill(0, 0, this.width, this.height, 0xCC000000);
        g.fill(pageX, pageY, pageX + pageW, pageY + pageH, GuiTheme.C_PANEL);
        outline(g, pageX, pageY, pageW, pageH, GuiTheme.C_PANEL_EDGE);

        // 标题栏
        g.fill(pageX, pageY, pageX + pageW, pageY + GuiTheme.TITLE_H, 0xFF241A15);
        g.drawString(font, "地  图", pageX + 8, pageY + 7, GuiTheme.C_TEXT, false);

        // 返回
        int bx = pageX + pageW - 50;
        boolean backHover = ContractScreen.inRect(mouseX, mouseY, bx, pageY + 3, 42, 16);
        g.fill(bx, pageY + 3, bx + 42, pageY + 19, backHover ? 0xFF5A2A22 : 0xFF2A2119);
        outline(g, bx, pageY + 3, 42, 16, GuiTheme.C_PANEL_EDGE);
        g.drawString(font, "返回", bx + 12, pageY + 7, backHover ? 0xFFFF9C8F : GuiTheme.C_TEXT_MUTED, false);

        if (player == null || mc.level == null) {
            g.drawString(font, "未进入世界", pageX + 10, pageY + GuiTheme.TITLE_H + 10,
                    GuiTheme.C_TEXT_DIM, false);
            return;
        }

        int infoH = 52;
        mapX = pageX + 6;
        mapY = pageY + GuiTheme.TITLE_H + 4;
        mapW = pageW - 12;
        mapH = pageH - GuiTheme.TITLE_H - infoH - 12;

        // 群系网格：玩家移动超过 16 格才重采样
        if (!gridReady || lastSamplePos == null || lastSamplePos.distSqr(player.blockPosition()) > 16 * 16) {
            sampleBiomes(player);
            gridReady = true;
            lastSamplePos = player.blockPosition();
        }

        drawBiomeMap(g, player);

        // 实体点
        refreshEntities(mc, player);
        drawEntities(g, player);

        // 玩家点
        drawPlayer(g, player);

        // 坐标/维度/群系
        drawInfo(g, font, player, mc);

        // 图例
        drawLegend(g, font);
    }

    /** 采样玩家周围的生物群系颜色 */
    private void sampleBiomes(Player player) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        BlockPos center = player.blockPosition();
        for (int gz = 0; gz < GRID; gz++) {
            for (int gx = 0; gx < GRID; gx++) {
                int bx = center.getX() + (gx - GRID / 2) * SAMPLE_STEP;
                int bz = center.getZ() + (gz - GRID / 2) * SAMPLE_STEP;
                try {
                    // 用玩家当前 Y 采样群系（简单可靠，避免 heightmap 在未加载区块上的问题）
                    var holder = mc.level.getBiome(new BlockPos(bx, center.getY(), bz));
                    ResourceLocation id = null;
                    try {
                        id = mc.level.registryAccess()
                                .registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                                .getKey(holder.value());
                    } catch (Throwable ignored) {
                    }
                    biomeGrid[gz * GRID + gx] = biomeColor(holder.value(), id);
                } catch (Throwable t) {
                    biomeGrid[gz * GRID + gx] = 0xFF1E1712;
                }
            }
        }
    }

    /** 群系颜色：按群系 id 的路径关键字推断（避免依赖 Biome 的温度 API，1.20.4 版本差异大） */
    private static int biomeColor(Biome biome, ResourceLocation id) {
        if (id != null) {
            Integer cached = BIOME_COLORS.get(id);
            if (cached != null) return cached;
        }

        String path = (id == null) ? "" : id.getPath();
        int color;

        if (path.contains("ocean") || path.contains("river"))                color = 0xFF2C5D8C;
        else if (path.contains("deep_dark"))                                 color = 0xFF1B2430;
        else if (path.contains("desert") || path.contains("badlands"))       color = 0xFFD9C07A;
        else if (path.contains("beach") || path.contains("stony_shore"))     color = 0xFFE8DCB0;
        else if (path.contains("snow") || path.contains("frozen") || path.contains("ice") || path.contains("grove"))
                                                                             color = 0xFFEDF6FB;
        else if (path.contains("jungle") || path.contains("bamboo"))         color = 0xFF2E7D32;
        else if (path.contains("swamp") || path.contains("mangrove"))        color = 0xFF4E6B3A;
        else if (path.contains("nether") || path.contains("crimson") || path.contains("warped") || path.contains("basalt") || path.contains("soul"))
                                                                             color = 0xFF8B2020;
        else if (path.contains("end"))                                       color = 0xFFB39DDB;
        else if (path.contains("mushroom"))                                  color = 0xFF9C7B8C;
        else if (path.contains("lush") || path.contains("cherry") || path.contains("meadow"))
                                                                             color = 0xFF5BAA63;
        else if (path.contains("dripstone") || path.contains("cave") || path.contains("lush_caves"))
                                                                             color = 0xFF6B5B4B;
        else if (path.contains("savanna"))                                   color = 0xFFA8A83E;
        else if (path.contains("taiga"))                                     color = 0xFF3E5F45;
        else if (path.contains("forest") || path.contains("dark"))           color = 0xFF3F7A3F;
        else if (path.contains("plains") || path.contains("meadow"))         color = 0xFF6FA24F;
        else if (path.contains("hills") || path.contains("windswept") || path.contains("mountain"))
                                                                             color = 0xFF9AA0A0;
        else                                                                  color = 0xFF5E8C46;

        if (id != null) BIOME_COLORS.put(id, color);
        return color;
    }

    /** 画群系俯视图 */
    private void drawBiomeMap(GuiGraphics g, Player player) {
        if (mapW <= 0 || mapH <= 0) return;

        g.fill(mapX, mapY, mapX + mapW, mapY + mapH, 0xFF0B0806);
        outline(g, mapX, mapY, mapW, mapH, GuiTheme.C_PANEL_EDGE);

        // 把 GRID 网格按比例画进 mapW x mapH（保持正方形居中）
        int size = Math.min(mapW - 4, mapH - 4);
        int ox = mapX + (mapW - size) / 2;
        int oy = mapY + (mapH - size) / 2;

        float cell = size / (float) GRID;
        for (int gz = 0; gz < GRID; gz++) {
            for (int gx = 0; gx < GRID; gx++) {
                int c = biomeGrid[gz * GRID + gx];
                if (c == 0) continue;
                int x0 = ox + (int) (gx * cell);
                int y0 = oy + (int) (gz * cell);
                int x1 = ox + (int) ((gx + 1) * cell) + 1;
                int y1 = oy + (int) ((gz + 1) * cell) + 1;
                g.fill(x0, y0, x1, y1, c);
            }
        }
    }

    /** 每 10 tick 刷新附近实体 */
    private void refreshEntities(Minecraft mc, Player player) {
        if (entRefreshCounter++ % 10 != 0) return;
        nearby.clear();
        if (mc.level == null) return;
        try {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e == player) continue;
                if (e.distanceToSqr(player) > (double) RADIUS * RADIUS * 4) continue;
                if (!(e instanceof LivingEntity)) continue;
                nearby.add(e);
                if (nearby.size() > 200) break;
            }
        } catch (Throwable ignored) {
        }
    }

    /** 画实体点 */
    private void drawEntities(GuiGraphics g, Player player) {
        int size = Math.min(mapW - 4, mapH - 4);
        int ox = mapX + (mapW - size) / 2;
        int oy = mapY + (mapH - size) / 2;
        float pxPerBlock = size / (float) (RADIUS * 2);

        for (Entity e : nearby) {
            double dx = e.getX() - player.getX();
            double dz = e.getZ() - player.getZ();
            if (Math.abs(dx) > RADIUS || Math.abs(dz) > RADIUS) continue;

            int sx = ox + (int) ((dx + RADIUS) * pxPerBlock);
            int sy = oy + (int) ((dz + RADIUS) * pxPerBlock);

            int color;
            if (e instanceof Enemy) color = 0xFFFF4A4A;            // 敌对
            else if (e instanceof Player) color = 0xFF4AFF7A;      // 玩家
            else if (e instanceof Mob) color = 0xFFFFD24A;         // 中立/动物
            else continue;

            g.fill(sx - 1, sy - 1, sx + 2, sy + 2, color);
        }
    }

    /** 画玩家点 + 朝向 */
    private void drawPlayer(GuiGraphics g, Player player) {
        int size = Math.min(mapW - 4, mapH - 4);
        int ox = mapX + (mapW - size) / 2;
        int oy = mapY + (mapH - size) / 2;
        float pxPerBlock = size / (float) (RADIUS * 2);

        int cx = ox + (int) (RADIUS * pxPerBlock);
        int cy = oy + (int) (RADIUS * pxPerBlock);

        // 朝向指示线
        double yaw = Math.toRadians(player.getYRot());
        // Minecraft: yaw 0 = +Z(南)，顺时针
        double dirX = -Math.sin(yaw);
        double dirZ = Math.cos(yaw);
        for (int i = 1; i <= 6; i++) {
            int tx = cx + (int) (dirX * i);
            int ty = cy + (int) (dirZ * i);
            g.fill(tx, ty, tx + 1, ty + 1, 0xFFFFFFFF);
        }

        // 玩家点（白圈）
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFFFFFFFF);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFF1A6FE0);
    }

    /** 底部信息区 */
    private void drawInfo(GuiGraphics g, net.minecraft.client.gui.Font font, Player player, Minecraft mc) {
        int ix = pageX + 6;
        int iy = pageY + pageH - 50;
        int iw = pageW - 12;

        g.fill(ix, iy, ix + iw, iy + 46, 0xFF231B16);
        outline(g, ix, iy, iw, 46, GuiTheme.C_PANEL_EDGE);

        BlockPos pos = player.blockPosition();
        g.drawString(font, String.format("坐标  X %d  Y %d  Z %d", pos.getX(), pos.getY(), pos.getZ()),
                ix + 6, iy + 5, GuiTheme.C_TEXT, false);

        // 所在群系
        String biomeName = "未知";
        try {
            var biome = mc.level.getBiome(pos);
            ResourceLocation id = mc.level.registryAccess()
                    .registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                    .getKey(biome.value());
            biomeName = id == null ? "未知" : id.getPath();
        } catch (Throwable ignored) {
        }
        g.drawString(font, "群系  " + biomeName, ix + 6, iy + 17, 0xFF9FD4FF, false);

        String dim = player.level().dimension().location().getPath();
        g.drawString(font, "维度  " + dim, ix + 6, iy + 29, GuiTheme.C_TEXT_MUTED, false);

        // 右侧：附近敌人统计
        int hostiles = 0, neutrals = 0;
        for (Entity e : nearby) {
            if (e instanceof Enemy) hostiles++;
            else if (e instanceof Mob) neutrals++;
        }
        String stat = "附近 敌对 " + hostiles + " · 中立 " + neutrals;
        g.drawString(font, stat, ix + iw - font.width(stat) - 6, iy + 5, 0xFFFF9C8F, false);

        // 当前生效词条的敌人强化摘要
        String enh = "敌人强化：" + enhanceSummary();
        if (font.width(enh) > iw - 12) enh = font.plainSubstrByWidth(enh, iw - 14);
        g.drawString(font, enh, ix + iw - font.width(enh) - 6, iy + 17, 0xFFFFB3AA, false);

        String hint = "半径 " + RADIUS + " 格 · 每 " + SAMPLE_STEP + " 格采样";
        g.drawString(font, hint, ix + iw - font.width(hint) - 6, iy + 29, GuiTheme.C_TEXT_DIM, false);
    }

    /** 敌人强化摘要（读客户端镜像） */
    private static String enhanceSummary() {
        StringBuilder sb = new StringBuilder();
        double hp = ClientRunState.multiplier(Effect.ENEMY_HP);
        double atk = ClientRunState.multiplier(Effect.ENEMY_ATK);
        double spd = ClientRunState.multiplier(Effect.ENEMY_SPD);
        Contract armor = ClientRunState.firstOf(Effect.ENEMY_ARMOR);
        if (hp != 1.0) sb.append("生命×").append(fmt(hp)).append(' ');
        if (atk != 1.0) sb.append("攻击×").append(fmt(atk)).append(' ');
        if (spd != 1.0) sb.append("移速×").append(fmt(spd)).append(' ');
        if (armor != null) sb.append("护甲+").append((int) armor.value()).append(' ');
        if (ClientRunState.has(Effect.ELITE)) sb.append("精英 ");
        if (ClientRunState.has(Effect.ADV_HP_ATK)) sb.append("进阶 ");
        return sb.length() == 0 ? "无" : sb.toString().trim();
    }

    private static String fmt(double v) {
        return String.format("%.2f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** 图例 */
    private void drawLegend(GuiGraphics g, net.minecraft.client.gui.Font font) {
        int y = mapY + 4;
        int x = mapX + 4;
        int w = 74;
        g.fill(x, y, x + w, y + 40, 0xC0201710);
        outline(g, x, y, w, 40, 0xFF3A2E24);

        int[] colors = {0xFFFF4A4A, 0xFFFFD24A, 0xFF4AFF7A, 0xFFFFFFFF};
        String[] labels = {"敌对", "中立", "玩家", "你"};
        for (int i = 0; i < 4; i++) {
            int ly = y + 4 + i * 9;
            g.fill(x + 4, ly + 2, x + 7, ly + 5, colors[i]);
            g.drawString(font, labels[i], x + 11, ly, GuiTheme.C_TEXT_MUTED, false);
        }
    }

    // ======================= 交互 =======================

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int bx = pageX + pageW - 50;
        if (ContractScreen.inRect(mx, my, bx, pageY + 3, 42, 16)) {
            Minecraft.getInstance().setScreen(parent);
            return true;
        }
        // 点击地图区域：强制重采样
        if (ContractScreen.inRect(mx, my, mapX, mapY, mapW, mapH)) {
            gridReady = false;
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    protected void rebuildWidgets() {
        // 不需要原版控件
    }

    public boolean shouldRunNarration() {
        return false;
    }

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
