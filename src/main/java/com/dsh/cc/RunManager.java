package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;

import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 行动状态管理。
 *
 * Phase 1（内存态）：重启游戏会丢失，阶段 2 换 SavedData。
 */
public final class RunManager {

    public static final class Run {
        public final Set<String> ids = new LinkedHashSet<>();
        public boolean active = false;
        public int deaths = 0;
        /** 支援补给是否已发放（防止重复给物品） */
        public boolean suppliesGranted = false;
        /** 复活支援是否已用掉 */
        public boolean reviveUsed = false;

        public int score() {
            int s = 0;
            for (String id : ids) {
                Contract c = ContractRegistry.byId(id);
                if (c != null) s += c.score();
            }
            return s;
        }
    }

    private static final Map<UUID, Run> RUNS = new HashMap<>();

    private RunManager() {}

    public static Run get(Player p) {
        return RUNS.computeIfAbsent(p.getUUID(), k -> new Run());
    }

    // ======================= 选择 / 清空 =======================

    public static String select(Player p, String id) {
        Run run = get(p);
        Contract c = ContractRegistry.byId(id);
        if (c == null) return "没有这个合约：" + id;
        if (run.ids.contains(id)) return "已经选过了：" + c.name();
        if (c.group() != null) {
            for (String other : run.ids) {
                Contract o = ContractRegistry.byId(other);
                if (o != null && c.group().equals(o.group())) {
                    return "与「" + o.name() + "」互斥，先取消它";
                }
            }
        }
        run.ids.add(id);
        apply(p, c);
        return null;
    }

    public static void clear(Player p) {
        Run run = get(p);
        for (String id : run.ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null) remove(p, c);
        }
        run.ids.clear();
        run.active = false;
        run.deaths = 0;
        run.suppliesGranted = false;
        run.reviveUsed = false;
    }

    public static void reapply(Player p) {
        for (String id : get(p).ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null) apply(p, c);
        }
    }

    // ======================= 属性修饰符 =======================

    private static UUID uuidOf(String contractId) {
        return UUID.nameUUIDFromBytes(("cc:" + contractId).getBytes(StandardCharsets.UTF_8));
    }

    private static void apply(Player p, Contract c) {
        switch (c.effect()) {
            case FLESH -> addMod(p, Attributes.MAX_HEALTH, c, c.value() - 1.0);
            case BLUNT -> addMod(p, Attributes.ATTACK_DAMAGE, c, c.value() - 1.0);
            case SLOW -> addMod(p, Attributes.MOVEMENT_SPEED, c, c.value() - 1.0);
            // 以下效果由事件或 tick 处理，这里只处理需要补血/补物品的
            case SUP_FOOD -> grantFood(p, c);
            case SUP_GEAR -> grantGear(p);
            case SUP_TORCH -> grantTorch(p, c);
            case SUP_NIGHTVISION -> grantNightVision(p);
            default -> { }
        }
        if (c.effect() == Effect.FLESH) {
            float max = p.getMaxHealth();
            if (p.getHealth() > max) p.setHealth(max);
        }
    }

    private static void remove(Player p, Contract c) {
        switch (c.effect()) {
            case FLESH -> removeMod(p, Attributes.MAX_HEALTH, c);
            case BLUNT -> removeMod(p, Attributes.ATTACK_DAMAGE, c);
            case SLOW -> removeMod(p, Attributes.MOVEMENT_SPEED, c);
            case SUP_NIGHTVISION -> p.removeEffect(MobEffects.NIGHT_VISION);
            default -> { }
        }
        float max = p.getMaxHealth();
        if (p.getHealth() > max) p.setHealth(max);
    }

    private static void addMod(Player p, net.minecraft.core.Holder<Attribute> attr, Contract c, double amount) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        AttributeModifier mod = new AttributeModifier(uuidOf(c.id()), "cc:" + c.id(), amount,
                AttributeModifier.Operation.MULTIPLY_BASE);
        if (!inst.hasModifier(mod)) inst.addPermanentModifier(mod);
    }

    private static void removeMod(Player p, net.minecraft.core.Holder<Attribute> attr, Contract c) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst != null) inst.removeModifier(uuidOf(c.id()));
    }

    // ======================= 支援补给 =======================

    private static void grantFood(Player p, Contract c) {
        if (!p.level().isClientSide()) {
            for (int i = 0; i < (int) c.value(); i++) {
                ItemStack st = new ItemStack(Items.BREAD, 1);
                if (!p.getInventory().add(st)) p.drop(st, false);
            }
        }
    }

    private static void grantGear(Player p) {
        if (p.level().isClientSide()) return;
        for (ItemStack st : new ItemStack[]{
                new ItemStack(Items.IRON_PICKAXE),
                new ItemStack(Items.IRON_SWORD),
                new ItemStack(Items.IRON_CHESTPLATE)
        }) {
            if (!p.getInventory().add(st)) p.drop(st, false);
        }
    }

    private static void grantTorch(Player p, Contract c) {
        if (p.level().isClientSide()) return;
        int n = (int) c.value();
        while (n > 0) {
            int batch = Math.min(64, n);
            ItemStack st = new ItemStack(Items.TORCH, batch);
            if (!p.getInventory().add(st)) p.drop(st, false);
            n -= batch;
        }
    }

    private static void grantNightVision(Player p) {
        if (!p.level().isClientSide()) {
            p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, Integer.MAX_VALUE, 0, false, false));
        }
    }

    // ======================= 查询 =======================

    public static double multiplier(Player p, Effect effect) {
        double m = 1.0;
        for (String id : get(p).ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null && c.effect() == effect) m *= c.value();
        }
        return m;
    }

    public static boolean has(Player p, Effect effect) {
        for (String id : get(p).ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null && c.effect() == effect) return true;
        }
        return false;
    }

    public static Contract firstOf(Player p, Effect effect) {
        for (String id : get(p).ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null && c.effect() == effect) return c;
        }
        return null;
    }
}
