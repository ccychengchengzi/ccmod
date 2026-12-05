package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 充血 + 爆破 + 永夜：用实体 tick 驱动（LivingEvent.LivingTickEvent 在 1.20.4 确定存在）。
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

    /** 每个敌对生物 tick 时检查：充血 / 爆破 */
    @SubscribeEvent
    public static void onMobTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob.level().isClientSide()) return;
        if (!(mob instanceof Enemy)) return;
        if (mob.isDeadOrDying()) return;
        if (mob.level().getGameTime() % 20 != 0) return;

        Player near = mob.level().getNearestPlayer(mob, 48);
        if (near == null) return;

        handleRegen(mob, near);
        handleBreak(mob, near);
    }

    /** 玩家 tick：永夜锁定由客户端日出控制，这里靠玩家位置判断并改时间 */
    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;
        if (p.level().getGameTime() % 200 != 0) return;
        if (!RunManager.has(p, Effect.NIGHT)) return;
        if (!(p.level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
        sl.setDayTime(18000);
    }

    // ======================= 充血 =======================

    private static void handleRegen(Mob mob, Player near) {
        Contract regen = RunManager.firstOf(near, Effect.REGEN);
        if (regen == null) return;

        double perSec = regen.value();
        long delayTicks = perSec >= 0.10 ? 200 : 280;

        long last = mob.getPersistentData().getLong(LAST_HURT_KEY);
        if (mob.level().getGameTime() - last < delayTicks) return;

        float max = mob.getMaxHealth();
        if (mob.getHealth() >= max) return;

        int acc = REGEN_ACC.getOrDefault(mob.getUUID(), 0)
                + (int) Math.round(max * perSec * 100);
        int gain = acc / 100;
        REGEN_ACC.put(mob.getUUID(), acc % 100);
        if (gain > 0) mob.setHealth(Math.min(max, mob.getHealth() + gain));
    }

    // ======================= 爆破 =======================

    private static void handleBreak(Mob mob, Player near) {
        if (!RunManager.has(near, Effect.BREAK_BLOCK)) return;
        if (near.distanceTo(mob) > 16) return;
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
