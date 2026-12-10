package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * 玩家 tick：永夜 / 白日 / 时间控制。
 *
 *   入夜 I   value 0.5  → 每次醒来有 50% 概率直接是夜晚
 *   入夜 II  value 0.75 → 75%
 *   永夜     value 1.0  → 永远锁定夜晚
 *   白日（支援）        → 白天不进夜晚
 */
public final class TickEvents {

    public static final String LAST_HURT_KEY = "cc_last_hurt";

    private TickEvents() {}

    /** 记录受伤时间（充血用） */
    public static void markHurt(LivingEntity e) {
        e.getPersistentData().putLong(LAST_HURT_KEY, e.level().getGameTime());
    }

    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;
        if (p.level().getGameTime() % 200 != 0) return;
        if (!(p.level() instanceof ServerLevel sl)) return;

        Contract night = RunManager.firstOf(p, Effect.NIGHT);
        boolean dayHelp = RunManager.has(p, Effect.SUP_DAY);

        long t = sl.getDayTime() % 24000;

        // 永夜：锁定 18000（午夜）
        if (night != null && night.value() >= 1.0) {
            if (t < 13000 || t > 23000) sl.setDayTime(18000);
            return;
        }

        // 白日支援：夜里拉回白天
        if (dayHelp) {
            if (t > 12000 && t < 23500) sl.setDayTime(1000);
            return;
        }

        // 入夜 I / II：天亮时按概率直接跳到夜晚
        if (night != null && t < 100) {
            double chance = night.value();      // 0.5 / 0.75
            if (p.getRandom().nextDouble() < chance) {
                sl.setDayTime(14000);
            }
        }
    }
}
