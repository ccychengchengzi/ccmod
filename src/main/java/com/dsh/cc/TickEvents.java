package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 需要每 tick 处理的效果：
 *  - 充血：敌人脱战后每秒回血（被打就重置）
 *  - 爆破：敌人破坏挡路方块
 *  - 永夜：锁定时间
 */
public final class TickEvents {

    /** 每个实体上次受伤的 tick */
    private static final Map<UUID, Long> LAST_HURT = new HashMap<>();
    /** 每个实体的回血累计（用于每秒结算） */
    private static final Map<UUID, Integer> REGEN_ACC = new HashMap<>();
    /** 每个实体的拆方块进度 */
    private static final Map<UUID, Integer> BREAK_PROGRESS = new HashMap<>();

    public static final String LAST_HURT_KEY = "cc_last_hurt";

    private TickEvents() {}

    /** 受伤时由 PlayerEvents / MobEvents 调用，记录时间 */
    public static void markHurt(LivingEntity e) {
        long t = e.level().getGameTime();
        e.getPersistentData().putLong(LAST_HURT_KEY, t);
        LAST_HURT.put(e.getUUID(), t);
        REGEN_ACC.remove(e.getUUID());
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        // 永夜：锁定时间
        if (isNightLocked(level)) {
            level.setDayTime(18000);
        }

        if (level.getGameTime() % 20 != 0) return;   // 每秒一次

        Player nearest = null;
        for (Player p : level.players()) {
            if (!p.isSpectator()) { nearest = p; break; }
        }
        if (nearest == null) return;

        handleRegen(level, nearest);
        handleBreakBlocks(level, nearest);
    }

    private static boolean isNightLocked(ServerLevel level) {
        for (Player p : level.players()) {
            if (RunManager.has(p, Effect.NIGHT)) return true;
        }
        return false;
    }

    // ======================= 充血 =======================

    private static void handleRegen(ServerLevel level, Player ref) {
        Contract regen = RunManager.firstOf(ref, Effect.REGEN);
        if (regen == null) return;

        double perSec = regen.value();          // 0.05 或 0.10
        long delayTicks = perSec >= 0.10 ? 200 : 280;   // 10s / 14s

        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                ref.getBoundingBox().inflate(48))) {
            if (!(e instanceof Mob mob)) continue;
            if (!(mob instanceof Enemy)) continue;
            if (mob.isDeadOrDying()) continue;

            long last = mob.getPersistentData().getLong(LAST_HURT_KEY);
            long now = level.getGameTime();
            if (now - last < delayTicks) continue;   // 还在脱战计时中

            float max = mob.getMaxHealth();
            if (mob.getHealth() >= max) continue;

            // 每秒回 perSec × max
            float add = (float) (max * perSec);
            int acc = REGEN_ACC.getOrDefault(mob.getUUID(), 0) + Math.round(add * 100);
            int gain = acc / 100;
            REGEN_ACC.put(mob.getUUID(), acc % 100);
            if (gain > 0) {
                mob.setHealth(Math.min(max, mob.getHealth() + gain));
            }
        }
    }

    // ======================= 爆破 =======================

    private static void handleBreakBlocks(ServerLevel level, Player ref) {
        if (!RunManager.has(ref, Effect.BREAK_BLOCK)) return;

        for (Mob mob : level.getEntitiesOfClass(Mob.class, ref.getBoundingBox().inflate(16))) {
            if (!(mob instanceof Enemy)) continue;
            if (mob.isDeadOrDying()) continue;

            Player target = level.getNearestPlayer(mob, 16);
            if (target == null) continue;
            if (mob.getNavigation().isDone()) continue;   // 没在寻路，不需要拆

            // 找前方阻挡的方块
            var dir = mob.getDirection();
            var pos = mob.blockPosition().relative(dir);
            var state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (!MobBreaker.canBreak(state)) continue;

            int prog = BREAK_PROGRESS.getOrDefault(mob.getUUID(), 0) + 1;
            if (prog >= 2) {   // 2 秒拆一块
                level.destroyBlock(pos, false);
                BREAK_PROGRESS.put(mob.getUUID(), 0);
            } else {
                BREAK_PROGRESS.put(mob.getUUID(), prog);
            }
        }
    }
}
