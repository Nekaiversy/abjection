package io.github.safedecimal.decayingaftermath.medical;

import java.util.UUID;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public final class SeveredLimb extends Entity {
    private static final int VISIBLE_TICKS = 20 * 120;
    private static final int SINK_TICKS = 30;
    private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath("abjection", "severed_limb"));
    private static final String NO_OWNER = new UUID(0, 0).toString();
    private static final EntityDataAccessor<String> OWNER = SynchedEntityData.defineId(SeveredLimb.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> LIMB = SynchedEntityData.defineId(SeveredLimb.class, EntityDataSerializers.INT);
    public static final EntityType<SeveredLimb> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
            EntityType.Builder.<SeveredLimb>of(SeveredLimb::new, MobCategory.MISC)
                    .sized(.54f, .26f).clientTrackingRange(8).updateInterval(1).build(KEY));
    private long sinkAt = -1;

    public SeveredLimb(EntityType<? extends SeveredLimb> type, Level level) { super(type, level); }

    public static void register() { }

    public static void spawn(ServerPlayer player, BodyPart part) {
        if (!part.isLimb()) return;
        var limb = new SeveredLimb(TYPE, player.level());
        float side = part == BodyPart.LEFT_ARM || part == BodyPart.LEFT_LEG ? 1 : -1;
        Vec3 outward = new Vec3(side, 0, 0).yRot((float)Math.toRadians(-player.getYRot()));
        limb.setPos(player.position().add(outward.scale(part.isLeg() ? .25 : .42)).add(0, part.isLeg() ? .55 : 1.22, 0));
        limb.setYRot(player.getYRot() + side * 60);
        limb.setDeltaMovement(outward.scale(.11).add(0, .12, 0));
        limb.entityData.set(OWNER, player.getUUID().toString());
        limb.entityData.set(LIMB, part.ordinal());
        limb.sinkAt = player.level().getGameTime() + VISIBLE_TICKS;
        player.level().addFreshEntity(limb);
    }

    public UUID owner() { return UUID.fromString(entityData.get(OWNER)); }
    public BodyPart part() { return BodyPart.values()[entityData.get(LIMB)]; }

    @Override protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 2);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(OWNER, NO_OWNER).define(LIMB, BodyPart.RIGHT_ARM.ordinal());
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide()) { getInterpolation().interpolate(); return; }
        long now = level().getGameTime();
        if (sinkAt < 0) sinkAt = now + VISIBLE_TICKS;
        if (now >= sinkAt + SINK_TICKS) { discard(); return; }
        if (now >= sinkAt) {
            setDeltaMovement(Vec3.ZERO);
            setPos(getX(), getY() - .024, getZ());
            return;
        }
        Vec3 velocity = getDeltaMovement().add(0, -.045, 0);
        move(MoverType.SELF, velocity);
        double drag = onGround() ? .58 : .96;
        setDeltaMovement(velocity.x * drag, onGround() ? 0 : velocity.y * .98, velocity.z * drag);
    }

    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        output.putLong("sink_at", sinkAt);
        output.putString("owner", entityData.get(OWNER));
        output.putInt("limb", entityData.get(LIMB));
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        sinkAt = input.getLongOr("sink_at", -1);
        try { entityData.set(OWNER, UUID.fromString(input.getStringOr("owner", NO_OWNER)).toString()); }
        catch (IllegalArgumentException ignored) { entityData.set(OWNER, NO_OWNER); }
        int part = input.getIntOr("limb", BodyPart.RIGHT_ARM.ordinal());
        if (part >= 0 && part < BodyPart.values().length && BodyPart.values()[part].isLimb()) entityData.set(LIMB, part);
    }
}
