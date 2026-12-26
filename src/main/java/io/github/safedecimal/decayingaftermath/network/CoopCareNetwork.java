package io.github.safedecimal.decayingaftermath.network;

import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;

/** A server-selected patient; subsequent requests cannot name or replace that patient. */
public final class CoopCareNetwork {
    public static final double REACH_SQUARED = 16;
    public static final int CLOSE=0, INVENTORY=1, CPR=2;
    private static final Map<UUID,CareSession> SESSIONS=new HashMap<>();
    private static final Map<UUID,Long> LAST_INSPECT=new HashMap<>();
    private static int nextSession;
    private CoopCareNetwork() {}

    public static void register() {
        CoopActivityNetwork.register();
        CoopInventoryMenu.register();
        PayloadTypeRegistry.serverboundPlay().register(Inspect.TYPE,Inspect.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Action.TYPE,Action.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Control.TYPE,Control.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Defib.TYPE,Defib.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(State.TYPE,State.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Feedback.TYPE,Feedback.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Closed.TYPE,Closed.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Inspect.TYPE,(p,c)->c.server().execute(()->inspect(c.player(),p.entityId())));
        ServerPlayNetworking.registerGlobalReceiver(Action.TYPE,(p,c)->c.server().execute(()->{
            var s=session(c.player(),p.session());
            if(s!=null)MedicalNetwork.handleCare(c.player(),s.patient,p.action());
        }));
        ServerPlayNetworking.registerGlobalReceiver(Control.TYPE,(p,c)->c.server().execute(()->control(c.player(),p)));
        ServerPlayNetworking.registerGlobalReceiver(Defib.TYPE,(p,c)->c.server().execute(()->{
            var s=session(c.player(),p.session());
            if(s!=null)DefibNetwork.applyForPatient(c.player(),s.patient,p.slot());
        }));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for(var s:java.util.List.copyOf(SESSIONS.values())) {
                if(!validCare(s.actor,s.patient)) {close(s.actor);continue;}
                if(s.actor.tickCount%5==0)sendState(s,false);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h,s)->{
            invalidate(h.getPlayer());LAST_INSPECT.remove(h.getPlayer().getUUID());
        });
        ServerPlayerEvents.COPY_FROM.register((oldPlayer,newPlayer,alive)->invalidate(oldPlayer));
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{SESSIONS.clear();LAST_INSPECT.clear();});
    }

    public static boolean nearby(ServerPlayer actor,ServerPlayer patient) {
        return actor!=null&&patient!=null&&actor!=patient&&!actor.isRemoved()&&!patient.isRemoved()
                &&actor.isAlive()&&patient.isAlive()&&!actor.isSpectator()&&!patient.isSpectator()
                &&actor.level()==patient.level()&&!patient.isInvisibleTo(actor)&&ServerMedicalSystem.canAct(actor)
                &&ServerMedicalSystem.get(patient).mode()!=BodySnapshot.Mode.DEAD
                &&visiblePart(actor,patient);
    }
    private static boolean visiblePart(ServerPlayer actor,ServerPlayer patient) {
        // The helper is looking at a GUI once care starts, so the gaze may move away from the patient.
        Vec3 eye=actor.getEyePosition();
        for (var segment:Anatomy.pose(patient)) {
            Vec3 point=segment.surface(eye).point();
            if (eye.distanceToSqr(point)>REACH_SQUARED) continue;
            var hit=actor.level().clip(new ClipContext(eye,point,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor));
            if (hit.getType()==HitResult.Type.MISS || hit.getLocation().distanceToSqr(point)<1e-6) return true;
        }
        return false;
    }
    public static boolean validCare(ServerPlayer actor,ServerPlayer patient) {
        return nearby(actor,patient)&&CoopSocialNetwork.allows(patient,actor,CoopPermission.INVENTORY_VIEW);
    }
    public static ServerPlayer patient(ServerPlayer actor) {
        var s=SESSIONS.get(actor.getUUID());
        return s!=null&&s.actor==actor&&validCare(actor,s.patient)?s.patient:null;
    }
    public static boolean allowed(ServerPlayer actor,ServerPlayer patient,CoopPermission permission) {
        return actor==patient||nearby(actor,patient)&&CoopSocialNetwork.allows(patient,actor,permission);
    }
    public static void inspect(ServerPlayer actor,int entityId) {
        long now=actor.level().getGameTime();
        Long previous=LAST_INSPECT.put(actor.getUUID(),now);
        if(previous!=null&&now>=previous&&now-previous<5)return;
        if(actor.containerMenu!=actor.inventoryMenu||!actor.inventoryMenu.getCarried().isEmpty()
                ||!(actor.level().getEntity(entityId) instanceof ServerPlayer patient)||!nearby(actor,patient))return;
        if(!CoopSocialNetwork.allows(patient,actor,CoopPermission.INVENTORY_VIEW)) {
            feedback(actor,"abjection.coop.inventory_denied");return;
        }
        MedicalNetwork.cancelProcedures(actor);DefibNetwork.cancelActor(actor);
        CareSession previousSession=SESSIONS.get(actor.getUUID());
        if(previousSession!=null)CoopActivityNetwork.stop(previousSession.patient,actor);
        var session=new CareSession(actor,patient,++nextSession);
        SESSIONS.put(actor.getUUID(),session);sendState(session,true);
        CoopActivityNetwork.startChecking(patient,actor);
    }
    private static CareSession session(ServerPlayer actor,int id) {
        var s=SESSIONS.get(actor.getUUID());
        if(s==null||s.actor!=actor||s.id!=id)return null;
        if(!validCare(actor,s.patient)) {close(actor);return null;}
        return s;
    }
    private static void control(ServerPlayer actor,Control request) {
        var s=session(actor,request.session());if(s==null)return;
        switch(request.control()) {
            case CLOSE -> close(actor);
            case INVENTORY -> {
                if(actor.containerMenu!=actor.inventoryMenu||!actor.inventoryMenu.getCarried().isEmpty())return;
                MedicalNetwork.cancelProcedures(actor);DefibNetwork.cancelActor(actor);
                actor.openMenu(new SimpleMenuProvider((id,inventory,viewer)->new CoopInventoryMenu(id,inventory,s.patient),
                        Component.translatable("abjection.coop.patient_inventory",s.patient.getGameProfile().name())));
                CoopActivityNetwork.startInventory(s.patient,actor);
            }
            case CPR -> {
                if(actor.containerMenu!=actor.inventoryMenu||!actor.inventoryMenu.getCarried().isEmpty()
                        ||!allowed(actor,s.patient,CoopPermission.CPR)) {feedback(actor,"abjection.coop.action_denied");return;}
                long now=actor.level().getGameTime();
                if(now<s.lastCompression||now-s.lastCompression<10)return;
                s.lastCompression=now;
                if(ServerMedicalSystem.get(s.patient).cprCompression()) {
                    CoopActivityNetwork.pulseCpr(s.patient,actor);
                    if(!s.cprAnnounced) {
                        MedicalNetwork.thought(actor,"abjection.coop.thought.cpr");s.cprAnnounced=true;
                    }
                    ServerMedicalSystem.syncNow(s.patient);sendState(s,false);
                } else feedback(actor,"abjection.coop.cpr_not_needed");
            }
        }
    }
    public static void feedback(ServerPlayer actor,String key) {
        if(ServerPlayNetworking.canSend(actor,Feedback.TYPE))ServerPlayNetworking.send(actor,new Feedback(key));
    }
    public static void close(ServerPlayer actor) {
        var s=SESSIONS.remove(actor.getUUID());if(s==null)return;
        CoopActivityNetwork.stop(s.patient,actor);
        MedicalNetwork.cancelProcedures(actor);DefibNetwork.cancelActor(actor);
        if(actor.containerMenu instanceof CoopInventoryMenu)actor.closeContainer();
        if(!actor.isRemoved()&&ServerPlayNetworking.canSend(actor,Closed.TYPE))ServerPlayNetworking.send(actor,new Closed(s.id));
    }
    private static void invalidate(ServerPlayer player) {
        for(var s:java.util.List.copyOf(SESSIONS.values()))if(s.actor==player||s.patient==player)close(s.actor);
    }
    public static void syncPatient(ServerPlayer patient) {
        for(var s:SESSIONS.values())if(s.patient==patient&&validCare(s.actor,patient))sendState(s,false);
    }
    private static void sendState(CareSession s,boolean open) {
        if(ServerPlayNetworking.canSend(s.actor,State.TYPE))ServerPlayNetworking.send(s.actor,
                new State(s.id,s.patient.getId(),s.patient.getGameProfile().name(),
                        CoopSocialNetwork.permissions(s.patient,s.actor),
                        ServerMedicalSystem.get(s.patient).snapshot().withBloodGroup(BloodGroup.forPlayer(s.patient.getUUID())),open));
    }
    private static final class CareSession {
        final ServerPlayer actor,patient;final int id;long lastCompression=Long.MIN_VALUE/2;boolean cprAnnounced;
        CareSession(ServerPlayer actor,ServerPlayer patient,int id){this.actor=actor;this.patient=patient;this.id=id;}
    }
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("abjection",name));
    }
    public record Inspect(int entityId) implements CustomPacketPayload {
        public static final Type<Inspect> TYPE=CoopCareNetwork.type("coop_inspect_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf,Inspect> CODEC=CustomPacketPayload.codec((p,b)->b.writeVarInt(p.entityId),(b)->new Inspect(b.readVarInt()));
        public Type<Inspect> type(){return TYPE;}
    }
    public record Action(int session,MedicalActionPayload action) implements CustomPacketPayload {
        public static final Type<Action> TYPE=CoopCareNetwork.type("coop_action_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf,Action> CODEC=CustomPacketPayload.codec((p,b)->{b.writeInt(p.session);MedicalActionPayload.CODEC.encode(b,p.action);},b->new Action(b.readInt(),MedicalActionPayload.CODEC.decode(b)));
        public Type<Action> type(){return TYPE;}
    }
    public record Control(int session,int control) implements CustomPacketPayload {
        public static final Type<Control> TYPE=CoopCareNetwork.type("coop_control_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf,Control> CODEC=CustomPacketPayload.codec((p,b)->{b.writeInt(p.session);b.writeByte(p.control);},b->new Control(b.readInt(),b.readUnsignedByte()));
        public Type<Control> type(){return TYPE;}
    }
    public record Defib(int session,int slot) implements CustomPacketPayload {
        public static final Type<Defib> TYPE=CoopCareNetwork.type("coop_defib_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf,Defib> CODEC=CustomPacketPayload.codec((p,b)->{b.writeInt(p.session);b.writeVarInt(p.slot);},b->new Defib(b.readInt(),b.readVarInt()));
        public Type<Defib> type(){return TYPE;}
    }
    public record Feedback(String key) implements CustomPacketPayload {
        public static final Type<Feedback> TYPE=CoopCareNetwork.type("coop_feedback_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf,Feedback> CODEC=CustomPacketPayload.codec((p,b)->b.writeUtf(p.key,128),b->new Feedback(b.readUtf(128)));
        public Type<Feedback> type(){return TYPE;}
    }
    public record Closed(int session) implements CustomPacketPayload {
        public static final Type<Closed> TYPE=CoopCareNetwork.type("coop_closed_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf,Closed> CODEC=CustomPacketPayload.codec((p,b)->b.writeInt(p.session),b->new Closed(b.readInt()));
        public Type<Closed> type(){return TYPE;}
    }
    public record State(int session,int entityId,String name,long permissions,BodySnapshot body,boolean open) implements CustomPacketPayload {
        // This packet embeds BodyPayload, so its channel version follows the merged body layout too.
        public static final Type<State> TYPE=CoopCareNetwork.type("coop_patient_v5");
        public static final StreamCodec<RegistryFriendlyByteBuf,State> CODEC=CustomPacketPayload.codec((p,b)->{
            b.writeInt(p.session);b.writeVarInt(p.entityId);b.writeUtf(p.name,16);b.writeLong(p.permissions);
            BodyPayload.CODEC.encode(b,new BodyPayload(p.body));b.writeBoolean(p.open);
        },b->new State(b.readInt(),b.readVarInt(),b.readUtf(16),b.readLong(),BodyPayload.CODEC.decode(b).snapshot(),b.readBoolean()));
        public Type<State> type(){return TYPE;}
    }
}
