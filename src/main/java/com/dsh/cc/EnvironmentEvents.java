package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerTickEvent;

/**
 * 环境类效果：
 *  - 夜视支援
 *  - 迷雾提示
 *  - 贫瘠：矿物 50% 概率挖了不掉
 *  - 禁附：禁止使用附魔台与铁砧
 */
public final class EnvironmentEvents {

    private EnvironmentEvents() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (level.getGameTime() % 20 != 0) continue;

            for (Player p : level.players()) {
                if (RunManager.has(p, Effect.SUP_NIGHTVISION)) {
                    if (!p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION)) {
                        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.NIGHT_VISION,
                                Integer.MAX_VALUE, 0, false, false));
                    }
                }

                if (RunManager.has(p, Effect.FOG) && level.getGameTime() % 100 == 0) {
                    ContractRegistry.Contract c = RunManager.firstOf(p, Effect.FOG);
                    int dist = c != null ? (int) c.value() : 8;
                    p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                            "§8[迷雾] 视野受限 " + dist + " 格"), true);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Player p = event.getPlayer();
        if (p == null) return;

        var state = event.getState();

        if (RunManager.has(p, Effect.ORE) && isOre(state) && level.getRandom().nextBoolean()) {
            event.setCanceled(true);
            return;
        }

        if (RunManager.has(p, Effect.NO_ENCHANT)
                && state.is(net.minecraft.world.level.block.Blocks.ENCHANTING_TABLE)) {
            event.setCanceled(true);
            p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§c[禁附] 无法破坏附魔台"), true);
        }
    }

    private static boolean isOre(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(BlockTags.COAL_ORES)
                || state.is(BlockTags.IRON_ORES)
                || state.is(BlockTags.GOLD_ORES)
                || state.is(BlockTags.DIAMOND_ORES)
                || state.is(BlockTags.EMERALD_ORES)
                || state.is(BlockTags.REDSTONE_ORES)
                || state.is(BlockTags.LAPIS_ORES)
                || state.is(BlockTags.COPPER_ORES);
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player p = event.getEntity();
        if (p.level().isClientSide()) return;
        if (!RunManager.has(p, Effect.NO_ENCHANT)) return;

        var state = event.getLevel().getBlockState(event.getPos());
        if (state.is(net.minecraft.world.level.block.Blocks.ENCHANTING_TABLE)
                || state.is(net.minecraft.world.level.block.Blocks.ANVIL)
                || state.is(net.minecraft.world.level.block.Blocks.CHIPPED_ANVIL)
                || state.is(net.minecraft.world.level.block.Blocks.DAMAGED_ANVIL)) {
            event.setCanceled(true);
            p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§c[禁附] 无法使用附魔台与铁砧"), true);
        }
    }
}
