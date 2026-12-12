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
        Player p = event.getEntity();
        if (p.level().isClientSide()) return;

        // 登记到名册（结算界面用）
        if (p instanceof net.minecraft.server.level.ServerPlayer sp0) {
            RunStats.register(RunManager.worldKey(p), p.getUUID(),
                    sp0.getGameProfile().getName());
        }

        // 先开发育期（此时 active 还不为 true，apply 不会生效）
        if (PendingContracts.has()) {
            GracePeriod.start(p);

            RunManager.clear(p);
            for (String id : PendingContracts.get()) {
                RunManager.select(p, id);
            }
            RunManager.Run run = RunManager.get(p);
            run.active = true;
            PendingContracts.clear();

            // 关键：立刻把词条推给客户端（否则客户端 UI 读不到，情报页永远显示原数值）
            RunManager.syncToClient(p);

            // 已存在的怪也要按新词条重算
            MobEvents.invalidateAll(p);

            p.sendSystemMessage(Component.literal(
                    "\u00a7e[\u5371\u673a\u5408\u7ea6] \u5df2\u8bb0\u5f55 " + run.ids.size()
                            + " \u6761\u5408\u7ea6\uff0c\u53d1\u80b2\u671f "
                            + GracePeriod.GRACE_SECONDS + " \u79d2\u540e\u751f\u6548"));
            return;   // 发育期内不 reapply
        }

        RunManager.syncToClient(p);
        MobEvents.invalidateAll(p);
        RunManager.reapply(p);
    }

    /** 登出时清掉所有效果，避免残留 */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Player p = event.getEntity();
        if (p.level().isClientSide()) return;
        RunManager.clearMobEffects(p);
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

    /** 破甲 + 中毒 + 支援免伤（防护/坚忍） */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;

        double mult = RunManager.multiplier(player, Effect.VULNERABLE);
        if (mult != 1.0) event.setAmount((float) (event.getAmount() * mult));

        // ---- 支援：防护（固定 50% 免伤）----
        var guard = RunManager.firstOf(player, Effect.SUP_GUARD);
        if (guard != null) {
            double reduce = guard.value();                       // 0.50
            event.setAmount((float) (event.getAmount() * (1.0 - reduce)));
        }

        // ---- 支援：坚忍（生命越低，免伤越高，最高 30%）----
        var fort = RunManager.firstOf(player, Effect.SUP_FORTITUDE);
        if (fort != null) {
            float max = player.getMaxHealth();
            float cur = player.getHealth();
            if (max > 0) {
                float ratio = cur / max;                          // 0~1
                if (ratio < 0.5f) {
                    // ratio=0.5 → 0 减伤；ratio=0 → 满额 fort.value()（0.30）
                    double t = (0.5f - ratio) / 0.5f;             // 0~1
                    double reduce = fort.value() * t;
                    event.setAmount((float) (event.getAmount() * (1.0 - reduce)));
                }
            }
        }

        // 记录玩家受伤时间（玩家侧充备用）
        TickEvents.markHurt(player);

        // 中毒：受伤后获得中毒 II 12 秒（掉到 1 点自动停）
        if (RunManager.has(player, Effect.POISON_HIT) && event.getAmount() > 0
                && !player.level().isClientSide()) {
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.POISON, 240, 1, false, true));
        }
    }

    /** 支援：疾速 —— 免疫掉落伤害 */
    @SubscribeEvent
    public static void onFall(net.neoforged.neoforge.event.entity.living.LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (RunManager.has(player, Effect.SUP_HASTE)) {
            event.setCanceled(true);
        }
    }

    /** 高压词缀：怪物打玩家时附带效果 */
    @SubscribeEvent
    public static void onAffixHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;
        if (!(event.getSource().getEntity() instanceof net.minecraft.world.entity.Mob mob)) return;

        int affix = MobEvents.affix(mob);
        if (affix <= 0) return;

        switch (affix) {
            case 1 -> player.setRemainingFireTicks(100);      // 烈焰：着火 5 秒
            case 2 -> player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.POISON, 160, 0, false, true));
            case 3 -> {                                       // 蛮力：额外击退
                double dx = player.getX() - mob.getX();
                double dz = player.getZ() - mob.getZ();
                double len = Math.sqrt(dx * dx + dz * dz);
                if (len > 0.001) player.push(dx / len * 1.2, 0.4, dz / len * 1.2);
            }
            default -> { }
        }
    }

    /** 乏力：每 N 次攻击武器脱手 + 掉 10% 耐久 */
    @SubscribeEvent
    public static void onFatigueAttack(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        if (sp.level().isClientSide()) return;
        if (!RunManager.has(sp, Effect.FATIGUE_WEAPON)) return;

        var c = RunManager.firstOf(sp, Effect.FATIGUE_WEAPON);
        if (c == null) return;
        int need = (int) c.value();                 // 3
        if (need <= 0) return;

        // 每 N 次攻击处触发
        var data = sp.getPersistentData();
        int n = data.getInt("cc_fatigue_n") + 1;
        if (n < need) { data.putInt("cc_fatigue_n", n); return; }
        data.putInt("cc_fatigue_n", 0);

        ItemStack held = sp.getMainHandItem();
        if (held.isEmpty()) return;

        // 掉 10% 耐久
        if (held.isDamageableItem()) {
            int dmg = Math.max(1, held.getMaxDamage() / 10);
            int nd = held.getDamageValue() + dmg;
            if (nd >= held.getMaxDamage()) held.shrink(1);
            else held.setDamageValue(nd);
        }

        // 武器脱手
        if (!held.isEmpty()) {
            var drop = held.copy();
            held.shrink(1);
            sp.drop(drop, true, false);
            sp.displayClientMessage(Component.literal("\u00a7c[\u4e4f\u529b] \u6b66\u5668\u8131\u624b\u4e86\uff01"), true);
        }
    }


    /**
     * 记录怪物受伤时间（充血用）。
     * 任何伤害来源都算——玩家、环境、其它怪物、爆炸，全部重置计时。
     */
    @SubscribeEvent
    public static void onMobHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof Player) return;
        if (!(event.getEntity() instanceof net.minecraft.world.entity.Mob mob)) return;
        if (mob.level().isClientSide()) return;
        if (event.getAmount() <= 0) return;
        TickEvents.markHurt(mob);

        // 伤害统计（结算界面排名用）
        if (event.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer damager) {
            RunStats.addDamage(RunManager.worldKey(damager), damager.getUUID(),
                    damager.getGameProfile().getName(), event.getAmount());
        } else if (event.getSource().getEntity() instanceof Player damager2) {
            // 兜底：非 ServerPlayer 时用显示名
            RunStats.addDamage(RunManager.worldKey(damager2), damager2.getUUID(),
                    damager2.getName().getString(), event.getAmount());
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
                // 只清负面效果，保留正面 buff
                for (var eff : new java.util.ArrayList<>(player.getActiveEffects())) {
                    if (!eff.getEffect().isBeneficial()) player.removeEffect(eff.getEffect());
                }
                player.invulnerableTime = 40;          // 2 秒无敌，防止瞬间再死
                player.displayClientMessage(Component.literal("\u00a7a[\u8fd4\u9b42\u4e4b\u7ea6] \u4f60\u590d\u6d3b\u4e86\uff01"), false);
                return;
            }

            run.deaths++;
            if (player instanceof net.minecraft.server.level.ServerPlayer spd) {
                RunStats.addDeath(RunManager.worldKey(player), player.getUUID(),
                        spd.getGameProfile().getName());
            }

            // 极限模式：一命结束 → 转旁观
            if (RunManager.has(player, Effect.HARDCORE) && run.active && !player.level().isClientSide()) {
                run.active = false;
                player.sendSystemMessage(Component.literal(
                        "§c[极限模式] 行动失败。阶段分 " + run.score() + " × 40%"));

                if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                    final var server = sp.server;
                    server.execute(() -> {
                        try {
                            sp.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                            sp.sendSystemMessage(Component.literal("§7已进入旁观模式"));
                        } catch (Throwable ignored) {
                        }
                    });
                }
            }
            return;
        }

        // 末影龙死亡 → 结算
        if (event.getEntity() instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon) {
            Player killer = dragon.level().getNearestPlayer(dragon, 128);
            if (killer != null && !killer.level().isClientSide()) {
                RunManager.Run run = RunManager.get(killer);
                // 若有「复活」词条，先不结算，等龙真正不再复活
                if (!RunManager.has(killer, Effect.DRAGON_REVIVE)
                        || dragon.getPersistentData().getBoolean("cc_dragon_revived")) {
                    run.active = false;
                    killer.sendSystemMessage(Component.literal(
                            "\u00a76[\u5371\u673a\u5408\u7ea6] \u884c\u52a8\u5b8c\u6210\uff01\u98ce\u9669\u5206 " + run.score()
                                    + "\u3000\u6b7b\u4ea1 " + run.deaths + " \u6b21"));

                    // 结算信号：score|id1,id2,...|uuid,name,dmg,deaths;...
                    StringBuilder fb = new StringBuilder();
                    for (var e : RunStats.ranked(RunManager.worldKey(killer))) {
                        if (fb.length() > 0) fb.append(';');
                        fb.append(e.uuid).append(',').append(e.name.replace(",", " ").replace(";", " ").replace("|", " "))
                          .append(',').append(Math.round(e.damage)).append(',').append(e.deaths);
                    }
                    killer.sendSystemMessage(Component.literal(
                            "CCRESULT:" + run.score() + "|"
                                    + String.join(",", run.ids) + "|" + fb));
                }
            }
        }
    }
}
