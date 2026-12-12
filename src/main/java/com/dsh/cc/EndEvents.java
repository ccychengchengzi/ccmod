package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 终局：龙威 / 水晶 / 群龙。
 *
 *   龙威 DRAGON_HP       龙最大生命 ×1.5
 *   水晶 DRAGON_CRYSTAL  龙的回血速度 ×2
 *   群龙 DRAGON_ADDS     每 15 秒生成 3 只末影螨
 */
public final class EndEvents {

    private static final Map<UUID, Integer> ADD_TIMER = new HashMap<>();
    private static final UUID DRAGON_HP_ID =
            UUID.nameUUIDFromBytes("cc:dragon_hp".getBytes());

    private EndEvents() {}

    @SubscribeEvent
    public static void onDragonTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof EnderDragon dragon)) return;
        if (dragon.level().isClientSide()) return;
        if (dragon.level().getGameTime() % 20 != 0) return;

        Player player = dragon.level().getNearestPlayer(dragon, 256);
        if (player == null) return;

        handleDragonHp(player, dragon);

        // 末影龙也吃通用敌人强化（精锐/狂暴/重甲/疾行/进阶/精英）
        // 它不是 Enemy 实例，所以 MobTickUnified 的通用分支覆盖不到，这里单独补上
        MobEvents.ensureAttributes(dragon, player);

        handleAdds(player, dragon);
    }

    // ---- 龙威：最大生命 ×1.5 ----
    private static void handleDragonHp(Player player, EnderDragon dragon) {
        AttributeInstance inst = dragon.getAttribute(Attributes.MAX_HEALTH);
        if (inst == null) return;

        double mult = RunManager.has(player, Effect.DRAGON_HP)
                ? RunManager.multiplier(player, Effect.DRAGON_HP) : 1.0;
        double amount = mult - 1.0;

        AttributeModifier cur = inst.getModifier(DRAGON_HP_ID);
        if (Math.abs(amount) < 1e-9) {
            if (cur != null) inst.removeModifier(DRAGON_HP_ID);
            return;
        }
        // 用 MULTIPLY_TOTAL，与敌人强化词条（精锐/进阶）叠加时逐次相乘，不会互相抵消
        if (cur != null) {
            if (Math.abs(cur.getAmount() - amount) < 1e-6
                    && cur.getOperation() == AttributeModifier.Operation.MULTIPLY_TOTAL) {
                return;
            }
            inst.removeModifier(DRAGON_HP_ID);
        }
        inst.addPermanentModifier(new AttributeModifier(
                DRAGON_HP_ID, "cc:dragon_hp", amount,
                AttributeModifier.Operation.MULTIPLY_TOTAL));

        // 上限变大后补满，确保血条显示的是新上限
        float max = dragon.getMaxHealth();
        if (dragon.getHealth() < max) dragon.setHealth(max);
    }

    // ---- 水晶：龙回血速度 ×2 ----
    @SubscribeEvent
    public static void onDragonHeal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof EnderDragon dragon)) return;
        if (dragon.level().isClientSide()) return;

        Player player = dragon.level().getNearestPlayer(dragon, 256);
        if (player == null) return;
        if (!RunManager.has(player, Effect.DRAGON_CRYSTAL)) return;

        double mult = RunManager.multiplier(player, Effect.DRAGON_CRYSTAL);  // 2.0
        if (mult > 1.0) {
            event.setAmount((float) (event.getAmount() * mult));
        }
    }

    // ---- 群龙：每 15 秒 3 只末影螨 ----
    private static void handleAdds(Player player, EnderDragon dragon) {
        if (!RunManager.has(player, Effect.DRAGON_ADDS)) return;

        int t = ADD_TIMER.getOrDefault(dragon.getUUID(), 0) + 20;
        if (t < 300) {
            ADD_TIMER.put(dragon.getUUID(), t);
            return;
        }
        ADD_TIMER.put(dragon.getUUID(), 0);

        for (int i = 0; i < 3; i++) {
            Endermite bug = EntityType.ENDERMITE.create(dragon.level());
            if (bug == null) continue;
            double dx = (dragon.getRandom().nextDouble() - 0.5) * 8;
            double dz = (dragon.getRandom().nextDouble() - 0.5) * 8;
            bug.moveTo(dragon.getX() + dx, dragon.getY(), dragon.getZ() + dz,
                    dragon.getRandom().nextFloat() * 360f, 0f);
            bug.setTarget(player);
            bug.setPersistenceRequired();
            dragon.level().addFreshEntity(bug);
        }
        player.displayClientMessage(
                net.minecraft.network.chat.Component.literal("§5[群龙] 末影螨增援！"), true);
    }
}
