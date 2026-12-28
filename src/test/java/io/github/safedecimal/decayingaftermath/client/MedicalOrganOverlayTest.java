package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.OrganType;
import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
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
        List<String> icons;
        int fillsAtLastIcon;
        private Graphics() { super(null, null, 0, 0); }
        static Graphics create() throws Exception {
            // Test-only constructor bypass: the renderer uses fills, with no live client or GPU.
            var access = Unsafe.class.getDeclaredField("theUnsafe");
            access.setAccessible(true);
            var graphics = (Graphics) ((Unsafe) access.get(null)).allocateInstance(Graphics.class);
            graphics.fills = new ArrayList<>();
            graphics.icons = new ArrayList<>();
            return graphics;
        }
        @Override public void blit(net.minecraft.client.gui.GuiPipeline pipeline, net.minecraft.resources.Identifier id,
                int x, int y, float u, float v, int w, int h, int sw, int sh, int tw, int th, int color) {
            icons.add(id.getPath()+"@"+x+","+y+","+w+","+h);
            fillsAtLastIcon = fills.size();
        }
        @Override public void fill(int x0, int y0, int x1, int y1, int color) {
            fills.add(new Fill(x0, y0, x1, y1, color));
        }
        @Override public void outline(int x,int y,int w,int h,int color) {
            fill(x,y,x+w,y+1,color);
            fill(x,y+h-1,x+w,y+h,color);
            fill(x,y,x+1,y+h,color);
            fill(x+w-1,y,x+w,y+h,color);
        }
    }

    @Test void fieldWarningsFlashOnTheCorrectPartAndPlateTogetherEvenWithoutHover() throws Exception {
        for(var injured:BodyPart.values()) {
            var model=new BodyModel();
            model.adminSetPart(injured,"integrity",.3f);
            var body=model.snapshot();
            for(boolean slim:new boolean[]{false,true})for(boolean hovering:new boolean[]{false,true}) {
                var b=FieldLayout.box(injured,slim);
                var p=FieldLayout.callout(injured);
                for(int ms:new int[]{0,250,499,500,750,999,1000}) {
                    var g=Graphics.create();
                    var pulse=CriticalInjury.Flash.at(ms*1_000_000L);
                    int color=ms/500%2==0?CriticalInjury.RED:CriticalInjury.WHITE;
                    for(var candidate:BodyPart.values()) {
                        boolean lit=FieldAnatomy.warning(g,body,candidate,slim,hovering && candidate==injured,pulse);
                        assertEquals(candidate==injured,lit);
                    }
                    assertTrue(g.fills.contains(new Fill(p.x(),p.y(),p.x()+p.width(),p.y()+1,color)));
                    assertTrue(g.fills.contains(new Fill(b.x(),b.y(),b.x()+b.width(),b.y()+1,color)));
                    assertEquals(!hovering,g.fills.contains(new Fill(b.x()+1,b.y()+1,b.x()+b.width()-1,b.y()+b.height()-1,
                            0x48000000|(color&0xFFFFFF))));
                    int cy=b.y()+(hovering?b.height()-6:b.height()/2);
                    for(int mark=0;mark<3;mark++) {
                        int x=b.x()+b.width()/2-5+mark*4;
                        assertTrue(g.fills.contains(new Fill(x,cy-4,x+2,cy+1,pulse.markColor(mark))));
                    }
                    for(var f:g.fills)assertTrue(
                            b.contains(f.x0,f.y0)&&b.contains(f.x1-1,f.y1-1)
                            ||p.contains(f.x0,f.y0)&&p.contains(f.x1-1,f.y1-1));
                }
            }
        }
    }

    @Test void aCriticalOrganAloneAlertsTheParentLabelAndAHealedStumpStopsFlashing() throws Exception {
        var pulse=CriticalInjury.Flash.at(0);
        var local=new BodyModel().snapshot();
        var g=Graphics.create();
        for(var part:BodyPart.values())assertFalse(FieldAnatomy.warning(g,local,part,false,false,pulse));
        assertTrue(g.fills.isEmpty());
        var patient=local.withBrainHealth(.19f);
        assertTrue(PartCallouts.issues(patient,BodyPart.HEAD).isEmpty());
        assertEquals(MedicalOrgan.BRAIN,FieldAnatomy.criticalOrgan(patient,BodyPart.HEAD));
        assertTrue(FieldAnatomy.warning(g,patient,BodyPart.HEAD,true,false,pulse));
        assertFalse(FieldAnatomy.warning(g,patient,BodyPart.TORSO,true,false,pulse));
        var cardiac=local.withCardiacTicks(-1);
        assertEquals(MedicalOrgan.HEART,FieldAnatomy.criticalOrgan(cardiac,BodyPart.TORSO));
        assertTrue(FieldAnatomy.warning(g,cardiac,BodyPart.TORSO,true,false,pulse));
        for(var part:BodyPart.values())if(part.isLimb()) {
            var model=new BodyModel();
            assertTrue(model.amputate(part));
            var stump=Graphics.create();
            assertTrue(FieldAnatomy.warning(stump,model.snapshot(),part,false,false,pulse));
            var box=FieldLayout.box(part,false);
            for(var f:stump.fills)if(box.contains(f.x0,f.y0))assertTrue(f.y1<=box.y()+18);
            assertTrue(model.treat(part,TreatmentKind.TOURNIQUET,1));
            assertFalse(FieldAnatomy.warning(stump,model.snapshot(),part,false,false,pulse));
        }
    }

    @Test void fieldAndPatientPlatesReserveTheTrailingEdgeForRealWoundGlyphs() throws Exception {
        var mixed=new BodySnapshot.PartSnapshot(.19f,.21f,0,true,true,false,false,.88f,true,false);
        for(var part:BodyPart.values()) {
            var box=FieldLayout.callout(part);
            var icons=MedicalStatusIcons.plateIcons(mixed,box);
            assertEquals(List.of("bleeding_covered_arterial","fracture","infection_decreasing","disinfected"),
                    icons.stream().map(icon->icon.icon().name()).toList());
            var g=Graphics.create();
            int text=MedicalStatusIcons.plate(g,mixed,box);
            assertEquals(5,g.icons.size()); // Includes the vessel type on the blood droplet.
            assertTrue(text>=45 && text<box.width());
            assertTrue(MedicalStatusIcons.plateIcons(new BodyModel().snapshot().part(part),box).isEmpty());
        }
        for(int h:new int[]{7,9,11,15,18,23,25,27})for(int mask=1;mask<16;mask++) {
            var wound=new BodySnapshot.PartSnapshot(.2f,(mask&1)==0?0:.25f,0,(mask&2)!=0,
                    false,false,false,(mask&4)==0?0:.82f,(mask&8)!=0,false);
            var box=new MinecraftBodyLayout.Box(147,20,56,h);
            var icons=MedicalStatusIcons.plateIcons(wound,box);
            assertEquals(Integer.bitCount(mask),icons.size());
            int text=MedicalStatusIcons.plate(Graphics.create(),wound,box);
            for(var glyph:icons) {
                int size=glyph.size(),x=glyph.x()-size/2,y=glyph.y()-size/2;
                assertTrue(x>box.x()+text-4 && box.contains(x,y) && box.contains(x+size-1,y+size-1));
                for(var other:icons)if(other!=glyph)
                    assertTrue(Math.abs(glyph.x()-other.x())>size || Math.abs(glyph.y()-other.y())>size);
            }
        }
    }

    @Test void extremeFramesReserveSpaceForAllThreeMarksInEveryRowSizeAndFlashWithoutGaps() throws Exception {
        for (int height : new int[]{7,9,11,15,18,23,27}) for (boolean right:new boolean[]{true,false}) {
            int x=1,y=4,w=66;
            for (boolean focused:new boolean[]{false,true}) {
                var ordinary=Graphics.create();
                assertEquals(w,OrganCallouts.frame(ordinary,x,y,w,height,right,focused,true,0xFFFF8580,null));
                assertEquals(6,ordinary.fills.size());
                for (int ms=0;ms<3000;ms+=50) {
                    var g=Graphics.create();
                    var flash=CriticalInjury.Flash.at(ms*1_000_000L);
                    int textWidth=OrganCallouts.frame(g,x,y,w,height,right,focused,true,0xFFFF8580,flash);
                    int color = ms/500%2==0 ? CriticalInjury.RED : CriticalInjury.WHITE;
                    assertTrue(g.fills.contains(new Fill(x,y,x+w,y+1,color)));
                    assertEquals(12,g.fills.size());
                    for (int i=0;i<3;i++) {
                        var bar=g.fills.get(6+i*2);
                        var dot=g.fills.get(7+i*2);
                        assertEquals(color,bar.color);
                        assertEquals(color,dot.color);
                        assertEquals(x+w-11+3*i,bar.x0);
                        assertEquals(bar.x0,dot.x0);
                        assertTrue(bar.y0>y && bar.y1>bar.y0 && dot.y0>bar.y1 && dot.y1<y+height);
                        assertTrue(bar.x0>=x+textWidth-2 && dot.x1<=x+w-2);
                        assertTrue(bar.x1-bar.x0==2 && dot.x1-dot.x0==2);
                    }
                }
            }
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

    @Test void threeFlashingExclamationMarksAreCenteredEvenOnSlimArmsAndStumps() throws Exception {
        for (boolean slim : new boolean[]{true,false}) for (BodyPart part : BodyPart.values()) {
            for (boolean stump : new boolean[]{true,false}) {
                var box = MinecraftBodyLayout.visibleBox(part,slim,stump);
                int cx = box.x()+box.width()/2, cy = box.y()+box.height()/2;
                for (int phase : new int[]{0, 199, 200, 319, 320, 399, 400, 499, 500, 599, 600, 820, 1000, 1199, 1200}) {
                    var g = Graphics.create();
                    var flash = CriticalInjury.Flash.at(phase*1_000_000L);
                    CriticalInjury.outline(g,box,flash,false);
                    CriticalInjury.marks(g,box,flash);
                    int color = phase >= 500 && phase < 1000 ? CriticalInjury.WHITE : CriticalInjury.RED;
                    assertTrue(g.fills.contains(new Fill(box.x(),box.y(),box.x()+box.width(),box.y()+1,color)));
                    for (var f : g.fills) {
                        assertTrue(box.contains(f.x0, f.y0) && box.contains(f.x1-1,f.y1-1));
                    }
                    assertEquals(phase/200%3,flash.lit());
                    for (int i=0;i<3;i++) {
                        int x=cx-5+4*i,mark=flash.markColor(i);
                        assertTrue((mark>>>24)>0);
                        assertEquals(i==phase/200%3,mark==CriticalInjury.WHITE);
                        assertTrue(g.fills.contains(new Fill(x,cy-4,x+2,cy+1,mark)));
                        assertTrue(g.fills.contains(new Fill(x,cy+2,x+2,cy+4,mark)));
                    }
                }
            }
        }
    }

    @Test void woundIconsAreStableUnderEveryMarkAndOnInspection() throws Exception {
        var part=BodyPart.RIGHT_ARM;
        var model=new BodyModel();
        model.survival().organs().setMuscle(part,.2f,0);
        model.adminSetPart(part,"infection",.88f);
        model.adminSetPart(part,"bleeding",.7f);
        model.adminSetFracture(part,true);
        model.treat(part,TreatmentKind.ANTISEPTIC,1);
        var body=model.snapshot();
        List<String> baseline=null;
        for (int ms=0;ms<3000;ms+=50) {
            var flash=CriticalInjury.Flash.at(ms*1_000_000L);
            for(int hover:new int[]{-1,70}) {
                var g=Graphics.create();
                MedicalInventoryAppearance.body(g,null,body,null,null,hover,60,flash);
                assertEquals(5,g.icons.size()); // droplet, vessel type, fracture, infection, antiseptic
                if (baseline==null) baseline=List.copyOf(g.icons);
                assertEquals(baseline,g.icons);
                var top=g.fills.subList(g.fillsAtLastIcon,g.fills.size());
                for(int i=0;i<3;i++) {
                    int x=65+i*4;
                    assertTrue(top.contains(new Fill(x,56,x+2,61,flash.markColor(i))));
                    assertTrue(top.contains(new Fill(x,62,x+2,64,flash.markColor(i))));
                }
                assertTrue(top.stream().noneMatch(f -> f.x1-f.x0>2),"no opaque marker backdrop");
            }
        }
    }

    @Test void labelsAndLeadersAvoidEquipmentAndControlsWithEveryPartAndOrganInjured() throws Exception {
        for (boolean stump:new boolean[]{false,true}) for (boolean slim:new boolean[]{false,true}) {
            var model=new BodyModel();
            for(var part:BodyPart.values()) {
                if (part.isLimb() && stump) model.amputate(part);
                else model.adminSetPart(part,"burn",.9f);
            }
            for(var type:OrganType.values())model.survival().organs().setHealth(type,.2f);
            var body=model.snapshot().withBrainHealth(.15f);
            var organs=OrganCallouts.layout(body);
            var parts=PartCallouts.layout(body,organs);
            assertEquals(10,organs.size());
            assertEquals(6,parts.size());
            var panels=new ArrayList<Fill>();
            var graphics=Graphics.create();
            for(var label:organs) {
                panels.add(new Fill(label.x(),label.y(),label.x()+label.width(),label.y()+label.height(),0));
                OrganCallouts.leader(graphics,label,0xFFFF8580);
            }
            for(var label:parts) {
                var box=MinecraftBodyLayout.visibleBox(label.part(),slim,body.part(label.part()).amputated());
                assertTrue(label.critical());
                panels.add(new Fill(label.x(),label.y(),label.x()+label.width(),label.y()+label.height(),0));
                int begin=graphics.fills.size();
                PartCallouts.leader(graphics,label,box,0xFFFF8580);
                var path=graphics.fills.subList(begin,graphics.fills.size());
                var pin=path.getLast();
                assertEquals(0xFFFFFFFF,pin.color);
                assertTrue(box.contains(pin.x0,pin.y0));
                assertTrue(path.stream().anyMatch(f -> overlaps(f,panels.getLast())),label.part().name());
            }
            for(var panel:panels)for(var other:panels)if(panel!=other) assertFalse(overlaps(panel,other));
            graphics.fills.addAll(panels);
            for(var f:graphics.fills) {
                assertTrue(f.x0>=0 && f.x1<=224 && f.y0>=0 && f.y1<=148 && f.x0<f.x1 && f.y0<f.y1);
                for(int slot=0;slot<=45;slot++) {
                    var p=MedicalInventoryLayout.slot(slot);
                    if (overlaps(f,new Fill(p.x()-1,p.y()-1,p.x()+17,p.y()+17,0)))
                        fail("Slot " + slot + " covered by " + f);
                }
                assertFalse(overlaps(f,new Fill(178,130,256,152,0)));
                assertFalse(overlaps(f,new Fill(0,128,92,151,0)));
                assertFalse(overlaps(f,new Fill(215,19,260,29,0)));
            }
        }
    }

    private static boolean overlaps(Fill a,Fill b) {
        return a.x0 < b.x1 && b.x0 < a.x1 && a.y0 < b.y1 && b.y0 < a.y1;
    }

    @Test void cutawayFlashesOnlyTheDamagedOrgansAndMusclesIncludingUnderDressings() throws Exception {
        var model = new BodyModel();
        model.survival().organs().setHealth(OrganType.HEART,.18f);
        model.survival().organs().setMuscle(BodyPart.RIGHT_ARM,.2f,0);
        model.treat(BodyPart.TORSO,TreatmentKind.BANDAGE,1);
        model.treat(BodyPart.RIGHT_ARM,TreatmentKind.BANDAGE,1);
        var body = model.snapshot();
        for (int color : new int[]{CriticalInjury.RED, CriticalInjury.WHITE}) {
            var g = Graphics.create();
            var flash = new CriticalInjury.Flash(color,0);
            MedicalInventoryAppearance.body(g,null,body,null,null,112,65,flash);
            assertTrue(g.fills.contains(new Fill(111,60,112,61,color)), "damaged heart");
            assertFalse(g.fills.contains(new Fill(100,55,101,56,color)), "healthy right lung");
            assertTrue(g.fills.contains(new Fill(46,52,94,53,color)), "right arm outline");
            assertFalse(g.fills.contains(new Fill(126,52,174,53,color)), "healthy left arm");
            var arm = Graphics.create();
            MedicalInventoryAppearance.body(arm,null,body,null,null,66,59,flash);
            assertTrue(arm.fills.stream().anyMatch(f -> f.color==color && f.x0==66 && f.y0==55));
            assertFalse(arm.fills.stream().anyMatch(f -> f.x0==46 && f.color==0xCCE8E5DC));
        }
    }

    @Test void calloutsUsePaintedPixelsAndStayClearOfSlotsForEveryCombinationOfOrgans() throws Exception {
        var model = new BodyModel();
        var organs = MedicalOrgan.values();
        var g = Graphics.create();
        for (int mask=0; mask<(1 << organs.length); mask++) {
            for (var organ : OrganType.values()) {
                int bit = 1 << MedicalOrgan.valueOf(organ.name()).ordinal();
                model.survival().organs().setHealth(organ, (mask & bit) == 0 ? 1f : .24f);
            }
            var body = model.snapshot().withBrainHealth((mask & 1 << MedicalOrgan.BRAIN.ordinal()) == 0 ? 1f : .15f);
            var labels = OrganCallouts.layout(body);
            assertEquals(Integer.bitCount(mask), labels.size());
            for (var label : labels) {
                var pin = label.pin();
                assertEquals(pin.organ(), MedicalOrganOverlay.hover(body, pin.x()+.5, pin.y()+.5));
                assertTrue(label.x()>=0 && label.x()+label.width()<=214 && label.y()>=0);
                assertTrue(label.y()+label.height() < Math.min(52,pin.y()));
                for (var other : labels) {
                    if (other == label) continue;
                    assertTrue(label.x()+label.width() <= other.x() || other.x()+other.width() <= label.x()
                            || label.y()+label.height() <= other.y() || other.y()+other.height() <= label.y());
                }
                g.fills.clear();
                OrganCallouts.leader(g,label,0xFFFF7975);
                assertTrue(g.fills.contains(new Fill(pin.x(),pin.y(),pin.x()+1,pin.y()+1,0xFFFFFFFF)));
                for (var f : g.fills) {
                    assertTrue(f.x0 < f.x1 && f.y0 < f.y1);
                    for (int slot : new int[]{5,6,7,8,45}) {
                        var pos=MedicalInventoryLayout.slot(slot);
                        if (f.x1>pos.x()-1 && f.x0<pos.x()+17 && f.y1>pos.y()-1 && f.y0<pos.y()+17)
                            fail("Callout for " + pin.organ() + " covers slot " + slot + " at " + f);
                    }
                }
            }
        }
    }

    @Test void calloutsReportTheActualConditionAndDisappearAsSoonAsItClears() {
        var model = new BodyModel();
        var healthy = model.snapshot();
        assertTrue(OrganCallouts.layout(healthy).isEmpty());
        var arrest=OrganCallouts.layout(healthy.withCardiacTicks(-1)).getFirst();
        assertEquals("arrest",arrest.report().reason());
        assertEquals(MedicalOrgan.HEART,arrest.pin().organ());
        model.survival().organs().setHealth(OrganType.HEART,.24f);
        var weak=OrganCallouts.layout(model.snapshot()).getFirst();
        assertEquals("heart",weak.report().reason());
        assertEquals(32,weak.report().percent());
        model.survival().organs().setHealth(OrganType.HEART,1);
        model.survival().organs().setHealth(OrganType.LEFT_KIDNEY,.3f);
        var damage=OrganCallouts.layout(model.snapshot()).getFirst();
        assertEquals("damage",damage.report().reason());
        assertEquals(70,damage.report().percent());
        model.survival().organs().setHealth(OrganType.RIGHT_KIDNEY,.60f);
        var kidneys = OrganCallouts.layout(model.snapshot());
        assertEquals(2,kidneys.size());
        var right = kidneys.stream().filter(l -> l.pin().organ() == MedicalOrgan.RIGHT_KIDNEY).findFirst().orElseThrow();
        assertEquals("damage",right.report().reason());
        assertEquals(40,right.report().percent());
        var left = kidneys.stream().filter(l -> l.pin().organ() == MedicalOrgan.LEFT_KIDNEY).findFirst().orElseThrow();
        assertEquals("filtration",left.report().reason());
        assertEquals(70,left.report().percent());
        model.survival().organs().setHealth(OrganType.LEFT_KIDNEY,0);
        assertEquals("destroyed", OrganCallouts.layout(model.snapshot()).stream()
                .filter(l -> l.pin().organ() == MedicalOrgan.LEFT_KIDNEY).findFirst().orElseThrow().report().reason());
        assertTrue(OrganCallouts.layout(healthy).isEmpty());
        model.reset();
        assertTrue(OrganCallouts.layout(model.snapshot()).isEmpty());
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
