package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/**
 * 直接创建世界并进入游戏（不经过原版建世界界面）。
 *
 * 基于 WorldOpenFlows#createFreshLevel：
 *   mc.createWorldOpenFlows().createFreshLevel(name, settings, options, worldGen, parent)
 */
public final class WorldLauncher {

    private static final org.slf4j.Logger LOG = com.dsh.cc.ContingencyContract.LOG;

    private WorldLauncher() {}

    public static void create(Minecraft mc) {
        if (mc == null) return;

        // 用 WorldOptions 里玩家设的值（没有就用默认）
        String worldName = com.dsh.cc.WorldOptions.worldName;
        if (worldName == null || worldName.isBlank()) worldName = "新的世界";

        int gmIdx = com.dsh.cc.WorldOptions.gameMode;
        GameType gameType = switch (gmIdx) {
            case 1 -> GameType.CREATIVE;
            default -> GameType.SURVIVAL;
        };
        boolean hardcore = gmIdx == 2;

        Difficulty diff = switch (com.dsh.cc.WorldOptions.difficulty) {
            case 0 -> Difficulty.PEACEFUL;
            case 1 -> Difficulty.EASY;
            case 3 -> Difficulty.HARD;
            default -> Difficulty.NORMAL;
        };

        boolean allowCommands = com.dsh.cc.WorldOptions.cheats;

        // 避免重名
        String finalName = worldName;
        int suffix = 1;
        try {
            while (mc.getLevelSource().levelExists(finalName) && suffix < 100) {
                finalName = worldName + " (" + suffix + ")";
                suffix++;
            }
        } catch (Throwable ignored) {
        }

        try {
            GameRules rules = new GameRules();
            LevelSettings settings = new LevelSettings(
                    finalName,
                    gameType,
                    hardcore,
                    diff,
                    allowCommands,
                    rules,
                    WorldDataConfiguration.DEFAULT);

            // 种子
            WorldOptions options;
            String seed = com.dsh.cc.WorldOptions.seed;
            if (seed != null && !seed.isBlank()) {
                long seedVal;
                try {
                    seedVal = Long.parseLong(seed.trim());
                } catch (Throwable t) {
                    seedVal = seed.trim().hashCode();
                }
                options = new WorldOptions(seedVal, true, false);
            } else {
                options = WorldOptions.defaultWithRandomSeed();
            }

            LOG.info("[危机合约] 创建世界: {} / {} / {}", finalName, gameType, diff);

            mc.createWorldOpenFlows().createFreshLevel(
                    finalName,
                    settings,
                    options,
                    WorldPresets::createNormalWorldDimensions,
                    mc.screen);

            LOG.info("[危机合约] createFreshLevel 已调用");
        } catch (Throwable t) {
            LOG.error("[危机合约] 创建世界失败", t);
            try {
                mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            } catch (Throwable ignored) {
            }
        }
    }
}
