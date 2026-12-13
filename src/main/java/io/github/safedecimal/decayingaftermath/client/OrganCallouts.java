package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.joml.Vector2i;

/** The two clear strips above the shoulders belong to the inventory's 260 x 250 canvas. */
final class OrganCallouts {
    private OrganCallouts() {}

    // Visible pixels of the cutaway, in vertical order on each side. Left/right in organ names
    // refer to the patient. The two lower right leaders pass between torso and chest armor.
    record Pin(MedicalOrgan organ, int x, int y) {}
    private static final List<Pin> LEFT = List.of(
            new Pin(MedicalOrgan.RIGHT_LUNG, 101, 62),
            new Pin(MedicalOrgan.LIVER, 102, 76),
            new Pin(MedicalOrgan.PANCREAS, 111, 82),
            new Pin(MedicalOrgan.RIGHT_KIDNEY, 99, 85),
            new Pin(MedicalOrgan.INTESTINES, 105, 92));
    private static final List<Pin> RIGHT = List.of(
            new Pin(MedicalOrgan.BRAIN, 117, 33),
            new Pin(MedicalOrgan.LEFT_LUNG, 119, 60),
            new Pin(MedicalOrgan.HEART, 112, 66),
            new Pin(MedicalOrgan.STOMACH, 118, 79),
            new Pin(MedicalOrgan.LEFT_KIDNEY, 122, 85));

    record Report(String title, String reason, int percent) {
        boolean hasFunctionalWarning() {
            return switch (reason) {
                case "clearance", "enzymes", "emptying", "absorption", "filtration" -> true;
                default -> false;
            };
        }

        String detail() {
            return Component.translatable("abjection.callout." + reason, displayValue()).getString();
        }

        String displayValue() {
            return percent == 0 && (reason.equals("damage") || reason.equals("brain") || reason.equals("gut"))
                    ? "<1" : Integer.toString(percent);
        }
    }
    record Label(Pin pin, Report report, int x, int y, int width, int height, int lane) {
        boolean right() { return x > pin.x; }
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    private static Report report(Pin pin, BodySnapshot body) {
        MedicalOrgan organ = pin.organ;
        String title = organ == MedicalOrgan.PANCREAS ? "abjection.callout.pancreas" : organ.titleKey();
        if (organ.puncture(body) > 0) return new Report(title, "puncture", Math.round(100*organ.function(body)));
        if (organ == MedicalOrgan.INTESTINES && body.survival().gutInfection() > 0
                && (organ.condition(body) > CriticalInjury.CRITICAL || body.survival().gutInfection() >= .95f))
            return new Report(title, "gut", Math.round(100*body.survival().gutInfection()));
        if (organ == MedicalOrgan.HEART) {
            if (body.cardiacArrest()) return new Report(title, "arrest", 0);
            if (body.racingHeart() && !CriticalInjury.extremeOrgan(body,organ)) return new Report(title, "rhythm", Math.round(body.bpm()));
            float pump = body.survival().organs().cardiacFunction();
            if (pump < 1) return new Report(title, "heart", Math.round(100 * pump));
        }
        float condition = organ.condition(body);
        if (condition == 0) return new Report(title, "destroyed", 100);
        if (!CriticalInjury.organ(body,organ)) return new Report(title, "damage", Math.round((1-condition)*100));
        String reason = switch (organ) {
            case BRAIN -> "brain";
            case LIVER -> "clearance";
            case PANCREAS -> "enzymes";
            case STOMACH -> "emptying";
            case INTESTINES -> "absorption";
            // The other kidney can compensate fully. Don't report impaired filtration then.
            case LEFT_KIDNEY, RIGHT_KIDNEY -> body.survival().organs().kidneyFunction() < 1 ? "filtration" : "damage";
            default -> "damage";
        };
        return new Report(title, reason, Math.round((1-condition)*100));
    }

