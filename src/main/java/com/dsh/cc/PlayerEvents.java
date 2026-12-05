package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 玩家侧事件：属性重施加、破甲、禁疗、挖掘疲劳、死亡、龙结算。
 * 注意：NeoForge 不同小版本里 LivingHurtEvent 可能叫 LivingIncomingDamageEvent，
 * 首次编译若报 not found，改个名即可（见 README）。
 */
public final class PlayerEvents {

    private PlayerEvents() {}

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

    /** 破甲：受到伤害 * 系数。 */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        double mult = RunManager.multiplier(player, Effect.VULNERABLE);
        if (mult != 1.0) event.setAmount((float) (event.getAmount() * mult));
    }

    /** 疲劳：挖掘速度 * 系数。 */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        double mult = RunManager.multiplier(event.getEntity(), Effect.MINE);
        if (mult != 1.0) event.setNewSpeed((float) (event.getNewSpeed() * mult));
    }

    /** 禁疗：治疗量 * 系数。 */
    @SubscribeEvent
    public static void onHeal(net.neoforged.neoforge.event.entity.living.LivingHealEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        double mult = RunManager.multiplier(player, Effect.HEAL);
        if (mult != 1.0) event.setAmount((float) (event.getAmount() * mult));
    }

    /** 死亡：记次数；极限模式直接判负。 */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player) {
            RunManager.Run run = RunManager.get(player);
            run.deaths++;
            if (RunManager.has(player, Effect.HARDCORE) && run.active) {
                run.active = false;
                if (!player.level().isClientSide()) {
                    player.sendSystemMessage(Component.literal(
                            "§c[极限模式] 行动失败。阶段分 " + run.score() + " × 40%"));
                }
            }
            return;
        }
        // 末影龙死亡 → 结算
        if (event.getEntity() instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon) {
            Player killer = dragon.level().getNearestPlayer(dragon, 128);
            if (killer != null) {
                RunManager.Run run = RunManager.get(killer);
                run.active = false;
                if (!killer.level().isClientSide()) {
                    killer.sendSystemMessage(Component.literal(
                            "§6[危机合约] 行动完成！风险分 " + run.score()
                            + "　死亡 " + run.deaths + " 次"));
                }
            }
        }
    }

    /** 极限模式下每次受伤都提醒血线（可选，先留着）。 */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        // 阶段 2 再做封印 / 充血 / 永夜等持续效果
    }
}
