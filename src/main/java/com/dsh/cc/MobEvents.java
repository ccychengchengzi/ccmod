package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * 敌人强化：生成时挂属性。
 * 阶段 1 只做 生命/护甲/攻击/移速 四项。
 */
public final class MobEvents {

    private MobEvents() {}

    @SubscribeEvent
    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        Mob mob = event.getEntity();
        Level level = event.getLevel().getLevel();
        Player nearest = level.getNearestPlayer(mob, 128.0D);
        if (nearest == null) return;
        applyToMob(nearest, mob);
    }

    private static void applyToMob(Player player, Mob mob) {
        double hp = RunManager.multiplier(player, Effect.ENEMY_HP);
        if (hp != 1.0) add(mob, Attributes.MAX_HEALTH, "ehp", hp - 1.0);

        double atk = RunManager.multiplier(player, Effect.ENEMY_ATK);
        if (atk != 1.0) add(mob, Attributes.ATTACK_DAMAGE, "eatk", atk - 1.0);

        double spd = RunManager.multiplier(player, Effect.ENEMY_SPD);
        if (spd != 1.0) add(mob, Attributes.MOVEMENT_SPEED, "espd", spd - 1.0);

        if (RunManager.has(player, Effect.ENEMY_ARMOR)) {
            add(mob, Attributes.ARMOR, "earmor", 8.0);
        }

        if (hp != 1.0) mob.setHealth(mob.getMaxHealth());
    }

    private static void add(LivingEntity entity, Holder<Attribute> attr, String tag, double amount) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst == null) return;
        UUID id = UUID.nameUUIDFromBytes(("cc:" + tag).getBytes(StandardCharsets.UTF_8));
        AttributeModifier mod = new AttributeModifier(id, "cc:" + tag, amount,
                AttributeModifier.Operation.MULTIPLY_BASE);
        if (!inst.hasModifier(mod)) inst.addPermanentModifier(mod);
    }
}
