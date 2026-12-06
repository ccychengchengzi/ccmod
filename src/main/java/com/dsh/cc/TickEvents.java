package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * 玩家 tick 处理：永夜 / 白日。
 *
 * 性能：每 200 tick（10 秒）才检查一次。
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
        if (!(p.level() instanceof net.minecraft.server.level.ServerLevel sl)) return;

        // 白日（支援）：入夜前拉回白天
        if (RunManager.has(p, Effect.SUP_DAY)) {
            long t = sl.getDayTime() % 24000;
            if (t > 11000 && t < 13000) {
                sl.setDayTime(1800);
                return;
            }
        }

        // 永夜档位
        Contract night = RunManager.firstOf(p, Effect.NIGHT);
        if (night == null) return;

        double v = night.value();
        if (v >= 1.0) {
            sl.setDayTime(18000);   // 锁定夜晚
        }
    }
}
