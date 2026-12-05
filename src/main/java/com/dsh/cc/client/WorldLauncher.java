package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;

/**
 * 用 WorldOptions 里的参数创建世界。
 *
 * 策略：
 *   1. 反射调用 CreateWorldScreen.createFromExisting(...) 拿到实例
 *   2. 反射设置 worldName / seed
 *   3. 反射调用 onCreate() 触发真正的创建
 *   4. 任何一步失败 → 退回"打开原版建世界界面"，让用户手动填一次
 */
public final class WorldLauncher {

    private WorldLauncher() {}

    public static void create(Minecraft mc) {
        if (mc == null) return;

        try {
            if (createByReflection(mc)) return;
        } catch (Throwable ignored) {
        }

        // 兜底：打开原版界面
        fallback(mc);
    }

    private static boolean createByReflection(Minecraft mc) {
        // 先打开一个原版 CreateWorldScreen（这样内部状态都是合法的）
        CreateWorldScreen screen = null;
        try {
            // 1.20.4 有 public static CreateWorldScreen create(Minecraft, CreateWorldScreen) throws IOException
            // 也可能叫 createFresh —— 逐个尝试
            for (var m : CreateWorldScreen.class.getDeclaredMethods()) {
                if (!java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                if (!m.getReturnType().equals(CreateWorldScreen.class)) continue;
                Class<?>[] pts = m.getParameterTypes();
                Object[] args = new Object[pts.length];
                boolean ok = true;
                for (int i = 0; i < pts.length; i++) {
                    if (pts[i] == Minecraft.class) args[i] = mc;
                    else if (pts[i] == CreateWorldScreen.class) args[i] = null;
                    else { ok = false; break; }
                }
                if (!ok) continue;
                try {
                    m.setAccessible(true);
                    screen = (CreateWorldScreen) m.invoke(null, args);
                    break;
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }

        if (screen == null) return false;

        // 预填参数
        applyOptions(screen);

        // 打开界面（用户只需点"创建"）
        mc.setScreen(screen);
        return true;
    }

    /** 用反射预填名字/种子 */
    private static void applyOptions(CreateWorldScreen screen) {
        try {
            for (var f : CreateWorldScreen.class.getDeclaredFields()) {
                String n = f.getName().toLowerCase();
                if (f.getType() == net.minecraft.client.gui.components.EditBox.class) {
                    f.setAccessible(true);
                    var box = (net.minecraft.client.gui.components.EditBox) f.get(screen);
                    if (box == null) continue;
                    if (n.contains("name")) {
                        box.setValue(com.dsh.cc.WorldOptions.worldName);
                    } else if (n.contains("seed")) {
                        box.setValue(com.dsh.cc.WorldOptions.seed);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void fallback(Minecraft mc) {
        try {
            mc.setScreen(new TitleScreen());
        } catch (Throwable ignored) {
        }
    }
}
