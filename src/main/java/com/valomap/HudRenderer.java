package com.valomap;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Top-center match bar like in Valorant: YOUR team is always on the left. Attackers are red, defenders blue-green.
 * Heads of dead players disappear. When the spike is planted the timer becomes a pulsing beacon.
 * The spike carrier gets a small beacon under the colored band (attackers only). Coins are drawn bottom-right.
 */
public final class HudRenderer {
    private static final int SLOT = 18;
    private static final int SLOTS = 5;
    private static final int SCORE_W = 22;
    private static final int PILL_W = 44;       // width of the center hexagon at its top / bottom edge
    private static final int TIP = 7;           // how far the hexagon points out at mid height
    private static final int GAP = 3;           // gap between the center hexagon and the team bars
    private static final int BAR_H = 26;        // 16 px head + 5 px margin above and below
    private static final int TOP = 3;

    private static final int COLOR_ATTACK = 0xC0B8454A;
    private static final int COLOR_DEFENSE = 0xC03A9E96;
    private static final int COLOR_PILL = 0xD0181C20;
    private static final int COLOR_PILL_SPIKE = 0xD05A1E1E;

    private HudRenderer() {
    }

    /** x offset (to the left / right of the center) of the hexagon edge at row r. */
    private static double pillHalf(int row) {
        double t = Math.abs(2.0 * (row + 0.5) / BAR_H - 1.0);   // 0 at mid height, 1 at top / bottom
        return PILL_W / 2.0 + TIP * (1.0 - t);
    }

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null || !GameState.matchActive(mc) || !GameState.fresh()) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        String myTeam = mc.player.getTeam().getName();
        Scoreboard sb = mc.level.getScoreboard();
        List<PlayerInfo> mine = new ArrayList<>();
        List<PlayerInfo> theirs = new ArrayList<>();
        if (mc.getConnection() != null) {
            for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
                PlayerTeam t = sb.getPlayersTeam(info.getProfile().getName());
                if (t == null || !t.getName().startsWith("valo_")) {
                    continue;
                }
                (t.getName().equals(myTeam) ? mine : theirs).add(info);
            }
        }
        Comparator<PlayerInfo> byName = Comparator.comparing(i -> i.getProfile().getName());
        mine.sort(byName);
        theirs.sort(byName);

        boolean attacker = GameState.iAmAttacker(mc);
        int leftColor = attacker ? COLOR_ATTACK : COLOR_DEFENSE;
        int rightColor = attacker ? COLOR_DEFENSE : COLOR_ATTACK;

        int cx = screenWidth / 2;
        int slotsW = SLOT * SLOTS;
        int innerOffset = PILL_W / 2 + TIP + GAP;               // narrowest distance bar <-> center
        int leftX0 = cx - innerOffset - SCORE_W - slotsW;
        int rightX0 = cx + innerOffset + SCORE_W;

        // colored bars (slanted inner ends) and the center hexagon, row by row
        boolean planted = GameState.planted == 1 || GameState.phase == 3;
        for (int r = 0; r < BAR_H; r++) {
            int y = TOP + r;
            int half = (int) Math.round(pillHalf(r));
            g.fill(leftX0, y, cx - half - GAP, y + 1, leftColor);
            g.fill(cx + half + GAP, y, rightX0 + slotsW, y + 1, rightColor);
            g.fill(cx - half, y, cx + half, y + 1, planted ? COLOR_PILL_SPIKE : COLOR_PILL);
        }

        boolean mineIsA = GameState.iAmTeamA(mc);
        String myScore = String.valueOf(mineIsA ? GameState.scoreA : GameState.scoreB);
        String enemyScore = String.valueOf(mineIsA ? GameState.scoreB : GameState.scoreA);
        int scoreY = TOP + (BAR_H - 8) / 2;
        g.drawString(mc.font, myScore, cx - innerOffset - SCORE_W / 2 - mc.font.width(myScore) / 2 + 2, scoreY, 0xFFFFFFFF, true);
        g.drawString(mc.font, enemyScore, cx + innerOffset + SCORE_W / 2 - mc.font.width(enemyScore) / 2 - 2, scoreY, 0xFFFFFFFF, true);

        drawHeads(g, mine, leftX0 + 3, attacker);
        drawHeads(g, theirs, rightX0, false);

        // center: timer, or a pulsing beacon once the spike is planted
        if (planted) {
            double t = (System.currentTimeMillis() % 900L) / 900.0;
            float scale = (float) (1.0 + 0.5 * (0.5 + 0.5 * Math.sin(t * Math.PI * 2.0)));
            g.pose().pushPose();
            g.pose().translate(cx, TOP + BAR_H / 2.0, 0.0);
            g.pose().scale(scale, scale, 1.0F);
            g.renderItem(new ItemStack(Items.BEACON), -8, -8);
            g.pose().popPose();
        } else if (GameState.phase != 4) {
            int s = Math.max(0, GameState.seconds);
            String time = (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
            int color = GameState.phase == 1 ? 0xFFFFE066 : (s <= 10 ? 0xFFFF6060 : 0xFFFFFFFF);
            g.drawString(mc.font, time, cx - mc.font.width(time) / 2, TOP + (BAR_H - 8) / 2, color, true);
        }

        // coins, bottom-right
        String coins = "$ " + GameState.coins;
        g.drawString(mc.font, coins, screenWidth - 8 - mc.font.width(coins), screenHeight - 22, 0xFFFFD34E, true);
        RenderSystem.disableBlend();
    }

    private static void drawHeads(GuiGraphics g, List<PlayerInfo> team, int x0, boolean showCarrier) {
        for (int i = 0; i < SLOTS; i++) {
            int x = x0 + i * SLOT;
            int y = TOP + (BAR_H - 16) / 2;
            g.fill(x, y, x + 16, y + 16, 0x40000000);
            if (i >= team.size()) {
                continue;
            }
            PlayerInfo info = team.get(i);
            if (info.getGameMode() == GameType.SPECTATOR) {
                continue; // dead: the head disappears
            }
            PlayerFaceRenderer.draw(g, info.getSkinLocation(), x, y, 16);
            if (showCarrier && !GameState.carrier.isEmpty() && GameState.carrier.contains(info.getProfile().getName())) {
                // under the colored band, so the band keeps the same margin above and below the heads
                g.pose().pushPose();
                g.pose().translate(x + 4, TOP + BAR_H + 1, 0.0);
                g.pose().scale(0.5F, 0.5F, 1.0F);
                g.renderItem(new ItemStack(Items.BEACON), 0, 0);
                g.pose().popPose();
            }
        }
    }
}
