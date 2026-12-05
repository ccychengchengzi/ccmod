package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;

/**
 * 破损：使用工具 / 武器时额外扣耐久。
 *   破损 I  1分：+10%
 *   破损 II 2分：+30%
 *   破损 III 3分：+50%
 *
 * 只挂在"破坏方块"和"玩家造成伤害"两个事件上（1.20.4 都有）。
 */
public final class WearEvents {

    private WearEvents() {}

    /** 破坏方块后额外掉耐久 */
    @SubscribeEvent
    public static void onBlockBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        if (event.isCanceled()) return;
        Player p = event.getPlayer();
        if (p == null || p.level().isClientSide()) return;
        wear(p, p.getMainHandItem());
    }

    /** 玩家造成伤害后额外掉耐久 */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;
        wear(p, p.getMainHandItem());
    }

    private static void wear(Player p, ItemStack stack) {
        if (stack.isEmpty()) return;
        if (!stack.isDamageableItem()) return;
        if (!RunManager.has(p, Effect.DURABILITY)) return;

        double extra = RunManager.multiplier(p, Effect.DURABILITY) - 1.0;   // 0.10 / 0.30 / 0.50
        if (extra <= 0) return;

        // extra × 2 次额外扣 1 点（1.1x→20%，1.3x→60%，1.5x→100%）
        double times = extra * 2.0;
        int whole = (int) Math.floor(times);
        double frac = times - whole;
        int total = whole + (p.getRandom().nextDouble() < frac ? 1 : 0);

        for (int i = 0; i < total; i++) {
            if (stack.isEmpty() || !stack.isDamageableItem()) break;
            stack.setDamageValue(stack.getDamageValue() + 1);
            if (stack.getDamageValue() >= stack.getMaxDamage()) {
                stack.shrink(1);
                break;
            }
        }
    }
}
