package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * 压制：减少敌方攻击间隔。
 *
 * MC 没有"攻击间隔"属性，但攻击冷却由 ATTACK_SPEED 控制：
 *   攻击间隔 = 1 / ATTACK_SPEED
 * 所以提高 ATTACK_SPEED 就等于缩短间隔。
 *
 * 压制 I  1分：间隔 -20%  → ATTACK_SPEED ×1.25
 * 压制 II 2分：间隔 -30%  → ATTACK_SPEED ×1.43
 * 压制 III 3分：间隔 -40% → ATTACK_SPEED ×1.67
 */
public final class SuppressEvents {

    private static final UUID MOD_ID =
            UUID.nameUUIDFromBytes("cc:suppress".getBytes(StandardCharsets.UTF_8));

    private SuppressEvents() {}

    @SubscribeEvent
    public static void onMobTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob.level().isClientSide()) return;
        if (!(mob instanceof Enemy)) return;
        if (mob.level().getGameTime() % 40 != 0) return;   // 每 2 秒检查一次

        Player near = mob.level().getNearestPlayer(mob, 64);
        if (near == null) return;

        AttributeInstance inst = mob.getAttribute(Attributes.ATTACK_SPEED);
        if (inst == null) return;

        double reduce = 0;
        var c = RunManager.firstOf(near, Effect.SUPPRESS);
        if (c != null) reduce = c.value();     // 0.20 / 0.30 / 0.40

        boolean has = inst.getModifier(MOD_ID) != null;

        if (reduce > 0) {
            // ATTACK_SPEED 倍数 = 1 / (1 - reduce)
            //   0.20 → 1.25
            //   0.30 → 1.43
            //   0.40 → 1.67
            double mult = 1.0 / (1.0 - reduce) - 1.0;

            if (!has) {
                inst.addPermanentModifier(new AttributeModifier(
                        MOD_ID, "cc:suppress", mult,
                        AttributeModifier.Operation.MULTIPLY_BASE));
            } else {
                // 档位可能变了，检查数值
                var mod = inst.getModifier(MOD_ID);
                if (mod != null && Math.abs(mod.getAmount() - mult) > 0.01) {
                    inst.removeModifier(MOD_ID);
                    inst.addPermanentModifier(new AttributeModifier(
                            MOD_ID, "cc:suppress", mult,
                            AttributeModifier.Operation.MULTIPLY_BASE));
                }
            }
        } else if (has) {
            inst.removeModifier(MOD_ID);
        }
    }
}
