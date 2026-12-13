package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Front-view cutaway at the inventory body's native pixel scale. Left/right are the patient's. */
public final class MedicalOrganOverlay {
    private record Palette(int outline, int flesh, int shadow, int light, int detail) {
        int color(char pixel, boolean hovered) {
            return switch (pixel) {
                case 'o' -> hovered ? 0xFFFFD998 : outline;
                case 'm' -> flesh;
                case 's' -> shadow;
                case 'h' -> light;
                case 'v' -> detail;
                default -> 0;
            };
        }
    }
    private record Glyph(MedicalOrgan organ, BodyPart part, int x, int y, Palette palette, String... rows) {
        boolean contains(double px, double py) {
            int row = (int) Math.floor(py - y), column = (int) Math.floor(px - x);
            return row >= 0 && row < rows.length && column >= 0 && column < rows[row].length()
                    && rows[row].charAt(column) != '.';
        }
    }

    private static final Palette BRAIN = new Palette(0xFF743D53, 0xFFD38D9F, 0xFFAE657C, 0xFFF0B6BA, 0xFF92536F);
    private static final Palette LUNG = new Palette(0xFF62394B, 0xFFC27C8E, 0xFF95576F, 0xFFE5A5AD, 0xFF82495F);
    private static final Palette HEART = new Palette(0xFF641D35, 0xFFC94C67, 0xFF992C4C, 0xFFF28186, 0xFF7993AF);
    private static final Palette LIVER = new Palette(0xFF5F2834, 0xFF9B4B50, 0xFF77333E, 0xFFC9776F, 0xFFCC8E73);
    private static final Palette STOMACH = new Palette(0xFF743B43, 0xFFCE8B82, 0xFFAB6769, 0xFFF0B5A0, 0xFF9F5967);
    private static final Palette PANCREAS = new Palette(0xFF8A613C, 0xFFD6AA69, 0xFFBA8855, 0xFFF0D093, 0xFFD59D5F);
    private static final Palette KIDNEY = new Palette(0xFF692737, 0xFFAB505D, 0xFF853346, 0xFFD7807C, 0xFFCF9580);
    private static final Palette GUT = new Palette(0xFF844A53, 0xFFD3958C, 0xFFB46C77, 0xFFF1BB9E, 0xFF9B5B69);

