package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 破损：额外扣耐久。
 *
 * 直接改 damage value，不 delay，不触发音效。
 */
public final class WearEvents {

    private WearEvents() {}

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getPlayer() instanceof ServerPlayer sp)) return;
        wear(sp);
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer sp)) return;
        wear(sp);
    }

    private static void wear(ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        if (stack.isEmpty()) return;
        if (!stack.isDamageableItem()) return;
        if (!RunManager.has(p, Effect.DURABILITY)) return;

        double extra = RunManager.multiplier(p, Effect.DURABILITY) - 1.0;
        if (extra <= 0) return;

        // 1.1x -> 20%，1.3x -> 60%，1.5x -> 100%
        double times = extra * 2.0;
        int whole = (int) Math.floor(times);
        double frac = times - whole;
        int total = whole + (p.getRandom().nextDouble() < frac ? 1 : 0);
        if (total <= 0) return;

        int newDamage = stack.getDamageValue() + total;
        if (newDamage >= stack.getMaxDamage()) {
            stack.shrink(1);
        } else {
            stack.setDamageValue(newDamage);
        }
    }
}