    private static boolean affected(BodySnapshot body, MedicalOrgan organ) {
        return organ.condition(body) < 1 || organ.puncture(body) > 0
                || organ == MedicalOrgan.HEART && (body.cardiacArrest() || body.racingHeart())
                || organ == MedicalOrgan.INTESTINES && body.survival().gutInfection() > 0;
    }

    static List<Label> layout(BodySnapshot body) {
        var labels = new ArrayList<Label>();
        column(labels, body, LEFT, false, !PartCallouts.issues(body,BodyPart.HEAD).isEmpty());
        column(labels, body, RIGHT, true, false);
        return labels;
    }

    private static void column(List<Label> labels, BodySnapshot body, List<Pin> pins, boolean right, boolean head) {
        int count = head ? 1 : 0;
        for (Pin pin : pins) {
            if (affected(body, pin.organ)) count++;
        }
        if (count == 0) return;
        int slot = Math.min(24, 50 / count);
        int index = head ? 1 : 0;
        for (Pin pin : pins) {
            if (!affected(body, pin.organ)) continue;
            int y = count == 1 && pin.y > 50 ? 19 : 1 + index * slot;
            int inset = count == 6 ? 6 : count >= 4 ? 3 : 0;
            labels.add(new Label(pin, report(pin,body), right ? 140+inset : 1, y, (right ? 73 : 80)-inset, slot-1, index++));
        }
    }

    static void draw(GuiGraphicsExtractor g, Font font, BodySnapshot body, List<Label> labels,
            MedicalOrgan hover, double mx, double my, CriticalInjury.Flash flash) {
        for (Label label : labels) {
            boolean focus = hover == label.pin.organ || label.contains(mx,my);
            boolean critical = CriticalInjury.organ(body,label.pin.organ);
            boolean extreme = CriticalInjury.extremeOrgan(body,label.pin.organ);
            int accent = focus ? 0xFFFFE0B4 : critical ? 0xFFFF8580 : 0xFFE9AF6D;
            leader(g, label, extreme ? flash.color() : accent);
            int x = label.x, y = label.y, w = label.width, h = label.height;
            w = frame(g,x,y,w,h,label.right(),focus,critical,accent,extreme ? flash : null);
            String name = Component.translatable(label.report.title).getString();
            if (h >= 15) {
                String detail = label.report.detail();
                if (label.report.hasFunctionalWarning()) name += " −" + label.report.percent + "%";
                text(g, font, name, x+4, y+2, w-8, (h-3)/2, 0xFFFFEEEB);
                text(g, font, detail, x+4, y+1+h/2, w-8, (h-3)/2, accent);
            } else {
                // Keep all organs visible even for five simultaneous injuries in one column.
                String value = switch (label.report.reason) {
                    case "arrest" -> Component.translatable("abjection.callout.no_pulse").getString();
                    case "heart" -> label.report.percent + "%";
                    case "rhythm" -> Component.translatable("abjection.callout.unstable").getString();
                    case "puncture" -> Component.translatable("abjection.callout.puncture_short").getString();
                    case "gut" -> Component.translatable("abjection.callout.infection",label.report.displayValue()).getString();
                    default -> "−" + label.report.displayValue() + "%";
                };
                text(g, font, name + " " + value, x+3, y+1, w-6, h-2, accent);
            }
        }
    }

    /** Return the width left for text. The alert has a dedicated strip even in a seven-pixel row. */
    static int frame(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean right,
            boolean focus, boolean critical, int accent, CriticalInjury.Flash alert) {
        int background = critical ? 0xEC180F16 : 0xEC1C1612;
        if (alert != null) background = alert.color() == CriticalInjury.RED ? 0xFA42121C : 0xFA302832;
        g.fill(x, y, x+w, y+h, background);
        int border = alert != null ? alert.color() : focus ? accent : critical ? 0xFF955058 : 0xFF947246;
        g.outline(x, y, w, h, border);
        int edge = right ? x : x+w-2;
        g.fill(edge, y, edge+2, y+h, alert == null ? accent : border);
        if (alert == null) return w;
        int height = Math.min(8,h-2), top = y + (h-height)/2;
        int dot = height >= 7 ? 2 : 1;
        for (int i=0;i<3;i++) {
            int left = x+w-11+i*3;
            g.fill(left,top,left+2,top+height-dot-1,border);
            g.fill(left,top+height-dot,left+2,top+height,border);
        }
        return w-10;
    }