    // Draw order is also the reverse hover priority: the heart lies in front of the lungs.
    private static final List<Glyph> GLYPHS = List.of(
            new Glyph(MedicalOrgan.BRAIN, BodyPart.HEAD, 99, 26, BRAIN,
                    "......oooo..oooo......",
                    "....oohhhmoomhhhoo....",
                    "...ohhmsmmoomsmhhho...",
                    "..ohmmhmmmoommmhmhho..",
                    ".ohmsmvmmmoomvmmsmhho.",
                    "ohhmmvhhmmoommhhvmmhho",
                    "ohmvmmmsmmoommsmmvmhho",
                    "ohmmhhvmmmoommmvhhmmho",
                    "ohmvsmmmmooommmmsvmmho",
                    "ohmmmhmmmooommhmmmhmho",
                    ".omvmmvsmooomsvmmvmho.",
                    ".ohmhhmmmooommmhhmmho.",
                    "..ommmvmmsoosmmvmmmo..",
                    "...oosmmmsoosmmmsso...",
                    ".....ooooo..ooooo.....",
                    "..........oo..........",
                    "..........oo.........."),
            new Glyph(MedicalOrgan.RIGHT_LUNG, BodyPart.TORSO, 97, 55, LUNG,
                    "...ooo.....", "..ohmmo....", ".ohhmmmo...", ".ohhmmmo...",
                    "ohhhmmmmo..", "ohmmvmmmo..", "ohhmvmmmo..", "ohmmvvmmmo.",
                    "ohhmmvmmmo.", "ohmmmvvmmmo", "ohhmmmvmmmo", "ohmmmmvmmmo",
                    "ohmmmmmmsmo", "ohmmmmmmsmo", ".ommmmssmmo", ".omsssssmo.", "..ooooooo.."),
            new Glyph(MedicalOrgan.LEFT_LUNG, BodyPart.TORSO, 112, 55, LUNG,
                    ".....ooo...", "....ommho..", "...ommmhho.", "...ommmhho.",
                    "..ommmmhhho", "...ommvmmho", "...ommvmhho", "....ovvmmho",
                    "....ovmmhho", "....ovmmmho", "....ommmhho", "...ovmmmmho",
                    "...ommmmmho", "omsmmmmmmho", "ommssmmmmo.", ".omsssssmo.", "..ooooooo.."),
            new Glyph(MedicalOrgan.RIGHT_KIDNEY, BodyPart.TORSO, 97, 80, KIDNEY,
                    ".ooo.", "ohmmo", "ohmso", "ohvo.", "ohvo.", "ohmso", "ommso", ".ooo."),
            new Glyph(MedicalOrgan.LEFT_KIDNEY, BodyPart.TORSO, 120, 80, KIDNEY,
                    ".ooo.", "ommho", "osmho", ".ovho", ".ovho", "osmho", "osmmo", ".ooo."),
            new Glyph(MedicalOrgan.LIVER, BodyPart.TORSO, 97, 73, LIVER,
                    ".ooooooooooooooo", "ohhhhhmmmmmmmmoo", "ohmmmmmmmmmmmsmo", "ohmmmmvmmmmmssmo",
                    ".ommmmvmmmsssmo.", ".ommmmssssssmo..", "..omsssssoooo...", "...oooooo......."),
            new Glyph(MedicalOrgan.STOMACH, BodyPart.TORSO, 114, 73, STOMACH,
                    ".....oo..", "....ohmo.", "....ohmo.", "...ohmmo.", ".ooohmmmo",
                    "ohhmmmmmo", "ohmmvmmmo", ".ommmssmo", "..omssmo.", "...ooo..."),
            new Glyph(MedicalOrgan.PANCREAS, BodyPart.TORSO, 105, 81, PANCREAS,
                    "...ooooooooo..", ".oohhmhhmhhoo.", "ohmshmmhmmsmmo", ".oooooooooooo."),
            new Glyph(MedicalOrgan.INTESTINES, BodyPart.TORSO, 98, 85, GUT,
                    "....oooooooooooooooo....", "..oohhhhhhhhhhhhhhhhoo..",
                    ".ohhhsssssssssssssshhho.", "ohhsoohhhhhhohhhhhooshho",
                    "ohhsohmsssmmohmssmhoshho", "ohhsohmmhmmhohmmhmhoshho",
                    "ohhsoovvhohmoovvhmhoshho", "ohhsohmmhohmmhmmhmhoshho",
                    "ohhsohmshvvhmmvvmhhoshho", "ohhsohmmhmmhohmmhmhoshho",
                    ".ohhssmmmmhmmhmmmmsshho.", ".ohhhsssssssssssssshhho.",
                    "..ohhhhhhhhhhhhhhhhhho..", "....oooooooooooooooo...."),
            new Glyph(MedicalOrgan.HEART, BodyPart.TORSO, 108, 60, HEART,
                    "...ovvo..", "..ovomvo.", "..ommmoo.", ".oohmmmo.", "ohhhmmmmo",
                    "ohhmmvmmo", "ohmmmvmmo", ".ommmvmmo", ".ommmmsmo", "..ommsmo.", "...oooo..")
    );

    private MedicalOrganOverlay() {}

    /** Hover takes precedence over an explicit selection; an unopened body has no cutaway. */
    public static BodyPart inspectedPart(BodySnapshot body, double x, double y, BodyPart selected, boolean slim) {
        BodyPart pointed = Double.isFinite(x) && Double.isFinite(y)
                ? MinecraftBodyLayout.partAt(x, y, slim, part -> body.part(part).amputated()) : null;
        return pointed != null ? pointed : selected;
    }

