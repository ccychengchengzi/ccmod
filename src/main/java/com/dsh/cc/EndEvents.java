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
        handleAdds(player, dragon);
    }

    // ---- 龙威：最大生命 ×1.5 ----
    private static void handleDragonHp(Player player, EnderDragon dragon) {
        AttributeInstance inst = dragon.getAttribute(Attributes.MAX_HEALTH);
        if (inst == null) return;

        boolean want = RunManager.has(player, Effect.DRAGON_HP);
        boolean has = inst.getModifier(DRAGON_HP_ID) != null;

        if (want && !has) {
            double mult = RunManager.multiplier(player, Effect.DRAGON_HP);
            inst.addPermanentModifier(new AttributeModifier(
                    DRAGON_HP_ID, "cc:dragon_hp", mult - 1.0,
                    AttributeModifier.Operation.MULTIPLY_BASE));
            dragon.setHealth(dragon.getMaxHealth());
        } else if (!want && has) {
            inst.removeModifier(DRAGON_HP_ID);
        }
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
