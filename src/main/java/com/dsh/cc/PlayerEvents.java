package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class PlayerEvents {

    private PlayerEvents() {}

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        RunManager.reapply(event.getEntity());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        RunManager.reapply(event.getEntity());
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        RunManager.reapply(event.getEntity());
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        double mult = RunManager.multiplier(player, Effect.VULNERABLE);
        if (mult != 1.0) event.setAmount((float) (event.getAmount() * mult));
    }

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        double mult = RunManager.multiplier(event.getEntity(), Effect.MINE);
        if (mult != 1.0) event.setNewSpeed(event.getNewSpeed() * (float) mult);
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        double mult = RunManager.multiplier(player, Effect.HEAL);
        if (mult != 1.0) event.setAmount((float) (event.getAmount() * mult));
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player) {
            RunManager.Run run = RunManager.get(player);
            run.deaths++;
            if (RunManager.has(player, Effect.HARDCORE) && run.active) {
                run.active = false;
                if (!player.level().isClientSide()) {
                    player.sendSystemMessage(Component.literal(
                            "[Hardcore] Run failed. Score " + run.score() + " x 40%"));
                }
            }
            return;
        }

        if (event.getEntity() instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon) {
            Player killer = dragon.level().getNearestPlayer(dragon, 128);
            if (killer != null) {
                RunManager.Run run = RunManager.get(killer);
                run.active = false;
                if (!killer.level().isClientSide()) {
                    killer.sendSystemMessage(Component.literal(
                            "[Contingency Contract] Run complete! Score " + run.score()
                            + "  deaths " + run.deaths));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        // reserved: seal / regen / eternal night handled later
    }
}
