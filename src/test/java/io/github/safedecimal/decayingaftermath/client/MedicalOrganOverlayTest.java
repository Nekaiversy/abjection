package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import static org.junit.jupiter.api.Assertions.*;

class MedicalOrganOverlayTest {
    private record Fill(int x0, int y0, int x1, int y1, int color) {}
    private static final class Graphics extends GuiGraphicsExtractor {
        List<Fill> fills;
        private Graphics() { super(null, null, 0, 0); }
        static Graphics create() throws Exception {
            // Test-only constructor bypass: the renderer uses fills, with no live client or GPU.
            var access = Unsafe.class.getDeclaredField("theUnsafe");
            access.setAccessible(true);
            var graphics = (Graphics) ((Unsafe) access.get(null)).allocateInstance(Graphics.class);
            graphics.fills = new ArrayList<>();
            return graphics;
        }
        @Override public void fill(int x0, int y0, int x1, int y1, int color) {
            fills.add(new Fill(x0, y0, x1, y1, color));
        }
    }

    @Test void everyOrganHasVisibleReachablePixelsStrictlyInsideItsBodyPart() throws Exception {
        var body = new BodyModel().snapshot();
        var positions = new EnumMap<MedicalOrgan, double[]>(MedicalOrgan.class);
        var graphics = Graphics.create();
        MedicalOrganOverlay.extract(graphics, body, -1, -1,BodyPart.HEAD,false);
        MedicalOrganOverlay.extract(graphics, body, -1, -1,BodyPart.TORSO,false);
        for (int x = 0; x < MedicalInventoryLayout.WIDTH; x++) {
            for (int y = 0; y < MedicalInventoryLayout.HEIGHT; y++) {
                MedicalOrgan organ = MedicalOrganOverlay.hover(body, x + .5, y + .5);
                if (organ == null) continue;
                BodyPart part = organ == MedicalOrgan.BRAIN ? BodyPart.HEAD : BodyPart.TORSO;
                for (boolean slim : new boolean[]{false, true}) {
                    var box = MinecraftBodyLayout.box(part, slim);
                    assertTrue(x > box.x() && x < box.x() + box.width() - 1);
                    assertTrue(y > box.y() && y < box.y() + box.height() - 1);
                }
                int px = x, py = y;
                assertTrue(graphics.fills.stream().anyMatch(fill -> px >= fill.x0 && px < fill.x1
                        && py >= fill.y0 && py < fill.y1), "hover must correspond to a painted pixel");
                positions.putIfAbsent(organ, new double[]{x + .5, y + .5});
                assertEquals(organ, MedicalOrganOverlay.hover(body, x + .1, y + .1));
                assertEquals(organ, MedicalOrganOverlay.hover(body, x + .9, y + .9));
            }
        }
        assertEquals(MedicalOrgan.values().length, positions.size(), "all organs must be reachable without overlap hiding them");
        for (var position : positions.values()) {
            BodyPart part=MedicalOrganOverlay.inspectedPart(body,position[0],position[1],null,false);
            var baseGraphics=Graphics.create();
            MedicalOrganOverlay.extract(baseGraphics,body,-1,-1,part,false);
            var hoverGraphics = Graphics.create();
            MedicalOrganOverlay.extract(hoverGraphics, body, position[0], position[1]);
            assertEquals(baseGraphics.fills.size(), hoverGraphics.fills.size());
            assertNotEquals(baseGraphics.fills, hoverGraphics.fills, "hover should visibly identify the organ");
            assertInsideVitalParts(hoverGraphics);
        }
        assertInsideVitalParts(graphics);
    }

    @Test void anatomyIsClosedByDefaultAndOnlyTheInspectedPartOpens() throws Exception {
        var body=new BodyModel().snapshot();
        var closed=Graphics.create();
        MedicalOrganOverlay.extract(closed,body,-1,-1);
        assertTrue(closed.fills.isEmpty(),"opening inventory must not reveal all organs");
        assertNull(MedicalOrganOverlay.inspectedPart(body,-1,-1,null,false));
        assertEquals(BodyPart.TORSO,MedicalOrganOverlay.inspectedPart(body,-1,-1,BodyPart.TORSO,false));
        assertEquals(BodyPart.HEAD,MedicalOrganOverlay.inspectedPart(body,110,30,BodyPart.TORSO,false));
        for(boolean slim:new boolean[]{false,true})for(BodyPart part:BodyPart.values()) {
            var graphics=Graphics.create();
            MedicalOrganOverlay.extract(graphics,body,-1,-1,part,slim);
            assertFalse(graphics.fills.isEmpty(),"every body part needs visible muscles");
            var box=MinecraftBodyLayout.box(part,slim);
            for(var fill:graphics.fills) {
                assertTrue(fill.x0>=box.x()&&fill.y0>=box.y());
                assertTrue(fill.x1<=box.x()+box.width()&&fill.y1<=box.y()+box.height(),part.toString());
            }
        }
        assertNull(MedicalOrganOverlay.hover(body,112.5,66.5,BodyPart.HEAD));
    }

