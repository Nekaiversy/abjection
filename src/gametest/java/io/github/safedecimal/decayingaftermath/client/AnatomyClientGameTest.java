package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.anatomy.MobInjuries;
import io.github.safedecimal.decayingaftermath.anatomy.PartHit;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.ragdola.RagClient;
import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import static io.github.safedecimal.decayingaftermath.medical.BodyPart.*;

/** Actual entities, damage hooks, synchronized attachments, rig packets and deferred client rendering. */
public final class AnatomyClientGameTest implements FabricClientGameTest {
    private record Scene(int crawler,int still,int warden) {}

    private static void require(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static <T extends Mob> T spawn(ServerLevel level,EntityType<T> type,double x,double z) {
        T mob=type.create(level,EntitySpawnReason.COMMAND);
        if (mob==null) throw new AssertionError("Failed to create "+type);
        mob.setPos(x,180,z);
        mob.setYRot(180);
        mob.yBodyRot=mob.yBodyRotO=180;
        mob.yHeadRot=mob.yHeadRotO=180;
        mob.setOldPosAndRot();
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        require(level.addFreshEntity(mob),"Mob was not added");
        return mob;
    }
    private static Segment limb(LivingEntity mob,BodyPart part) {
        return Anatomy.pose(mob).stream().filter(s->s.part()==part).findFirst()
                .orElseThrow(()->new AssertionError("No "+part+" in "+Anatomy.pose(mob)));
    }
    private static float bodyWidth(Mob fish) {
        return (float)Anatomy.rest(fish).getFirst().half().x;
    }
    private static void cut(ServerPlayer actor,Mob mob,BodyPart part) {
        var segment=limb(mob,part);
        var contact=Anatomy.clip(List.of(segment),actor.getEyePosition(),segment.center());
        require(contact!=null,"Expected a segment contact");
        // Simulate separate, fully recovered hits while building the scene in one server tick.
        mob.damageCooldownTime=0;
        try (var scope=Anatomy.contact(actor,new PartHit(mob,contact.point(),contact))) {
            require(mob.hurtServer(actor.level(),actor.damageSources().playerAttack(actor),30),
                    "Damage not accepted on "+part+" at "+mob.getHealth()+" HP");
        }
        mob.setDeltaMovement(Vec3.ZERO);
        require(Anatomy.rest(mob).stream().noneMatch(s->s.name().equals(segment.name())
                && s.slice().equals(segment.slice())),"Intact limb remained after a direct axe hit to "+part);
    }
    private static void durable(Mob mob) {
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(240);
        mob.setHealth(240);
    }
    private static Scene scene(ServerPlayer actor) {
        ServerLevel level=actor.level();
        actor.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.DIAMOND_AXE));
        var squid=spawn(level,EntityTypes.GLOW_SQUID,4,7);
        squid.xBodyRotO=0;
        squid.xBodyRot=-65;
        squid.oldTentacleAngle=0;
        squid.tentacleAngle=1;
        var old=Anatomy.rest(squid,0);
        var next=Anatomy.rest(squid,1);
        require(next.stream().filter(s->s.name().contains("tentacle")).count()==8,"Missing squid tentacles");
        require(old.get(1).center().distanceTo(next.get(1).center())>.08,"Squid rig did not rotate");
        var puffer=spawn(level,EntityTypes.PUFFERFISH,4,6);
        float small=bodyWidth(puffer);
        puffer.setPuffState(1);
        float medium=bodyWidth(puffer);
        puffer.setPuffState(2);
        require(small<medium && medium<bodyWidth(puffer),"Puff state did not select a new layer");
        puffer.discard();
        squid.discard();

        var crawler=spawn(level,EntityTypes.ZOMBIE,-.55,4.8);
        var still=spawn(level,EntityTypes.ZOMBIE,1.15,5.2);
        var dummy=spawn(level,EntityTypes.COW,6,8);
        durable(crawler);
        durable(still);
        durable(dummy);
        cut(actor,still,RIGHT_ARM);
        float before=dummy.getHealth();
        require(dummy.hurtServer(level,level.damageSources().mobAttack(still),10),"One arm should still work");
        float reduced=before-dummy.getHealth();
        require(reduced>0 && reduced<8,"One-arm damage "+reduced);
        cut(actor,still,LEFT_ARM);
        dummy.damageCooldownTime=0;
        require(!still.doHurtTarget(level,dummy) && !dummy.hurtServer(level,level.damageSources().mobAttack(still),10),
                "An armless mob still deals melee damage");
        dummy.discard();
        for (var mob:List.of(still,crawler)) {
            cut(actor,mob,LEFT_LEG);
            double limp=mob.getAttributeValue(Attributes.MOVEMENT_SPEED);
            require(limp>0 && limp<.16,"Missing limp modifier "+limp);
            cut(actor,mob,RIGHT_LEG);
            require(MobInjuries.prone(mob) && mob.getBbHeight()<1,"Upright dimensions after both legs were lost");
            require(Anatomy.rest(mob).getFirst().rotate(Vec3.Y_AXIS).y<.2,"Upright torso");
        }
        require(still.getAttributeValue(Attributes.MOVEMENT_SPEED)==0,"No limbs should mean no voluntary movement");
        require(crawler.getAttributeValue(Attributes.MOVEMENT_SPEED)>0,"Mob with arms must be able to crawl");
        require(RagWorld.bodies(level).stream().filter(b->b.appearance().fragment()).count()==6,"Duplicate or missing pieces");

