package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.anatomy.MobInjuries;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BriefcaseCargo;
import io.github.safedecimal.decayingaftermath.server.ServerBriefcases;
import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import io.github.safedecimal.decayingaftermath.server.InventoryMass;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Installed pack indices, real attachment cache, projectile ticks and the two native damage calls. */
final class TaczGameCheck {
    private TaczGameCheck() {}
    private static Class<?> tacz(String name) throws ClassNotFoundException {
        return Class.forName("com.tacz.guns."+name);
    }
    static void ammo(ServerPlayer player,String key) {
        var cargo=ServerBriefcases.read(player,key);
        var inventory=player.getInventory();
        if(!inventory.getItem(9).isEmpty()) throw new AssertionError("Expected an empty pack slot");
        try {
            var gun=Gun.make("glock_17").item();
            var type=tacz("api.item.builder.AmmoItemBuilder");
            var builder=type.getMethod("create").invoke(null);
            type.getMethod("setId",Identifier.class).invoke(builder,Identifier.parse("tacz:9mm"));
            var ammo=(ItemStack)type.getMethod("build").invoke(builder);
            var registry=tacz("api.item.ammo.AmmoSourceRegistry");
            var has=registry.getMethod("hasAmmo",LivingEntity.class,ItemStack.class);
            var take=registry.getMethod("consumeAmmo",LivingEntity.class,ItemStack.class,int.class);
            var cells=cargo.read(4);
            cells[6]=new BriefcaseCargo.Cell(6,ammo,13);
            ServerBriefcases.save(player,key,cargo.replace(4,cells));
            if(!(boolean)has.invoke(null,player,gun)) throw new AssertionError("Case-only reload rejected");
            inventory.setItem(9,ammo.copyWithCount(3));
            if((int)take.invoke(null,player,gun,10)!=10 || !inventory.getItem(9).isEmpty()
                    || ServerBriefcases.read(player,key).read(4)[6].count()!=6)
                throw new AssertionError("Partial pack and case reload debited the wrong amount");
            if((int)take.invoke(null,player,gun,20)!=6 || (boolean)has.invoke(null,player,gun)
                    || ServerBriefcases.read(player,key).last()!=1)
                throw new AssertionError("Empty case still supplied ammo");
            System.out.println("ABJECTION_TACZ_AMMO_PASS");
        } catch(ReflectiveOperationException e) {
            throw new AssertionError(e);
        } finally {
            inventory.setItem(9,ItemStack.EMPTY);
            ServerBriefcases.save(player,key,cargo);
        }
    }

    private record Gun(Identifier id,ItemStack item,Object data) {
        static Gun make(String name) throws ReflectiveOperationException {
            var id=Identifier.fromNamespaceAndPath("tacz",name);
            var type=tacz("api.item.builder.GunItemBuilder");
            var builder=type.getMethod("create").invoke(null);
            type.getMethod("setId",Identifier.class).invoke(builder,id);
            var item=(ItemStack)type.getMethod("build").invoke(builder);
            var index=((Optional<?>)tacz("api.TimelessAPI").getMethod("getCommonGunIndex",Identifier.class)
                    .invoke(null,id)).orElseThrow(()->new AssertionError("Missing installed gun "+id));
            var data=index.getClass().getMethod("getGunData").invoke(index);
            float mass=InventoryMass.mass(item);
            float draw=(float)data.getClass().getMethod("getDrawTime").invoke(data);
            float aim=(float)data.getClass().getMethod("getAimTime").invoke(data);
            System.out.println("ABJECTION_TACZ_GUN "+name+" mass="+mass+" draw="+draw+" aim="+aim);
            if(name.equals("m107")? mass<10||draw<2||aim<.85f:mass<.9f||mass>1.5f||draw>.4f||aim>.18f)
                throw new AssertionError("Unexpected handling for "+id);
            return new Gun(id,item,data);
        }

        void shoot(LivingEntity shooter,Vec3 aim) throws ReflectiveOperationException {
            shooter.setItemSlot(EquipmentSlot.MAINHAND,item);
            var operator=tacz("api.entity.IGunOperator");
            var owner=operator.getMethod("fromLivingEntity",LivingEntity.class).invoke(null,shooter);
            var props=tacz("resource.modifier.AttachmentCacheProperty");
            var cache=props.getConstructor().newInstance();
            var gunData=tacz("resource.pojo.data.gun.GunData");
            cache.getClass().getMethod("eval",ItemStack.class,gunData).invoke(cache,item,data);
            operator.getMethod("updateCacheProperty",props).invoke(owner,cache);
            var ammo=gunData.getMethod("getAmmoId").invoke(data);
            var bulletData=gunData.getMethod("getBulletData").invoke(data);
            var projectile=(Entity)tacz("entity.EntityKineticBullet").getConstructor(Level.class,LivingEntity.class,
                    ItemStack.class,Identifier.class,Identifier.class,boolean.class,gunData,tacz("resource.pojo.data.gun.BulletData"))
                    .newInstance(shooter.level(),shooter,item,ammo,id,false,data,bulletData);
            projectile.setPos(aim.add(0,0,-1.4));
            projectile.setOldPosAndRot();
            projectile.setDeltaMovement(new Vec3(0,0,2.8));
            try { projectile.tick(); }
            finally { projectile.discard(); }
        }
    }

    private static Segment limb(LivingEntity target,BodyPart part) {
        return Anatomy.pose(target).stream().filter(s->s.part()==part).findFirst().orElseThrow();
    }

