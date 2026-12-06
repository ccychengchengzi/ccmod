package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.Mob;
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
 * 合并的 mob tick 处理（性能优化版）。
 *
 * 把 猎手(FOLLOW_RANGE) / 压制(ATTACK_SPEED) / 爆破 / 充血 合到一个监听器里，
 * 每只 mob 每 20 tick 只调用一次 getNearestPlayer。
 */
public final class MobTickUnified {

    private static final UUID HUNTER_ID =
            UUID.nameUUIDFromBytes("cc:hunter".getBytes(StandardCharsets.UTF_8));
    private static final UUID SUPPRESS_ID =
            UUID.nameUUIDFromBytes("cc:suppress".getBytes(StandardCharsets.UTF_8));

    private static final Map<UUID, Integer> REGEN_ACC = new HashMap<>();
    private static final Map<UUID, Integer> BREAK_PROGRESS = new HashMap<>();

    private MobTickUnified() {}

    @SubscribeEvent
    public static void onMobTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob.level().isClientSide()) return;
        if (mob.isDeadOrDying()) return;
        if (!(mob instanceof Enemy)) return;

        // 每 20 tick（1 秒）处理一次
        if (mob.level().getGameTime() % 20 != 0) return;

        Player near = mob.level().getNearestPlayer(mob, 64);
        if (near == null) return;

        // ---- 猎手：FOLLOW_RANGE ----
        updateFollowRange(mob, RunManager.has(near, Effect.HUNTER));

        // ---- 压制：ATTACK_SPEED ----
        updateAttackSpeed(mob, near);

        // ---- 充血：每秒回血 ----
        handleRegen(mob, near);

        // ---- 爆破 ----
        handleBreak(mob, near);
    }

    // ======================= 猎手 =======================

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

    // ======================= 压制 =======================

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

    private static void handleRegen(Mob mob, Player near) {
        Contract regen = RunManager.firstOf(near, Effect.REGEN);
        if (regen == null) return;

        long last = mob.getPersistentData().getLong("cc_last_hurt");
        long delay = (regen.value() >= 0.10) ? 200 : 280;
        if (mob.level().getGameTime() - last < delay) return;

        float max = mob.getMaxHealth();
        if (mob.getHealth() >= max) return;

        int acc = REGEN_ACC.getOrDefault(mob.getUUID(), 0)
                + (int) Math.round(max * regen.value() * 100);
        int gain = acc / 100;
        REGEN_ACC.put(mob.getUUID(), acc % 100);
        if (gain > 0) mob.setHealth(Math.min(max, mob.getHealth() + gain));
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
