package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 服务端每 tick 处理：
 *  - 充血：敌人脱战后每秒回血
 *  - 爆破：敌人破坏挡路方块
 *  - 永夜：锁定时间
 *
 * 用 ServerTickEvent（1.20.4 确定存在），遍历服务器所有维度。
 */
public final class TickEvents {

    private static final Map<UUID, Integer> REGEN_ACC = new HashMap<>();
    private static final Map<UUID, Integer> BREAK_PROGRESS = new HashMap<>();

    public static final String LAST_HURT_KEY = "cc_last_hurt";

    private TickEvents() {}

    public static void markHurt(LivingEntity e) {
        e.getPersistentData().putLong(LAST_HURT_KEY, e.level().getGameTime());
        REGEN_ACC.remove(e.getUUID());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();

        for (ServerLevel level : server.getAllLevels()) {
            // 永夜
            if (isNightLocked(level)) {
                level.setDayTime(18000);
            }

            if (level.getGameTime() % 20 != 0) continue;

            Player ref = null;
            for (Player p : level.players()) {
                if (!p.isSpectator()) { ref = p; break; }
            }
            if (ref == null) continue;

            handleRegen(level, ref);
            handleBreakBlocks(level, ref);
        }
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

        double perSec = regen.value();
        long delayTicks = perSec >= 0.10 ? 200 : 280;

        for (Mob mob : level.getEntitiesOfClass(Mob.class, ref.getBoundingBox().inflate(48))) {
            if (!(mob instanceof Enemy)) continue;
            if (mob.isDeadOrDying()) continue;

            long last = mob.getPersistentData().getLong(LAST_HURT_KEY);
            if (level.getGameTime() - last < delayTicks) continue;

            float max = mob.getMaxHealth();
            if (mob.getHealth() >= max) continue;

            int acc = REGEN_ACC.getOrDefault(mob.getUUID(), 0)
                    + (int) Math.round(max * perSec * 100);
            int gain = acc / 100;
            REGEN_ACC.put(mob.getUUID(), acc % 100);
            if (gain > 0) mob.setHealth(Math.min(max, mob.getHealth() + gain));
        }
    }

    // ======================= 爆破 =======================

    private static void handleBreakBlocks(ServerLevel level, Player ref) {
        if (!RunManager.has(ref, Effect.BREAK_BLOCK)) return;

        for (Mob mob : level.getEntitiesOfClass(Mob.class, ref.getBoundingBox().inflate(16))) {
            if (!(mob instanceof Enemy)) continue;
            if (mob.isDeadOrDying()) continue;
            if (mob.getNavigation().isDone()) continue;

            var pos = mob.blockPosition().relative(mob.getDirection());
            var state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (!MobBreaker.canBreak(state)) continue;

            int prog = BREAK_PROGRESS.getOrDefault(mob.getUUID(), 0) + 1;
            if (prog >= 2) {
                level.destroyBlock(pos, false);
                BREAK_PROGRESS.put(mob.getUUID(), 0);
            } else {
                BREAK_PROGRESS.put(mob.getUUID(), prog);
            }
        }
    }
}
