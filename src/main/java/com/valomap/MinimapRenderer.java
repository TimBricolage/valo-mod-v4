package com.valomap;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Round minimap (client side only). Fixed picture per map (assets/valomap/maps/<map>.png).
 * - Attackers see the picture as it is, defenders see it turned by 180 degrees (like in Valorant).
 * - Teammates are always shown. Enemies and the dropped spike only while a living teammate (or you) sees them.
 * - The start-of-round barriers are drawn while they exist (buy phase).
 * - L: whole map / zoom on me.   K: show / hide.
 */
public final class MinimapRenderer {
    private static final int D = 88;                 // diameter on screen (GUI pixels) = texture size
    private static final int HUD_X = 6;
    private static final int HUD_Y = 42;             // below the top match bar
    private static final double SEE_DISTANCE = 60.0;
    private static final double SEE_CONE_COS = Math.cos(Math.toRadians(55.0));
    private static final double PAN_RATIO = 0.70;      // the circle shows 70% of the map width, then jumps
    private static final double WHOLE_RATIO = 1.45;    // whole map inside the circle

    private static boolean enabled = true;
    private static boolean whole = false;
    private static boolean rotate = false;
    private static int tickCounter = 0;

    private static DynamicTexture texture;
    private static ResourceLocation textureId;
    private static MapDef currentDef;
    private static NativeImage srcImage;
    private static double fullCx, fullCy, fullSide;
    private static double bbMinX, bbMaxX, bbMinY, bbMaxY;
    private static double viewCx, viewCy, viewSide;
    private static boolean textureDirty = true;

    private static final List<Marker> markers = new ArrayList<>();

    private static final class Marker {
        double x, z;
        float yaw;
        boolean ally, self, spike;
    }

    private MinimapRenderer() {
    }

