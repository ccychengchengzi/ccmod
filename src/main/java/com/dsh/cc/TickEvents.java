package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 玩家 tick：永夜 / 入夜 / 白日 / 时间控制。
 *
 *   value 含义（NIGHT）：
 *     0.25 = 入夜 I   夜晚延长到 15000 tick（12000 → 15000，+25%）
 *     0.45 = 入夜 II  夜晚延长到 17400 tick（12000 → 17400，+45%）
 *     1.0  = 永夜     永远锁定午夜 18000
 *
 *   白日（支援）SUP_DAY：夜里拉回白天（与入夜/永夜互斥）
 *
 * 关键修复：
 *   合约被取消（或换成白日）后，必须把被强制改动的时间恢复回去，
 *   否则玩家选了永夜再取消，世界会永远停在午夜。
 */
public final class TickEvents {

    public static final String LAST_HURT_KEY = "cc_last_hurt";

    /** 原版白天时长（0 ~ 12000） */
    private static final long DAY_END = 12000L;

    /** 记录"本模组上一次把时间强制改到了哪个值"，用于取消后恢复 */
    private static final Map<UUID, Long> FORCED_TIME = new HashMap<>();

    private TickEvents() {}

    /** 记录受伤时间（充血用） */
    public static void markHurt(LivingEntity e) {
        e.getPersistentData().putLong(LAST_HURT_KEY, e.level().getGameTime());
    }

    /**
     * 合约取消时调用：把被强制改掉的时间恢复到白天。
     */
    public static void releaseTime(Player p) {
        if (p == null) return;
        Long forced = FORCED_TIME.remove(p.getUUID());
        if (forced == null) return;                 // 没强制过，不乱动时间

        if (p.level() instanceof ServerLevel sl) {
            long base = sl.getDayTime() - (sl.getDayTime() % 24000);
            sl.setDayTime(base + 1000);             // 拨到清晨，天亮刚开始
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;
        if (p.level().getGameTime() % 20 != 0) return;   // 1 秒检查一次（需要精确卡时间点）
        if (!(p.level() instanceof ServerLevel sl)) return;

        Contract night = RunManager.firstOf(p, Effect.NIGHT);
        boolean dayHelp = RunManager.has(p, Effect.SUP_DAY);
        boolean hasNightEffect = (night != null);

        long full = sl.getDayTime();
        long base = full - (full % 24000);
        long t = full % 24000;

        // ---------------------------------------------------------------
        // 情况 0：既没有入夜类合约、也没有白日支援 → 放开时间控制
        // ---------------------------------------------------------------
        if (!hasNightEffect && !dayHelp) {
            releaseTime(p);
            return;
        }

        // ---------------------------------------------------------------
        // 情况 1：永夜（value >= 1.0）→ 锁定午夜
        // ---------------------------------------------------------------
        if (hasNightEffect && night.value() >= 1.0) {
            if (t < 13000 || t > 23000) {
                sl.setDayTime(base + 18000);
                remember(p);
            }
            return;
        }

        // ---------------------------------------------------------------
        // 情况 2：白日支援 → 夜里拉回白天
        // ---------------------------------------------------------------
        if (dayHelp) {
            if (t > 12000 && t < 23500) {
                sl.setDayTime(base + 1000);
                remember(p);
            }
            return;
        }

        // ---------------------------------------------------------------
        // 情况 3：入夜 I / II → 延长夜晚
        //
        //   原版：白天 0~12000，夜晚 12000~24000（共 12000 tick）
        //   入夜 I  (0.25)：夜晚延长到 15000 tick → 天亮推迟到 "12000+15000"=超出一天
        //                    实现方式：白天结束时不进入夜晚的"正常日落"，
        //                    而是把当天时间拉到 24000 之前的下一个周期，
        //                    并在白天回到 12000 时直接跳到夜晚起点 13000。
        //
        //   更简单的等价做法：
        //   夜晚占比 = 12000/24000 = 50%。要变成 62.5%（+25%）/ 72.5%（+45%），
        //   即夜晚长度 = 15000 / 17400，白天长度 = 24000 - 夜晚长度。
        //   于是"白天结束点"提前到：白天长度 = 9000（+25%）/ 6600（+45%）。
        // ---------------------------------------------------------------
        if (hasNightEffect) {
            long nightLen = Math.round(12000 * (1.0 + night.value()));   // 15000 / 17400
            if (nightLen > 23400) nightLen = 23400;
            long dayLen = 24000 - nightLen;                              // 9000 / 6600

            // 白天超过压缩后的长度 → 直接跳到夜晚起点（保留一点日落过渡）
            if (t >= dayLen && t < DAY_END) {
                sl.setDayTime(base + 13000);
                remember(p);
            }
        }
    }

    private static void remember(Player p) {
        FORCED_TIME.put(p.getUUID(), 1L);      // 只记录"用过强制"，具体值不重要
    }
}
