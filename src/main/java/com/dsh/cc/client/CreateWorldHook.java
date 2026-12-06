package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * 「创建新世界」界面的统一处理：
 *
 *   1. 拦截：首次点创建 → 换成合约界面
 *   2. 放行：开始行动之后 → 保留原版界面
 *   3. 布局：原版界面只留「创建新的世界」，居中
 */
public final class CreateWorldHook {

    private CreateWorldHook() {}

    /** 程序主动打开时置 true，完全跳过 */
    public static boolean suppress = false;

    /** 「开始行动」之后置 true：下一次 CreateWorldScreen 放行 */
    private static boolean passNext = false;

    public static void allowNext() {
        passNext = true;
    }

    // ======================= 统一入口 =======================

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (!screen.getClass().getSimpleName().equals("CreateWorldScreen")) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        // 1) 程序主动打开 → 只改布局
        if (suppress) {
            suppress = false;
            scheduleLayout(mc, screen);
            return;
        }

        // 2) 开始行动之后 → 改布局，放行
        if (passNext) {
            passNext = false;
            com.dsh.cc.ContingencyContract.LOG.info("[危机合约] 放行 CreateWorldScreen");
            scheduleLayout(mc, screen);
            return;
        }

        // 3) 首次打开 → 换成合约界面
        com.dsh.cc.ContingencyContract.LOG.info("[危机合约] 拦截 CreateWorldScreen");
        mc.execute(() -> {
            try {
                if (mc.screen == screen) {
                    mc.setScreen(new MenuContractScreen(
                            new net.minecraft.client.gui.screens.TitleScreen(),
                            ids -> com.dsh.cc.PendingContracts.set(ids)));
                }
            } catch (Throwable t) {
                com.dsh.cc.ContingencyContract.LOG.warn("[危机合约] 替换失败: {}", t.toString());
            }
        });
    }

    // ======================= 布局 =======================

    private static void scheduleLayout(Minecraft mc, Screen screen) {
        mc.execute(() -> {
            try {
                layout(screen);
            } catch (Throwable ignored) {
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static void layout(Screen screen) {
        List<Object> widgets = null;
        try {
            for (var f : Screen.class.getDeclaredFields()) {
                if (java.util.List.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object v = f.get(screen);
                    if (v instanceof List<?> l && !l.isEmpty()
                            && l.get(0) instanceof AbstractWidget) {
                        widgets = (List<Object>) l;
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (widgets == null) return;

        Button createBtn = null;
        List<Object> toRemove = new ArrayList<>();

        for (Object w : widgets) {
            if (!(w instanceof Button b)) continue;
            String txt = b.getMessage().getString();
            if (txt.contains("创建") || txt.contains("Create")) {
                createBtn = b;
            } else if (txt.contains("取消") || txt.contains("Cancel")) {
                toRemove.add(w);
            }
        }

        widgets.removeAll(toRemove);

        if (createBtn != null) {
            int w = Math.max(200, createBtn.getWidth());
            createBtn.setX((screen.width - w) / 2);
            createBtn.setY(screen.height - 40);
            createBtn.setWidth(w);
        }
    }
}
