package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 环境类效果：夜视支援 / 饥饿 / 赤裸 / 贫瘠 / 禁附。
 */
public final class EnvironmentEvents {

    private EnvironmentEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;

        long gt = p.level().getGameTime();
        if (gt % 20 != 0) return;

        // ---- 侦察支援：永久夜视 ----
        if (RunManager.has(p, Effect.SUP_NIGHTVISION)
                && !p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION)) {
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.NIGHT_VISION,
                    Integer.MAX_VALUE, 0, false, false));
        }

        // ---- 饥饿：额外的饱食度消耗 ----
        // 原版每 tick 消耗 exhaustion；这里每 20 tick 补一次额外消耗
        if (RunManager.has(p, Effect.HUNGER)) {
            double mult = RunManager.multiplier(p, Effect.HUNGER);   // 1.5 / 1.75 / 2.0
            float extra = (float) ((mult - 1.0) * 4.0f);             // 每秒最多 4 点
            if (extra > 0f) p.causeFoodExhaustion(extra);
        }

        // ---- 肌无力：锁定背包末尾 N 行（9 格/行），物品掉出 ----
        var weakBag = RunManager.firstOf(p, Effect.WEAK_BAG);
        if (weakBag != null) {
            int rows = (int) weakBag.value();          // 1 / 2
            int locked = rows * 9;
            var inv = p.getInventory();
            int hotbarStart = 0;
            // 主背包 9..35 是 3 行；锁掉末尾 locked 格
            int lockFrom = 36 - locked;
            if (lockFrom < 9) lockFrom = 9;

            for (int i = lockFrom; i < 36; i++) {
                ItemStack st = inv.getItem(i);
                if (st.isEmpty()) continue;
                inv.setItem(i, ItemStack.EMPTY);
                p.drop(st, false);
                p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "§c[肌无力] " + st.getHoverName().getString() + " 拿不动，掉了"), true);
            }
        }

        // ---- 赤裸：摧毁对应部位护甲 ----
        var naked = RunManager.firstOf(p, Effect.NAKED);
        if (naked != null) {
            int lv = (int) naked.value();     // 1 / 2 / 3
            var armor = p.getInventory().armor;

            // armor 索引：0=脚 1=腿 2=胸 3=头
            for (int i = 0; i < armor.size(); i++) {
                boolean forbid = switch (i) {
                    case 3 -> lv >= 1;    // 头盔
                    case 1 -> lv >= 2;    // 裤子
                    case 2, 0 -> lv >= 3; // 胸甲 + 靴子
                    default -> false;
                };
                if (!forbid) continue;

                ItemStack st = armor.get(i);
                if (st.isEmpty()) continue;

                armor.set(i, ItemStack.EMPTY);
                p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "§c[赤裸] " + st.getHoverName().getString() + " 被摧毁"), true);
            }
        }
    }

    // ======================= 贫瘠 =======================

    /**
     * 贫瘠：50% 概率挖矿石"什么都不掉"，但矿石必须正常消失。
     *
     * 已核对 NeoForge 1.20.4 源码：
     *   BlockEvent.BreakEvent 被取消 = "Canceling this event will prevent the Block from being broken"
     *   所以【绝对不能】只 setCanceled(true) —— 那会让矿石原地不动。
     *
     * 正确流程：
     *   1) setBlock(AIR, flag=3)：移除方块且不产生掉落、通知客户端同步
     *   2) setCanceled(true)：阻止原版后续的掉落/经验/统计逻辑
     *   3) setExpToDrop(0)：经验也不掉
     */
    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled()) return;
        Player p = event.getPlayer();
        if (p == null || p.level().isClientSide()) return;

        var state = event.getState();
        if (!isOre(state)) return;
        if (!RunManager.has(p, Effect.ORE)) return;
        if (p.getRandom().nextFloat() >= 0.5f) return;      // 50% 概率正常掉落

        net.minecraft.core.BlockPos pos = event.getPos();
        if (p.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            // flag 3 = 通知客户端 + 通知邻居；不触发掉落（掉落是 destroyBlock 的职责）
            sl.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        }

        event.setCanceled(true);      // 阻止原版再走一遍破坏/掉落流程
        event.setExpToDrop(0);        // 经验也不给

        p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "§8[贫瘠] 矿石碎裂了，什么也没留下"), true);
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

    // ======================= 禁附 =======================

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
