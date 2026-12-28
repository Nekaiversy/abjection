package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.MedicalPhysiology;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** A fixed place for each injured part keeps the lines steady while the warning flashes. */
final class PartCallouts {
    private PartCallouts() {}

    enum Severity { ORDINARY, CRITICAL, EXTREME }

    record Issue(String reason, int percent, Severity severity) {
        Issue(String reason,int percent,boolean critical) { this(reason,percent,critical,false); }
        Issue(String reason,int percent,boolean critical,boolean extreme) {
            this(reason, percent, extreme ? Severity.EXTREME : critical ? Severity.CRITICAL : Severity.ORDINARY);
        }
        boolean critical() { return severity != Severity.ORDINARY; }
        Component description() {
            String key = "abjection.callout." + reason;
            if (percent < 0) return Component.translatable(key);
            boolean remaining = reason.equals("lung") || reason.equals("saturation") || reason.equals("blood_clearance");
            return Component.translatable(key, percent == 0 && !remaining ? "<1" : Integer.toString(percent));
        }
    }

    record Label(BodyPart part, List<Issue> issues, int x, int y, int width, int height) {
        boolean critical() { return issues.getFirst().critical(); }
        boolean extreme() { return issues.getFirst().severity() == Severity.EXTREME; }
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    static String missingSegment(BodyPart part,BodySnapshot.PartSnapshot wound) {
        return switch (wound.limb().retained()) {
            case 1 -> part.isArm() ? "missing_forearm" : "missing_lower_leg";
            case 2 -> part.isArm() ? "missing_hand" : "missing_foot";
            default -> throw new IllegalArgumentException("Expected a partial limb");
        };
    }

    static List<Issue> issues(BodySnapshot body, BodyPart part) {
        var p = body.part(part);
        var organs = body.survival().organs();
        var list = new ArrayList<Issue>();
        if (MedicalStatusIcons.hasExternalBleeding(p))
            list.add(new Issue("bleed", -1, CriticalInjury.severeBleeding(p), p.bleeding() >= .5f));
        if (p.internalBleeding() > 0)
            list.add(new Issue("internal", -1, p.internalBleeding() > CriticalInjury.INTERNAL_BLEED, p.internalBleeding() >= .2f));
        if (part == BodyPart.TORSO) {
            float breathing = body.survival().ventilation();
            if (Math.round(breathing*100)<100) list.add(new Issue("lung", Math.round(100 * breathing),
                    breathing <= CriticalInjury.CRITICAL || organs.punctures().active(), breathing <= CriticalInjury.EXTREME));
            if (body.oxygen() < .70f) list.add(new Issue("saturation",Math.round(100*body.oxygen()),
                    body.oxygen() <= CriticalInjury.LOW_OXYGEN, body.oxygen() <= .15f));
            float clearance = organs.clearance();
            if (clearance <= .70f) list.add(new Issue("blood_clearance",Math.round(100*clearance),
                    clearance <= CriticalInjury.CRITICAL, clearance <= CriticalInjury.EXTREME));
        }
        if (p.limb().partial()) list.add(new Issue(missingSegment(part,p), -1, false));
        if (p.fractured()) list.add(new Issue("fracture", -1, false));
        if (p.dislocated()) list.add(new Issue("dislocation", -1, false));
        if (p.foreignBody()) list.add(new Issue("foreign", -1, false));
        if (p.coldInjury()) list.add(new Issue("cold", -1, false));
        if (p.burn() > 0) list.add(new Issue("burn", Math.round(100*p.burn()), p.burn() >= CriticalInjury.SEVERE_BURN, p.burn() >= .95f));
        if (p.infection() > 0)
            list.add(new Issue("infection", Math.round(100*p.infection()), p.infection() > CriticalInjury.SEVERE_INFECTION, p.infection() >= .95f));
        if (p.amputated()) {
            list.add(new Issue("amputation", -1, false));
        } else {
            float muscle = organs.muscleCondition(part);
            if (muscle < 1) list.add(new Issue("muscle", Math.round(100*(1-muscle)), CriticalInjury.muscle(body,part),
                    muscle <= CriticalInjury.EXTREME));
            if (p.integrity() < 1)
                list.add(new Issue("tissue", Math.round(100*(1-p.integrity())), p.integrity() <= CriticalInjury.CRITICAL,
                        p.integrity() <= CriticalInjury.EXTREME));
            if (p.openWound()) list.add(new Issue("wound", -1, false));
        }
        if (p.bandaged() && p.bandageSoak() >= .15f) list.add(new Issue("soaked", -1, false));
        if (p.pain() > 0) list.add(new Issue("pain", Math.round(100*p.pain()), false));
        // Stable order within each group. A small surface wound must never mask a critical muscle.
        list.sort(Comparator.comparing(Issue::severity).reversed());
        return list;
    }

