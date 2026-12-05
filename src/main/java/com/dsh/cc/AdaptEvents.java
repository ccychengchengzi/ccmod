package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.AxeItem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingHurtEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 适应：按伤害来源分类累积抗性。
 *
 *   近战（剑/斧/怪手）  最大 10% / 25% / 50%（按档）
 *   远程（弓/弩/三叉戟）  同上，各自独立
 *   爆炸               同上，各自独立
 *   魔法（药水/龙息）    同上，各自独立
 *
 * 每次受伤该类 +5%，脱战 10 秒后全部清零。
 */
public final class AdaptEvents {

    /** 抗性类别 */
    public enum Cat { MELEE, RANGED, EXPLOSION, MAGIC }

    /** 玩家 → 各类当前抗性 */
    private static final Map<UUID, Map<Cat, Double>> STACK = new HashMap<>();
    private static final Map<UUID, Long> LAST_HURT = new HashMap<>();

    private static final String[] NAMES = {"近战", "远程", "爆炸", "魔法"};

    private AdaptEvents() {}

    // ======================= 受伤 =======================

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;

        Contract c = RunManager.firstOf(p, Effect.ADAPT);
        if (c == null) return;

        double cap = c.value();                      // 0.10 / 0.25 / 0.50
        Cat cat = classify(event.getSource(), event.getEntity());

        Map<Cat, Double> map = STACK.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        double cur = map.getOrDefault(cat, 0.0);

        // 1) 按该类当前抗性减免
        if (cur > 0) {
            event.setAmount((float) (event.getAmount() * (1.0 - cur)));
        }

        // 2) 该类 +5%，不超过上限
        double next = Math.min(cap, cur + 0.05);
        map.put(cat, next);
        LAST_HURT.put(p.getUUID(), p.level().getGameTime());

        if (next > cur) {
            p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "§b[适应] " + NAMES[cat.ordinal()] + "抗性 "
                            + Math.round(next * 100) + "% / " + Math.round(cap * 100) + "%"), true);
        }
    }

    /** 判断伤害属于哪一类 */
    private static Cat classify(DamageSource src, LivingEntity victim) {
        // 爆炸
        var key = src.typeHolder().unwrapKey();
        String name = key.map(k -> k.location().getPath()).orElse("");
        if (name.contains("explosion")) return Cat.EXPLOSION;

        // 魔法 / 药水 / 龙息
        if (name.contains("indirect_magic") || name.contains("magic")
                || name.contains("dragon_breath") || name.contains("wither")
                || name.contains("thorns")) {
            return Cat.MAGIC;
        }

        // 直接伤害的实体
        var attacker = src.getDirectEntity();
        var owner = src.getEntity();

        // 远程：箭 / 三叉戟 / 雪球 / 火球
        if (attacker instanceof AbstractArrow) return Cat.RANGED;
        if (attacker instanceof net.minecraft.world.entity.projectile.ThrownTrident) return Cat.RANGED;
        if (attacker instanceof net.minecraft.world.entity.projectile.Projectile) return Cat.RANGED;

        // 近战：看攻击者手里的武器
        if (owner instanceof LivingEntity le) {
            ItemStack weapon = le.getMainHandItem();
            if (weapon.getItem() instanceof SwordItem) return Cat.MELEE;
            if (weapon.getItem() instanceof AxeItem) return Cat.MELEE;
            if (weapon.isEmpty()) return Cat.MELEE;
            return Cat.MELEE;
        }

        // 兜底
        return Cat.MELEE;
    }

    // ======================= 脱战清零 =======================

    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (p.level().isClientSide()) return;
        if (p.level().getGameTime() % 20 != 0) return;

        Long last = LAST_HURT.get(p.getUUID());
        if (last == null) return;

        if (p.level().getGameTime() - last > 200) {    // 10 秒
            STACK.remove(p.getUUID());
            LAST_HURT.remove(p.getUUID());
        }
    }

    public static void reset(Player p) {
        STACK.remove(p.getUUID());
        LAST_HURT.remove(p.getUUID());
    }

    /** 给 /cc status 用 */
    public static String describe(Player p) {
        Map<Cat, Double> map = STACK.get(p.getUUID());
        if (map == null || map.isEmpty()) return "无";
        StringBuilder sb = new StringBuilder();
        for (Cat cat : Cat.values()) {
            double v = map.getOrDefault(cat, 0.0);
            if (v > 0) {
                sb.append(NAMES[cat.ordinal()]).append(" ")
                  .append(Math.round(v * 100)).append("%  ");
            }
        }
        return sb.length() == 0 ? "无" : sb.toString().trim();
    }
}
