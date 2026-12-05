package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;




/**
 * 破损：使用工具时额外扣耐久。
 * 破损 I  1分：额外 10%
 * 破损 II 2分：额外 30%
 * 破损 III 3分：额外 50%
 *
 * 实现：玩家每次破坏方块 / 攻击后，按概率额外扣 1 点耐久。
 */
public final class WearEvents {

    private WearEvents() {}

    /** 破坏方块后：按概率额外掉耐久 */
    @SubscribeEvent
    public static void onBlockBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        if (event.isCanceled()) return;
        Player p = event.getPlayer();
        if (p == null) return;
        if (p.level().isClientSide()) return;
        if (!RunManager.has(p, Effect.DURABILITY)) return;

        double extra = RunManager.multiplier(p, Effect.DURABILITY) - 1.0;  // 0.10/0.30/0.50
        if (extra <= 0) return;

        // 按概率额外扣 1 点（1.2 次破坏 = 100% 额外扣 1 点）
        int rolls = (int) Math.floor(extra * 2);
        double frac = extra * 2 - rolls;
        int total = rolls + (p.getRandom().nextDouble() < frac ? 1 : 0);

        ItemStack tool = p.getMainHandItem();
        for (int i = 0; i < total && !tool.isEmpty(); i++) {
            tool.hurtAndBreak(1, p, e -> {});
            if (tool.isEmpty() || tool.getDamageValue() >= tool.getMaxDamage()) break;
        }
    }

    /** 攻击后：同样加速损耗武器 */
    @SubscribeEvent
    public static void onAttack(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;
        if (!RunManager.has(p, Effect.DURABILITY)) return;

        double extra = RunManager.multiplier(p, Effect.DURABILITY) - 1.0;
        if (extra <= 0) return;

        int rolls = (int) Math.floor(extra * 2);
        double frac = extra * 2 - rolls;
        int total = rolls + (p.getRandom().nextDouble() < frac ? 1 : 0);

        ItemStack weapon = p.getMainHandItem();
        for (int i = 0; i < total && !weapon.isEmpty(); i++) {
            weapon.hurtAndBreak(1, p, e -> {});
            if (weapon.isEmpty() || weapon.getDamageValue() >= weapon.getMaxDamage()) break;
        }
    }
}
