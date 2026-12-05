package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 终局：龙威 / 水晶 / 群龙。靠龙自己的 tick 驱动。
 */
public final class EndEvents {

    private static final Map<UUID, Integer> ADD_TIMER = new HashMap<>();
    private static final Map<UUID, Integer> CRYSTAL_TIMER = new HashMap<>();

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
        handleCrystals(player, dragon);
    }

    private static void handleDragonHp(Player player, EnderDragon dragon) {
        if (!RunManager.has(player, Effect.DRAGON_HP)) return;
        double mult = RunManager.multiplier(player, Effect.DRAGON_HP);
        if (mult <= 1.0) return;

        AttributeInstance inst = dragon.getAttribute(Attributes.MAX_HEALTH);
        if (inst == null) return;

        UUID id = UUID.nameUUIDFromBytes("cc:dragon_hp".getBytes());
        AttributeModifier mod = new AttributeModifier(id, "cc:dragon_hp", mult - 1.0,
                AttributeModifier.Operation.MULTIPLY_BASE);
        if (!inst.hasModifier(mod)) {
            inst.addPermanentModifier(mod);
            dragon.setHealth(dragon.getMaxHealth());
        }
    }

    private static void handleAdds(Player player, EnderDragon dragon) {
        if (!RunManager.has(player, Effect.DRAGON_ADDS)) return;

        int t = ADD_TIMER.getOrDefault(dragon.getUUID(), 0) + 20;
        if (t < 400) {
            ADD_TIMER.put(dragon.getUUID(), t);
            return;
        }
        ADD_TIMER.put(dragon.getUUID(), 0);

        for (int i = 0; i < 3; i++) {
            Endermite bug = EntityType.ENDERMITE.create(dragon.level());
            if (bug == null) continue;
            double dx = (dragon.getRandom().nextDouble() - 0.5) * 6;
            double dz = (dragon.getRandom().nextDouble() - 0.5) * 6;
            bug.moveTo(dragon.getX() + dx, dragon.getY() + 1, dragon.getZ() + dz,
                    dragon.getRandom().nextFloat() * 360f, 0f);
            bug.setTarget(player);
            dragon.level().addFreshEntity(bug);
        }
    }

    private static void handleCrystals(Player player, EnderDragon dragon) {
        if (!RunManager.has(player, Effect.DRAGON_CRYSTAL)) return;

        var crystals = dragon.level().getEntitiesOfClass(EndCrystal.class,
                new net.minecraft.world.phys.AABB(-64, 0, -64, 64, 256, 64));
        int alive = 0;
        for (EndCrystal c : crystals) if (c.isAlive()) alive++;
        if (alive >= 10) return;

        int t = CRYSTAL_TIMER.getOrDefault(dragon.getUUID(), 0) + 20;
        if (t < 600) {
            CRYSTAL_TIMER.put(dragon.getUUID(), t);
            return;
        }
        CRYSTAL_TIMER.put(dragon.getUUID(), 0);

        for (int r = 0; r < 10; r++) {
            BlockPos pos = new BlockPos(r * 4 - 18, 70, (r % 2 == 0) ? 4 : -4);
            if (!dragon.level().isEmptyBlock(pos)) continue;
            EndCrystal crystal = EntityType.END_CRYSTAL.create(dragon.level());
            if (crystal == null) break;
            crystal.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0f, 0f);
            crystal.setBeamTarget(new BlockPos(0, 70, 0));
            dragon.level().addFreshEntity(crystal);
            break;
        }
    }
}
