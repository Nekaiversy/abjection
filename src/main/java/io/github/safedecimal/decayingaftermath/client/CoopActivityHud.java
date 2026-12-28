package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import io.github.safedecimal.decayingaftermath.network.CoopActivityNetwork;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Right-top co-op care activity feed, independent of whichever screen the patient has open. */
public final class CoopActivityHud {
    private static List<CoopActivityNetwork.Entry> entries=List.of();
    private static long shownAtNanos;
    private static boolean registered;
    private CoopActivityHud() {}

    public static void register() {
        if(registered)return;
        registered=true;
        ClientPlayNetworking.registerGlobalReceiver(CoopActivityNetwork.State.TYPE,
                (payload,context)->context.client().execute(()->receive(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->reset());
    }

    private static void receive(CoopActivityNetwork.State state) {
        List<CoopActivityNetwork.Entry> next=List.copyOf(state.entries());
        if(entries.isEmpty()&&!next.isEmpty())shownAtNanos=System.nanoTime();
        entries=next;
        if(entries.isEmpty())shownAtNanos=0;
    }

    public static void reset() {entries=List.of();shownAtNanos=0;}
    static List<CoopActivityNetwork.Entry> entries() {return entries;}

    public static void extract(GuiGraphicsExtractor graphics) {
        Minecraft client=Minecraft.getInstance();
        if(client.player==null||client.level==null)return;
        if(!CoopActivityHudPolicy.visible(entries.size(),ClientMedicalState.snapshot(),AftermathClient.active(),
                client.gui.hud.isHidden())||MedicalClient.hasForegroundMessage()
                ||client.gui.screen() instanceof VoluntarySleepScreen)return;

        int panelWidth=Math.max(150,Math.min(292,graphics.guiWidth()-16));
        int textWidth=panelWidth-18;
        List<Row> rows=new ArrayList<>();
        for(CoopActivityNetwork.Entry entry:entries) {
            Component message=message(entry);
            List<FormattedCharSequence> lines=client.font.split(message,textWidth);
            rows.add(new Row(lines));
        }
        int line=client.font.lineHeight;
        int headerHeight=line+10;
        int panelHeight=headerHeight+rows.stream().mapToInt(row->Math.max(1,row.lines().size())*(line+2)+6).sum()+2;
        double elapsed=shownAtNanos==0?0:Math.max(0,(System.nanoTime()-shownAtNanos)/1_000_000_000d);
        double progress=CoopActivityHudPolicy.dropProgress(elapsed);
        int top=8-(int)Math.round(panelHeight*(1-progress));
        int right=graphics.guiWidth()-8;
        int left=right-panelWidth;
        graphics.fill(left,top,right,top+panelHeight,0xDD08090B);
        graphics.fill(left,top,right,top+headerHeight,0xF0101113);
        graphics.fill(left,top+headerHeight-1,right,top+headerHeight,0xFF55595F);
        graphics.text(client.font,Component.translatable("abjection.coop.activity.title").getString(),
                left+9,top+5,0xFFF0F0F0,true);
        int y=top+headerHeight+4;
        for(int rowIndex=0;rowIndex<rows.size();rowIndex++) {
            List<FormattedCharSequence> wrapped=rows.get(rowIndex).lines();
            for(FormattedCharSequence text:wrapped) {
                graphics.text(client.font,text,left+9,y,0xFFE3E3E3,true);
                y+=line+2;
            }
            y+=4;
            if(rowIndex+1<rows.size()) {
                graphics.fill(left+8,y-2,right-8,y-1,0x665B5E62);
            }
        }
    }

    static Component message(CoopActivityNetwork.Entry entry) {
        Component name=Component.literal(entry.name());
        return switch(entry.action()) {
            case CoopActivityNetwork.INVENTORY -> Component.translatable("abjection.coop.activity.inventory",name);
            case CoopActivityNetwork.CPR -> Component.translatable("abjection.coop.activity.cpr",name);
            case CoopActivityNetwork.TREATMENT -> {
                int part=entry.part();
                Component bodyPart=part>=0&&part<BodyPart.values().length
                        ?Component.translatable(BodyPart.values()[part].translationKey())
                        :Component.translatable("abjection.coop.activity.you");
                TreatmentKind treatment=entry.treatment()>=0&&entry.treatment()<TreatmentKind.values().length
                        ?TreatmentKind.values()[entry.treatment()]:null;
                if(treatment==TreatmentKind.DISLOCATION_REDUCTION)
                    yield Component.translatable("abjection.coop.activity.dislocation",name,bodyPart);
                yield Component.translatable("abjection.coop.activity.treatment",name,
                        Component.translatable(treatmentKey(treatment)),bodyPart);
            }
            default -> Component.translatable("abjection.coop.activity.checking",name);
        };
    }

    static String treatmentKey(TreatmentKind treatment) {
        if(treatment==null)return "abjection.coop.activity.treatment_unknown";
        return switch(treatment) {
            case BANDAGE -> "item.abjection.bandage";
            case PRESSURE_DRESSING -> "item.abjection.pressure_dressing";
            case SPLINT -> "item.abjection.splint";
            case TOURNIQUET -> "item.abjection.tourniquet";
            case FENTANYL -> "item.abjection.fentanyl";
            case HEALING_POTION,REGENERATION_POTION,POTION -> "item.minecraft.potion";
            case ANESTHETIC -> "item.abjection.anesthetic";
            case ANTISEPTIC -> "item.abjection.antiseptic";
            case ANTIBIOTICS -> "item.abjection.antibiotics";
            case PAINKILLERS -> "item.abjection.painkillers";
            case NALOXONE -> "item.abjection.naloxone";
            case COAGULANT -> "item.abjection.coagulant";
            case COMBAT_STIMULANT -> "item.abjection.combatpen";
            case BLOOD_BAG -> "item.abjection.blood_bag";
            case SALINE -> "item.abjection.saline";
            case ICE_PACK -> "item.abjection.ice_pack";
            case CHEST_DRAIN -> "item.abjection.chest_drain";
            case REMOVE_FOREIGN_BODY -> "item.abjection.tweezers";
            case ANTIDEPRESSANT -> "item.abjection.antidepressants";
            case ANXIOLYTIC -> "item.abjection.anxiolytic";
            case HERBAL_TEA -> "item.abjection.herbal_tea";
            case BOTCHED_INJECTION -> "item.abjection.botched_syringe";
            case AMPUTATION -> "abjection.coop.activity.tool";
            case LOBOTOMY -> "item.abjection.lobotomy_kit";
            case DISLOCATION_REDUCTION -> "abjection.coop.activity.dislocation_item";
        };
    }

    private record Row(List<FormattedCharSequence> lines) {}
}
