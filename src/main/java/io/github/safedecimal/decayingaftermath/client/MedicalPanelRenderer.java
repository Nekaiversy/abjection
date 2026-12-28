package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.util.FormattedCharSequence;

/** CU's enabled ComputerBack monitor: original gray/green frame, live name and pulse. */
public final class MedicalPanelRenderer {
    private static final Identifier PANEL = id("textures/gui/medical/native/panel.png");
    private static final Identifier COMPACT = id("textures/gui/medical/compact.png");
    private static final Identifier FONT = id("textures/font/monitor.png");
    private static final EcgTrace TRACE = new EcgTrace();
    private static final int ECG_COLOR = 0x002BE080;
    private static final int TEXT_COLOR = 0xFF18B93B;
    private static long lastDrawNanos;
    private static MonitorIdentity lastMonitorIdentity;

    private record MonitorIdentity(boolean patient,int session,UUID player) {}

    private MedicalPanelRenderer() {
    }

    public static void extract(GuiGraphicsExtractor graphics, MedicalPanelLayout.Box box) {
        var client=Minecraft.getInstance();
        boolean patientMonitor=isPatientMonitor(client);
        if (!patientMonitor&&!MedicalClient.isMedicalPanelOpen(client)) {
            lastDrawNanos = 0;
            return;
        }
        var identity=new MonitorIdentity(patientMonitor,patientMonitor?CoopPatientScreen.session():-1,
                patientMonitor?CoopPatientScreen.patientUuid():client.player==null?null:client.player.getUUID());
        if(!Objects.equals(lastMonitorIdentity,identity)) {
            TRACE.reset();lastDrawNanos=0;lastMonitorIdentity=identity;
        }
        var body=patientMonitor?CoopPatientScreen.snapshot():ClientMedicalState.snapshot();
        String name=patientMonitor?CoopPatientScreen.patientName():client.getUser().getName();
        double bpm=patientMonitor?body.bpm():PulseState.bpmExact();
        int roundedBpm=patientMonitor?Math.round(body.bpm()):PulseState.bpm();
        double beatPhase=patientMonitor?MedicalClient.patientBeatPhase():MedicalClient.beatPhase();
        long now = System.nanoTime();
        if (lastDrawNanos != 0) {
            TRACE.follow((now - lastDrawNanos) / 1_000_000_000.0,
                    bpm, beatPhase);
        }
        lastDrawNanos = now;
        graphics.pose().pushMatrix();
        // Uniformly enlarge the original CU artwork, glyphs, icons and ECG together.
        graphics.pose().translate(box.x(), box.y());
        graphics.pose().scale(box.scale(), box.scale());
        if (box.compact()) {
            graphics.blit(GuiPipeline.TEXTURED, COMPACT, 0, 0, 0f, 0f, 133, 23, 133, 23);
            text(graphics, name, 6, 4);
            text(graphics, Integer.toString(roundedBpm), 16, 12);
        } else {
            String moodOverride=!patientMonitor&&BerserkClient.active()?BerserkClient.mood():null;
            extractMonitor(graphics, body, name, roundedBpm, moodOverride);
            trace(graphics, CuMedicalGeometry.ECG.x(), CuMedicalGeometry.ECG.y());
        }
        graphics.pose().popMatrix();
    }

    private static boolean isPatientMonitor(Minecraft client) {
        return CoopPatientScreen.isCareScreen(client.gui.screen());
    }

    static void extractMonitor(GuiGraphicsExtractor graphics,
            io.github.safedecimal.decayingaftermath.medical.BodySnapshot body, String name, int bpm) {
        extractMonitor(graphics,body,name,bpm,null);
    }

