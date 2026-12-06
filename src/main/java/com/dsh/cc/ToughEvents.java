package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;

/**
 * 坚忍：敌人血量低于阈值时，其造成的伤害翻倍。
 *
 * （永夜/白日由 TickEvents 处理）
 */
public final class ToughEvents {

    private ToughEvents() {}

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;

        if (!(event.getSource().getEntity() instanceof Mob attacker)) return;
        if (!(attacker instanceof Enemy)) return;

        Contract tough = RunManager.firstOf(player, Effect.TOUGH);
        if (tough == null) return;

        float pct = attacker.getHealth() / attacker.getMaxHealth();
        if (pct <= tough.value()) {
            event.setAmount(event.getAmount() * 2.0f);
        }
    }
}
