package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.tags.BlockTags;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.LevelTickEvent;

/**
 * 环境类效果：
 *  - 迷雾：视距限制（客户端处理渲染，这里给提示）
 *  - 夜视支援
 *  - 贫瘠：矿物 50% 概率不掉
 *  - 禁附：用附魔台 / 铁砧时取消
 *
 * 只用 LevelTickEvent（1.20.4 确定存在），避免玩家 tick 事件兼容问题。
 */
public final class EnvironmentEvents {

    private EnvironmentEvents() {}

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        if (level.getGameTime() % 20 != 0) return;

        for (ServerPlayer sp : level.players()) {
            // 夜视支援：保底给夜视
            if (RunManager.has(sp, Effect.SUP_NIGHTVISION)) {
                if (!sp.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION)) {
                    sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.NIGHT_VISION,
                            Integer.MAX_VALUE, 0, false, false));
                }
            }

            // 迷雾：每 5 秒提示一次
            if (RunManager.has(sp, Effect.FOG) && level.getGameTime() % 100 == 0) {
                ContractRegistry.Contract c = RunManager.firstOf(sp, Effect.FOG);
                int dist = c != null ? (int) c.value() : 8;
                sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "§8[迷雾] 视野受限 " + dist + " 格"), true);
            }
        }
    }

    /** 贫瘠 + 禁附：方块破坏拦截 */
    @SubscribeEvent
    public static void onBlockBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        if (!(event.getPlayer() instanceof Player p)) return;

        var state = event.getState();

        // 贫瘠：矿物 50% 概率挖了也没用
        if (RunManager.has(p, Effect.ORE) && isOre(state)) {
            if (level.getRandom().nextBoolean()) {
                event.setCanceled(true);
            }
            return;
        }

        // 禁附：禁止破坏附魔台（变相禁用）
        if (RunManager.has(p, Effect.NO_ENCHANT)) {
            if (state.is(net.minecraft.world.level.block.Blocks.ENCHANTING_TABLE)) {
                event.setCanceled(true);
                p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "§c[禁附] 无法使用附魔台"), true);
            }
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

    /** 禁附：拦截打开附魔台 */
    @SubscribeEvent
    public static void onRightClickBlock(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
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