    static void run(ServerPlayer actor) {
        var level=actor.level();
        var zombie=EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
        zombie.setPos(actor.position().add(0,0,4));
        zombie.yBodyRot=zombie.yBodyRotO=zombie.yHeadRot=zombie.yHeadRotO=0;
        zombie.setOldPosAndRot();
        zombie.setNoAi(true);
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(240);
        zombie.setHealth(240);
        if (!level.addFreshEntity(zombie))throw new AssertionError("No TaCZ target");
        var original=actor.getMainHandItem();
        try {
            var pistol=Gun.make("glock_17");
            var heavy=Gun.make("m107");
            var leg=limb(zombie,BodyPart.RIGHT_LEG);
            heavy.shoot(actor,leg.center().add(2,0,0));
            if(zombie.getHealth()!=240||MobInjuries.injured(zombie))throw new AssertionError("A miss cut the target");
            pistol.shoot(actor,leg.center());
            if(zombie.getHealth()>=240||MobInjuries.injured(zombie))throw new AssertionError("Light shot "+zombie.getHealth());
            zombie.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(160);
            zombie.setAbsorptionAmount(160);
            float protectedHp=zombie.getHealth();
            heavy.shoot(actor,limb(zombie,BodyPart.LEFT_LEG).center());
            if(zombie.getAbsorptionAmount()>=160 || zombie.getHealth()!=protectedHp || MobInjuries.injured(zombie))
                throw new AssertionError("Fully absorbed hit caused trauma or missed entirely");
            zombie.setAbsorptionAmount(0);
            heavy.shoot(actor,Anatomy.pose(zombie).getFirst().center());
            if(MobInjuries.injured(zombie))throw new AssertionError("Torso hit removed a limb");
            long before=RagWorld.bodies(level).stream().filter(b->b.appearance().fragment()).count();
            heavy.shoot(actor,leg.center());
            long after=RagWorld.bodies(level).stream().filter(b->b.appearance().fragment()).count();
            if(after!=before+1 || !MobInjuries.injured(zombie) || limb(zombie,BodyPart.RIGHT_LEG).slice().end()>=16
                    || limb(zombie,BodyPart.LEFT_LEG).slice().end()!=16)
                throw new AssertionError("TaCZ split hit should cut only the right leg once: "+before+" -> "+after);
            var gap=leg.toWorld(new Vec3(0,-leg.half().y*.72,0));
            if(Anatomy.clip(zombie,gap.add(0,0,-1.4),gap.add(0,0,1.4))!=null)
                throw new AssertionError("Missing-limb fixture did not clear the remaining pose");
            float health=zombie.getHealth();
            heavy.shoot(actor,gap);
            if (zombie.getHealth()!=health || RagWorld.bodies(level).stream().filter(b->b.appearance().fragment()).count()!=after)
                throw new AssertionError("TaCZ damaged a missing leg through the original entity box");
            // A teleport turns the view before the torso has caught up. A +Z
            // ray at a diagonal hand can hit the hip first. Face the fixture squarely.
            actor.yBodyRot=actor.yBodyRotO=actor.yHeadRot=actor.yHeadRotO=0;
            var hand=Anatomy.pose(actor).stream().filter(s->s.name().equals("left_hand")).findFirst().orElseThrow();
            var first=Anatomy.clip(actor,hand.center().add(0,0,-1.4),hand.center().add(0,0,1.4));
            if(first==null || !first.segment().name().equals("left_hand"))
                throw new AssertionError("Hand obstructed by "+first);
            heavy.shoot(zombie,hand.center());
            var body=ServerMedicalSystem.get(actor).snapshot();
            var left=body.part(BodyPart.LEFT_ARM);
            if(left.limb().retained()!=2||body.part(BodyPart.RIGHT_ARM).limb().retained()!=3
                    ||body.part(BodyPart.TORSO).integrity()<.99f)
                throw new AssertionError("TaCZ missed exact player hand "+left+" at "+hand.center()
                        +" torso="+body.part(BodyPart.TORSO).integrity()+" alive="+actor.isAlive());
            // The lethal first channel must create one fragment before vanilla
            // snapshots the corpse, even when the target has very little HP.
            var arm=limb(zombie,BodyPart.LEFT_ARM);
            zombie.setHealth(2);
            long fragments=RagWorld.bodies(level).stream().filter(b->b.appearance().fragment()).count();
            heavy.shoot(actor,arm.center());
            var corpse=RagWorld.bodies(level).stream().filter(b->b.appearance().entity()==zombie.getId()
                    && !b.appearance().fragment() && b.dead()).findFirst().orElseThrow();
            if (zombie.isAlive() || RagWorld.bodies(level).stream().filter(b->b.appearance().fragment()).count()!=fragments+1
                    || corpse.segments().stream().anyMatch(s->s.part()==BodyPart.LEFT_ARM && s.slice().end()==16))
                throw new AssertionError("Lethal TaCZ contact lost its strength or duplicated the arm");
            System.out.println("ABJECTION_TACZ_PASS miss, light hit, full absorption, torso, one right leg fragment, gap, left hand retained=2, lethal hit at 2 HP");
        } catch(ReflectiveOperationException e) {
            throw new AssertionError("Failed to exercise TaCZ runtime",e);
        } finally {
            zombie.discard();
            actor.setItemSlot(EquipmentSlot.MAINHAND,original);
        }
    }
}
