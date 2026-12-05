package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 环境：夜视支援 / 迷雾提示 / 贫瘠 / 禁附 / 赤裸。全部靠实体 tick + 交互事件驱动。
 */
public final class EnvironmentEvents {

    private EnvironmentEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;
        if (p.level().getGameTime() % 20 != 0) return;

        // 夜视支援
        if (RunManager.has(p, Effect.SUP_NIGHTVISION)
                && !p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION)) {
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.NIGHT_VISION,
                    Integer.MAX_VALUE, 0, false, false));
        }

        // 迷雾：失明（视野压缩到最短）
        if (RunManager.has(p, Effect.FOG)) {
            var bl = p.getEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
            if (bl == null || bl.getDuration() < 60) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.BLINDNESS, 100, 0, false, false));
            }
        }

        // 饥饿：按倍率额外扣饱食度（1.5x / 1.75x / 2.0x）
        if (RunManager.has(p, Effect.HUNGER) && p.level().getGameTime() % 40 == 0) {
            double mult = RunManager.multiplier(p, Effect.HUNGER);
            var food = p.getFoodData();
            // 自然消耗是 4 tick 1 点，这里 40 tick 基础算 10 点
            float extra = (float) ((mult - 1.0) * 1.0);
            if (extra > 0) {
                if (food.getSaturationLevel() > extra) {
                    food.setSaturation(food.getSaturationLevel() - extra);
                } else {
                    float rest = extra - food.getSaturationLevel();
                    food.setSaturation(0f);
                    if (food.getFoodLevel() > 0) {
                        food.setFoodLevel((int) Math.max(0, food.getFoodLevel() - Math.ceil(rest)));
                    }
                }
            }
        }

        // 黑暗：持续失明
        if (RunManager.has(p, Effect.DARK)) {
            var bl = p.getEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
            if (bl == null || bl.getDuration() < 200) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.BLINDNESS, 300, 0, false, false));
            }
        }

        // 赤裸：按档位禁止穿对应部位
        //   I   → 头盔
        //   II  → 头盔 + 裤子
        //   III → 全部
        if (p.level().getGameTime() % 10 == 0) {
            var naked = RunManager.firstOf(p, Effect.NAKED);
            if (naked != null) {
                int lv = (int) naked.value();          // 1 / 2 / 3
                var armor = p.getInventory().armor;

                // armor 索引：0=脚 1=腿 2=胸 3=头
                for (int i = 0; i < armor.size(); i++) {
                    boolean forbid = switch (i) {
                        case 3 -> lv >= 1;   // 头盔
                        case 1 -> lv >= 2;   // 裤子
                        case 2 -> lv >= 3;   // 胸甲
                        case 0 -> lv >= 3;   // 靴子
                        default -> false;
                    };
                    if (!forbid) continue;

                    var st = armor.get(i);
                    if (st.isEmpty()) continue;
                    armor.set(i, net.minecraft.world.item.ItemStack.EMPTY);
                    p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                            "§c[赤裸] " + st.getHoverName().getString() + " 被摧毁"), true);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled()) return;
        var level = event.getLevel();
        Player p = event.getPlayer();
        if (p == null) return;

        var state = event.getState();

        // 贫瘠：矿物 50% 挖了不掉
        if (RunManager.has(p, Effect.ORE) && isOre(state)
                && level.getRandom().nextBoolean()) {
            event.setCanceled(true);
            return;
        }

        // 禁附：禁止破坏附魔台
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
