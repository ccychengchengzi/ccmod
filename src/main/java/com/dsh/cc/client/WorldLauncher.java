package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * 用 WorldOptions 参数打开原版建世界界面（预填名字/种子）。
 *
 * 兜底策略：
 *  1) 反射找 CreateWorldScreen 的静态工厂方法（返回 CreateWorldScreen 的）
 *  2) 找到就先打开，再用反射把 EditBox 填上
 *  3) 找不到就打开一个最基础的原版建世界界面（用户手动填）
 */
public final class WorldLauncher {

    private WorldLauncher() {}

    public static void create(Minecraft mc) {
        if (mc == null) return;

        com.dsh.cc.ContingencyContract.LOG.info("[危机合约] WorldLauncher.create() 开始");
        CreateWorldScreen screen = findOrCreate(mc);
        com.dsh.cc.ContingencyContract.LOG.info("[危机合约] findOrCreate 结果: {}", screen);
        if (screen != null) {
            fillInputs(screen);
            // 放行，避免 CreateWorldHook 又把它换回合约界面
            CreateWorldHook.allowCreateWorldScreen = true;
            mc.setScreen(screen);
            return;
        }

        // 最后兜底：回主菜单
        try {
            mc.setScreen(new TitleScreen());
        } catch (Throwable ignored) {
        }
    }

    /** 尝试找静态工厂方法 */
    private static CreateWorldScreen findOrCreate(Minecraft mc) {
        Class<CreateWorldScreen> cls = CreateWorldScreen.class;

        for (Method m : cls.getDeclaredMethods()) {
            if (!Modifier.isStatic(m.getModifiers())) continue;
            if (!cls.isAssignableFrom(m.getReturnType())) continue;

            Class<?>[] pts = m.getParameterTypes();
            Object[] args = new Object[pts.length];
            boolean ok = true;
            for (int i = 0; i < pts.length; i++) {
                if (pts[i] == Minecraft.class) {
                    args[i] = mc;
                } else if (pts[i] == Screen.class || pts[i] == CreateWorldScreen.class) {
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
                com.dsh.cc.ContingencyContract.LOG.info("[危机合约] 尝试方法 {} -> {}", m.getName(), r);
                if (r instanceof CreateWorldScreen cws) return cws;
            } catch (Throwable t) {
                com.dsh.cc.ContingencyContract.LOG.warn("[危机合约] 方法 {} 失败: {}", m.getName(), t.toString());
            }
        }
        return null;
    }

    /** 反射把世界名/种子填进去 */
    private static void fillInputs(CreateWorldScreen screen) {
        try {
            String wantName = com.dsh.cc.WorldOptions.worldName;
            String wantSeed = com.dsh.cc.WorldOptions.seed;

            for (Field f : CreateWorldScreen.class.getDeclaredFields()) {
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
