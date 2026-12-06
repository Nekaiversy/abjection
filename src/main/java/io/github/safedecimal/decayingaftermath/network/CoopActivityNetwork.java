package io.github.safedecimal.decayingaftermath.network;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Server-authored status feed shown to the player whose body is being inspected or treated. */
public final class CoopActivityNetwork {
    public static final int CHECKING=0, INVENTORY=1, CPR=2, TREATMENT=3;
    private static final int MAX_ENTRIES=8;
    private static final long CPR_LEASE_TICKS=40;
    private static final Map<UUID,LinkedHashMap<UUID,Active>> BY_PATIENT=new LinkedHashMap<>();
    private CoopActivityNetwork() {}

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(State.TYPE,State.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for(var patientEntry:List.copyOf(BY_PATIENT.entrySet())) {
                ServerPlayer patient=server.getPlayerList().getPlayer(patientEntry.getKey());
                if(patient==null) {BY_PATIENT.remove(patientEntry.getKey());continue;}
                boolean changed=false;
                for(var entry:List.copyOf(patientEntry.getValue().entrySet())) {
                    Active active=entry.getValue();
                    if(active.expiresAt>0&&patient.level().getGameTime()>=active.expiresAt) {
                        ServerPlayer actor=server.getPlayerList().getPlayer(entry.getKey());
                        patientEntry.getValue().remove(entry.getKey());changed=true;
                        if(actor!=null)resume(patient,actor);
                    }
                }
                if(changed)send(patient);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->clearActor(handler.getPlayer()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server->BY_PATIENT.clear());
    }

    /** Begin or replace one helper's status. Only server-side validated interaction paths call this. */
    public static void update(ServerPlayer patient,ServerPlayer actor,int action,BodyPart part,TreatmentKind treatment) {
        update(patient,actor,action,part,treatment,0);
    }

    private static void update(ServerPlayer patient,ServerPlayer actor,int action,BodyPart part,
            TreatmentKind treatment,long leaseTicks) {
        if(patient==null||actor==null||patient==actor||patient.isRemoved()||actor.isRemoved()
                ||action<CHECKING||action>TREATMENT)return;
        if(!CoopCareNetwork.validCare(actor,patient))return;
        LinkedHashMap<UUID,Active> helpers=BY_PATIENT.computeIfAbsent(patient.getUUID(),ignored->new LinkedHashMap<>());
        long expiry=leaseTicks<=0?0:actor.level().getGameTime()+leaseTicks;
        Active old=helpers.get(actor.getUUID());
        int partOrdinal=part==null?-1:part.ordinal(), treatmentOrdinal=treatment==null?-1:treatment.ordinal();
        if(old!=null&&old.action==action&&old.part==partOrdinal&&old.treatment==treatmentOrdinal) {
            old.expiresAt=expiry;
            return;
        }
        helpers.put(actor.getUUID(),new Active(actor.getGameProfile().name(),action,partOrdinal,treatmentOrdinal,expiry));
        while(helpers.size()>MAX_ENTRIES)helpers.remove(helpers.keySet().iterator().next());
        send(patient);
    }

    public static void startChecking(ServerPlayer patient,ServerPlayer actor) {
        update(patient,actor,CHECKING,null,null);
    }

    public static void startInventory(ServerPlayer patient,ServerPlayer actor) {
        update(patient,actor,INVENTORY,null,null);
    }

    /** CPR is refreshed by each valid compression and falls back to the open-care status if it stops. */
    public static void pulseCpr(ServerPlayer patient,ServerPlayer actor) {
        update(patient,actor,CPR,null,null,CPR_LEASE_TICKS);
    }

    public static void startTreatment(ServerPlayer patient,ServerPlayer actor,BodyPart part,TreatmentKind treatment) {
        update(patient,actor,TREATMENT,part,treatment);
    }

    /** Restore the persistent inspect/inventory row, or remove it if the care session has ended. */
    public static void resume(ServerPlayer patient,ServerPlayer actor) {
        if(patient!=null&&actor!=null&&CoopCareNetwork.patient(actor)==patient) {
            if(actor.containerMenu instanceof io.github.safedecimal.decayingaftermath.medical.CoopInventoryMenu)
                startInventory(patient,actor);
            else startChecking(patient,actor);
        } else stop(patient,actor);
    }

    public static void stop(ServerPlayer patient,ServerPlayer actor) {
        if(patient==null||actor==null)return;
        LinkedHashMap<UUID,Active> helpers=BY_PATIENT.get(patient.getUUID());
        if(helpers==null||helpers.remove(actor.getUUID())==null)return;
        if(helpers.isEmpty())BY_PATIENT.remove(patient.getUUID());
        send(patient);
    }

    /** Removes a departing actor from all patients and forgets a departing patient's whole feed. */
    public static void clearActor(ServerPlayer player) {
        if(player==null)return;
        UUID id=player.getUUID();
        for(var item:List.copyOf(BY_PATIENT.entrySet())) {
            LinkedHashMap<UUID,Active> helpers=item.getValue();
            if(helpers.remove(id)==null)continue;
            var server=player.level().getServer();
            ServerPlayer patient=server==null?null:server.getPlayerList().getPlayer(item.getKey());
            if(helpers.isEmpty())BY_PATIENT.remove(item.getKey());
            if(patient!=null&&!patient.isRemoved())send(patient);
        }
        BY_PATIENT.remove(id);
    }

    private static void send(ServerPlayer patient) {
        if(patient==null||patient.isRemoved()||!ServerPlayNetworking.canSend(patient,State.TYPE))return;
        var helpers=BY_PATIENT.get(patient.getUUID());
        List<Entry> entries=new ArrayList<>();
        if(helpers!=null)for(Active active:helpers.values())
            entries.add(new Entry(active.name,active.action,active.part,active.treatment));
        ServerPlayNetworking.send(patient,new State(entries));
    }

    private static CustomPacketPayload.Type<State> type() {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("abjection","coop_activity_v1"));
    }

    private static final class Active {
        final String name;final int action,part,treatment;long expiresAt;
        Active(String name,int action,int part,int treatment,long expiresAt) {
            this.name=name;this.action=action;this.part=part;this.treatment=treatment;this.expiresAt=expiresAt;
        }
    }

    public record Entry(String name,int action,int part,int treatment) {}
    public record State(List<Entry> entries) implements CustomPacketPayload {
        public static final Type<State> TYPE=CoopActivityNetwork.type();
        public static final StreamCodec<RegistryFriendlyByteBuf,State> CODEC=CustomPacketPayload.codec((state,buf)->{
            int count=Math.min(MAX_ENTRIES,state.entries().size());buf.writeByte(count);
            for(int i=0;i<count;i++) {
                Entry e=state.entries().get(i);buf.writeUtf(e.name(),16);buf.writeByte(e.action());
                buf.writeByte(e.part());buf.writeByte(e.treatment());
            }
        },buf->{
            int count=buf.readUnsignedByte();
            if(count>MAX_ENTRIES)throw new IllegalArgumentException("Too many co-op activity entries");
            List<Entry> entries=new ArrayList<>(count);
            for(int i=0;i<count;i++)entries.add(new Entry(buf.readUtf(16),buf.readByte(),buf.readByte(),buf.readByte()));
            return new State(List.copyOf(entries));
        });
        public State { entries=List.copyOf(entries); }
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
}