    /** Coordinates are in the same inventory canvas units as MinecraftBodyLayout. */
    public static void extract(GuiGraphicsExtractor graphics, BodySnapshot body, double hoverX, double hoverY) {
        extract(graphics, body, hoverX, hoverY, inspectedPart(body, hoverX, hoverY, null, false), false);
    }

    public static void extract(GuiGraphicsExtractor graphics, BodySnapshot body, double hoverX, double hoverY,
            BodyPart inspected, boolean slim) {
        extract(graphics,body,hoverX,hoverY,inspected,slim,CriticalInjury.Flash.at(System.nanoTime()).color());
    }

    static void extract(GuiGraphicsExtractor graphics, BodySnapshot body, double hoverX, double hoverY,
            BodyPart inspected, boolean slim, int flash) {
        if (inspected == null || body.part(inspected).amputated()) return;
        MedicalOrgan hovered = hover(body, hoverX, hoverY, inspected);
        extractCutaway(graphics, body, inspected);
        extractMuscles(graphics, body, inspected, slim, CriticalInjury.muscle(body, inspected) ? flash : 0);
        // Trachea remains within the chest. Its branches lead into the two lung silhouettes.
        if (inspected == BodyPart.TORSO) {
            graphics.fill(109, 53, 111, 59, 0xFFD0B59F);
            graphics.fill(107, 58, 110, 61, 0xFFC4A48F);
            graphics.fill(110, 58, 113, 61, 0xFFC4A48F);
        }
        for (Glyph glyph : GLYPHS) {
            if (glyph.part != inspected || body.part(glyph.part).amputated()) continue;
            boolean critical = CriticalInjury.organ(body,glyph.organ);
            float condition = glyph.organ.condition(body);
            for (int row = 0; row < glyph.rows.length; row++) {
                String pixels = glyph.rows[row];
                for (int column = 0; column < pixels.length(); column++) {
                    char pixel = pixels.charAt(column);
                    int color = glyph.palette.color(pixel, hovered == glyph.organ);
                    if (critical && (pixel == 'o' || pixel == 'h')) color = flash;
                    else if (color != 0 && hovered != glyph.organ) color = organColor(color,condition);
                    if (color != 0) graphics.fill(glyph.x + column, glyph.y + row,
                            glyph.x + column + 1, glyph.y + row + 1, color);
                }
            }
        }
    }

    private static void extractCutaway(GuiGraphicsExtractor graphics, BodySnapshot body, BodyPart inspected) {
        // Inset skin windows have stepped corners and leave the body outline and a skin rim visible.
        // The dark translucent interior keeps the anatomy readable over every player's skin.
        int interior = 0xD51A242B;
        if (inspected == BodyPart.HEAD && !body.part(BodyPart.HEAD).amputated()) {
            graphics.fill(100, 23, 120, 24, interior);
            graphics.fill(98, 24, 122, 25, interior);
            graphics.fill(97, 25, 123, 42, interior);
            graphics.fill(98, 42, 122, 44, interior);
            graphics.fill(100, 44, 120, 46, interior);
        }
        if (inspected == BodyPart.TORSO && !body.part(BodyPart.TORSO).amputated()) {
            graphics.fill(99, 53, 121, 54, interior);
            graphics.fill(97, 54, 123, 56, interior);
            graphics.fill(96, 56, 125, 94, interior);
            graphics.fill(97, 94, 124, 97, interior);
            graphics.fill(99, 97, 121, 99, interior);
        }
    }

    /** Only painted pixels respond; transparent corners keep the ordinary body-part tooltip. */
    public static MedicalOrgan hover(BodySnapshot body, double x, double y) {
        return hover(body, x, y, inspectedPart(body, x, y, null, false));
    }

