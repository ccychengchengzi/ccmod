package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;

/**
 * 打开原版「创建新世界」界面。
 *
 * 不做任何预填（预填依赖私有字段，风险高），
 * 只保证能把界面打开。
 */
public final class WorldLauncher {

    private static final org.slf4j.Logger LOG = com.dsh.cc.ContingencyContract.LOG;

    private WorldLauncher() {}

    public static void create(Minecraft mc) {
        if (mc == null) return;
        LOG.info("[危机合约] WorldLauncher.create() 被调用");

        // 先尝试用反射构造一个干净的 CreateWorldScreen
        CreateWorldScreen screen = tryConstruct(mc);
        if (screen != null) {
            CreateWorldHook.suppress = true;
            mc.setScreen(screen);
            LOG.info("[危机合约] 已打开 CreateWorldScreen（反射构造）");
            return;
        }

        // 兜底 1：静态工厂（1.20.4 里可能有）
        screen = tryStatic(mc);
        if (screen != null) {
            CreateWorldHook.suppress = true;
            mc.setScreen(screen);
            LOG.info("[危机合约] 已打开 CreateWorldScreen（静态工厂）");
            return;
        }

        LOG.warn("[危机合约] 无法打开建世界界面，回主菜单");
        try {
            mc.setScreen(new TitleScreen());
        } catch (Throwable ignored) {
        }
    }

    /** 反射调用无参/少参的构造器 */
    private static CreateWorldScreen tryConstruct(Minecraft mc) {
        Class<CreateWorldScreen> cls = CreateWorldScreen.class;
        for (var ctor : cls.getDeclaredConstructors()) {
            Class<?>[] pts = ctor.getParameterTypes();
            Object[] args = new Object[pts.length];
            boolean ok = true;
            for (int i = 0; i < pts.length; i++) {
                Object v = defaultValue(pts[i], mc);
                if (v == NOTHING) { ok = false; break; }
                args[i] = v;
            }
            if (!ok) continue;
            try {
                ctor.setAccessible(true);
                Object r = ctor.newInstance(args);
                LOG.info("[危机合约] 构造器({}) 成功", pts.length);
                if (r instanceof CreateWorldScreen cws) return cws;
            } catch (Throwable t) {
                LOG.warn("[危机合约] 构造器({}) 失败: {}", pts.length, t.toString());
            }
        }
        return null;
    }

    /** 反射调用静态工厂 */
    private static CreateWorldScreen tryStatic(Minecraft mc) {
        Class<CreateWorldScreen> cls = CreateWorldScreen.class;
        for (var m : cls.getDeclaredMethods()) {
            if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
            if (!cls.isAssignableFrom(m.getReturnType())) continue;

            Class<?>[] pts = m.getParameterTypes();
            Object[] args = new Object[pts.length];
            boolean ok = true;
            for (int i = 0; i < pts.length; i++) {
                Object v = defaultValue(pts[i], mc);
                if (v == NOTHING) { ok = false; break; }
                args[i] = v;
            }
            if (!ok) continue;
            try {
                m.setAccessible(true);
                Object r = m.invoke(null, args);
                LOG.info("[危机合约] 静态方法 {} 结果: {}", m.getName(), r);
                if (r instanceof CreateWorldScreen cws) return cws;
            } catch (Throwable t) {
                LOG.warn("[危机合约] 静态方法 {} 失败: {}", m.getName(), t.toString());
            }
        }
        return null;
    }

    private static final Object NOTHING = new Object();

    private static Object defaultValue(Class<?> t, Minecraft mc) {
        if (t == Minecraft.class) return mc;
        if (t == java.nio.file.Path.class) return null;
        if (t == java.util.Optional.class) return java.util.Optional.empty();
        if (t == java.util.OptionalLong.class) return java.util.OptionalLong.empty();
        if (!t.isPrimitive()) return null;   // 任意引用类型传 null
        return NOTHING;                       // 基本类型不处理
    }
}
