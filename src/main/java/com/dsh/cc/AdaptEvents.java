package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 适应（给敌人）：敌人每次受到某类伤害后，对该类伤害的抗性 +5%，
 * 上限由档位决定（10% / 25% / 50%）。
 *
 * 三类独立累积：
 *   MELEE   近战（剑/斧/空手）
 *   RANGED  远程（弓/弩/三叉戟）
 *   MAGIC   魔法（药水/龙息）
 *
 * 也就是说：一直用剑砍，敌人就越砍越硬；换弓箭又能打满。
 */
public final class AdaptEvents {

    public enum Cat { MELEE, RANGED, MAGIC }

    private static final String[] NAMES = {"近战", "远程", "魔法"};

    /** 敌人 → 各类抗性 */
    private static final Map<UUID, Map<Cat, Double>> STACK = new HashMap<>();

    private AdaptEvents() {}

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        // 只作用于敌对生物
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (!(mob instanceof Enemy)) return;
        if (mob.level().isClientSide()) return;

        // 找最近的玩家看是否签了适应
        Player player = mob.level().getNearestPlayer(mob, 64);
        if (player == null) return;

        Contract c = RunManager.firstOf(player, Effect.ADAPT);
        if (c == null) return;

        double cap = c.value();
        Cat cat = classify(event.getSource());

        Map<Cat, Double> map = STACK.computeIfAbsent(mob.getUUID(), k -> new HashMap<>());
        double cur = map.getOrDefault(cat, 0.0);

        // 1) 按抵抗性减免本次伤害
        if (cur > 0) {
            event.setAmount((float) (event.getAmount() * (1.0 - cur)));
        }

        // 2) 该类抗性 +5%
        double next = Math.min(cap, cur + 0.05);
        map.put(cat, next);

        // 提示（只在第一次叠满时提示，避免刷屏）
        if (next >= cap && cur < cap) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§8[适应] 该敌人" + NAMES[cat.ordinal()] + "抗性已满 "
                            + Math.round(cap * 100) + "%"), true);
        }
    }

    private static Cat classify(DamageSource src) {
        var attacker = src.getDirectEntity();

        if (attacker instanceof AbstractArrow) return Cat.RANGED;
        if (attacker instanceof Projectile) return Cat.RANGED;

        var owner = src.getEntity();
        if (owner instanceof LivingEntity le) {
            ItemStack w = le.getMainHandItem();
            if (w.getItem() instanceof SwordItem || w.getItem() instanceof AxeItem) return Cat.MELEE;
            return Cat.MELEE;
        }

        return Cat.MELEE;
    }

    /** 清理已死敌人的数据 */
    public static void cleanup() {
        if (STACK.size() > 2000) STACK.clear();
    }
}
