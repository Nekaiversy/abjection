package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.CoopInventoryMenu;
import io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import static io.github.safedecimal.decayingaftermath.client.FieldLayout.*;
import static io.github.safedecimal.decayingaftermath.client.FieldArt.*;
import static io.github.safedecimal.decayingaftermath.client.MinecraftBodyLayout.Box;

/** Shared patient projection. All pointer targets use the same coordinates as their paint. */
final class PatientField {
    static final Box INVENTORY = new Box(415, 52, 176, 22);
    static final Box CPR = new Box(415, 77, 176, 22);
    static final Box TOURNIQUET = new Box(415, 102, 86, 22);
    static final Box SPLINT = new Box(505, 102, 86, 22);
    static final Box APPLY = new Box(415, 143, 176, 22);
    static final Box CLOSE = new Box(7, 253, 132, 24);
    final FieldLayout view;
    private float turn, target;
    private long last = System.nanoTime();

    PatientField(int width,int height) { view = fit(width,height); }

    static MedicalInventoryLayout.Position menuSlot(int index) {
        // Right column: patient's cargo, hotbar, equipment. Bottom: helper's own hotbar.
        if (index < 36) return cell(index, 47);
        if (index < CoopInventoryMenu.PATIENT_SLOTS) return new MedicalInventoryLayout.Position(423 + 18*(index-36), 126);
        int helper = index-CoopInventoryMenu.PATIENT_SLOTS;
        if (helper < 27) return cell(helper, 193);
        return new MedicalInventoryLayout.Position(cx(36+helper-27)-8, HOTBAR-17);
    }
    private static MedicalInventoryLayout.Position cell(int n,int top) {
        return new MedicalInventoryLayout.Position(423 + n%9*18, top + n/9*18 + (n>=27?4:0));
    }
    static MedicalInventoryLayout.Position supply(int id) {
        return id < 36 ? cell(id-9, 193) : new MedicalInventoryLayout.Position(cx(id)-8, cy(id)-8);
    }
    static int supplyAt(double x,double y) {
        if (x>=422 && x<584 && y>=192 && y<246 && !ServerBackpackSystem.locked(Minecraft.getInstance().player))
            return 9 + (int)((x-422)/18) + 9*(int)((y-192)/18);
        return slot(x,y,false,false);
    }
    static boolean patientLocked() {
        var patient = CoopPatientScreen.patient();
        return patient != null && ServerBackpackSystem.locked(patient);
    }
    void rotate() { target = target == 0 ? 180 : 0; }
    BodyPart pointed(double x,double y) {
        if (turn > 5) return null;
        BodyPart label = labelAt(x,y);
        if (label != null) return label;
        boolean slim = MedicalInventoryAppearance.slim(CoopPatientScreen.patientSkin());
        var part = part(x,y,slim);
        if (part != null && CoopPatientScreen.snapshot().part(part).amputated() && y > box(part,slim).y()+18)
            return null;
        return part;
    }

    void begin(GuiGraphicsExtractor g, double x,double y, BodyPart selected, boolean free, boolean transfer) {
        var client = Minecraft.getInstance();
        var font = client.font;
        long now = System.nanoTime();
        turn += (target-turn)*(float)(1-Math.exp(-17*Math.clamp((now-last)*1e-9,0,.1)));
        last = now;
        if (Math.abs(target-turn)<.1f) turn=target;
        MedicalPanelRenderer.extract(g,view.monitor());
        g.pose().pushMatrix();
        g.pose().translate(view.left(),view.top());
        g.pose().scale(view.scale(),view.scale());
        var patient = CoopPatientScreen.patient();
        FieldAvatar.draw(g,view,patient,x,y,turn,false,0);
        var body = CoopPatientScreen.snapshot();
        var part = pointed(x,y);
        if (turn < 5) {
            boolean slim = MedicalInventoryAppearance.slim(CoopPatientScreen.patientSkin());
            var organ = FieldAnatomy.draw(g,font,body,part,part,slim,x,y,1,free,now);
            if (free && part != null) {
                var lines = MedicalInventoryScreen.inspectionTooltip(body,part,organ);
                if (!lines.isEmpty()) OrganCallouts.tooltip(g,font,body,lines,g.mouseX(),g.mouseY(),
                        g.guiWidth(),view.top(),view.scale());
            }
        }
        button(g,TURN,target==0?"abjection.field.rotate":"abjection.field.front",true,x,y);
        button(g,CLOSE,transfer?"gui.back":"gui.done",true,x,y);
        panel(g,415,12,176,transfer?139:37);
        FieldIcons.head(g,423,20,20,CoopPatientScreen.patientSkin());
        FieldAnatomy.fit(g,font,CoopPatientScreen.patientName(),449,19,134,TEXT);
        FieldAnatomy.fit(g,font,Component.translatable(transfer?"container.inventory":selected.translationKey()).getString(),
                449,32,134,OK);
        panel(g,415,169,176,84);
        FieldIcons.pack(g,421,172,16);
        FieldAnatomy.fit(g,font,Component.translatable("abjection.coop.your_supplies").getString(),441,177,141,TEXT);
        if (ServerBackpackSystem.locked(client.player)) locked(g,192);
        if (transfer && patientLocked()) locked(g,46);
    }
    private static void locked(GuiGraphicsExtractor g,int y) {
        var font = Minecraft.getInstance().font;
        String text = Component.translatable("abjection.backpack.required").getString();
        g.text(font,text,503-font.width(text)/2,y+23,MUTED,false);
    }
    static void button(GuiGraphicsExtractor g, Box b, String key, boolean enabled, double mx,double my) {
        boolean hover = enabled && b.contains(mx,my);
        if (hover) label(g,b.x(),b.y(),b.width(),b.height());
        else panel(g,b.x(),b.y(),b.width(),b.height());
        var font=Minecraft.getInstance().font;
        String text=Component.translatable(key).getString();
        int pad=key.startsWith("abjection.field.")?25:6;
        if (pad>6) icon(g,ROTATE,b.x()+4,b.y()+4);
        int left = Math.max(pad,(b.width()-font.width(text))/2);
        FieldAnatomy.fit(g,font,text,b.x()+left,b.y()+b.height()/2-4,b.width()-left-5,
                !enabled?0xFF78857D:hover?OK:TEXT);
    }
}
