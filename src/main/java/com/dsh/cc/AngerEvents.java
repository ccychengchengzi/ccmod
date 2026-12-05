package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
 *  - 有攻击 AI 的（僵尸猪灵/末影人/铁傀儡等）：直接 setTarget
 *  - 和平生物（兔子/羊/牛）：手写"冲刺撞击"——冲向玩家，贴身时撞一下掉血
 */
public final class AngerEvents {

    /** 每只动物的冲刺冷却（tick） */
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

        // --- 特殊动物（有攻击 AI，必须先判断）---
        if (mob instanceof net.minecraft.world.entity.animal.Panda panda) {
            try {
                panda.setTarget(near);
                panda.setLastHurtByMob(near);
                panda.setRemainingPersistentAngerTime(400);
                panda.setPersistentAngerTarget(near.getUUID());
            } catch (Throwable ignored) {
            }
            return;
        }

        if (mob instanceof net.minecraft.world.entity.animal.PolarBear bear) {
            try {
                bear.setTarget(near);
                bear.setLastHurtByMob(near);
                bear.setRemainingPersistentAngerTime(400);
                bear.setPersistentAngerTarget(near.getUUID());
            } catch (Throwable ignored) {
            }
            return;
        }

        if (mob instanceof net.minecraft.world.entity.animal.horse.Llama llama) {
            try {
                llama.setTarget(near);
                llama.setLastHurtByMob(near);
                llama.setRemainingPersistentAngerTime(400);
                llama.setPersistentAngerTarget(near.getUUID());
            } catch (Throwable ignored) {
            }
            return;
        }

        if (mob instanceof net.minecraft.world.entity.animal.Wolf wolf) {
            try {
                wolf.setTarget(near);
                wolf.setLastHurtByMob(near);
                wolf.setRemainingPersistentAngerTime(400);
                wolf.setPersistentAngerTarget(near.getUUID());
            } catch (Throwable ignored) {
            }
            return;
        }

        if (mob instanceof net.minecraft.world.entity.animal.Bee bee) {
            try {
                bee.setTarget(near);
                bee.setLastHurtByMob(near);
                bee.setRemainingPersistentAngerTime(400);
                bee.setPersistentAngerTarget(near.getUUID());
            } catch (Throwable ignored) {
            }
            return;
        }

        // --- 普通动物：冲刺撞击 ---
        if (mob instanceof Animal) {
            chargeAttack(mob, near);
            return;
        }

        // 僵尸猪灵 / 猪灵 / 猪灵蛮兵：整群一起愤怒
        boolean isPiglinFamily =
                mob instanceof net.minecraft.world.entity.monster.ZombifiedPiglin
                || mob instanceof net.minecraft.world.entity.monster.piglin.Piglin
                || mob instanceof net.minecraft.world.entity.monster.piglin.PiglinBrute;

        if (isPiglinFamily) {
            try {
                mob.setTarget(near);
                mob.setLastHurtByMob(near);
                if (mob instanceof NeutralMob nm) {
                    nm.setPersistentAngerTarget(near.getUUID());
                    nm.startPersistentAngerTimer();
                }
                // 猪灵还需要解除"和平"状态
                if (mob instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin ap) {
                    try {
                        ap.setImmuneToZombification(true);
                    } catch (Throwable ignored) {
                    }
                }

                // 16 格内所有同类一起愤怒
                for (var other : mob.level().getEntitiesOfClass(
                        net.minecraft.world.entity.monster.piglin.AbstractPiglin.class,
                        mob.getBoundingBox().inflate(16))) {
                    if (other == mob) continue;
                    other.setTarget(near);
                    other.setLastHurtByMob(near);
                    try {
                        other.setPersistentAngerTarget(near.getUUID());
                        other.startPersistentAngerTimer();
                    } catch (Throwable ignored) {
                    }
                }
                for (var other : mob.level().getEntitiesOfClass(
                        net.minecraft.world.entity.monster.ZombifiedPiglin.class,
                        mob.getBoundingBox().inflate(16))) {
                    if (other == mob) continue;
                    other.setTarget(near);
                    other.setLastHurtByMob(near);
                    other.setPersistentAngerTarget(near.getUUID());
                    other.startPersistentAngerTimer();
                }
            } catch (Throwable ignored) {
            }
            return;
        }

        // 雪傀儡
        if (mob instanceof net.minecraft.world.entity.animal.SnowGolem snow) {
            try {
                snow.setTarget(near);
                snow.setLastHurtByMob(near);
            } catch (Throwable ignored) {
            }
            return;
        }

        // 铁傀儡：直接锁定并追击
        if (mob instanceof net.minecraft.world.entity.animal.IronGolem golem) {
            try {
                golem.setTarget(near);
                golem.setLastHurtByMob(near);
                golem.setRemainingPersistentAngerTime(400);
                golem.setPersistentAngerTarget(near.getUUID());
            } catch (Throwable ignored) {
            }
            return;
        }

        // 其它有攻击 AI 的：直接锁定
        try {
            mob.setTarget(near);
            mob.setLastHurtByMob(near);
            if (mob instanceof NeutralMob nm) {
                nm.setPersistentAngerTarget(near.getUUID());
                nm.startPersistentAngerTimer();
            }
            // 末影人：额外让它传送追人
            if (mob instanceof net.minecraft.world.entity.monster.EnderMan em) {
                em.setTarget(near);
                em.setLastHurtByMob(near);
            }
        } catch (Throwable ignored) {
        }
    }

    // ======================= 和平生物：冲刺撞击 =======================

    private static void chargeAttack(Mob mob, Player player) {
        double dist = mob.distanceTo(player);

        // 贴近了就撞一下（1.5 格内）
        if (dist < 1.5) {
            int cd = COOLDOWN.getOrDefault(mob.getUUID(), 0);
            if (cd > 0) {
                COOLDOWN.put(mob.getUUID(), cd - 5);
                return;
            }
            // 造成伤害：1~3 点，取决于生物大小
            float dmg = mob.getBbWidth() > 0.8f ? 3.0f : 2.0f;
            DamageSource src = mob.damageSources().mobAttack(mob);
            player.hurt(src, dmg);

            // 击退
            double dx = player.getX() - mob.getX();
            double dz = player.getZ() - mob.getZ();
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0.001) {
                player.push(dx / len * 0.4, 0.3, dz / len * 0.4);
            }

            COOLDOWN.put(mob.getUUID(), 30);   // 1.5 秒冷却
            return;
        }

        // 远的话：朝玩家冲
        if (dist < 20) {
            mob.getLookControl().setLookAt(player, 30f, 30f);
            mob.getNavigation().moveTo(player, 1.6);   // 比平时快

            // 跳起来越过障碍
            if (mob.horizontalCollision && mob.onGround()) {
                mob.jumpFromGround();
            }
        }
    }
}
