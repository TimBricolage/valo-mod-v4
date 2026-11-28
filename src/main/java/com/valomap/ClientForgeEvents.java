package com.valomap;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge bus events (client only). */
@Mod.EventBusSubscriber(modid = ValoMapMod.MODID, value = Dist.CLIENT)
public class ClientForgeEvents {
    private static boolean forcedSneak = false;
    private static int helloTimer = 0;

    /** Reads the hidden data bossbar and hides the datapack's own bossbars (the mod HUD replaces them). */
    @SubscribeEvent
    public static void onBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        LerpingBossEvent bar = event.getBossEvent();
        String name = bar.getName().getString();
        if (name.startsWith("VALO|")) {
            GameState.parse(name);
            event.setCanceled(true);
            return;
        }
        if (name.startsWith("VALOT|")) {
            GameState.parseTeam(name);
            event.setCanceled(true);
            return;
        }
        if (name.startsWith("VALOR|")) {
            GameState.parseReport(name);
            event.setCanceled(true);
            return;
        }
        if (GameState.fresh()
                && (name.startsWith("Buy phase") || name.startsWith("Plant the spike") || name.startsWith("SPIKE"))) {
            event.setCanceled(true);
        }
    }

    /** The Valorant scoreboard replaces the vanilla player list while a match is running. */
    @SubscribeEvent
    public static void onOverlayPre(RenderGuiOverlayEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_LIST.id())
                && GameState.matchActive(mc) && GameState.teamFresh()) {
            event.setCanceled(true);
        }
    }

    /** The shop (FancyMenu custom screen) can only be opened during the buy phase of a match. */
    private static boolean shopClosed(Minecraft mc, Screen screen) {
        if (screen == null || mc.player == null || !GameState.matchActive(mc) || !GameState.fresh() || GameState.phase == 1) {
            return false;
        }
        String cls = screen.getClass().getName();
        return cls.startsWith("de.keksuccino.fancymenu") && screen.getClass().getSimpleName().contains("CustomGui");
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        Minecraft mc = Minecraft.getInstance();
        if (shopClosed(mc, event.getNewScreen())) {
            event.setCanceled(true);
            mc.player.displayClientMessage(Component.literal("The shop is closed.").withStyle(ChatFormatting.RED), true);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START) {
            holdToSneak(mc);
            if (shopClosed(mc, mc.screen)) {
                mc.setScreen(null);
                mc.player.displayClientMessage(Component.literal("The shop is closed.").withStyle(ChatFormatting.RED), true);
            }
        } else {
            MinimapRenderer.tick();
            sendHello(mc);
        }
    }

    /**
     * Holding left click with the spike (beacon) or the defuse stick in hand = crouching. The datapack plants and
     * defuses while the player crouches, so with the mod "hold left click" works; without it, hold Shift.
     */
    private static void holdToSneak(Minecraft mc) {
        boolean want = false;
        if (mc.player != null && mc.screen == null && GameState.matchActive(mc) && mc.options.keyAttack.isDown()) {
            ItemStack stack = mc.player.getMainHandItem();
            if (stack.is(Items.BEACON)) {
                want = true;
            } else if (stack.is(Items.STICK)) {
                want = true;
            }
        }
        if (want) {
            mc.options.keyShift.setDown(true);
            forcedSneak = true;
        } else if (forcedSneak) {
            boolean physical = InputConstants.isKeyDown(mc.getWindow().getWindow(), mc.options.keyShift.getKey().getValue());
            mc.options.keyShift.setDown(physical);
            forcedSneak = false;
        }
    }

    /** Tells the datapack that this player has the mod (so the coins are not shown in the actionbar). */
    private static void sendHello(Minecraft mc) {
        if (mc.player == null || mc.getConnection() == null || !GameState.matchActive(mc)) {
            helloTimer = 0;
            return;
        }
        if (helloTimer <= 0) {
            mc.getConnection().sendCommand("trigger valo_mod set 1");
            helloTimer = 100;
        }
        helloTimer--;
    }
}
