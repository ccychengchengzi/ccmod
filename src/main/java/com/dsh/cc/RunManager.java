package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.ai.attributes.Attribute;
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

    public static String select(Player p, String id) {
        Run run = get(p);
        Contract c = ContractRegistry.byId(id);
        if (c == null) return "No such contract: " + id;
        if (run.ids.contains(id)) return "Already selected: " + c.name();
        if (c.group() != null) {
            for (String other : run.ids) {
                Contract o = ContractRegistry.byId(other);
                if (o != null && c.group().equals(o.group())) {
                    return "Conflicts with: " + o.name();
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
            case FLESH -> addMod(p, Attributes.MAX_HEALTH, c, c.value() - 1.0);
            case BLUNT -> addMod(p, Attributes.ATTACK_DAMAGE, c, c.value() - 1.0);
            case SLOW  -> addMod(p, Attributes.MOVEMENT_SPEED, c, c.value() - 1.0);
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
            case SLOW  -> removeMod(p, Attributes.MOVEMENT_SPEED, c);
            default -> { }
        }
        float max = p.getMaxHealth();
        if (p.getHealth() > max) p.setHealth(max);
    }

    private static void addMod(Player p, Attribute attr, Contract c, double amount) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        AttributeModifier mod = new AttributeModifier(uuidOf(c.id()), "cc:" + c.id(), amount,
                AttributeModifier.Operation.MULTIPLY_BASE);
        if (!inst.hasModifier(mod)) inst.addPermanentModifier(mod);
    }

    private static void removeMod(Player p, Attribute attr, Contract c) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst != null) inst.removeModifier(uuidOf(c.id()));
    }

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
}package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import net.minecraft.world.entity.ai.attributes.Attribute;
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

    public static String select(Player p, String id) {
        Run run = get(p);
        Contract c = ContractRegistry.byId(id);
        if (c == null) return "No such contract: " + id;
        if (run.ids.contains(id)) return "Already selected: " + c.name();
        if (c.group() != null) {
            for (String other : run.ids) {
                Contract o = ContractRegistry.byId(other);
                if (o != null && c.group().equals(o.group())) {
                    return "Conflicts with: " + o.name();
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
            case FLESH -> addMod(p, Attributes.MAX_HEALTH, c, c.value() - 1.0);
            case BLUNT -> addMod(p, Attributes.ATTACK_DAMAGE, c, c.value() - 1.0);
            case SLOW  -> addMod(p, Attributes.MOVEMENT_SPEED, c, c.value() - 1.0);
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
            case SLOW  -> removeMod(p, Attributes.MOVEMENT_SPEED, c);
            default -> { }
        }
        float max = p.getMaxHealth();
        if (p.getHealth() > max) p.setHealth(max);
    }

    private static void addMod(Player p, Attribute attr, Contract c, double amount) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        AttributeModifier mod = new AttributeModifier(uuidOf(c.id()), "cc:" + c.id(), amount,
                AttributeModifier.Operation.MULTIPLY_BASE);
        if (!inst.hasModifier(mod)) inst.addPermanentModifier(mod);
    }

    private static void removeMod(Player p, Attribute attr, Contract c) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst != null) inst.removeModifier(uuidOf(c.id()));
    }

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
