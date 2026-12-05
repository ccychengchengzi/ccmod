package com.dsh.cc;

/**
 * 世界创建参数（从地图选择界面带过来）。
 */
public final class WorldOptions {

    public static String worldName = "新的世界";
    public static String seed = "";
    public static int gameMode = 0;      // 0生存 1创造 2硬核
    public static int difficulty = 2;    // 0和平 1简单 2普通 3困难
    public static boolean structures = true;
    public static boolean cheats = false;

    private WorldOptions() {}

    public static boolean hasSeed() {
        return seed != null && !seed.isEmpty();
    }

    public static String summary() {
        return worldName + " / 种子:" + (hasSeed() ? seed : "随机");
    }
}
