package com.dsh.cc;

import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;

import java.lang.reflect.Field;

/**
 * 突破原版属性上限（尤其是 MAX_HEALTH 的 1024 上限）。
 *
 * 背景：
 *   Minecraft 把每个属性包成 RangedAttribute，其中 maxValue 是 private final double。
 *   MAX_HEALTH 的上限是 1024（见 MC-97197），所以末影龙叠满词条算出的 1800 血
 *   会被静默钳到 1024。
 *
 * 做法：
 *   用反射把 RangedAttribute.maxValue 改大。这是各属性大修模组（AttributeFix 等）
 *   的通用手段。JDK 17 对 final 字段默认也有写保护，所以这里同时尝试：
 *     1) 直接 setAccessible + set
 *     2) 去掉 Field 的 final 修饰符后再 set
 *   两条都失败就安静降级（继续用 1024 上限），绝不让游戏崩。
 */
public final class AttributeUncap {

    /** 我们想要的新上限 */
    private static final double NEW_MAX_HEALTH = 100_000.0;
    private static final double NEW_MAX_DAMAGE = 10_000.0;

    private static boolean applied = false;
    private static boolean failed = false;

    private AttributeUncap() {}

    /** 启动时调用一次；失败也只记录一次日志 */
    public static void apply() {
        if (applied || failed) return;

        boolean ok1 = tryRaise(Attributes.MAX_HEALTH, NEW_MAX_HEALTH);
        boolean ok2 = tryRaise(Attributes.ATTACK_DAMAGE, NEW_MAX_DAMAGE);

        applied = ok1 || ok2;
        failed = !applied;

        if (applied) {
            ContingencyContract.LOG.info("[CC] 已突破属性上限：MAX_HEALTH -> {}, ATTACK_DAMAGE -> {}",
                    ok1 ? NEW_MAX_HEALTH : "1024(未变)", ok2 ? NEW_MAX_DAMAGE : "2048(未变)");
        } else {
            ContingencyContract.LOG.warn("[CC] 无法突破属性上限（继续使用原版上限 1024）");
        }
    }

    /**
     * 把某个属性的 maxValue 提到 target。
     * 注意：Attribute 是全局单例，改一次对所有实体生效。
     */
    private static boolean tryRaise(Attribute attr, double target) {
        if (!(attr instanceof RangedAttribute ranged)) return false;

        try {
            Field f = findMaxValueField(ranged.getClass());
            if (f == null) return false;

            f.setAccessible(true);
            Object cur = f.get(ranged);
            if (cur instanceof Double d && d >= target) return true;   // 已经被别的模组提过

            // 某些 JDK 会对 final 字段的写入抛异常，先尝试去掉 final 修饰
            try {
                Field mods = Field.class.getDeclaredField("modifiers");
                mods.setAccessible(true);
                mods.setInt(f, f.getModifiers() & ~java.lang.reflect.Modifier.FINAL);
            } catch (Throwable ignored) {
                // JDK 12+ 可能不让改 modifiers，直接试 set
            }

            f.setDouble(ranged, target);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 在 RangedAttribute 及其父类里找 maxValue 字段 */
    private static Field findMaxValueField(Class<?> cls) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getType() == double.class
                        && (f.getName().equals("maxValue") || f.getName().equals("maximumValue")
                            || f.getName().equals("field_111118_b") || f.getName().equals("f_22308_"))) {
                    return f;
                }
            }
            // 兜底：只要 double 且名字里带 max 的静态/实例字段
            for (Field f : c.getDeclaredFields()) {
                if (f.getType() == double.class && f.getName().toLowerCase().contains("max")) {
                    return f;
                }
            }
        }
        return null;
    }

    /** 是否成功突破（供 UI / 调试使用） */
    public static boolean isApplied() {
        return applied;
    }

    /** 取某个实体当前生命上限（安全版，避免被钳） */
    public static float safeMaxHealth(net.minecraft.world.entity.LivingEntity e) {
        AttributeInstance inst = e.getAttribute(Attributes.MAX_HEALTH);
        if (inst == null) return e.getMaxHealth();
        return (float) inst.getValue();
    }
}
