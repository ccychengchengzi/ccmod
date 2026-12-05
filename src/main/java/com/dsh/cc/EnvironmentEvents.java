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

        // 迷雾：给"盲视"效果模拟视野压缩（周期性续期，避免闪烁）
        if (RunManager.has(p, Effect.FOG)) {
            var blind = p.getEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
            // 盲视会让画面全黑，不适合；改用"黑暗"效果（降低亮度）
            var dark = p.getEffect(net.minecraft.world.effect.MobEffects.DARKNESS);
            if (dark == null || dark.getDuration() < 200) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.DARKNESS, 400, 0, false, false));
            }
            if (p.level().getGameTime() % 100 == 0) {
                ContractRegistry.Contract c = RunManager.firstOf(p, Effect.FOG);
                int dist = c != null ? (int) c.value() : 8;
                p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "§8[迷雾] 视野受限 " + dist + " 格"), true);
            }
        }

        // 空腹：额外消耗饥饿值（每 2 秒扣 1 点）
        if (RunManager.has(p, Effect.HUNGER) && p.level().getGameTime() % 40 == 0) {
            var food = p.getFoodData();
            if (food.getFoodLevel() > 0) {
                food.setFoodLevel(food.getFoodLevel() - 1);
            }
            if (food.getSaturationLevel() > 0.5f) {
                food.setSaturation(food.getSaturationLevel() - 0.5f);
            }
        }

        // 愤怒：把附近中立生物持续转为敌对
        if (RunManager.has(p, Effect.ANGER) && p.level().getGameTime() % 20 == 0) {
            for (var e : p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                    p.getBoundingBox().inflate(48))) {
                if (e instanceof net.minecraft.world.entity.monster.Enemy) continue;
                if (e instanceof net.minecraft.world.entity.animal.Animal) continue;
                try {
                    if (e instanceof net.minecraft.world.entity.NeutralMob nm) {
                        nm.setPersistentAngerTarget(p.getUUID());
                        nm.startPersistentAngerTimer();
                    }
                    e.setTarget(p);
                } catch (Throwable ignored) {
                }
            }
        }
        // 黑暗：持续 DARKNESS
        if (RunManager.has(p, Effect.DARK)) {
            var dk = p.getEffect(net.minecraft.world.effect.MobEffects.DARKNESS);
            if (dk == null || dk.getDuration() < 200) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.DARKNESS, 400, 1, false, false));
            }
        }

        // 赤裸：穿上就销毁（不再退回背包，避免刷物品）
        if (RunManager.has(p, Effect.NAKED) && p.level().getGameTime() % 10 == 0) {
            for (int i = 0; i < p.getInventory().armor.size(); i++) {
                var armor = p.getInventory().armor.get(i);
                if (armor.isEmpty()) continue;
                p.getInventory().armor.set(i, net.minecraft.world.item.ItemStack.EMPTY);
                p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "§c[赤裸] 盔甲被摧毁（" + armor.getHoverName().getString() + "）"), true);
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
