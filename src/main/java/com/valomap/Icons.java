package com.valomap;

import net.minecraft.resources.ResourceLocation;

/** Weapon / armor pictures. Index = weapon number of the shop (3 Classic ... 21 Odin). EDIT HERE if a gun is wrong. */
public final class Icons {
    private Icons() {
    }

    /** name of the picture (assets/valomap/guns/NAME.png), size of the picture */
    private static final String[] GUN = new String[22];
    private static final boolean[] SMALL = new boolean[22];   // 180x60 picture instead of 384x128

    static {
        set(3, "glock_17", true);   // Classic
        set(4, "db_short", false);  // Shorty
        set(5, "b93r", false);      // Frenzy
        set(6, "hk_mk23", false);   // Ghost
        set(7, "m1911", false);     // Bandit
        set(8, "deagle", true);     // Sheriff
        set(9, "hk_mp5a5", false);  // Stinger
        set(10, "ump45", false);    // Spectre
        set(11, "m870", false);     // Bucky
        set(12, "aa12", false);     // Judge
        set(13, "g36k", false);     // Bulldog
        set(14, "m16a4", false);    // Guardian
        set(15, "m4a1", false);     // Phantom
        set(16, "ak47", false);     // Vandal
        set(17, "m700", false);     // Marshal
        set(18, "spr15hb", false);  // Outlaw
        set(19, "ai_awp", true);    // Operator
        set(20, "fn_evolys", false);// Ares
        set(21, "m249", true);      // Odin
    }

    private static void set(int n, String name, boolean small) {
        GUN[n] = name;
        SMALL[n] = small;
    }

    public static ResourceLocation gun(int n) {
        if (n < 3 || n > 21 || GUN[n] == null) {
            return null;
        }
        return new ResourceLocation(ValoMapMod.MODID, "guns/" + GUN[n] + ".png");
    }

    public static int gunW(int n) {
        return SMALL[n] ? 180 : 384;
    }

    public static int gunH(int n) {
        return SMALL[n] ? 60 : 128;
    }

    public static final ResourceLocation HEAVY = new ResourceLocation(ValoMapMod.MODID, "guns/diamant.png");
    public static final ResourceLocation LIGHT = new ResourceLocation(ValoMapMod.MODID, "guns/maille.png");
}
