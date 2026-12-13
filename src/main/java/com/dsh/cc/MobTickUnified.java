package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 所有 mob 相关的 tick 处理，合并成一个监听器。
 *
 * 性能要点：
 *   - 一次 LivingTickEvent 里只调一次 getNearestPlayer
 *   - 全部功能共用一个 20 tick 节流
 *   - 用 gameTime 做局部变量，避免重复调用
 */
public final class MobTickUnified {

    private static final UUID HUNTER_ID =
            UUID.nameUUIDFromBytes("cc:hunter".getBytes(StandardCharsets.UTF_8));
    private static final UUID SUPPRESS_ID =
            UUID.nameUUIDFromBytes("cc:suppress".getBytes(StandardCharsets.UTF_8));

    private static final Map<UUID, Integer> REGEN_ACC = new HashMap<>();
    private static final Map<UUID, Integer> BREAK_PROGRESS = new HashMap<>();
    private static final Map<UUID, Integer> CHARGE_CD = new HashMap<>();

    private MobTickUnified() {}

    @SubscribeEvent
    public static void onMobTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob.level().isClientSide()) return;
        if (mob.isDeadOrDying()) return;

        long gt = mob.level().getGameTime();

        // 统一 20 tick 节流（1 秒）
        if (gt % 20 != 0) return;

        boolean hostile = mob instanceof Enemy;

        Player near = mob.level().getNearestPlayer(mob, 64);
        if (near == null) return;

        // ---- 中立生物：愤怒词条会让它们敌对，此时也要吃敌人强化 ----
        if (!hostile) {
            boolean angry = RunManager.has(near, Effect.ANGER);
            handleAnger(mob, near);

            // 愤怒生效时，中立生物同样接受敌人强化词条（生命/攻击/护甲/移速/精英等）
            if (angry) {
                MobEvents.ensureAttributes(mob, near);
            }
            return;
        }

        // ---- 以下仅敌对生物 ----
        // 已存在的怪补挂词条属性（词条是进游戏后才选的，只在刷怪时施放会漏掉老怪）
        MobEvents.ensureAttributes(mob, near);

        updateFollowRange(mob, RunManager.has(near, Effect.HUNTER));
        updateAttackSpeed(mob, near);
        handleRegen(mob, near, gt);
        handleBreak(mob, near);
    }

    // ======================= 愤怒 =======================

    private static void handleAnger(Mob mob, Player near) {
        if (!RunManager.has(near, Effect.ANGER)) return;

        if (mob instanceof Animal) {
            charge(mob, near);
            return;
        }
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

    private static void charge(Mob mob, Player player) {
        double dist = mob.distanceTo(player);

        if (dist < 1.5) {
            int cd = CHARGE_CD.getOrDefault(mob.getUUID(), 0);
            if (cd > 0) {
                CHARGE_CD.put(mob.getUUID(), cd - 20);
                return;
            }
            float dmg = mob.getBbWidth() > 0.8f ? 3.0f : 2.0f;
            player.hurt(mob.damageSources().mobAttack(mob), dmg);

            double dx = player.getX() - mob.getX();
            double dz = player.getZ() - mob.getZ();
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0.001) player.push(dx / len * 0.4, 0.3, dz / len * 0.4);
            CHARGE_CD.put(mob.getUUID(), 30);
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

    // ======================= 属性 =======================

    private static void updateFollowRange(Mob mob, boolean hunter) {
        AttributeInstance inst = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (inst == null) return;
        boolean has = inst.getModifier(HUNTER_ID) != null;
        if (hunter && !has) {
            inst.addPermanentModifier(new AttributeModifier(
                    HUNTER_ID, "cc:hunter", 0.5,
                    AttributeModifier.Operation.MULTIPLY_BASE));
        } else if (!hunter && has) {
            inst.removeModifier(HUNTER_ID);
        }
    }

    private static void updateAttackSpeed(Mob mob, Player near) {
        AttributeInstance inst = mob.getAttribute(Attributes.ATTACK_SPEED);
        if (inst == null) return;

        Contract c = RunManager.firstOf(near, Effect.SUPPRESS);
        double reduce = (c != null) ? c.value() : 0;
        AttributeModifier cur = inst.getModifier(SUPPRESS_ID);

        if (reduce > 0) {
            double mult = 1.0 / (1.0 - reduce) - 1.0;
            if (cur == null) {
                inst.addPermanentModifier(new AttributeModifier(
                        SUPPRESS_ID, "cc:suppress", mult,
                        AttributeModifier.Operation.MULTIPLY_BASE));
            } else if (Math.abs(cur.getAmount() - mult) > 0.01) {
                inst.removeModifier(SUPPRESS_ID);
                inst.addPermanentModifier(new AttributeModifier(
                        SUPPRESS_ID, "cc:suppress", mult,
                        AttributeModifier.Operation.MULTIPLY_BASE));
            }
        } else if (cur != null) {
            inst.removeModifier(SUPPRESS_ID);
        }
    }

    // ======================= 充血 =======================

    /**
     * 充血：脱离战斗后每秒回复 value% 最大生命。
     *
     *   充血 I  5%  / 秒，需脱离战斗 14 秒
     *   充血：脱战一段时间后，每秒回复一定比例的最大生命
     *     I   (20 分) → 脱战 20 秒（400 tick），每秒 +3%
     *     II  (30 分) → 脱战 14 秒（280 tick），每秒 +5%
     *     III (40 分) → 脱战 10 秒（200 tick），每秒 +10%
     *
     * 任何伤害都会重置计时（见 PlayerEvents.onMobHurt / TickEvents.markHurt）。
     */
    private static void handleRegen(Mob mob, Player near, long gt) {
        Contract regen = RunManager.firstOf(near, Effect.REGEN);
        if (regen == null) {
            REGEN_ACC.remove(mob.getUUID());
            return;
        }

        long last = mob.getPersistentData().getLong(TickEvents.LAST_HURT_KEY);
        if (last <= 0) return;                    // 从没受过伤 -> 不回血

        // 按档位（用分数区分）决定脱战时长
        long delayTicks = regenDelayTicks(regen);
        if (gt - last < delayTicks) return;

        float max = mob.getMaxHealth();
        if (mob.getHealth() >= max) {
            REGEN_ACC.put(mob.getUUID(), 0);      // 满血清零累积
            return;
        }

        // 每秒回复 regen.value()（0.03 / 0.05 / 0.10）的最大生命
        // 用 ×100 的整数累积，避免 float 精度丢失
        int perSec = (int) Math.round(max * regen.value() * 100.0);
        int acc = REGEN_ACC.getOrDefault(mob.getUUID(), 0) + perSec;
        int gain = acc / 100;
        REGEN_ACC.put(mob.getUUID(), acc % 100);

        if (gain > 0) {
            mob.setHealth(Math.min(max, mob.getHealth() + gain));
        }
    }

    /** 充血各档的脱战时长（tick）：I(10分)20秒 / II(20分)14秒 / III(30分)10秒 */
    private static long regenDelayTicks(Contract regen) {
        int score = regen.score();
        if (score >= 30) return 200L;    // III: 10 秒
        if (score >= 20) return 280L;    // II : 14 秒
        return 400L;                     // I  : 20 秒
    }

    // ======================= 爆破 =======================

    private static void handleBreak(Mob mob, Player near) {
        if (!RunManager.has(near, Effect.BREAK_BLOCK)) return;
        if (mob.distanceTo(near) > 16) return;
        if (mob.getNavigation().isDone()) return;

        var pos = mob.blockPosition().relative(mob.getDirection());
        var state = mob.level().getBlockState(pos);
        if (state.isAir()) return;
        if (!MobBreaker.canBreak(state)) return;

        int prog = BREAK_PROGRESS.getOrDefault(mob.getUUID(), 0) + 1;
        if (prog >= 2) {
            mob.level().destroyBlock(pos, false);
            BREAK_PROGRESS.put(mob.getUUID(), 0);
        } else {
            BREAK_PROGRESS.put(mob.getUUID(), prog);
        }
    }
}
