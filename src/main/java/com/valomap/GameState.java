package com.valomap;

import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Team;

/**
 * Match data sent by the datapack through a hidden bossbar named
 * "VALO|phase|seconds|scoreA|scoreB|attackingTeam|coins|spikeCarrier|planted|overtime".
 * phase: 1 buy, 2 action, 3 spike planted, 4 round end.   attackingTeam: 1 = team A attacks, 2 = team B attacks.
 */
public final class GameState {
    public static int phase, seconds, scoreA, scoreB, attack, coins, planted, overtime;
    public static String carrier = "";
    private static long lastNanos = 0L;

    /** One line of the scoreboard (index = player number 1..10 chosen by the datapack). */
    public static final class Rec {
        public String name = "";
        public int kills, deaths, assists, coins, weapon, armor, carrier;
    }

    public static final Rec[] recs = new Rec[10];
    public static final int[] hist = new int[40];      // round history codes: 0 none, 1..8 (see datapack)
    private static long teamNanos = 0L;

    public static int killedMe = 0;                    // number of the player who killed me last round
    public static final int[] repOut = new int[10];    // damage I did to player j (tenths of HP)
    public static final int[] repIn = new int[10];     // damage player j did to me
    public static final int[] repKiller = new int[10]; // who killed player j last round
    private static long reportNanos = 0L;

    private GameState() {
    }

    public static void parse(String name) {
        String[] p = name.split("\\|", -1);
        if (p.length < 10) {
            return;
        }
        try {
            phase = Integer.parseInt(p[1].trim());
            seconds = Integer.parseInt(p[2].trim());
            scoreA = Integer.parseInt(p[3].trim());
            scoreB = Integer.parseInt(p[4].trim());
            attack = Integer.parseInt(p[5].trim());
            coins = Integer.parseInt(p[6].trim());
            carrier = p[7].trim();
            planted = Integer.parseInt(p[8].trim());
            overtime = Integer.parseInt(p[9].trim());
            lastNanos = System.nanoTime();
        } catch (NumberFormatException ignored) {
            // malformed: keep the previous values
        }
    }

    /** "VALOT|h1,h2,...|name,k,d,a,coins,weapon,armor,carrier;...;" */
    public static void parseTeam(String text) {
        String[] p = text.split("\\|", -1);
        if (p.length < 3) {
            return;
        }
        String[] h = p[1].split(",", -1);
        for (int i = 0; i < hist.length; i++) {
            hist[i] = i < h.length ? toInt(h[i]) : 0;
        }
        String[] r = p[2].split(";", -1);
        for (int i = 0; i < 10; i++) {
            recs[i] = null;
            if (i >= r.length) {
                continue;
            }
            String[] f = r[i].split(",", -1);
            if (f.length < 8 || f[0].trim().isEmpty()) {
                continue;
            }
            Rec rec = new Rec();
            rec.name = f[0].trim();
            rec.kills = toInt(f[1]);
            rec.deaths = toInt(f[2]);
            rec.assists = toInt(f[3]);
            rec.coins = toInt(f[4]);
            rec.weapon = toInt(f[5]);
            rec.armor = toInt(f[6]);
            rec.carrier = toInt(f[7]);
            recs[i] = rec;
        }
        teamNanos = System.nanoTime();
    }

    /** "VALOR|killerOfMe|out,in,killerOfJ;out,in,killerOfJ;..." */
    public static void parseReport(String text) {
        String[] p = text.split("\\|", -1);
        if (p.length < 3) {
            return;
        }
        killedMe = toInt(p[1]);
        String[] t = p[2].split(";", -1);
        for (int j = 0; j < 10; j++) {
            repOut[j] = 0;
            repIn[j] = 0;
            repKiller[j] = 0;
            if (j < t.length) {
                String[] f = t[j].split(",", -1);
                if (f.length >= 3) {
                    repOut[j] = toInt(f[0]);
                    repIn[j] = toInt(f[1]);
                    repKiller[j] = toInt(f[2]);
                }
            }
        }
        reportNanos = System.nanoTime();
    }

    private static int toInt(String v) {
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static boolean teamFresh() {
        return System.nanoTime() - teamNanos < 2_500_000_000L;
    }

    public static boolean reportFresh() {
        return System.nanoTime() - reportNanos < 2_500_000_000L;
    }

    /** Index (0..9) of a player in the datapack table, or -1. */
    public static int indexOf(String name) {
        for (int i = 0; i < 10; i++) {
            if (recs[i] != null && recs[i].name.equals(name)) {
                return i;
            }
        }
        return -1;
    }

    /** true while the datapack keeps sending data (the bossbar is rendered every frame). */
    public static boolean fresh() {
        return System.nanoTime() - lastNanos < 1_500_000_000L;
    }

    /** A Valorant match is running (the datapack shows the sidebar "valo.sb") and the local player is in a team. */
    public static boolean matchActive(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            return false;
        }
        Objective sidebar = mc.level.getScoreboard().getDisplayObjective(1);
        if (sidebar == null || !"valo.sb".equals(sidebar.getName())) {
            return false;
        }
        Team team = mc.player.getTeam();
        return team != null && team.getName().startsWith("valo_");
    }

    public static boolean iAmTeamA(Minecraft mc) {
        Team team = mc.player == null ? null : mc.player.getTeam();
        return team != null && "valo_a".equals(team.getName());
    }

    /** true when my team attacks (needs fresh data, otherwise assumes attacker). */
    public static boolean iAmAttacker(Minecraft mc) {
        if (!fresh()) {
            return true;
        }
        return iAmTeamA(mc) ? attack == 1 : attack == 2;
    }
}