    static void text(GuiGraphicsExtractor g, Font font, String line, int x, int y, int w, int h, int color) {
        float scale = Math.min(1, Math.min(w / (float) Math.max(1, font.width(line)), h / 8f));
        g.pose().pushMatrix();
        g.pose().translate(x, y + (h - 8 * scale) / 2);
        g.pose().scale(scale, scale);
        g.text(font, line, 0, 0, color, false);
        g.pose().popMatrix();
    }

    static void leader(GuiGraphicsExtractor g, Label label, int color) {
        var pin = label.pin;
        int dir = label.right() ? 1 : -1;
        int endX = label.right() ? label.x : label.x + label.width - 1;
        int endY = label.y + label.height / 2;
        int elbow = label.right() ? 127 + label.lane*3 : 92 - label.lane*3;
        boolean bypassArmor = label.right() && pin.y > 73;
        int exitX = bypassArmor ? (pin.y < 82 ? 126 : 128) : elbow;
        int exitY = bypassArmor ? (pin.y < 82 ? 69 : 72) : pin.y;
        int lo = Math.min(pin.x, exitX), hi = Math.max(pin.x, exitX) + 1;
        g.fill(lo, pin.y+1, hi, pin.y+2, 0xC01A090D);
        g.fill(lo, pin.y, hi, pin.y+1, color);
        if (bypassArmor) {
            elbow = Math.max(elbow, exitX);
            g.fill(exitX, exitY, exitX+1, pin.y, color);
            g.fill(exitX, exitY, elbow+1, exitY+1, color);
        }
        int dx = Math.abs(endX - elbow);
        int bendY = label.height >= 23 && label.y == 19 ? exitY : Math.min(exitY, endY + 2*dx);
        if (bendY < exitY) {
            g.fill(elbow+dir, bendY, elbow+dir+1, exitY, 0xC01A090D);
            g.fill(elbow, bendY, elbow+1, exitY, color);
        }
        // Rasterize the slant in vertical strips so it stays continuous at reduced GUI scales.
        int dy = bendY - endY;
        for (int i = 0; i < dx; i++) {
            int x = elbow + i*dir;
            int y0 = bendY - (i+1)*dy/dx, y1 = bendY - i*dy/dx + 1;
            g.fill(x+dir, y0, x+dir+1, y1, 0xC01A090D);
            g.fill(x, y0, x+1, y1, color);
        }
        g.fill(pin.x-2, pin.y-2, pin.x+3, pin.y+3, 0xFF411321);
        g.fill(pin.x-1, pin.y-1, pin.x+2, pin.y+2, color);
        g.fill(pin.x, pin.y, pin.x+1, pin.y+1, 0xFFFFFFFF);
    }

    /** Move the ordinary detailed inspection below the labels when the vanilla cursor offset would cover them. */
    static void tooltip(GuiGraphicsExtractor g, Font font, BodySnapshot body, List<Component> details,
            int mx, int my, int width, int originY, float scale) {
        var lines = details.stream().flatMap(line -> font.split(line, Math.max(80, Math.min(240, width-24))).stream()).toList();
        if (layout(body).isEmpty() && !PartCallouts.any(body)) {
            g.setTooltipForNextFrame(font, lines, mx, my);
            return;
        }
        int below = originY + (int)Math.ceil(128*scale) + 6;
        g.setTooltipForNextFrame(font, lines, (sw,sh,px,py,tw,th) -> new Vector2i(
                Math.clamp(px+12+tw <= sw-6 ? px+12 : px-12-tw, 6, Math.max(6, sw-tw-6)),
                Math.clamp(Math.max(below, py+12), 6, Math.max(6, sh-th-6))), mx, my, false);
    }
}
