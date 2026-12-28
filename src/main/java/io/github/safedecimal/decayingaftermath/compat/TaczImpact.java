package io.github.safedecimal.decayingaftermath.compat;

import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.anatomy.Impact;
import io.github.safedecimal.decayingaftermath.anatomy.PartHit;
import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * TaCZ sends one regular and one armor-piercing hit per target. Leave both armor calculations
 * to their owners. Produce one medical hit from the accepted amounts, never from the raw bullet.
 */
public final class TaczImpact implements AutoCloseable {
    private static final ThreadLocal<TaczImpact> ACTIVE = new ThreadLocal<>();
    private final TaczImpact parent;
    private final LivingEntity victim;
    private final Entity bullet;
    private final Identifier gun, ammo;
    private final Impact direct;
    private final Anatomy.ContactScope contact;
    private DamageSource accepted;
    private float damage;
    private boolean delivered;

    public TaczImpact(Entity bullet, LivingEntity victim, EntityHitResult result, Vec3 from, Vec3 to,
                      Identifier gun, Identifier ammo) {
        this.bullet=bullet;
        this.victim=victim;
        this.gun=gun;
        this.ammo=ammo;
        direct=Anatomy.clip(victim,from,to);
        // A latency-compensated box hit without a matching bone may wound, but never sever.
        contact=Anatomy.contact(bullet,direct==null?result:new PartHit(victim,direct.point(),direct));
        parent=ACTIVE.get();
        ACTIVE.set(this);
    }

    public static TaczImpact current(LivingEntity target, DamageSource source) {
        TaczImpact shot=ACTIVE.get();
        return shot!=null && shot.victim==target && shot.bullet==source.getDirectEntity()
                && !source.is(DamageTypeTags.IS_EXPLOSION) && !source.is(DamageTypeTags.IS_FIRE) ? shot : null;
    }

    public static boolean capture(LivingEntity target, DamageSource source, float amount) {
        TaczImpact shot=current(target,source);
        if (shot==null) return false;
        if (!shot.delivered && amount>0 && Float.isFinite(amount)) {
            shot.accepted=source;
            shot.damage+=amount;
            // A mob's death can create the corpse before the second channel is reached.
            if (!(target instanceof ServerPlayer) && target.getHealth()<=0) shot.deliver();
        }
        return true;
    }

    private void deliver() {
        if (delivered || accepted==null || !Float.isFinite(damage)) return;
        delivered=true;
        if (victim instanceof ServerPlayer player) {
            // applyDamage selects the injury voice once, using the combined damage and final body state.
            ServerMedicalSystem.applyDamage(player,accepted,damage);
        }
        RagWorld.hurt(victim,accepted,damage);
    }

    public boolean verified() { return direct!=null; }
    public String gun() { return gun==null?"":gun.getPath(); }
    public String ammo() { return ammo==null?"":ammo.getPath(); }

    @Override public void close() {
        try { deliver(); }
        finally {
            contact.close();
            if (parent==null) ACTIVE.remove(); else ACTIVE.set(parent);
        }
    }
}