    public static MedicalOrgan hover(BodySnapshot body, double x, double y, BodyPart inspected) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) return null;
        for (int index = GLYPHS.size() - 1; index >= 0; index--) {
            Glyph glyph = GLYPHS.get(index);
            if (glyph.part == inspected && !body.part(glyph.part).amputated() && glyph.contains(x, y)) return glyph.organ;
        }
        return null;
    }

    /** Pixel muscle bundles follow the native body's long axes, below skin dressings and wounds. */
    private static void extractMuscles(GuiGraphicsExtractor graphics, BodySnapshot body, BodyPart part, boolean slim, int flash) {
        var b = MinecraftBodyLayout.box(part, slim);
        float condition = body.survival().organs().muscleCondition(part);
        float fatigue = body.survival().organs().muscleFatigue(part);
        if (part.isArm()) {
            graphics.fill(b.x()+2,b.y()+2,b.x()+b.width()-2,b.y()+b.height()-2,0xDD38262B);
            int middle = b.y()+b.height()/2;
            muscleBundle(graphics,b.x()+3,b.y()+3,b.width()-6,middle-b.y()-3,true,condition,fatigue,flash);
            muscleBundle(graphics,b.x()+5,middle+1,b.width()-10,b.y()+b.height()-middle-3,true,condition,fatigue,flash);
        } else if (part.isLeg()) {
            graphics.fill(b.x()+2,b.y()+2,b.x()+b.width()-2,b.y()+b.height()-2,0xDD38262B);
            muscleBundle(graphics,b.x()+3,b.y()+3,5,25,false,condition,fatigue,flash);
            muscleBundle(graphics,b.x()+9,b.y()+4,4,23,false,condition,fatigue,flash);
            graphics.fill(b.x()+5,b.y()+28,b.x()+11,b.y()+31,0xFFE3C7AC);
            muscleBundle(graphics,b.x()+4,b.y()+32,8,12,false,condition,fatigue,flash);
        } else if (part == BodyPart.HEAD) {
            muscleBundle(graphics,96,29,3,13,false,condition,fatigue,flash);
            muscleBundle(graphics,121,29,3,13,false,condition,fatigue,flash);
            muscleBundle(graphics,100,45,8,5,true,condition,fatigue,flash);
            muscleBundle(graphics,112,45,8,5,true,condition,fatigue,flash);
        } else {
            muscleBundle(graphics,95,56,4,38,false,condition,fatigue,flash);
            muscleBundle(graphics,121,56,4,38,false,condition,fatigue,flash);
            muscleBundle(graphics,98,53,24,5,true,condition,fatigue,flash);
        }
    }

    private static void muscleBundle(GuiGraphicsExtractor graphics,int x,int y,int width,int height,
            boolean horizontal,float condition,float fatigue,int flash) {
        if (width <= 0 || height <= 0) return;
        int length=horizontal?width:height,cross=horizontal?height:width;
        int flesh=muscleColor(0xFFAD4E51,condition,fatigue),light=muscleColor(0xFFE38A7B,condition,fatigue);
        int shadow=muscleColor(0xFF6D303E,condition,fatigue);
        if (flash != 0) shadow = flash;
        for(int along=0;along<length;along++) {
            int inset=along<2||along>=length-2?Math.min(1,(cross-1)/2):0;
            for(int across=inset;across<cross-inset;across++) {
                int color=across==inset||across==cross-inset-1?shadow
                        :across==inset+1||along%5==0?light:flesh;
                int px=x+(horizontal?along:across),py=y+(horizontal?across:along);
                graphics.fill(px,py,px+1,py+1,color);
            }
        }
    }

    private static int muscleColor(int color,float condition,float fatigue) {
        float vitality=Math.clamp(condition*(1-fatigue*.45f),0,1);
        int red=Math.round((color>>16&255)*(.55f+.45f*vitality));
        int green=Math.round((color>>8&255)*(.65f+.35f*vitality));
        int blue=Math.round((color&255)*(.7f+.3f*vitality));
        return 0xFF000000|red<<16|green<<8|blue;
    }

    private static int organColor(int color,float condition) {
        float health=Math.clamp(condition,0,1),brightness=.48f+.52f*health;
        int red=Math.round((color>>16&255)*brightness);
        int green=Math.round((color>>8&255)*brightness);
        int blue=Math.round((color&255)*brightness);
        return color&0xFF000000|red<<16|green<<8|blue;
    }
}