    @Test void skinCornersAndInventorySlotsDoNotRespondAsOrgans() {
        var body = new BodyModel().snapshot();
        assertNull(MedicalOrganOverlay.hover(body, 99, 26)); // transparent brain corner
        assertNull(MedicalOrganOverlay.hover(body, 94, 70)); // torso skin edge
        assertNull(MedicalOrganOverlay.hover(body, 109.5, 54)); // trachea, not an independent organ
        assertNull(MedicalOrganOverlay.hover(body, 110, 110)); // legs
        for (int slot = 0; slot < 46; slot++) {
            var position = MedicalInventoryLayout.slot(slot);
            assertNull(MedicalOrganOverlay.hover(body, position.x() + 8, position.y() + 8));
        }
        assertNull(MedicalOrganOverlay.hover(body, Double.NaN, 60));
        assertNull(MedicalOrganOverlay.hover(body, 110, Double.POSITIVE_INFINITY));
    }

    @Test void heartInFrontOfLungsGetsHoverPriorityAndLeftRightFollowThePatient() {
        var body = new BodyModel().snapshot();
        assertEquals(MedicalOrgan.HEART, MedicalOrganOverlay.hover(body, 112.5, 66.5));
        assertEquals(MedicalOrgan.RIGHT_LUNG, MedicalOrganOverlay.hover(body, 101.5, 60.5));
        assertEquals(MedicalOrgan.LEFT_LUNG, MedicalOrganOverlay.hover(body, 120.5, 60.5));
        assertEquals(MedicalOrgan.RIGHT_KIDNEY, MedicalOrganOverlay.hover(body, 99.5, 83.5));
        assertEquals(MedicalOrgan.LEFT_KIDNEY, MedicalOrganOverlay.hover(body, 123.5, 83.5));
    }

    @Test void cpuPreviewUsesActualNativeRendererFillCalls() throws Exception {
        var graphics = Graphics.create();
        MedicalOrganOverlay.extract(graphics, new BodyModel().snapshot(), -1, -1,BodyPart.TORSO,false);
        BufferedImage nativeImage = new BufferedImage(180, 158, BufferedImage.TYPE_INT_ARGB);
        var canvas = nativeImage.createGraphics();
        canvas.setColor(new Color(0xFF1C2529, true));
        canvas.fillRect(0, 0, nativeImage.getWidth(), nativeImage.getHeight());
        for (BodyPart part : BodyPart.values()) {
            var box = MinecraftBodyLayout.box(part, false);
            canvas.setColor(new Color(0xFFAA8975, true));
            canvas.fillRect(box.x() - 20, box.y(), box.width(), box.height());
            canvas.setColor(new Color(0xFF537E72, true));
            canvas.drawRect(box.x() - 20, box.y(), box.width() - 1, box.height() - 1);
        }
        for (Fill fill : graphics.fills) {
            canvas.setColor(new Color(fill.color, true));
            canvas.fillRect(fill.x0 - 20, fill.y0, fill.x1 - fill.x0, fill.y1 - fill.y0);
        }
        canvas.dispose();
        BufferedImage preview = new BufferedImage(nativeImage.getWidth() * 6, nativeImage.getHeight() * 6,
                BufferedImage.TYPE_INT_ARGB);
        var enlarged = preview.createGraphics();
        enlarged.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        enlarged.drawImage(nativeImage, 0, 0, preview.getWidth(), preview.getHeight(), null);
        enlarged.dispose();
        Path output = Path.of("build", "organ-preview.png");
        Files.createDirectories(output.getParent());
        assertTrue(ImageIO.write(preview, "png", output.toFile()));
    }

    private static void assertInsideVitalParts(Graphics graphics) {
        for (Fill fill : graphics.fills) {
            assertTrue(fill.x1 > fill.x0 && fill.y1 > fill.y0);
            for (int x = fill.x0; x < fill.x1; x++) for (int y = fill.y0; y < fill.y1; y++) {
                BodyPart part = MinecraftBodyLayout.partAt(x + .5, y + .5, false);
                assertTrue(part == BodyPart.HEAD || part == BodyPart.TORSO,
                        "organ drawing escaped into background or another body part: " + x + "," + y);
            }
        }
    }
}
