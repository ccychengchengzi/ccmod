package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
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
import net.neoforged.neoforge.event.server.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 终局强化：
 *  - 龙威：末影龙生命 ×1.5
 *  - 水晶：水晶会重生
 *  - 群龙：末影龙附带小怪
 */
public final class EndEvents {

    private static final Map<UUID, Integer> ADD_TIMER = new HashMap<>();
    private static int crystalTimer = 0;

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
        if (t < 20 * 20) {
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

    /** 水晶重生 */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (level.dimension() != net.minecraft.world.level.Level.END) continue;
            if (level.getGameTime() % 20 != 0) continue;

            Player player = null;
            for (Player p : level.players()) { player = p; break; }
            if (player == null) continue;
            if (!RunManager.has(player, Effect.DRAGON_CRYSTAL)) continue;

            var crystals = level.getEntitiesOfClass(EndCrystal.class,
                    new net.minecraft.world.phys.AABB(-64, 0, -64, 64, 256, 64));
            int alive = 0;
            for (EndCrystal c : crystals) if (c.isAlive()) alive++;
            if (alive >= 10) continue;

            crystalTimer += 20;
            if (crystalTimer < 20 * 30) continue;
            crystalTimer = 0;

            for (int r = 0; r < 10; r++) {
                BlockPos pos = new BlockPos(r * 4 - 18, 70, (r % 2 == 0) ? 4 : -4);
                if (!level.isEmptyBlock(pos)) continue;
                EndCrystal crystal = EntityType.END_CRYSTAL.create(level);
                if (crystal == null) break;
                crystal.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0f, 0f);
                crystal.setBeamTarget(new BlockPos(0, 70, 0));
                level.addFreshEntity(crystal);
                break;
            }
        }
    }
}
