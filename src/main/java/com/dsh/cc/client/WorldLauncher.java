package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * 直接创建世界并进入游戏（不经过原版建世界界面）。
 *
 * 已验证的 1.20.4 API：
 *   LevelSettings(String, GameType, boolean, Difficulty, boolean, GameRules, WorldDataConfiguration)
 *   WorldOptions(long seed, boolean generateStructures, boolean generateBonusChest)
 *   WorldOpenFlows.createFreshLevel(String, LevelSettings, WorldOptions,
 *                                   Function<RegistryAccess, WorldDimensions>, Screen)
 */
public final class WorldLauncher {

    private static final org.slf4j.Logger LOG = com.dsh.cc.ContingencyContract.LOG;

    private WorldLauncher() {}

    public static void create(Minecraft mc) {
        if (mc == null) return;

        try {
            // ---- 世界名 ----
            String baseName = com.dsh.cc.WorldOptions.worldName;
            if (baseName == null || baseName.isBlank()) baseName = "新的世界";
            String worldName = uniqueName(mc, baseName);

            // ---- 游戏模式 ----
            int gmIdx = com.dsh.cc.WorldOptions.gameMode;
            GameType gameType = (gmIdx == 1) ? GameType.CREATIVE : GameType.SURVIVAL;
            boolean hardcore = (gmIdx == 2);

            // ---- 难度 ----
            Difficulty difficulty = switch (com.dsh.cc.WorldOptions.difficulty) {
                case 0 -> Difficulty.PEACEFUL;
                case 1 -> Difficulty.EASY;
                case 3 -> Difficulty.HARD;
                default -> Difficulty.NORMAL;
            };

            // ---- 游戏规则（必须 setDefaults，否则规则为空）----
            GameRules rules = new GameRules();
            rules.setAllDefaults();

            LevelSettings settings = new LevelSettings(
                    worldName,
                    gameType,
                    hardcore,
                    difficulty,
                    com.dsh.cc.WorldOptions.cheats,
                    rules,
                    WorldDataConfiguration.DEFAULT);

            // ---- 种子 ----
            WorldOptions options;
            String seedStr = com.dsh.cc.WorldOptions.seed;
            if (seedStr != null && !seedStr.isBlank()) {
                long seedVal = parseSeed(seedStr.trim());
                boolean structures = com.dsh.cc.WorldOptions.structures;
                options = new WorldOptions(seedVal, structures, false);
            } else {
                options = WorldOptions.defaultWithRandomSeed()
                        .withStructures(com.dsh.cc.WorldOptions.structures);
            }

            LOG.info("[危机合约] 创建世界 name={} mode={} diff={} hardcore={}",
                    worldName, gameType, difficulty, hardcore);

            mc.createWorldOpenFlows().createFreshLevel(
                    worldName,
                    settings,
                    options,
                    WorldPresets::createNormalWorldDimensions,
                    mc.screen);

            LOG.info("[危机合约] createFreshLevel 调用成功");

        } catch (Throwable t) {
            LOG.error("[危机合约] 创建世界失败", t);
            try {
                mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            } catch (Throwable ignored) {
            }
        }
    }

    /** 解析种子：纯数字用 long，其它用 hashCode（与 MC 一致） */
    private static long parseSeed(String s) {
        try {
            return Long.parseLong(s);
        } catch (Throwable ignored) {
        }
        return s.hashCode();
    }

    /** 避免重名 */
    private static String uniqueName(Minecraft mc, String base) {
        String name = base;
        int n = 1;
        try {
            while (mc.getLevelSource().levelExists(name) && n < 1000) {
                name = base + " (" + n + ")";
                n++;
            }
        } catch (Throwable ignored) {
        }
        return name;
    }
}