    static List<Label> layout(BodySnapshot body, List<OrganCallouts.Label> organs) {
        var labels = new ArrayList<Label>();
        for (BodyPart part : BodyPart.values()) {
            var issues = issues(body,part);
            if (issues.isEmpty()) continue;
            // Keep clear of the crafting grid, armor, load readout and treatment controls.
            labels.add(switch (part) {
                case HEAD -> {
                    int rows = 1;
                    for (var organ : organs) if (!organ.right()) rows++;
                    yield new Label(part,issues,1,1,80,Math.min(24,50/rows)-1);
                }
                case RIGHT_ARM -> new Label(part,issues,1,71,66,18);
                case TORSO -> new Label(part,issues,1,90,66,18);
                case RIGHT_LEG -> new Label(part,issues,1,109,66,18);
                case LEFT_ARM -> new Label(part,issues,151,71,72,27);
                case LEFT_LEG -> new Label(part,issues,151,100,72,27);
            });
        }
        return labels;
    }

    static boolean any(BodySnapshot body) {
        for (BodyPart part : BodyPart.values()) if (!issues(body,part).isEmpty()) return true;
        return false;
    }

    static List<Component> tooltip(BodySnapshot body, double x, double y) {
        // No labels on the silhouette, equipment, or inventory rows.
        if (x < 0 || y < 0 || x >= 224 || y >= 128 || y >= 51 && y < 71 || x >= 81 && x < 140) return List.of();
        var organs=OrganCallouts.layout(body);
        for (var label : organs) {
            if (!label.contains(x,y)) continue;
            var organ=label.pin().organ();
            var lines=new ArrayList<Component>();
            lines.add(Component.translatable(organ.titleKey()).withColor(0xFFEEEB));
            lines.add(Component.literal(label.report().detail()).withColor(CriticalInjury.organ(body,organ) ? 0xFF8580 : 0xE9AF6D));
            lines.add(Component.translatable("abjection.organ.condition",Math.round(organ.condition(body)*100)));
            organ.addComplications(lines,body);
            if (organ.puncture(body)>0)
                lines.add(Component.translatable("abjection.organ.measure.lungs",Math.round(body.survival().ventilation()*100),
                        Math.round(body.oxygen()*100),MedicalPhysiology.respiratoryRate(body)));
            if (organ == MedicalOrgan.INTESTINES && body.survival().gutInfection()>0 && !label.report().reason().equals("gut"))
                lines.add(Component.translatable("abjection.callout.gut",Math.round(body.survival().gutInfection()*100)));
            return lines;
        }
        for (Label label : layout(body,organs)) {
            if (!label.contains(x,y)) continue;
            var lines = new ArrayList<Component>();
            lines.add(Component.translatable(label.part.translationKey()).withColor(0xFFEEEB));
            for (Issue issue : label.issues)
                lines.add(issue.description().copy().withColor(issue.critical() ? 0xFF8580 : 0xE9AF6D));
            return lines;
        }
        return List.of();
    }

