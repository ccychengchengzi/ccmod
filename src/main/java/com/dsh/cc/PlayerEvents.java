package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 玩家侧事件：
 *  - 属性重施加（登录/重生/换维度）
 *  - 破甲（受伤倍率）
 *  - 疲劳（挖掘速度）
 *  - 禁疗（治疗量倍率）
 *  - 赤裸（禁止穿甲）
 *  - 封禁 / 铁胃（禁止特定食物）
 *  - 中毒（受伤后中毒）
 *  - 死亡（计数 / 极限模式判负 / 返魂之约复活）
 *  - 末影龙击杀结算
 */
public final class PlayerEvents {

    private PlayerEvents() {}

    // ======================= 生命周期 =======================

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        RunManager.reapply(event.getEntity());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        RunManager.reapply(event.getEntity());
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        RunManager.reapply(event.getEntity());
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        RunManager.reapply(event.getEntity());
    }

    // ======================= 战斗 =======================

    /** 破甲 + 中毒 */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;

        double mult = RunManager.multiplier(player, Effect.VULNERABLE);
        if (mult != 1.0) event.setAmount((float) (event.getAmount() * mult));

        // 记录受伤时间（充血用）
        TickEvents.markHurt(player);

        // 中毒：受伤后获得中毒 II 12 秒（掉到 1 点自动停）
        if (RunManager.has(player, Effect.POISON_HIT) && event.getAmount() > 0
                && !player.level().isClientSide()) {
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.POISON, 240, 1, false, true));
        }
    }

    /** 禁疗 */
    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        double mult = RunManager.multiplier(player, Effect.HEAL);
        if (mult != 1.0) event.setAmount((float) (event.getAmount() * mult));
    }

    /** 疲劳 */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        double mult = RunManager.multiplier(event.getEntity(), Effect.MINE);
        if (mult != 1.0) event.setNewSpeed(event.getNewSpeed() * (float) mult);
    }

    // ======================= 物品使用限制 =======================

    private static boolean isFood(ItemStack st) {
        return !st.isEmpty() && st.isEdible();
    }

    private static boolean isPotion(ItemStack st) {
        return st.is(Items.POTION) || st.is(Items.SPLASH_POTION)
                || st.is(Items.LINGERING_POTION);
    }

    private static boolean isGoldenApple(ItemStack st) {
        return st.is(Items.GOLDEN_APPLE) || st.is(Items.ENCHANTED_GOLDEN_APPLE);
    }

    private static boolean isRawFood(ItemStack st) {
        return st.is(Items.COOKED_BEEF) || st.is(Items.COOKED_PORKCHOP)
                || st.is(Items.COOKED_CHICKEN) || st.is(Items.COOKED_MUTTON)
                || st.is(Items.COOKED_RABBIT) || st.is(Items.COOKED_COD)
                || st.is(Items.COOKED_SALMON) || st.is(Items.BAKED_POTATO);
    }

    @SubscribeEvent
    public static void onItemUse(PlayerInteractEvent.RightClickItem event) {
        Player p = event.getEntity();
        if (p.level().isClientSide()) return;
        ItemStack st = event.getItemStack();

        // 封禁：金苹果 + 药水
        if (RunManager.has(p, Effect.BAN_CONSUME) && (isGoldenApple(st) || isPotion(st))) {
            event.setCanceled(true);
            p.displayClientMessage(Component.literal("§c[封禁] 无法使用该物品"), true);
            return;
        }

        // 铁胃：无法吃熟食
        if (RunManager.has(p, Effect.RAW_ONLY) && isFood(st) && isRawFood(st)) {
            event.setCanceled(true);
            p.displayClientMessage(Component.literal("§c[铁胃] 无法食用熟食"), true);
        }
    }

    /** 赤裸 + 禁附 + 夜视支援：服务端 tick 统一处理 */
    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.server.ServerTickEvent.Post event) {
        for (var level : event.getServer().getAllLevels()) {
            if (level.getGameTime() % 10 != 0) continue;
            for (Player p : level.players()) {
                // 赤裸：脱护甲
                if (RunManager.has(p, Effect.NAKED)) {
                    for (int i = 0; i < p.getInventory().armor.size(); i++) {
                        ItemStack armor = p.getInventory().armor.get(i);
                        if (armor.isEmpty()) continue;
                        p.getInventory().armor.set(i, ItemStack.EMPTY);
                        if (!p.getInventory().add(armor)) p.drop(armor, false);
                        p.displayClientMessage(Component.literal("§c[赤裸] 无法穿戴护甲"), true);
                    }
                }
                // 夜视支援
                if (RunManager.has(p, Effect.SUP_NIGHTVISION)
                        && !p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION)) {
                    p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.NIGHT_VISION,
                            Integer.MAX_VALUE, 0, false, false));
                }
            }
        }
    }

    // ======================= 死亡 =======================

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player) {
            RunManager.Run run = RunManager.get(player);

            // 返魂之约：复活一次
            if (RunManager.has(player, Effect.SUP_REVIVE) && !run.reviveUsed
                    && !player.level().isClientSide()) {
                run.reviveUsed = true;
                event.setCanceled(true);
                player.setHealth(player.getMaxHealth());
                player.removeAllEffects();
                player.displayClientMessage(Component.literal("§a[返魂之约] 你复活了！"), false);
                return;
            }

            run.deaths++;

            // 极限模式：一命结束
            if (RunManager.has(player, Effect.HARDCORE) && run.active && !player.level().isClientSide()) {
                run.active = false;
                player.sendSystemMessage(Component.literal(
                        "§c[极限模式] 行动失败。阶段分 " + run.score() + " × 40%"));
            }
            return;
        }

        // 末影龙死亡 → 结算
        if (event.getEntity() instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon) {
            Player killer = dragon.level().getNearestPlayer(dragon, 128);
            if (killer != null && !killer.level().isClientSide()) {
                RunManager.Run run = RunManager.get(killer);
                run.active = false;
                killer.sendSystemMessage(Component.literal(
                        "§6[危机合约] 行动完成！风险分 " + run.score()
                        + "　死亡 " + run.deaths + " 次"));
            }
        }
    }
}
