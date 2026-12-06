package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * 改版「创建新世界」界面：
 *   - 只保留「创建新的世界」按钮，居中
 *   - 去掉「取消」
 */
public final class CreateWorldLayout {

    private CreateWorldLayout() {}

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (!screen.getClass().getSimpleName().equals("CreateWorldScreen")) return;

        // 延迟一 tick，等原版控件都建好
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        mc.execute(() -> {
            try {
                layout(screen);
            } catch (Throwable ignored) {
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static void layout(Screen screen) {
        // 反射拿 children / renderables 列表
        List<Object> widgets = null;
        for (var f : Screen.class.getDeclaredFields()) {
            if (java.util.List.class.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                Object v = f.get(screen);
                if (v instanceof List<?> l && !l.isEmpty()) {
                    Object first = l.get(0);
                    if (first instanceof AbstractWidget) {
                        widgets = (List<Object>) l;
                        break;
                    }
                }
            }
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

        // 删除「取消」
        widgets.removeAll(toRemove);

        // 「创建」居中
        if (createBtn != null) {
            int w = Math.max(200, createBtn.getWidth());
            int x = (screen.width - w) / 2;
            int y = screen.height - 40;
            createBtn.setX(x);
            createBtn.setY(y);
            createBtn.setWidth(w);
        }
    }
}