    static void draw(GuiGraphicsExtractor g, Font font, BodySnapshot body, List<Label> labels,
            boolean slim, double mx, double my, CriticalInjury.Flash flash) {
        var pointed = MinecraftBodyLayout.partAt(mx,my,slim,part -> body.part(part).amputated());
        for (var label : labels) {
            boolean focus = label.part == pointed || label.contains(mx,my);
            boolean alert = label.critical() || CriticalInjury.part(body,label.part);
            int color = alert ? flash.color() : focus ? 0xFFFFE0B4 : 0xFFE9AF6D;
            var box = MinecraftBodyLayout.visibleBox(label.part,slim,body.part(label.part).amputated());
            leader(g,label,box,color);
            int x = label.x, y = label.y, w = label.width, h = label.height;
            w = OrganCallouts.frame(g,x,y,w,h,x>box.x(),focus,alert,color,alert ? flash : null);
            w = MedicalStatusIcons.plate(g,body.part(label.part),new MinecraftBodyLayout.Box(x,y,w,h));
            int shown = Math.min(label.issues.size(),h>=26 ? 2 : 1);
            int extra = label.issues.size() - shown;
            String more = extra == 0 ? "" : " +" + extra;
            String name = Component.translatable(label.part.translationKey()).getString();
            if (h < 15) {
                OrganCallouts.text(g,font,label.issues.getFirst().description().getString()+more,
                        x+3,y+1,w-6,h-2,color);
            } else {
                int line = (h-2)/(shown+1);
                OrganCallouts.text(g,font,name+more,x+4,y+1,w-8,line-1,0xFFFFEEEB);
                for (int i=0;i<shown;i++)
                    OrganCallouts.text(g,font,label.issues.get(i).description().getString(),
                            x+4,y+1+(i+1)*line,w-8,line-1,color);
            }
        }
    }

    static void leader(GuiGraphicsExtractor g, Label label, MinecraftBodyLayout.Box box, int color) {
        boolean right = label.x > box.x();
        int px = right ? box.x()+box.width()-3 : box.x()+2;
        int py = switch (label.part) {
            case HEAD -> box.y()+5;
            case TORSO -> box.y()+box.height()-3;
            case LEFT_ARM, RIGHT_ARM -> box.y()+box.height()-3;
            case LEFT_LEG, RIGHT_LEG -> box.y()+Math.min(32,box.height()-3);
        };
        int tx = right ? label.x : label.x+label.width-1;
        int ty = label.y+label.height/2;
        if (label.part.isArm() && box.width()>14) {
            // The hand sits directly above its label.
            g.fill(px,py,px+1,label.y+1,color);
        } else {
            // Legs pass under the leggings slot and above the boots. Short stumps exit above both.
            int elbow = switch (label.part) {
                case HEAD -> 87;
                case RIGHT_LEG -> 92;
                case LEFT_LEG -> 128;
                case RIGHT_ARM -> 70;
                case LEFT_ARM -> 148;
                case TORSO -> 74;
            };
            g.fill(Math.min(px,elbow),py,Math.max(px,elbow)+1,py+1,color);
            int bendY = py;
            if (label.part == BodyPart.RIGHT_LEG) {
                g.fill(elbow,Math.min(py,125),elbow+1,Math.max(py,125)+1,color);
                g.fill(69,125,elbow+1,126,color);
                elbow = 69;
                bendY = 125;
            }
            g.fill(elbow,Math.min(ty,bendY),elbow+1,Math.max(ty,bendY)+1,color);
            g.fill(Math.min(tx,elbow),ty,Math.max(tx,elbow)+1,ty+1,color);
        }
        g.fill(px-2,py-2,px+3,py+3,0xFF411321);
        g.fill(px-1,py-1,px+2,py+2,color);
        g.fill(px,py,px+1,py+1,0xFFFFFFFF);
    }
}
