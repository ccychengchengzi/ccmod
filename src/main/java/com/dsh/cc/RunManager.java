package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 行动状态管理（阶段 1：内存态，重进存档会丢失；阶段 2 换成存档持久化）。
 */
public final class RunManager {

    public static final class Run {
        public final Set<String> ids = new LinkedHashSet<>();
        public boolean active = false;
        public int deaths = 0;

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

    /** 选一条合约。返回错误信息，null 表示成功。 */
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
    }

    /** 登录 / 重生 / 换维度后重新施加，因为属性修饰符可能被清掉。 */
    public static void reapply(Player p) {
        for (String id : get(p).ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null) apply(p, c);
        }
    }

    private static UUID uuidOf(String contractId) {
        return UUID.nameUUIDFromBytes(("cc:" + contractId).getBytes(StandardCharsets.UTF_8));
    }

    private static void apply(Player p, Contract c) {
        switch (c.effect()) {
            case FLESH    -> addMod(p, Attributes.MAX_HEALTH,   c, c.value() - 1.0);
            case BLUNT    -> addMod(p, Attributes.ATTACK_DAMAGE, c, c.value() - 1.0);
            case SLOW     -> addMod(p, Attributes.MOVEMENT_SPEED, c, c.value() - 1.0);
            default -> { /* 其他效果在事件里读取，不挂属性 */ }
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
            case SLOW  -> removeMod(p, Attributes.MOVEMENT_SPEED, c);
            default -> {}
        }
        float max = p.getMaxHealth();
        if (p.getHealth() > max) p.setHealth(max);
    }

    private static void addMod(Player p, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr,
                               Contract c, double amount) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        AttributeModifier mod = new AttributeModifier(uuidOf(c.id()), "cc:" + c.id(), amount,
                AttributeModifier.Operation.MULTIPLY_BASE);
        if (!inst.hasModifier(mod)) inst.addPermanentModifier(mod);
    }

    private static void removeMod(Player p, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr,
                                  Contract c) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst != null) inst.removeModifier(uuidOf(c.id()));
    }

    /** 把所有同类效果乘起来，比如多档 fatigue 只会生效一个（互斥保证）。 */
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
}