    private static void extractMonitor(GuiGraphicsExtractor graphics,
            io.github.safedecimal.decayingaftermath.medical.BodySnapshot body, String name, int bpm, String moodOverride) {
        graphics.blit(GuiPipeline.TEXTURED, PANEL, 0, 0, 0f, 0f, 133, 196, 133, 196);
        text(graphics, name, 6, 3);
        // Keep the blood readings visible beneath the name, even during a rhythm alert.
        String heading = body.racingHeart() ? "RHYTHM ALERT" : "UNI-HEALTH v2.08";
        text(graphics, heading, 3 + (128 - MedicalPanelGlyphs.width(heading)) / 2, 24,
                body.racingHeart() ? 0xFFFFA763 : TEXT_COLOR);
        extractReadouts(graphics, body, bpm, moodOverride);
    }

    static void extractReadouts(GuiGraphicsExtractor graphics,
            io.github.safedecimal.decayingaftermath.medical.BodySnapshot body) {
        extractReadouts(graphics, body, Math.round(body.bpm()), null);
    }

    private static void extractReadouts(GuiGraphicsExtractor graphics,
            io.github.safedecimal.decayingaftermath.medical.BodySnapshot body, int bpm, String moodOverride) {
        for (var sprite : CuMedicalGeometry.SPRITES) {
            float amount = CuMedicalMonitor.amount(body, sprite.field());
            if (amount <= 0) continue;
            var r = sprite.box();
            int visible = Math.round((sprite.vertical() ? r.height() : r.width()) * amount);
            if (visible <= 0) continue;
            boolean clipped = amount < 1;
            if (clipped) {
                // Leave an empty margin on the non-fill axis: integer GUI scissors otherwise
                // collapse CU's one-source-pixel bars at small GUI sizes. The sprite itself
                // still supplies exact native bounds; no extra pixels or enlarged fill are drawn.
                if (sprite.vertical()) graphics.enableScissor(r.x()-1, r.y()+r.height()-visible, r.x()+r.width()+1, r.y()+r.height()+1);
                else graphics.enableScissor(r.x(), r.y()-1, r.x()+visible, r.y()+r.height()+1);
            }
            // Full native Sprite rectangle; the scissor only clips its fill, never stretches it.
            String spriteName = sprite.field().equals("Mood") ? CuMedicalMonitor.moodSpriteName(body) : sprite.name();
            graphics.blit(GuiPipeline.TEXTURED, id("textures/gui/medical/native/"+spriteName+".png"),
                    r.x(), r.y(), 0f, 0f, r.width(), r.height(), r.width(), r.height());
            if (clipped) graphics.disableScissor();
        }
        var external=CuMedicalMonitor.externalBleedSource(body);
        if(external!=null)MedicalStatusIcons.drawBleeding(graphics,external,18,65,8,0xFFFF5555);
        double seconds = System.nanoTime() / 1_000_000_000.0;
        for (var readout : CuMedicalGeometry.READOUTS) {
            String value = CuMedicalMonitor.value(body, readout.field(), bpm);
            if(readout.field().equals("IronText"))value="Fe "+value;
            if(readout.field().equals("HemoglobinText"))value="Hb "+value;
            if(readout.field().equals("HappinessText")&&moodOverride!=null)value=moodOverride;
            var r = readout.box();
            int x = readout.alignment() == 4 ? r.x()+r.width()-MedicalPanelGlyphs.width(value) : r.x();
            // Native WoundView.FlashText: green normally, red/blinking for critical readouts.
            int color = CuMedicalMonitor.critical(body,readout.field())
                    ? (Math.sin(seconds*20)>0 ? 0xFFFF0008 : 0x00FF0008) : TEXT_COLOR;
            text(graphics, value, x, r.y()+(readout.field().equals("TempText")?-2:0), color);
        }
    }

