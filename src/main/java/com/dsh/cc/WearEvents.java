package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 破损：额外扣耐久。
 *
 * 只在服务端处理，且延迟到下一 tick（避免和物品同步打架）。
 */
public final class WearEvents {

    private WearEvents() {}

    /** 破坏方块后额外掉耐久 */
    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled()) return;
        Player p = event.getPlayer();
        if (!(p instanceof ServerPlayer sp)) return;

        // 延迟一 tick，避免和方块破坏的物品同步冲突
        sp.server.execute(() -> wear(sp));
    }

    /** 玩家造成伤害后额外掉耐久 */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer sp)) return;
        sp.server.execute(() -> wear(sp));
    }

    private static void wear(ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        if (stack.isEmpty()) return;
        if (!stack.isDamageableItem()) return;
        if (!RunManager.has(p, Effect.DURABILITY)) return;

        double extra = RunManager.multiplier(p, Effect.DURABILITY) - 1.0;
        if (extra <= 0) return;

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
