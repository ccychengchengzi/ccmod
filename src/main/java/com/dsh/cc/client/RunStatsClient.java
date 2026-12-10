package com.dsh.cc.client;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 客户端持有的结算数据（由 ResultPainter 解析后写入） */
public final class RunStatsClient {

    private static final List<ResultScreen.Fighter> LIST = new ArrayList<>();

    private RunStatsClient() {}

    public static void set(List<ResultScreen.Fighter> fighters) {
        LIST.clear();
        LIST.addAll(fighters);
    }

    public static boolean isEmpty() {
        return LIST.isEmpty();
    }

    public static List<ResultScreen.Fighter> get() {
        return new ArrayList<>(LIST);
    }

    public static void clear() {
        LIST.clear();
    }

    /** 解析 "uuid,name,dmg,deaths;..." */
    public static void parseAndSet(String payload) {
        List<ResultScreen.Fighter> out = new ArrayList<>();
        if (payload != null && !payload.isBlank()) {
            for (String row : payload.split(";")) {
                if (row.isBlank()) continue;
                String[] f = row.split(",");
                if (f.length < 4) continue;
                try {
                    UUID id = UUID.fromString(f[0].trim());
                    String name = f[1];
                    float dmg = Float.parseFloat(f[2].trim());
                    int deaths = Integer.parseInt(f[3].trim());
                    out.add(new ResultScreen.Fighter(id, name, dmg, deaths));
                } catch (Throwable ignored) {
                }
            }
        }
        set(out);
    }
}
