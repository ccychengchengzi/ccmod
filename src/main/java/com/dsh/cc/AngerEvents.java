package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * 愤怒：所有中立生物持续攻击玩家。
 *
 * 原实现只在生成时生效 + 依赖 NeutralMob，很多怪用不了。
 * 这里改为每 tick 刷新附近所有非敌对 Mob 的目标。
 */
public final class AngerEvents {

    private AngerEvents() {}

    @SubscribeEvent
    public static void onMobTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob.level().isClientSide()) return;
        if (mob.isDeadOrDying()) return;
        if (mob instanceof Enemy) return;         // 已经是敌对，不用管

        if (mob.level().getGameTime() % 10 != 0) return;

        Player near = mob.level().getNearestPlayer(mob, 32);
        if (near == null) return;
        if (!RunManager.has(near, Effect.ANGER)) return;

        // 动物不攻击（羊、牛等），但可以逃走；这里只让"能攻击的"转敌对
        if (mob instanceof Animal) return;

        // 强制锁定玩家
        try {
            mob.setTarget(near);
            mob.setLastHurtByMob(near);

            // 中立生物额外设置愤怒计时器
            if (mob instanceof NeutralMob nm) {
                nm.setPersistentAngerTarget(near.getUUID());
                nm.startPersistentAngerTimer();
            }
        } catch (Throwable ignored) {
        }
    }
}