        var warden=spawn(level,EntityTypes.WARDEN,3.4,5.8);
        var torso=Anatomy.rest(warden).getFirst();
        var hit=torso.surface(actor.getEyePosition());
        try (var scope=Anatomy.contact(actor,new PartHit(warden,hit.point(),hit))) {
            warden.hurtServer(level,level.damageSources().playerAttack(actor),2000);
        }
        require(RagWorld.bodies(level).stream().anyMatch(b->b.dead() && b.appearance().entity()==warden.getId()),
                "Warden corpse missing");
        return new Scene(crawler.getId(),still.getId(),warden.getId());
    }

    @Override public void runTest(ClientGameTestContext context) {
        try (var world=context.worldBuilder().create()) {
            var server=world.getServer();
            server.runCommand("difficulty normal");
            server.runCommand("gamemode creative @a");
            server.runCommand("fill -9 179 -5 9 179 12 minecraft:smooth_stone");
            server.runCommand("fill -9 184 -5 9 184 12 minecraft:sea_lantern");
            server.runCommand("tp @a 0.5 180 0.5 0 12");
            context.waitFor(c->c.player!=null && c.gui.screen()==null && c.player.isCreative()
                    && Math.abs(c.player.getY()-180)<.1);
            context.waitTicks(8);
            var scene=server.computeOnServer(s->scene(s.getPlayerList().getPlayers().getFirst()));
            context.waitFor(c->c.level.getEntity(scene.crawler()) instanceof Mob mob && MobInjuries.prone(mob)
                    && c.level.getEntity(scene.still()) instanceof Mob still && MobInjuries.armless(still)
                    && RagWorld.bodies(c.level).stream().anyMatch(b->b.appearance().entity()==scene.warden())
                    && RagWorld.bodies(c.level).stream().filter(b->b.appearance().fragment()).count()==6,80);
            context.runOnClient(c->{
                var mob=(Mob)c.level.getEntity(scene.crawler());
                var state=c.getEntityRenderDispatcher().extractEntity(mob,.5f);
                var pose=state.getData(RagClient.INJURED);
                require(pose!=null && pose.stream().filter(s->s.part().isLeg()).allMatch(s->s.slice().end()<16),
                        "Client did not extract shortened leg geometry");
                for (var piece:RagWorld.bodies(c.level)) if (piece.appearance().fragment()) {
                    require(piece.segments().size()==1 && piece.segments().getFirst().parent()==-1,
                            "Bad detached chain on client");
                    require(piece.segments().getFirst().slice().start()>0,"Lost cropped UV interval on wire");
                }
            });
            server.runOnServer(s->{
                var level=s.getPlayerList().getPlayers().getFirst().level();
                var crawler=(Mob)level.getEntity(scene.crawler());
                var still=(Mob)level.getEntity(scene.still());
                crawler.setNoAi(false);
                still.setNoAi(false);
                require(crawler.getNavigation().moveTo(-.55,180,.5,1),"Could not plan crawl on a flat floor");
                still.getNavigation().moveTo(1.15,180,.5,1);
            });
            context.waitTicks(23);
            server.runOnServer(s->{
                var level=s.getPlayerList().getPlayers().getFirst().level();
                var crawler=(Mob)level.getEntity(scene.crawler());
                var still=(Mob)level.getEntity(scene.still());
                require(crawler.getZ()<4.65 && crawler.onGround() && MobInjuries.prone(crawler),
                        "Failed to crawl along the floor: "+crawler.position());
                require(Math.abs(still.getZ()-5.2)<.04,"Mob moved without support: "+still.position());
                System.out.println("ABJECTION_CRAWL_DISTANCE "+(4.8-crawler.getZ()));
            });
            context.takeScreenshot("anatomy-mob-trauma");
            server.runCommand("tp @a 3.4 180 2.2 0 16");
            context.waitTicks(12);
            context.takeScreenshot("anatomy-warden-layers");
            server.runOnServer(s->{
                var level=s.getPlayerList().getPlayers().getFirst().level();
                var pieces=RagWorld.bodies(level).stream().filter(b->b.appearance().fragment()).toList();
                require(!pieces.isEmpty() && pieces.stream().anyMatch(b->b.bounds().minY<180.25),
                        "Detached limbs failed to fall");
            });
            context.waitTicks(65);
            server.runOnServer(s->{
                var actor=s.getPlayerList().getPlayers().getFirst();
                var body=RagWorld.bodies(actor.level()).stream().filter(b->b.appearance().entity()==scene.still()).findFirst();
                require(body.isPresent(),"Severe blood loss never reached the ordinary death path");
                require(body.get().segments().stream().filter(seg->seg.part().isLimb()).noneMatch(seg->seg.slice().end()==16),
                        "Missing limbs returned on death");
                ServerMedicalSystem.healFully(actor);
            });
            System.out.println("ABJECTION_ANATOMY_PASS aquatic, trauma, movement, blood loss, corpse and fragment sync");
        }
    }
}
