package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.network.CoopCareNetwork;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import java.util.ArrayList;
import java.util.List;

/** Local gaze feedback and inventory-key routing; the server authorizes every action. */
public final class CoopInteractionClient {
    public static final double REACH_SQUARED = 16;
    private static final CinematicThought FEEDBACK = new CinematicThought();
    private static boolean registered;
    private static Object currentLevel;
    private static Object currentPlayer;
    private static boolean inventoryHeld;
    private static int nextRequestTick;
    private static long lastTickNanos;

    private record Selection(Player player, boolean ragdoll, double distance) {}

    private CoopInteractionClient() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(CoopCareNetwork.Feedback.TYPE,
                (payload, context) -> context.client().execute(() -> showFeedback(payload.key())));
        ClientTickEvents.END_CLIENT_TICK.register(CoopInteractionClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    private static void tick(Minecraft client) {
        if (client.level != currentLevel || client.player != currentPlayer) {
            reset(); currentLevel = client.level; currentPlayer = client.player;
        }
        if (client.player == null || client.level == null) return;
        if (!client.options.keyInventory.isDown()) inventoryHeld = false;
        lastTickNanos = System.nanoTime();
        if (!canInteract(client)) { FEEDBACK.reset(); return; }
        if (!client.isPaused() && FEEDBACK.advance(.05)) {
            MedicalClient.sound("thought_type", .45f, 1f);
        }
    }

    private static boolean canInteract(Minecraft client) {
        return client.player != null && client.level != null && client.player.isAlive()
                && !client.player.isSpectator() && !MedicalClient.blocksInventory(client)
                && !AftermathClient.active() && !SuicideClient.active();
    }

    /** Query fresh hit-test state, so an old gaze target can never retain its highlight. */
    public static Player target(Minecraft client) {
        Selection selection = selection(client);
        return selection == null ? null : selection.player();
    }

    private static Selection selection(Minecraft client) {
        if (!canInteract(client) || client.gui.screen() != null
                || !ClientPlayNetworking.canSend(CoopCareNetwork.Inspect.TYPE)) return null;

        Vec3 eye = client.player.getEyePosition();
        Selection best = null;
        if (client.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player player
                && validPlayer(client, player) && client.player.distanceToSqr(player) <= REACH_SQUARED
                && client.player.hasLineOfSight(player)) {
            double distance = eye.distanceTo(hit.getLocation());
            if (distance <= Math.sqrt(REACH_SQUARED)) best = new Selection(player, false, distance);
        }

        Vec3 direction = client.player.getViewVector(1.0F).normalize();
        Vec3 rayEnd = eye.add(direction.scale(Math.sqrt(REACH_SQUARED) + .5));
        for (Player player : client.level.players()) {
            if (!validPlayer(client, player)) continue;
            var hit = io.github.safedecimal.decayingaftermath.compat.ClientMedicalRagdolls
                    .aimedPart(player, eye, rayEnd, Math.sqrt(REACH_SQUARED));
            if (hit == null || best != null && hit.distance() >= best.distance()) continue;
            Vec3 contact = eye.add(direction.scale(hit.distance()));
            HitResult obstruction = client.level.clip(new ClipContext(eye, contact,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
            if (obstruction.getType() == HitResult.Type.BLOCK
                    && CoopRagdollAim.blockedBefore(hit.distance(), eye.distanceTo(obstruction.getLocation()))) continue;
            best = new Selection(player, true, hit.distance());
        }
        return best;
    }

    private static boolean validPlayer(Minecraft client, Player target) {
        return target != null && target != client.player && target.isAlive() && !target.isSpectator()
                && !target.isInvisibleTo(client.player) && target.level() == client.level;
    }

    public static boolean highlight(Entity entity) {
        return entity != null && entity == target(Minecraft.getInstance());
    }

    public static void extractTargetHint(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (!canInteract(client) || client.gui.screen() != null || client.gui.hud.isHidden()) return;
        Selection selection = selection(client);
        if (selection == null || !selection.ragdoll()) return;
        Component label = Component.translatable("abjection.coop.ragdoll_target", selection.player().getDisplayName());
        int width = client.font.width(label);
        int x = (graphics.guiWidth() - width) / 2;
        int y = graphics.guiHeight() / 2 + 17;
        graphics.fill(x - 5, y - 3, x + width + 5, y + client.font.lineHeight + 3, 0xB8101113);
        graphics.outline(x - 5, y - 3, width + 10, client.font.lineHeight + 6, 0xCFFFFFFF);
        graphics.text(client.font, label, x, y, 0xFFFFFFFF, true);
        graphics.outline(graphics.guiWidth() / 2 - 9, graphics.guiHeight() / 2 - 9, 18, 18, 0xAFFFFFFF);
    }

    /** Only called while vanilla attempts to open inventory from the configurable inventory key. */
    public static boolean interceptInventory(Screen incoming) {
        Minecraft client = Minecraft.getInstance();
        if (!(incoming instanceof InventoryScreen || incoming instanceof MedicalInventoryScreen)
                || client.gui.screen() != null || !client.options.keyInventory.isDown()) return false;
        Player target = target(client);
        if (target == null) return false;
        if (!inventoryHeld && client.player.tickCount >= nextRequestTick) {
            inventoryHeld = true; nextRequestTick = client.player.tickCount + 8;
            ClientPlayNetworking.send(new CoopCareNetwork.Inspect(target.getId()));
        }
        return true;
    }

    public static void showDenied() { showFeedback("abjection.coop.inventory_denied"); }
    public static void clearFeedback() { FEEDBACK.reset(); }

    public static void showFeedback(String key) {
        Minecraft client = Minecraft.getInstance();
        if (!canInteract(client)) return;
        String text = Component.translatable(key).getString();
        if (FEEDBACK.active() && FEEDBACK.text().equals(text)) return;
        FEEDBACK.begin(text);
    }

    public static void extractFeedback(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        boolean careScreen = CoopPatientScreen.isCareScreen(client.gui.screen());
        if (!FEEDBACK.active() || !canInteract(client) || client.gui.screen() != null && !careScreen
                || !careScreen && client.gui.hud.isHidden()) return;
        int maxWidth = Math.max(40, Math.min(360, graphics.guiWidth() - 32));
        List<Line> lines = lines(client, maxWidth);
        double partial = lastTickNanos == 0 || client.isPaused() ? 0
                : Math.clamp((System.nanoTime() - lastTickNanos) / 1_000_000_000.0, 0, .05);
        float y = careScreen ? graphics.guiHeight() - 10 - lines.size() * (client.font.lineHeight + 3)
                : graphics.guiHeight() / 2f + 20;
        if (careScreen) {
            int left = (graphics.guiWidth() - maxWidth) / 2;
            graphics.fill(left - 5, (int) y - 5, left + maxWidth + 5,
                    (int) y + lines.size() * (client.font.lineHeight + 3) + 2, 0xC8121517);
        }
        for (Line line : lines) {
            float x = (graphics.guiWidth() - line.width()) / 2f;
            for (int i = line.first(); i < line.end(); i++) {
                var glyph = FEEDBACK.glyph(i, partial);
                int width = client.font.width(glyph.text());
                if (glyph.alpha() > .02 && !glyph.text().isBlank()) {
                    int alpha = (int) Math.round(255 * glyph.alpha());
                    int green = (int) Math.round(77 + 105 * glyph.flash());
                    int blue = (int) Math.round(87 + 105 * glyph.flash());
                    int color = alpha << 24 | 0xF00000 | green << 8 | blue;
                    graphics.pose().pushMatrix();
                    graphics.pose().translate(x + (float) glyph.xOffset(), y + (float) glyph.yOffset());
                    graphics.pose().scale((float) glyph.scale(), (float) glyph.scale());
                    graphics.text(client.font, glyph.text(), 0, 0, color, true);
                    graphics.pose().popMatrix();
                }
                x += width;
            }
            y += client.font.lineHeight + 3;
        }
    }

    private record Line(int first, int end, int width) {}

    private static List<Line> lines(Minecraft client, int maxWidth) {
        List<Line> result = new ArrayList<>();
        int first = 0, width = 0, lastSpace = -1, spaceWidth = 0;
        for (int i = 0; i < FEEDBACK.size(); i++) {
            String glyph = FEEDBACK.text(i);
            int next = client.font.width(glyph);
            if (glyph.isBlank()) { lastSpace = i; spaceWidth = width; }
            if (width + next > maxWidth && i > first) {
                int end = lastSpace >= first ? lastSpace : i;
                result.add(new Line(first, end, lastSpace >= first ? spaceWidth : width));
                first = lastSpace >= first ? lastSpace + 1 : i;
                i = first - 1; width = 0; lastSpace = -1;
                continue;
            }
            width += next;
        }
        if (first < FEEDBACK.size()) result.add(new Line(first, FEEDBACK.size(), width));
        return result;
    }

    public static void reset() {
        FEEDBACK.reset(); currentLevel = currentPlayer = null;
        inventoryHeld = false; nextRequestTick = 0; lastTickNanos = 0;
    }
}
