package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;

import java.lang.reflect.Constructor;

/**
 * 打开原版「创建新世界」界面（预填世界名/种子）。
 *
 * 1.20.4 的做法：
 *   用反射调用 CreateWorldScreen 的静态工厂（create / createFromExisting），
 *   任何一步失败就退回主菜单并打日志。
 */
public final class WorldLauncher {

    private static final org.slf4j.Logger LOG = com.dsh.cc.ContingencyContract.LOG;

    private WorldLauncher() {}

    public static void create(Minecraft mc) {
        if (mc == null) return;
        LOG.info("[危机合约] WorldLauncher.create() 开始");

        CreateWorldScreen screen = null;

        // 方案 1：静态工厂
        screen = tryStaticFactories(mc);
        LOG.info("[危机合约] 静态工厂结果: {}", screen);

        // 方案 2：直接构造
        if (screen == null) {
            screen = tryConstruct(mc);
            LOG.info("[危机合约] 构造器结果: {}", screen);
        }

        if (screen != null) {
            fillInputs(screen);
            CreateWorldHook.allowCreateWorldScreen = true;
            mc.setScreen(screen);
            LOG.info("[危机合约] 已打开建世界界面");
            return;
        }

        LOG.warn("[危机合约] 无法打开建世界界面，回主菜单");
        try {
            mc.setScreen(new TitleScreen());
        } catch (Throwable ignored) {
        }
    }

    // ======================= 方案 1 =======================

    private static CreateWorldScreen tryStaticFactories(Minecraft mc) {
        Class<CreateWorldScreen> cls = CreateWorldScreen.class;
        for (var m : cls.getDeclaredMethods()) {
            if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
            if (!cls.isAssignableFrom(m.getReturnType())) continue;

            Class<?>[] pts = m.getParameterTypes();
            Object[] args = new Object[pts.length];
            boolean ok = true;
            for (int i = 0; i < pts.length; i++) {
                if (pts[i] == Minecraft.class) {
                    args[i] = mc;
                } else if (pts[i].isAssignableFrom(Screen.class) || pts[i] == Screen.class) {
                    args[i] = null;
                } else if (pts[i] == java.nio.file.Path.class) {
                    args[i] = null;
                } else {
                    ok = false;
                    break;
                }
            }
            if (!ok) continue;

            try {
                m.setAccessible(true);
                Object r = m.invoke(null, args);
                LOG.info("[危机合约] 静态方法 {} 成功 -> {}", m.getName(), r);
                if (r instanceof CreateWorldScreen cws) return cws;
            } catch (Throwable t) {
                LOG.warn("[危机合约] 静态方法 {} 失败: {}", m.getName(), t.toString());
            }
        }
        return null;
    }

    // ======================= 方案 2 =======================

    private static CreateWorldScreen tryConstruct(Minecraft mc) {
        Class<CreateWorldScreen> cls = CreateWorldScreen.class;
        for (Constructor<?> ctor : cls.getDeclaredConstructors()) {
            Class<?>[] pts = ctor.getParameterTypes();
            Object[] args = new Object[pts.length];
            boolean ok = true;
            for (int i = 0; i < pts.length; i++) {
                if (pts[i] == Minecraft.class) {
                    args[i] = mc;
                } else if (pts[i] == Screen.class || pts[i].isAssignableFrom(TitleScreen.class)) {
                    args[i] = null;
                } else if (pts[i] == java.nio.file.Path.class) {
                    args[i] = null;
                } else if (pts[i] == java.util.Optional.class) {
                    args[i] = java.util.Optional.empty();
                } else if (pts[i] == java.util.OptionalLong.class) {
                    args[i] = java.util.OptionalLong.empty();
                } else {
                    ok = false;
                    break;
                }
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

    // ======================= 预填 =======================

    private static void fillInputs(CreateWorldScreen screen) {
        try {
            String wantName = com.dsh.cc.WorldOptions.worldName;
            String wantSeed = com.dsh.cc.WorldOptions.seed;

            for (var f : CreateWorldScreen.class.getDeclaredFields()) {
                if (f.getType() != net.minecraft.client.gui.components.EditBox.class) continue;
                f.setAccessible(true);
                Object v = f.get(screen);
                if (!(v instanceof net.minecraft.client.gui.components.EditBox box)) continue;

                String n = f.getName().toLowerCase();
                if (n.contains("name") && wantName != null && !wantName.isEmpty()) {
                    box.setValue(wantName);
                } else if (n.contains("seed") && wantSeed != null) {
                    box.setValue(wantSeed);
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
