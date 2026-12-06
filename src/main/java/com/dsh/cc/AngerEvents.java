package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 愤怒：所有非敌对生物都会攻击玩家。
 *
 * 性能优化：
 *   - 每 10 tick（0.5 秒）才处理一次
 *   - 不用 getEntitiesOfClass 扫描（改为只处理自身）
 *   - 目标锁定持续生效，不需要每 tick 重设
 */
public final class AngerEvents {

    private static final Map<UUID, Integer> COOLDOWN = new HashMap<>();

    private AngerEvents() {}

    @SubscribeEvent
    public static void onMobTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob.level().isClientSide()) return;
        if (mob.isDeadOrDying()) return;
        if (mob instanceof Enemy) return;

        if (mob.level().getGameTime() % 10 != 0) return;

        Player near = mob.level().getNearestPlayer(mob, 24);
        if (near == null) return;
        if (!RunManager.has(near, Effect.ANGER)) return;

        if (mob instanceof Animal) {
            chargeAttack(mob, near);
            return;
        }

        // 有攻击 AI 的：直接锁定（已锁定则跳过）
        if (mob.getTarget() == near) return;

        try {
            mob.setTarget(near);
            mob.setLastHurtByMob(near);
            if (mob instanceof NeutralMob nm) {
                nm.setPersistentAngerTarget(near.getUUID());
                nm.startPersistentAngerTimer();
            }
        } catch (Throwable ignored) {
        }
    }

    // ======================= 动物冲刺 =======================

    private static void chargeAttack(Mob mob, Player player) {
        double dist = mob.distanceTo(player);

        if (dist < 1.5) {
            int cd = COOLDOWN.getOrDefault(mob.getUUID(), 0);
            if (cd > 0) {
                COOLDOWN.put(mob.getUUID(), cd - 10);
                return;
            }
            float dmg = mob.getBbWidth() > 0.8f ? 3.0f : 2.0f;
            player.hurt(mob.damageSources().mobAttack(mob), dmg);

            double dx = player.getX() - mob.getX();
            double dz = player.getZ() - mob.getZ();
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0.001) player.push(dx / len * 0.4, 0.3, dz / len * 0.4);
            COOLDOWN.put(mob.getUUID(), 30);
            return;
        }

        if (dist < 20) {
            mob.getLookControl().setLookAt(player, 30f, 30f);
            mob.getNavigation().moveTo(player, 1.6);
            if (mob.horizontalCollision && mob.onGround()) {
                try {
                    mob.getJumpControl().jump();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
