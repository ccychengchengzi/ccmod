package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * 坚忍 + 永夜 + 精英。
 */
public final class ToughEvents {

    private ToughEvents() {}

    /** 坚忍：敌人血量低于阈值时，造成的伤害翻倍 */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        // 只处理"玩家受到伤害"
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;

        // 攻击者必须是敌对生物
        if (!(event.getSource().getEntity() instanceof Mob attacker)) return;
        if (!(attacker instanceof Enemy)) return;

        Contract tough = RunManager.firstOf(player, Effect.TOUGH);
        if (tough == null) return;

        float pct = attacker.getHealth() / attacker.getMaxHealth();
        if (pct <= tough.value()) {
            event.setAmount(event.getAmount() * 2.0f);
        }
    }

    /** 永夜四档：按档位调整时间 */
    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;
        if (p.level().getGameTime() % 200 != 0) return;

        // 白日（支援）：让时间保持在白天
        if (RunManager.has(p, Effect.SUP_DAY)) {
            if (p.level() instanceof net.minecraft.server.level.ServerLevel sl) {
                long t = sl.getDayTime() % 24000;
                if (t > 11000 && t < 13000) {
                    sl.setDayTime(1800);
                }
            }
        }

        var night = RunManager.firstOf(p, Effect.NIGHT);
        if (night == null) return;

        long time = p.level().getDayTime() % 24000;
        boolean isNight = time >= 13000 && time <= 23000;

        double v = night.value();   // -0.5 / 0.5 / 0.75 / 1.0

        if (v < 0) {
            // 白日：-3 分，白天延长（相当于时间走得更慢）
            // 实现：白天时不让时间进入夜晚 → 保持白天
            if (p.level() instanceof net.minecraft.server.level.ServerLevel sl) {
                if (!isNight && time > 11000 && time < 13000) {
                    sl.setDayTime(1000);   // 拉回早晨
                }
            }
            return;
        }

        if (v >= 1.0) {
            // 永夜：锁死夜晚
            if (p.level() instanceof net.minecraft.server.level.ServerLevel sl) {
                sl.setDayTime(18000);
            }
        }
        // 1.0 以下（+50% / +75%）由 NaturalEvents 处理怪物生成加成
    }
}
