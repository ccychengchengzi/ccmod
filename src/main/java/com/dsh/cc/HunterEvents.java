package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 猎手：给附近敌人持续追加 FOLLOW_RANGE。
 * 不用 MobSpawnEvent，因为已存在的生物不会触发。
 */
public final class HunterEvents {

    private static final UUID HUNTER_ID =
            UUID.nameUUIDFromBytes("cc:hunter".getBytes(StandardCharsets.UTF_8));

    private HunterEvents() {}

    @SubscribeEvent
    public static void onMobTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob.level().isClientSide()) return;
        if (!(mob instanceof net.minecraft.world.entity.monster.Enemy)) return;
        if (mob.level().getGameTime() % 40 != 0) return;

        Player near = mob.level().getNearestPlayer(mob, 64);
        if (near == null) return;

        boolean hunter = RunManager.has(near, Effect.HUNTER);
        AttributeInstance inst = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (inst == null) return;

        boolean hasMod = inst.getModifier(HUNTER_ID) != null;

        if (hunter && !hasMod) {
            inst.addPermanentModifier(new AttributeModifier(
                    HUNTER_ID, "cc:hunter", 0.5,
                    AttributeModifier.Operation.MULTIPLY_BASE));
        } else if (!hunter && hasMod) {
            inst.removeModifier(HUNTER_ID);
        }
    }
}
