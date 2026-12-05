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
 *  1. 有攻击 AI 的中立生物（猪灵家族/末影人/铁傀儡/蜂/狼/熊猫/北极熊/羊驼）→ setTarget
 *  2. 没有攻击 AI 的动物（兔子/羊/牛/猪/鸡）→ 手写冲刺撞击
 *
 * 注意：1.20.4 里 Panda / Llama / AbstractPiglin 的 setPersistentAngerTarget
 * 并不是公开 API，这里只用 Mob#setTarget + Mob#setLastHurtByMob。
 */
public final class AngerEvents {

    private static final Map<UUID, Integer> COOLDOWN = new HashMap<>();

    private AngerEvents() {}

    @SubscribeEvent
    public static void onMobTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob.level().isClientSide()) return;
        if (mob.isDeadOrDying()) return;
        if (mob instanceof Enemy) return;      // 本来就敌对

        if (mob.level().getGameTime() % 5 != 0) return;

        Player near = mob.level().getNearestPlayer(mob, 24);
        if (near == null) return;
        if (!RunManager.has(near, Effect.ANGER)) return;

        // --- 有攻击 AI 的：直接锁定 ---
        if (hasAttackAi(mob)) {
            lockOn(mob, near);
            spreadAnger(mob, near);
            return;
        }

        // --- 没有攻击 AI 的动物：冲刺撞击 ---
        if (mob instanceof Animal) {
            chargeAttack(mob, near);
            return;
        }

        // --- 其它（雪傀儡等）也试着锁定 ---
        lockOn(mob, near);
    }

    /** 哪些生物有攻击 AI */
    private static boolean hasAttackAi(Mob mob) {
        return mob instanceof net.minecraft.world.entity.monster.ZombifiedPiglin
                || mob instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin
                || mob instanceof net.minecraft.world.entity.monster.EnderMan
                || mob instanceof net.minecraft.world.entity.animal.IronGolem
                || mob instanceof net.minecraft.world.entity.animal.SnowGolem
                || mob instanceof net.minecraft.world.entity.animal.Bee
                || mob instanceof net.minecraft.world.entity.animal.Wolf
                || mob instanceof net.minecraft.world.entity.animal.Panda
                || mob instanceof net.minecraft.world.entity.animal.PolarBear
                || mob instanceof net.minecraft.world.entity.animal.horse.Llama;
    }

    private static void lockOn(Mob mob, Player player) {
        try {
            mob.setTarget(player);
            mob.setLastHurtByMob(player);
            // NeutralMob 是公开接口，安全
            if (mob instanceof NeutralMob nm) {
                nm.setPersistentAngerTarget(player.getUUID());
                nm.startPersistentAngerTimer();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 猪灵家族：16 格内同类一起愤怒 */
    private static void spreadAnger(Mob mob, Player player) {
        boolean piglinFamily =
                mob instanceof net.minecraft.world.entity.monster.ZombifiedPiglin
                || mob instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin;
        if (!piglinFamily) return;

        try {
            for (Mob other : mob.level().getEntitiesOfClass(Mob.class,
                    mob.getBoundingBox().inflate(16))) {
                if (other == mob) continue;
                if (!(other instanceof net.minecraft.world.entity.monster.ZombifiedPiglin)
                        && !(other instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin)) {
                    continue;
                }
                lockOn(other, player);
            }
        } catch (Throwable ignored) {
        }
    }

    // ======================= 没有攻击 AI 的动物 =======================

    private static void chargeAttack(Mob mob, Player player) {
        double dist = mob.distanceTo(player);

        if (dist < 1.5) {
            int cd = COOLDOWN.getOrDefault(mob.getUUID(), 0);
            if (cd > 0) {
                COOLDOWN.put(mob.getUUID(), cd - 5);
                return;
            }
            float dmg = mob.getBbWidth() > 0.8f ? 3.0f : 2.0f;
            player.hurt(mob.damageSources().mobAttack(mob), dmg);

            double dx = player.getX() - mob.getX();
            double dz = player.getZ() - mob.getZ();
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0.001) {
                player.push(dx / len * 0.4, 0.3, dz / len * 0.4);
            }
            COOLDOWN.put(mob.getUUID(), 30);
            return;
        }

        if (dist < 20) {
            mob.getLookControl().setLookAt(player, 30f, 30f);
            mob.getNavigation().moveTo(player, 1.6);
            // 跳跃：用 jumpControl 而不是 jumpFromGround（后者是 protected）
            if (mob.horizontalCollision && mob.onGround()) {
                try {
                    mob.getJumpControl().jump();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