    public static void extractTooltip(GuiGraphicsExtractor graphics, MedicalPanelLayout.Box box,
            int mouseX, int mouseY) {
        var client=Minecraft.getInstance();
        boolean patientMonitor=isPatientMonitor(client);
        if (box.compact() || !patientMonitor&&!MedicalClient.isMedicalPanelOpen(client)) return;
        var body = patientMonitor?CoopPatientScreen.snapshot():ClientMedicalState.snapshot();
        int bpm=patientMonitor?Math.round(body.bpm()):PulseState.bpm();
        String field = CuMedicalMonitor.hover(body, box.localX(mouseX), box.localY(mouseY));
        if (field == null) return;
        String title = CuMedicalMonitor.label(field);
        String value = CuMedicalMonitor.tooltipValue(body,field,bpm);
        if(!patientMonitor&&BerserkClient.active()&&(field.equals("Mood")||field.equals("HappinessText")))value=BerserkClient.mood();
        // Explicit Russian tooltips, including when the game's language is English.
        // Use the native Unicode font, never CU's ASCII-only monitor atlas.
        var font = Minecraft.getInstance().font;
        var lines = new ArrayList<FormattedCharSequence>();
        lines.add(Component.literal(title).withColor(0x2BE080).getVisualOrderText());
        lines.add(Component.literal(value).getVisualOrderText());
        if(field.equals("BloodText")||field.equals("BloodFill")) {
            for(String detail:java.util.List.of("IronText","HemoglobinText"))
                lines.add(Component.literal(CuMedicalMonitor.label(detail)+" "+CuMedicalMonitor.value(body,detail,bpm))
                        .withColor(CuMedicalMonitor.critical(body,detail)?0xFF7766:0xFFFFFF).getVisualOrderText());
        }
        if(field.equals("BleedText"))for(String flow:CuMedicalMonitor.bleedingDetails(body))
            lines.add(Component.literal(flow).getVisualOrderText());
        if(field.equals("Mood")||field.equals("HappinessText")) {
            UUID profileId=patientMonitor?CoopPatientScreen.patientUuid():client.player==null?null:client.player.getUUID();
            var profile = profileId != null
                    ? io.github.safedecimal.decayingaftermath.medical.CharacterProfile.fromUuid(profileId)
                    : io.github.safedecimal.decayingaftermath.medical.CharacterProfile.DEFAULT;
            for(String line:CuMedicalMonitor.moodDetails(body, profile))
                lines.add(Component.literal(line).getVisualOrderText());
        }
        graphics.setTooltipForNextFrame(font, lines, mouseX, mouseY);
    }

    public static void text(GuiGraphicsExtractor graphics, String value, int x, int y) {
        text(graphics,value,x,y,TEXT_COLOR);
    }

    private static void text(GuiGraphicsExtractor graphics, String value, int x, int y, int color) {
        // CU's bitmap atlas is ASCII-only. Native Minecraft font renders Cyrillic without '?' glyphs.
        if(value.chars().anyMatch(c->c<32||(c>=127&&c!='°'))) {
            graphics.text(Minecraft.getInstance().font,value,x,y,color,false);return;
        }
        // Keep original I-pixel-u pixels and advances for supported ASCII text.
        for (int index = 0; index < value.length(); index++) {
            if(value.charAt(index)=='°') {
                graphics.fill(x,y+1,x+3,y+2,color);graphics.fill(x,y+3,x+3,y+4,color);
                graphics.fill(x,y+2,x+1,y+3,color);graphics.fill(x+2,y+2,x+3,y+3,color);
                x+=MedicalPanelGlyphs.advance('°');continue;
            }
            int glyph = MedicalPanelGlyphs.index(value.charAt(index));
            graphics.blit(GuiPipeline.TEXTURED, FONT, x, y,
                    (glyph % 16) * 8f, (glyph / 16) * 10f, 8, 10, 128, 60, color);
            x += MedicalPanelGlyphs.advance(value.charAt(index));
        }
    }

    private static void trace(GuiGraphicsExtractor graphics, int x, int y) {
        // The original ECGVisualizer's 120x25 circular sweep and fading pixel halo.
        for (int column = 0; column < EcgTrace.WIDTH; column++) {
            for (int row = 0; row < EcgTrace.HEIGHT; row++) {
                int alpha = TRACE.alpha(column, row);
                if (alpha != 0) {
                    graphics.fill(x + column, y + row, x + column + 1, y + row + 1,
                            (alpha << 24) | ECG_COLOR);
                }
            }
        }
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(DecayingAftermath.MOD_ID, path);
    }
}