    // ------------------------------------------------------------------ state

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        while (ClientModEvents.TOGGLE.consumeClick()) {
            enabled = !enabled;
        }
        while (ClientModEvents.ZOOM.consumeClick()) {
            whole = !whole;
            textureDirty = true;
            viewCx = Double.NaN;
        }
        if (!enabled || !GameState.matchActive(mc)) {
            markers.clear();
            return;
        }
        Entity cam = mc.getCameraEntity();
        if (cam == null) {
            return;
        }
        MapDef def = MapDef.find(cam.getX(), cam.getZ());
        if (def == null) {
            markers.clear();
            return;
        }
        if (def != currentDef) {
            loadMap(mc, def);
        }
        if (texture == null) {
            texture = new DynamicTexture(D, D, true);
            textureId = mc.getTextureManager().register("valomap_view", texture);
            textureDirty = true;
        }
        tickCounter++;
        boolean rot = !GameState.iAmAttacker(mc);
        if (rot != rotate) {
            rotate = rot;
            textureDirty = true;
        }
        updateView(cam);
        if (textureDirty) {
            redrawTexture();
            textureDirty = false;
        }
        if (tickCounter % 3 == 0) {
            updateMarkers(mc);
        }
    }

    private static void loadMap(Minecraft mc, MapDef def) {
        currentDef = def;
        if (srcImage != null) {
            srcImage.close();
            srcImage = null;
        }
        try {
            Optional<Resource> res = mc.getResourceManager().getResource(new ResourceLocation(ValoMapMod.MODID, def.image));
            if (res.isPresent()) {
                try (InputStream in = res.get().open()) {
                    srcImage = NativeImage.read(in);
                }
            }
        } catch (Exception e) {
            srcImage = null;
        }
        if (srcImage != null) {
            int w = srcImage.getWidth();
            int h = srcImage.getHeight();
            int minX = w, maxX = -1, minY = h, maxY = -1;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (((srcImage.getPixelRGBA(x, y) >>> 24) & 255) > 8) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
            if (maxX >= 0) {
                bbMinX = minX;
                bbMaxX = maxX;
                bbMinY = minY;
                bbMaxY = maxY;
                fullCx = (minX + maxX) / 2.0;
                fullCy = (minY + maxY) / 2.0;
                fullSide = Math.max(maxX - minX, maxY - minY) * 1.08;
            } else {
                fullCx = w / 2.0;
                fullCy = h / 2.0;
                fullSide = w;
            }
        } else {
            bbMinX = 0;
            bbMaxX = 640;
            bbMinY = 0;
            bbMaxY = 640;
            fullCx = 320.0;
            fullCy = 320.0;
            fullSide = 640.0;
        }
        textureDirty = true;
        viewCx = Double.NaN;
    }

    private static void updateView(Entity cam) {
        if (whole) {
            double side = fullSide * WHOLE_RATIO;
            if (viewCx != fullCx || viewCy != fullCy || viewSide != side) {
                viewCx = fullCx;
                viewCy = fullCy;
                viewSide = side;
                textureDirty = true;
            }
            return;
        }
        double side = fullSide * PAN_RATIO;
        double px = currentDef.imageX(cam.getX(), cam.getZ());
        double py = currentDef.imageY(cam.getX(), cam.getZ());
        boolean first = Double.isNaN(viewCx) || viewSide != side;
        // jump to the player as soon as he gets close to the part of the circle that fades out
        double dx = px - viewCx;
        double dy = py - viewCy;
        double limit = side * 0.5 * 0.62;
        if (first || dx * dx + dy * dy > limit * limit) {
            double half = side * 0.5 * 0.8;
            viewCx = clampCenter(px, bbMinX + half, bbMaxX - half, fullCx);
            viewCy = clampCenter(py, bbMinY + half, bbMaxY - half, fullCy);
            viewSide = side;
            textureDirty = true;
        }
    }

    private static double clampCenter(double v, double lo, double hi, double fallback) {
        if (lo > hi) {
            return fallback;
        }
        return Math.max(lo, Math.min(hi, v));
    }

    // ------------------------------------------------------------------ round texture

    private static final int BG = 0xB8221A14;    // ABGR dark translucent background
    private static final int RING = 0xFFE0E0E0;  // ABGR light ring

    private static void redrawTexture() {
        NativeImage out = texture.getPixels();
        if (out == null) {
            return;
        }
        double r = D / 2.0;
        double pxSize = viewSide / D;
        final int ss = 3;
        for (int py = 0; py < D; py++) {
            for (int px = 0; px < D; px++) {
                double dx = px + 0.5 - r;
                double dy = py + 0.5 - r;
                double dist = Math.sqrt(dx * dx + dy * dy);
                int color;
                if (dist > r) {
                    color = 0;
                } else if (dist > r - 1.6) {
                    color = RING;
                } else {
                    double sx = rotate ? -dx : dx;
                    double sy = rotate ? -dy : dy;
                    color = sample(viewCx + sx * pxSize, viewCy + sy * pxSize, pxSize, ss);
                }
                out.setPixelRGBA(px, py, color);
            }
        }
        texture.upload();
    }

    private static int sample(double u, double v, double size, int ss) {
        double sumA = 0, sumR = 0, sumG = 0, sumB = 0;
        if (srcImage != null) {
            int w = srcImage.getWidth();
            int h = srcImage.getHeight();
            for (int j = 0; j < ss; j++) {
                for (int i = 0; i < ss; i++) {
                    int ix = (int) Math.floor(u + ((i + 0.5) / ss - 0.5) * size);
                    int iy = (int) Math.floor(v + ((j + 0.5) / ss - 0.5) * size);
                    if (ix < 0 || iy < 0 || ix >= w || iy >= h) {
                        continue;
                    }
                    int c = srcImage.getPixelRGBA(ix, iy);
                    int a = (c >>> 24) & 255;
                    sumA += a;
                    sumR += (c & 255) * a;
                    sumG += ((c >> 8) & 255) * a;
                    sumB += ((c >> 16) & 255) * a;
                }
            }
        }
        double cover = sumA / (ss * ss * 255.0);
        int bgR = BG & 255, bgG = (BG >> 8) & 255, bgB = (BG >> 16) & 255;
        double bgA = ((BG >>> 24) & 255) / 255.0;
        double r = bgR, g = bgG, b = bgB, a = bgA;
        if (sumA > 0) {
            double mr = Math.min(255.0, sumR / sumA * 1.30);
            double mg = Math.min(255.0, sumG / sumA * 1.30);
            double mb = Math.min(255.0, sumB / sumA * 1.30);
            r = bgR + (mr - bgR) * cover;
            g = bgG + (mg - bgG) * cover;
            b = bgB + (mb - bgB) * cover;
            a = bgA + (1.0 - bgA) * cover;
        }
        return ((int) (a * 255) << 24) | ((int) b << 16) | ((int) g << 8) | (int) r;
    }

    // ------------------------------------------------------------------ players and spike

    private static void updateMarkers(Minecraft mc) {
        markers.clear();
        ClientLevel level = mc.level;
        Entity cam = mc.getCameraEntity();
        if (level == null || mc.player == null || mc.player.getTeam() == null || cam == null) {
            return;
        }
        String myTeam = mc.player.getTeam().getName();
        List<Player> allies = new ArrayList<>();
        List<Player> enemies = new ArrayList<>();
        for (AbstractClientPlayer p : level.players()) {
            if (p.isSpectator() || !p.isAlive()) {
                continue;
            }
            Team t = p.getTeam();
            if (t == null || !t.getName().startsWith("valo_")) {
                continue;
            }
            if (t.getName().equals(myTeam)) {
                allies.add(p);
            } else {
                enemies.add(p);
            }
        }
        for (Player a : allies) {
            Marker m = new Marker();
            m.x = a.getX();
            m.z = a.getZ();
            m.yaw = a.getYRot();
            m.ally = true;
            m.self = (a == cam);
            markers.add(m);
        }
        for (Player e : enemies) {
            if (seenByAny(level, allies, e.getEyePosition(), e.position().add(0.0, 0.4, 0.0))) {
                Marker m = new Marker();
                m.x = e.getX();
                m.z = e.getZ();
                m.yaw = e.getYRot();
                markers.add(m);
            }
        }
        // the spike lying on the ground, if a teammate sees it
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof ItemEntity item && item.getItem().is(Items.BEACON)) {
                Vec3 p = item.position().add(0.0, 0.3, 0.0);
                if (seenByAny(level, allies, p, p)) {
                    Marker m = new Marker();
                    m.x = item.getX();
                    m.z = item.getZ();
                    m.spike = true;
                    markers.add(m);
                }
            }
        }
    }

    private static boolean seenByAny(ClientLevel level, List<Player> viewers, Vec3 target1, Vec3 target2) {
        for (Player v : viewers) {
            if (canSee(level, v, target1, target2)) {
                return true;
            }
        }
        return false;
    }

    private static boolean canSee(ClientLevel level, Player viewer, Vec3 to1, Vec3 to2) {
        Vec3 from = viewer.getEyePosition();
        Vec3 dir = to1.subtract(from);
        double dist = dir.length();
        if (dist < 0.001) {
            return true;
        }
        if (dist > SEE_DISTANCE) {
            return false;
        }
        if (viewer.getViewVector(1.0F).dot(dir.scale(1.0 / dist)) < SEE_CONE_COS) {
            return false;
        }
        return rayClear(level, viewer, from, to1) || rayClear(level, viewer, from, to2);
    }

    private static boolean rayClear(ClientLevel level, Entity viewer, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer))
                .getType() == HitResult.Type.MISS;
    }

    // ------------------------------------------------------------------ drawing

    private static double hudX(double wx, double wz, double cx) {
        double dx = (currentDef.imageX(wx, wz) - viewCx) / viewSide * D;
        return cx + (rotate ? -dx : dx);
    }

    private static double hudY(double wx, double wz, double cy) {
        double dy = (currentDef.imageY(wx, wz) - viewCy) / viewSide * D;
        return cy + (rotate ? -dy : dy);
    }

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled || textureId == null || currentDef == null || mc.options.hideGui || mc.level == null
                || !GameState.matchActive(mc) || Double.isNaN(viewCx)) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(textureId, HUD_X, HUD_Y, D, D, 0.0F, 0.0F, D, D, D, D);

        double radius = D / 2.0;
        double cx = HUD_X + radius;
        double cy = HUD_Y + radius;
        drawBarriers(g, mc.level, cx, cy, radius);

        for (Marker m : markers) {
            double hx = hudX(m.x, m.z, cx);
            double hy = hudY(m.x, m.z, cy);
            double ddx = hx - cx;
            double ddy = hy - cy;
            if (ddx * ddx + ddy * ddy > (radius - 4) * (radius - 4)) {
                continue;
            }
            int px = (int) Math.round(hx);
            int py = (int) Math.round(hy);
            if (m.spike) {
                g.fill(px - 2, py - 2, px + 2, py + 2, 0x90000000);
                g.fill(px - 1, py - 1, px + 1, py + 1, 0xFF40E0FF);
                continue;
            }
            int color = m.self ? 0xFFFFFFFF : (m.ally ? 0xFF35E035 : 0xFFFF3030);
            g.fill(px - 2, py - 2, px + 3, py + 3, 0x90000000);
            g.fill(px - 1, py - 1, px + 2, py + 2, color);
            // facing direction: world direction (-sin yaw, cos yaw) turned into picture / screen direction
            double rad = Math.toRadians(m.yaw);
            double wdx = -Math.sin(rad);
            double wdz = Math.cos(rad);
            double sx = currentDef.ia * wdx + currentDef.ib * wdz;
            double sy = currentDef.ic * wdx + currentDef.id * wdz;
            double len = Math.sqrt(sx * sx + sy * sy);
            if (len > 1e-6) {
                sx /= len;
                sy /= len;
                if (rotate) {
                    sx = -sx;
                    sy = -sy;
                }
                for (int i = 3; i <= 4; i++) {
                    int lx = px + (int) Math.round(sx * i);
                    int ly = py + (int) Math.round(sy * i);
                    g.fill(lx, ly, lx + 1, ly + 1, color);
                }
            }
        }
        RenderSystem.disableBlend();
    }

    /** The round-start barriers, drawn only while the barrier blocks really exist in the world. */
    private static void drawBarriers(GuiGraphics g, ClientLevel level, double cx, double cy, double radius) {
        for (int[] b : currentDef.barriers) {
            BlockPos mid = new BlockPos((b[0] + b[3]) / 2, (b[1] + b[4]) / 2, (b[2] + b[5]) / 2);
            if (!level.getBlockState(mid).is(Blocks.BARRIER)) {
                continue;
            }
            double x1 = hudX(b[0] + 0.5, b[2] + 0.5, cx);
            double y1 = hudY(b[0] + 0.5, b[2] + 0.5, cy);
            double x2 = hudX(b[3] + 0.5, b[5] + 0.5, cx);
            double y2 = hudY(b[3] + 0.5, b[5] + 0.5, cy);
            int steps = (int) Math.max(2, Math.ceil(Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)) * 1.5));
            for (int i = 0; i <= steps; i++) {
                double t = i / (double) steps;
                double px = x1 + (x2 - x1) * t;
                double py = y1 + (y2 - y1) * t;
                double ddx = px - cx;
                double ddy = py - cy;
                if (ddx * ddx + ddy * ddy > (radius - 2) * (radius - 2)) {
                    continue;
                }
                int ix = (int) Math.round(px);
                int iy = (int) Math.round(py);
                g.fill(ix, iy, ix + 1, iy + 1, 0xFFFFD84A);
            }
        }
    }
}
