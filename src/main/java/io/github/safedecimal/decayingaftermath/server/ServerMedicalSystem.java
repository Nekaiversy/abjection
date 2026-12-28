package io.github.safedecimal.decayingaftermath.server;

import io.github.safedecimal.decayingaftermath.compat.TaczImpact;

import static io.github.safedecimal.decayingaftermath.medical.SurvivalMovementPolicy.limbPenalty;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import io.github.safedecimal.decayingaftermath.compat.MedicalCollapsePolicy;
import io.github.safedecimal.decayingaftermath.compat.MedicalDamageContext;
import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.LimbState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot.Mode;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot.PartSnapshot;
import io.github.safedecimal.decayingaftermath.medical.CharacterProfile;
import io.github.safedecimal.decayingaftermath.medical.FluidImpactTrauma;
import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import io.github.safedecimal.decayingaftermath.medical.DamageKind;
import io.github.safedecimal.decayingaftermath.medical.ItemMassPolicy;
import io.github.safedecimal.decayingaftermath.medical.TorsoRegion;
import io.github.safedecimal.decayingaftermath.medical.MobRecoveryGrace;
import io.github.safedecimal.decayingaftermath.medical.SurvivalMovementPolicy;
import io.github.safedecimal.decayingaftermath.network.Try3dPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.Holder;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Server authority and a guarded compatibility mirror; Minecraft HP never stores a second life. */
public final class ServerMedicalSystem {
    private static final String SAVE_KEY = "abjection_body";
    private static final ThreadLocal<Integer> BRIDGE = ThreadLocal.withInitial(() -> 0);
    private static final Map<ServerPlayer, DamageSource> LAST_SOURCE = new WeakHashMap<>();
    private static BiConsumer<ServerPlayer, BodySnapshot> syncHandler = (player, snapshot) -> {};
    private static Predicate<ServerPlayer> sleepBlocked = player -> false;
    private static Consumer<ServerPlayer> cancelActivities = player -> {};
    private static boolean registered;
    private static final Identifier LEG_SPEED = Identifier.fromNamespaceAndPath("abjection", "injured_leg_speed");
    private static final Identifier LEG_JUMP = Identifier.fromNamespaceAndPath("abjection", "injured_leg_jump");
    private static final Identifier ARM_SPEED = Identifier.fromNamespaceAndPath("abjection", "injured_arm_speed");
    private static final Identifier ARM_DAMAGE = Identifier.fromNamespaceAndPath("abjection", "injured_arm_damage");
    private static final Identifier ARM_MINING = Identifier.fromNamespaceAndPath("abjection", "injured_arm_mining");
    private static final Identifier SURVIVAL_SPEED = Identifier.fromNamespaceAndPath("abjection", "survival_speed");
    private static final Identifier MOOD_SPEED = Identifier.fromNamespaceAndPath("abjection", "mood_euphoria_speed");
    private static final Map<ServerPlayer,Float> CARRIED_MASS = new WeakHashMap<>();
    private static final Map<ServerPlayer,Integer> SLEEP_TICKS = new WeakHashMap<>();
    private static final Map<ServerPlayer,FallTracker> FALL_TRACKERS = new WeakHashMap<>();
    private static final Map<ServerPlayer,MobRecoveryGrace> MOB_RECOVERY = new WeakHashMap<>();
    private static final class FallTracker {
        boolean airborne;
        double peakY;
        double lastY;
        double lastFallDistance;
    }
    private ServerMedicalSystem() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ServerCombatMorale.register();
        ServerStaminaBreathing.register();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) tick(player);
        });
        ServerPlayerEvents.JOIN.register(player -> {
            get(player);
            mirrorHealth(player);
            syncBody(player, get(player).snapshot());
            if (ServerPlayNetworking.canSend(player, Try3dPayload.TYPE)) {
                ServerPlayNetworking.send(player, new Try3dPayload(!MedicalCommands.is2dEnabled(player.getUUID())));
            }
        });
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            BodyModel next = alive && get(oldPlayer).mode()!=Mode.DEAD
                    ? BodyModel.restoreState(get(oldPlayer).saveState()) : get(oldPlayer).respawnAfterDeath();
            next.setProfile(CharacterProfile.fromUuid(newPlayer.getUUID()));
            owner(newPlayer).decayingAftermath$setBody(next);
            ServerFoodAppetite.copy(oldPlayer, newPlayer);
            ServerStaminaBreathing.reset(newPlayer);
            LAST_SOURCE.remove(newPlayer); FALL_TRACKERS.remove(newPlayer); mirrorHealth(newPlayer);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, player, alive) -> syncBody(player, get(player).snapshot()));
        ServerPlayerEvents.LEAVE.register(player -> {
            ServerStaminaBreathing.disconnect(player);
            LAST_SOURCE.remove(player);
            MOB_RECOVERY.remove(player);
            CARRIED_MASS.remove(player);SLEEP_TICKS.remove(player);FALL_TRACKERS.remove(player);
            io.github.safedecimal.decayingaftermath.ragdola.RagWorld.release(player);
        });
    }

    public static BodyModel get(ServerPlayer player) {
        ServerBodyOwner owner = owner(player);
        BodyModel model = owner.decayingAftermath$getBody();
        model.setProfile(CharacterProfile.fromUuid(player.getUUID()));
        owner.decayingAftermath$setBodyReady(true);
        return model;
    }
    public static void setSyncHandler(BiConsumer<ServerPlayer, BodySnapshot> handler) {
        syncHandler = java.util.Objects.requireNonNull(handler);
    }
    public static void syncNow(ServerPlayer player) {
        syncBody(player, get(player).snapshot());
    }
    private static void syncBody(ServerPlayer player, BodySnapshot snapshot) {
        io.github.safedecimal.decayingaftermath.ragdola.RagWorld.medical(player,snapshot);
        io.github.safedecimal.decayingaftermath.blooda.Blooda.medical(player,snapshot);
        syncHandler.accept(player, snapshot);
        io.github.safedecimal.decayingaftermath.compat.MedicalVisualNetwork.sync(player, snapshot);
    }
    /** Walking in the plain and flying as a spirit are separate from interacting with items. */
    public static boolean canMove(ServerPlayer player) {
        if(ServerAftermathSystem.active(player)) return ServerAftermathSystem.canMove(player);
        return player.isSpectator() || canAct(player);
    }

    public static boolean canGrip(ServerPlayer player, InteractionHand hand) {
        return player.isCreative() || player.isSpectator() || get(player).canGrip(
                LimbState.arm(player.getMainArm()==HumanoidArm.LEFT,hand==InteractionHand.OFF_HAND));
    }

    public static boolean canAct(ServerPlayer player) {
        if (io.github.safedecimal.decayingaftermath.ragdola.RagWorld.live(player)!=null) return false;
        if (ServerLifeSystem.exhausted(player)) return false;
        if (ServerAftermathSystem.active(player)) return false;
        if (player.isCreative() || player.isSpectator()) return true;
        BodyModel body = get(player);
        if (body.voluntarySleeping()) return false;
        Mode mode = body.mode();
        return player.isAlive() && (mode == Mode.CONSCIOUS || mode == Mode.DYING);
    }

    /** AI sensors call this frequently. Read the live mode without allocating a full snapshot. */
    public static boolean inLastStand(ServerPlayer player) {
        return isReady(player) && owner(player).decayingAftermath$getBody().mode() == Mode.LAST_STANDING;
    }

    /** Targeting hook: collapse/intro and the two-second window after physically standing up. */
    public static boolean hiddenFromHostiles(ServerPlayer player) {
        if (player == null) return false;
        if (ServerAftermathSystem.active(player)) return true;
        if (!isReady(player)) return false;
        BodyModel model = get(player);
        BodySnapshot snapshot = model.snapshot();
        var grace = mobRecovery(player, snapshot);
        boolean collapsed = MedicalCollapsePolicy.ignorableByHostiles(
                snapshot, player.isAlive(), player.isSleeping(), player.isCreative() || player.isSpectator());
        // Once the intro has finished, mobs may attack the still-lying recovering player.
        return grace.ignoreTarget(player.level().getGameTime(), collapsed && !model.recoveringAfterLastStand(),
                player.isAlive(), player.isCreative() || player.isSpectator());
    }

    private static MobRecoveryGrace mobRecovery(ServerPlayer player, BodySnapshot snapshot) {
        var grace = MOB_RECOVERY.computeIfAbsent(player, ignored -> new MobRecoveryGrace());
        boolean collapsed = MedicalCollapsePolicy.ignorableByHostiles(
                snapshot, player.isAlive(), player.isSleeping(), player.isCreative() || player.isSpectator());
        grace.observe(player.level().getGameTime(), collapsed, player.isAlive(), player.isCreative() || player.isSpectator());
        return grace;
    }

    private static boolean protectedFromMobHit(ServerPlayer player, DamageSource source) {
        if (!(source.getEntity() instanceof Mob)) return false;
        BodySnapshot body = get(player).snapshot();
        return mobRecovery(player, body).blockMobHit(player.level().getGameTime(), body.mode() == Mode.LAST_STANDING,
                player.isAlive(), player.isCreative() || player.isSpectator());
    }

    /** Register a server-side medical activity during mod initialization. */
    public static void registerActivity(Predicate<ServerPlayer> blocksSleep, Consumer<ServerPlayer> onReset) {
        sleepBlocked = sleepBlocked.or(blocksSleep);
        cancelActivities = cancelActivities.andThen(onReset);
    }

    static boolean activityBlocksSleep(ServerPlayer player) {
        return sleepBlocked.test(player);
    }

    public static boolean startSleep(ServerPlayer player) {
        if(ServerLifeSystem.berserkActive(player))return false;
        if (!player.isAlive() || player.isCreative() || player.isSpectator()
                || ServerAftermathSystem.active(player)
                || activityBlocksSleep(player)) {
            return false;
        }
        BodyModel body = get(player);
        if (!body.startVoluntarySleep()) {
            if (body.mode() == Mode.CONSCIOUS && !body.voluntarySleeping()) {
                io.github.safedecimal.decayingaftermath.network.MedicalNetwork.thought(player, "abjection.sleep.too_awake");
            }
            return false;
        }
        io.github.safedecimal.decayingaftermath.network.MedicalNetwork.cancelProcedures(player);
        io.github.safedecimal.decayingaftermath.network.DefibNetwork.cancelFor(player);
        player.closeContainer();
        player.stopUsingItem();
        player.setSprinting(false);
        syncBody(player, body.snapshot());
        return true;
    }

    public static boolean wakeFromSleep(ServerPlayer player) {
        BodyModel body = get(player);
        int sleptTicks = body.voluntarySleepTicks();
        if (!body.wakeVoluntarily()) return false;
        if (sleptTicks >= 200) {
            player.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
        }
        syncBody(player, body.snapshot());
        return true;
    }
    /** Explicit administrator reset, independent of canAct and ordinary treatment budgets. */
    public static void healFully(ServerPlayer player) {resetFully(player,true);}
    public static void restoreAfterDeath(ServerPlayer player) {resetFully(player,false);}

    /** Explicit admin revive: immediately revives from afterlife, death, dying, arrest, or blackout on the spot. */
    public static ServerPlayer reviveNow(ServerPlayer player) {
        if (ServerAftermathSystem.active(player)) {
            ServerPlayer revived = ServerAftermathSystem.reviveNow(player);
            return revived != null ? revived : player;
        }
        if (!player.isAlive() || owner(player).decayingAftermath$isVanillaDead()) {
            player = player.level().getServer().getPlayerList().respawn(
                    player, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
            ServerAftermathSystem.rebindConnection(player);
        }
        restoreAfterDeath(player);
        return player;
    }
    private static void resetFully(ServerPlayer player,boolean announce) {
        BodyModel prior=get(player);
        io.github.safedecimal.decayingaftermath.network.MedicalNetwork.cancelProcedures(player);
        io.github.safedecimal.decayingaftermath.network.DefibNetwork.cancelFor(player);
        cancelActivities.accept(player);
        io.github.safedecimal.decayingaftermath.ragdola.RagWorld.release(player);
        player.removeAllEffects();player.clearFire();player.setTicksFrozen(0);
        player.deathTime = 0; player.hurtTime = 0;
        player.setAirSupply(player.getMaxAirSupply());player.resetFallDistance();
        player.getFoodData().setFoodLevel(20);player.getFoodData().setSaturation(5);
        player.setDeltaMovement(Vec3.ZERO);
        ServerStaminaBreathing.reset(player);
        MOB_RECOVERY.remove(player);
        LAST_SOURCE.remove(player);SLEEP_TICKS.remove(player);CARRIED_MASS.remove(player);FALL_TRACKERS.remove(player);
        if(announce) {
            owner(player).decayingAftermath$setBody(new BodyModel());
            get(player).setDiscoveredChemRecipes(prior.discoveredChemRecipes());
        } else {
            BodyModel next=prior.mode()==Mode.DEAD ? prior.respawnAfterDeath() : prior.withFreshBodyRememberingMental();
            next.setProfile(CharacterProfile.fromUuid(player.getUUID()));
            owner(player).decayingAftermath$setBody(next);
        }
        applyInjuryModifiers(player,get(player).snapshot(),false);
        mirrorHealth(player);syncBody(player,get(player).snapshot());
        if(announce) io.github.safedecimal.decayingaftermath.network.MedicalNetwork.thought(player,"abjection.heal.done");
    }
    public static void tryStandUp(ServerPlayer player) {
        if (!player.isAlive() || player.isCreative() || player.isSpectator() || player.isSleeping()
                || !player.onGround() || player.isPassenger() || player.isUnderWater()) return;
        BodyModel body = get(player);
        if (!body.tryStandUp()) return;
        mirrorHealth(player);
        syncBody(player, body.snapshot());
    }
    public static boolean defibrillate(ServerPlayer player) {
        BodyModel body=get(player);
        if(!body.defibrillate())return false;
        mirrorHealth(player);syncBody(player,body.snapshot());
        return true;
    }
    public static io.github.safedecimal.decayingaftermath.medical.DefibShockPolicy.Result defibrillate(
            ServerPlayer player,boolean automatic,float charge,float roll) {
        BodyModel body=get(player);
        var result=body.defibrillate(automatic,charge,roll);
        // Harm and failed shocks must reach the health bridge, ragdoll and vitals immediately too.
        mirrorHealth(player);syncBody(player,body.snapshot());
        return result;
    }
    public static boolean isReady(ServerPlayer player) { return owner(player).decayingAftermath$isBodyReady(); }
    public static boolean isHealthBridge() { return BRIDGE.get() > 0; }
    private static ServerBodyOwner owner(ServerPlayer player) { return (ServerBodyOwner) (Object) player; }
    private static void bridge(Runnable action) {
        BRIDGE.set(BRIDGE.get() + 1);
        try { action.run(); } finally { BRIDGE.set(BRIDGE.get() - 1); }
    }

    /** Replaces vanilla HP subtraction: resolves hit body part, mitigates via that slot's armor, applies anatomical trauma. */
    public static float applyIncomingHit(ServerPlayer player, ServerLevel level, DamageSource source, float rawAmount) {
        if(ServerAftermathSystem.active(player)) return 0;
        if (!Float.isFinite(rawAmount) || rawAmount <= 0) return 0f;
        if (protectedFromMobHit(player, source)) return 0f;
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            applyDamage(player, source, rawAmount);
            return rawAmount;
        }
        BodyHit hit = resolveHit(player, source);
        BodyPart hitPart = hit.part();
        float afterArmor = rawAmount;
        if (!source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            if (source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_FIRE)) {
                EquipmentSlot[] allSlots = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
                afterArmor = mitigateBySlots(player, source, rawAmount, 1.0f, allSlots);
                owner(player).decayingAftermath$hurtEquipment(source, rawAmount, allSlots);
            } else {
                EquipmentSlot[] slots = armorSlotsForPart(hitPart);
                float coverage = (hitPart == BodyPart.LEFT_ARM || hitPart == BodyPart.RIGHT_ARM) ? 0.65f : 1.0f;
                afterArmor = mitigateBySlots(player, source, rawAmount, coverage, slots);
                owner(player).decayingAftermath$hurtEquipment(source, rawAmount, slots);
            }
        }
        float mitigated = owner(player).decayingAftermath$afterMagic(source, afterArmor);
        if (!Float.isFinite(mitigated) || mitigated <= 0f) return 0f;

        player.causeFoodExhaustion(source.getFoodExhaustion());
        player.getCombatTracker().recordDamage(source, mitigated);
        if (mitigated < Float.MAX_VALUE) {
            player.awardStat(Stats.DAMAGE_TAKEN, Math.round(mitigated * 10.0f));
        }
        player.gameEvent(GameEvent.ENTITY_DAMAGE);
        if (TaczImpact.capture(player,source,mitigated)) return mitigated;
        applyDamageToPart(player, hit, source, mitigated);
        io.github.safedecimal.decayingaftermath.ragdola.RagWorld.hurt(player,source,mitigated);
        return mitigated;
    }

    /** Direct medical kill for /kill and the void without touching vanilla HP. */
    public static void killMedically(ServerPlayer player, DamageSource source) {
        if(ServerAftermathSystem.active(player)) return;
        BodyModel model = get(player);
        ServerAftermathSystem.rememberMood(player, model.snapshot());
        LAST_SOURCE.put(player, source);
        model.kill();
        syncBody(player, model.snapshot());
        if (!player.isRemoved() && !owner(player).decayingAftermath$isVanillaDead()) {
            player.die(source);
        }
    }

    public static void applyDamage(ServerPlayer player, DamageSource source, float amount) {
        if(ServerAftermathSystem.active(player)) return;
        if (!Float.isFinite(amount) || amount <= 0) return;
        applyDamageToPart(player, resolveHit(player, source), source, amount);
    }

    private static void applyDamageToPart(ServerPlayer player, BodyHit hit, DamageSource source, float incoming) {
        if (protectedFromMobHit(player, source)) return;
        BodyPart hitPart = hit.part();
        float amount = ServerLifeSystem.berserkActive(player) && !source.is(DamageTypes.GENERIC_KILL)
                && !source.is(DamageTypes.FELL_OUT_OF_WORLD) ? incoming * .35f : incoming;
        BodyModel model = get(player);
        BodySnapshot beforeHit = model.snapshot();
        ServerAftermathSystem.rememberMood(player, beforeHit);
        LAST_SOURCE.put(player, source);
        model.acuteTrauma(() -> {
            if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
                model.kill();
            } else if (source.is(DamageTypeTags.IS_FALL)) {
                model.fall(amount);
            } else if (source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypes.IN_WALL)) {
                model.reduceOxygen(Math.min(1, amount * .08f));
            } else if (source.is(DamageTypes.STARVE)) {
                model.starve(amount);
            } else if (source.is(DamageTypes.FREEZE)) {
                model.damage(BodyPart.TORSO, amount, DamageKind.FROSTBITE);
            } else if (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.WITHER)) {
                model.poison(Math.min(1, amount * .08f));
            } else if (source.is(DamageTypeTags.IS_EXPLOSION)) {
                model.damage(BodyPart.TORSO, amount * .3f, DamageKind.EXPLOSION);
                model.damage(BodyPart.HEAD, amount * .18f, DamageKind.EXPLOSION);
                model.damage(BodyPart.LEFT_ARM, amount * .11f, DamageKind.EXPLOSION);
                model.damage(BodyPart.RIGHT_ARM, amount * .11f, DamageKind.EXPLOSION);
                model.damage(BodyPart.LEFT_LEG, amount * .15f, DamageKind.EXPLOSION);
                model.damage(BodyPart.RIGHT_LEG, amount * .15f, DamageKind.EXPLOSION);
            } else if (source.is(DamageTypes.LAVA)) {
                model.applyLavaImmersion(amount * 2.2f, player.isEyeInFluid(FluidTags.LAVA));
            } else if (source.is(DamageTypeTags.IS_FIRE)) {
                for (BodyPart part : BodyPart.values()) {
                    model.damage(part, amount / BodyPart.values().length, DamageKind.BURN);
                }
            } else if (source.is(DamageTypeTags.IS_PROJECTILE) || TaczImpact.current(player, source) != null) {
                boolean embedded = source.getDirectEntity() instanceof AbstractArrow
                        && !(source.getDirectEntity() instanceof ThrownTrident);
                model.projectile(hitPart, amount, embedded, hit.region(), hit.site());
            } else {
                applyMobOrPhysicalHit(model, hit, source, amount);
            }
        });
        ServerCombatMorale.observeSuffering(model);
        if (model.snapshot().mode() == Mode.DEAD) tryBodyTotem(player, source);
        BodySnapshot afterHit = get(player).snapshot();
        if (!source.is(DamageTypes.GENERIC_KILL) && !source.is(DamageTypes.FELL_OUT_OF_WORLD))
            ServerPlayerVoice.damage(player, beforeHit, afterHit, source, amount);
        if (hiddenFromHostiles(player)) {
            disengageMobs(player);
        }
        syncBody(player, afterHit);
    }

    private static void applyMobOrPhysicalHit(BodyModel model, BodyHit hit, DamageSource source, float amount) {
        BodyPart hitPart = hit.part();
        Entity attacker = source.getEntity();
        String mobId = attacker == null ? "" : BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType()).getPath();
        if (mobId.equals("cave_spider") || mobId.equals("bee") || mobId.equals("pufferfish")) {
            model.damage(hitPart, amount, DamageKind.PUNCTURE, hit.region(), hit.site());
            model.poison(0.20f);
            model.contaminateWound(hitPart, 0.10f);
            return;
        }
        if (mobId.equals("zombie") || mobId.equals("husk") || mobId.equals("drowned")
                || mobId.equals("zombie_villager") || mobId.equals("zombified_piglin")
                || mobId.equals("spider") || mobId.equals("silverfish") || mobId.equals("phantom")) {
            model.damage(hitPart, amount, DamageKind.CUT,hit.region(),hit.site());
            model.contaminateWound(hitPart, 0.14f);
            return;
        }
        if (mobId.equals("iron_golem") || mobId.equals("warden") || mobId.equals("ravager")
                || mobId.equals("hoglin") || mobId.equals("zoglin") || mobId.equals("slime")
                || mobId.equals("magma_cube") || mobId.equals("goat") || mobId.equals("polar_bear")) {
            model.damage(hitPart, amount * 1.15f, DamageKind.BLUNT,hit.region(),hit.site());
            return;
        }
        boolean cutting = attacker instanceof LivingEntity living
                && (living.getMainHandItem().is(ItemTags.SWORDS) || living.getMainHandItem().is(ItemTags.AXES))
                || mobId.equals("vindicator") || mobId.equals("piglin_brute")
                || mobId.equals("wither_skeleton") || mobId.equals("wolf")
                || source.is(DamageTypes.CACTUS) || source.is(DamageTypes.SWEET_BERRY_BUSH);
        model.damage(hitPart, amount, cutting ? DamageKind.CUT : DamageKind.BLUNT,hit.region(),hit.site());
    }

    private static EquipmentSlot[] armorSlotsForPart(BodyPart part) {
        return switch (part) {
            case HEAD -> new EquipmentSlot[] { EquipmentSlot.HEAD };
            case TORSO, LEFT_ARM, RIGHT_ARM -> new EquipmentSlot[] { EquipmentSlot.CHEST };
            case LEFT_LEG, RIGHT_LEG -> new EquipmentSlot[] { EquipmentSlot.LEGS, EquipmentSlot.FEET };
        };
    }

    private static float mitigateBySlots(ServerPlayer player, DamageSource source, float amount,
            float coverage, EquipmentSlot... slots) {
        float armor = 0f, toughness = 0f;
        for (EquipmentSlot slot : slots) {
            ItemStack piece = player.getItemBySlot(slot);
            if (piece.isEmpty()) continue;
            ItemAttributeModifiers mods = piece.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            armor += (float) mods.compute(Attributes.ARMOR, 0.0, slot);
            toughness += (float) mods.compute(Attributes.ARMOR_TOUGHNESS, 0.0, slot);
        }
        return CombatRules.getDamageAfterAbsorb(player, amount, source, armor * coverage, toughness * coverage);
    }

    /** A mod's direct HP delta has no reliable hit position; route it to the torso once. */
    public static void directHealth(ServerPlayer player, float requested) {
        if(ServerAftermathSystem.active(player)) return;
        if (!Float.isFinite(requested)) return;
        ServerAftermathSystem.rememberMood(player, get(player).snapshot());
        float delta = requested - player.getHealth();
        if (delta < 0) {
            DamageSource source = MedicalDamageContext.activeDamageSource(player);
            if (source != null) applyDamage(player, source, -delta);
            else get(player).damage(BodyPart.TORSO, -delta, DamageKind.BLUNT);
        } else if (delta > 0) adaptHealing(player, delta);
    }
    public static void adaptHealing(ServerPlayer player, float amount) {
        if(ServerAftermathSystem.active(player)) return;
        if (!Float.isFinite(amount) || amount <= 0) return;
        get(player).treat(BodyPart.TORSO, TreatmentKind.HEALING_POTION, Math.clamp(amount / 8, 0, 1));
        syncBody(player, get(player).snapshot());
    }
    public static void mirrorHealth(ServerPlayer player) {
        // Vanilla HP variable is excised; keep body sync only.
    }

    private static void tick(ServerPlayer player) {
        if(ServerAftermathSystem.active(player)) return;
        BodyModel model = get(player);
        BodySnapshot beforeTick = model.snapshot();
        ServerPlayerVoice.tick(player, beforeTick);
        mobRecovery(player, beforeTick);
        if (player.isCreative() || player.isSpectator()) {
            ServerStaminaBreathing.reset(player);
            FALL_TRACKERS.remove(player);
            model.setLavaImmersion(false);
            if (player.tickCount % 5 == 0) applyInjuryModifiers(player, model.snapshot(), false);
            if (player.tickCount % 5 == 0) syncBody(player, model.snapshot());
            return;
        }
        if (player.isRemoved() || owner(player).decayingAftermath$isVanillaDead()) {
            ServerStaminaBreathing.reset(player);
            return;
        }
        if (player.isUsingItem() && !canGrip(player,player.getUsedItemHand())) player.stopUsingItem();
        trackFluidFallAndLava(player, model);
        if (model.mode() == Mode.DEAD) {
            ServerStaminaBreathing.reset(player);
            DamageSource source = LAST_SOURCE.getOrDefault(player, player.damageSources().generic());
            if (!tryBodyTotem(player, source)) {
                player.die(source);
            }
            return;
        }
        ServerAftermathSystem.rememberMood(player,model.snapshot());
        // Changes to a stack/cursor must take effect before the next movement/sprint decision.
        CARRIED_MASS.put(player,InventoryMass.carried(player));
        if(player.isSleeping())SLEEP_TICKS.merge(player,1,Integer::sum);
        else {
            Integer slept=SLEEP_TICKS.remove(player);if(slept!=null&&slept>=100)model.finishNightSleep();
        }
        boolean wasVoluntarySleeping = model.voluntarySleeping();
        Mode previousMode = model.mode();
        model.irradiate(ServerRadiationSources.dosePerTick(player));
        model.tick(ServerSurvivalEnvironment.sample(player,CARRIED_MASS.getOrDefault(player,0f)));
        if(ServerLifeSystem.berserkActive(player))model.sustainBerserk();
        else model.survival().mental().setBerserkMood(false);
        ServerCombatMorale.observeSuffering(model);
        BodySnapshot snapshot = model.snapshot();
        if (snapshot.mode() != Mode.DEAD)
            ServerBackpackSystem.tick(player, CARRIED_MASS.get(player), snapshot.survival().carryingCapacityKg());
        float bodyTemp = snapshot.survival().temperature();
        if (bodyTemp <= 35.5f && !player.isInPowderSnow) {
            int targetFrozen = Math.round(Math.clamp((35.5f - bodyTemp) / 5.5f, 0f, 1f) * player.getTicksRequiredToFreeze());
            if (player.getTicksFrozen() < targetFrozen) player.setTicksFrozen(targetFrozen);
        }
        if (wasVoluntarySleeping && !snapshot.voluntarySleeping() && snapshot.mode() == Mode.CONSCIOUS) {
            player.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
        }
        if (!SurvivalMovementPolicy.canSprint(snapshot)) player.setSprinting(false);
        if (player.tickCount % 5 == 0) applyInjuryModifiers(player, snapshot, true);
        if (snapshot.voluntarySleeping() || SurvivalMovementPolicy.isOverloaded(snapshot)
                || io.github.safedecimal.decayingaftermath.compat.MedicalCollapsePolicy.cannotWalk(snapshot)) {
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(0, Math.min(0, motion.y), 0);
            player.setSprinting(false);
            if (snapshot.mode() == Mode.UNCONSCIOUS || snapshot.voluntarySleeping()) player.stopUsingItem();
        }
        ServerStaminaBreathing.tick(player, snapshot);
        mobRecovery(player, snapshot);
        if ((player.tickCount % 5 == 0 || previousMode != snapshot.mode())
                && hiddenFromHostiles(player)) {
            disengageMobs(player);
        }
        if (snapshot.mode() == Mode.DEAD) {
            DamageSource source = LAST_SOURCE.getOrDefault(player, player.damageSources().generic());
            if (!tryBodyTotem(player, source)) {
                mirrorHealth(player); player.die(source);
            }
        }
        mirrorHealth(player);
        if (player.tickCount % 5 == 0 || previousMode != snapshot.mode() || snapshot.mode() == Mode.DEAD)
            syncBody(player, get(player).snapshot());
        for (String thought : model.drainPendingThoughts()) {
            io.github.safedecimal.decayingaftermath.network.MedicalNetwork.thought(player, thought);
        }
    }

    private static void trackFluidFallAndLava(ServerPlayer player, BodyModel model) {
        FallTracker tracker = FALL_TRACKERS.computeIfAbsent(player, p -> {
            FallTracker t = new FallTracker();
            t.peakY = p.getY();
            t.lastY = p.getY();
            return t;
        });
        double y = player.getY();
        boolean suppressed = player.hasEffect(MobEffects.SLOW_FALLING)
                || player.isPassenger()
                || player.onClimbable()
                || player.getAbilities().flying
                || player.isFallFlying();
        if (suppressed) {
            tracker.airborne = false;
            tracker.peakY = y;
            tracker.lastY = y;
            tracker.lastFallDistance = 0;
        } else if (player.isInWater()) {
            if (tracker.airborne) {
                double drop = Math.max(tracker.lastFallDistance, tracker.peakY - y);
                double vy = Math.max(0, tracker.lastY - y);
                int depth = waterDepthBelow(player);
                FluidImpactTrauma.WaterImpact impact = FluidImpactTrauma.assessWaterImpact(drop, vy, depth);
                if (impact.hasTrauma()) {
                    LAST_SOURCE.put(player, player.damageSources().fall());
                    BodySnapshot beforeImpact = model.snapshot();
                    model.applyWaterImpact(impact);
                    ServerPlayerVoice.damage(player, beforeImpact, model.snapshot(), player.damageSources().fall(), 1f);
                }
            }
            tracker.airborne = false;
            tracker.peakY = y;
            tracker.lastY = y;
            tracker.lastFallDistance = 0;
        } else if (player.isInLava()) {
            if (tracker.airborne && !player.fireImmune()) {
                double drop = Math.max(tracker.lastFallDistance, tracker.peakY - y);
                double vy = Math.max(0, tracker.lastY - y);
                float lavaFall = FluidImpactTrauma.lavaFallEquivalent(drop);
                if (lavaFall > 0f && vy > 0.30) {
                    LAST_SOURCE.put(player, player.damageSources().lava());
                    BodySnapshot beforeImpact = model.snapshot();
                    model.fall(lavaFall);
                    ServerPlayerVoice.damage(player, beforeImpact, model.snapshot(), player.damageSources().fall(), lavaFall);
                }
            }
            tracker.airborne = false;
            tracker.peakY = y;
            tracker.lastY = y;
            tracker.lastFallDistance = 0;
        } else if (player.onGround()) {
            tracker.airborne = false;
            tracker.peakY = y;
            tracker.lastY = y;
            tracker.lastFallDistance = 0;
        } else {
            if (!tracker.airborne) {
                tracker.airborne = true;
                tracker.peakY = Math.max(y, tracker.lastY);
            } else if (y > tracker.peakY) {
                tracker.peakY = y;
            }
            tracker.lastY = y;
            tracker.lastFallDistance = player.fallDistance;
        }

        boolean inLava = player.isInLava() && !player.fireImmune();
        model.setLavaImmersion(inLava);
        if (inLava && model.mode() != Mode.DEAD) {
            LAST_SOURCE.put(player, player.damageSources().lava());
            DamageSource lavaSrc = player.damageSources().lava();
            float mitigatedPerTick = owner(player).decayingAftermath$afterMagic(lavaSrc, 0.34f);
            if (mitigatedPerTick > 0f) {
                BodySnapshot beforeBurn = model.snapshot();
                model.applyLavaImmersion(mitigatedPerTick, player.isEyeInFluid(FluidTags.LAVA));
                ServerPlayerVoice.damage(player, beforeBurn, model.snapshot(), lavaSrc, mitigatedPerTick);
            }
        }
    }

    private static void disengageMobs(ServerPlayer player) {
        boolean lastStand = inLastStand(player);
        AABB box = player.getBoundingBox().inflate(lastStand ? 64.0 : 32.0);
        for (Mob mob : player.level().getEntitiesOfClass(Mob.class, box)) {
            if (!mob.isAlive()) continue;
            boolean targeting = mob.getTargetUnchecked() == player || mob.getTarget() == player;
            if (!lastStand && !(mob instanceof Enemy) && !targeting) continue;
            if (targeting) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
            var brain = mob.getBrain();
            if (lastStand) {
                if (brain.isMemoryValue(MemoryModuleType.NEAREST_VISIBLE_PLAYER, player))
                    brain.eraseMemory(MemoryModuleType.NEAREST_VISIBLE_PLAYER);
                if (brain.isMemoryValue(MemoryModuleType.NEAREST_VISIBLE_ATTACKABLE_PLAYER, player))
                    brain.eraseMemory(MemoryModuleType.NEAREST_VISIBLE_ATTACKABLE_PLAYER);
                if (brain.isMemoryValue(MemoryModuleType.NEAREST_ATTACKABLE, player))
                    brain.eraseMemory(MemoryModuleType.NEAREST_ATTACKABLE);
                if (brain.isMemoryValue(MemoryModuleType.HURT_BY_ENTITY, player))
                    brain.eraseMemory(MemoryModuleType.HURT_BY_ENTITY);
                if (brain.hasMemoryValue(MemoryModuleType.LOOK_TARGET)
                        && brain.getMemory(MemoryModuleType.LOOK_TARGET).orElseThrow() instanceof EntityTracker look
                        && look.getEntity() == player) brain.eraseMemory(MemoryModuleType.LOOK_TARGET);
                if (brain.hasMemoryValue(MemoryModuleType.WALK_TARGET)
                        && brain.getMemory(MemoryModuleType.WALK_TARGET).orElseThrow().getTarget() instanceof EntityTracker walk
                        && walk.getEntity() == player) {
                    brain.eraseMemory(MemoryModuleType.WALK_TARGET);
                    mob.getNavigation().stop();
                }
            }
            if (brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)) {
                brain.getMemory(MemoryModuleType.ATTACK_TARGET).ifPresent(target -> {
                    if (target == player) {
                        brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
                        mob.getNavigation().stop();
                    }
                });
            }
            if (brain.hasMemoryValue(MemoryModuleType.ANGRY_AT)) {
                brain.getMemory(MemoryModuleType.ANGRY_AT).ifPresent(id -> {
                    if (id.equals(player.getUUID())) brain.eraseMemory(MemoryModuleType.ANGRY_AT);
                });
            }
            if (mob instanceof NeutralMob neutral) {
                var anger = neutral.getPersistentAngerTarget();
                if (anger != null && anger.matches(player)) neutral.stopBeingAngry();
            }
        }
    }

    private static int waterDepthBelow(ServerPlayer player) {
        var level = player.level();
        BlockPos base = player.blockPosition();
        int depth = 0;
        for (int dy = 0; dy < 4; dy++) {
            BlockPos check = base.below(dy);
            if (level.getFluidState(check).is(FluidTags.WATER)) depth++;
            else if (dy > 0) break;
        }
        return depth;
    }

    private static void applyInjuryModifiers(ServerPlayer player, BodySnapshot snapshot, boolean active) {
        boolean immobilized = active && (snapshot.voluntarySleeping() || SurvivalMovementPolicy.isOverloaded(snapshot)
                || io.github.safedecimal.decayingaftermath.compat.MedicalCollapsePolicy.cannotWalk(snapshot));
        double legs = immobilized ? 1.0 : active ? (limbPenalty(snapshot.part(BodyPart.LEFT_LEG))
                + limbPenalty(snapshot.part(BodyPart.RIGHT_LEG))) * .5 : 0;
        double arms = active ? (limbPenalty(snapshot.part(BodyPart.LEFT_ARM))
                + limbPenalty(snapshot.part(BodyPart.RIGHT_ARM))) * .5 : 0;
        if(active)arms=Math.max(arms,SurvivalMovementPolicy.armMusclePenalty(snapshot));
        if (active && !canGrip(player, InteractionHand.MAIN_HAND)) {
            arms = Math.max(arms, 0.85);
        }
        transientPenalty(player, Attributes.MOVEMENT_SPEED, LEG_SPEED, immobilized ? 1.0 : Math.min(.85, legs));
        transientPenalty(player, Attributes.JUMP_STRENGTH, LEG_JUMP,
                active ? SurvivalMovementPolicy.jumpPenalty(snapshot, immobilized) : 0);
        transientPenalty(player, Attributes.ATTACK_SPEED, ARM_SPEED, Math.min(.85, arms));
        transientPenalty(player, Attributes.ATTACK_DAMAGE, ARM_DAMAGE, Math.min(.85, arms * .85));
        transientPenalty(player,Attributes.BLOCK_BREAK_SPEED,ARM_MINING,Math.min(.9,arms));
        var s=snapshot.survival();
        float depressionPenalty=s.depression()==io.github.safedecimal.decayingaftermath.medical.DepressionType.MELANCHOLIC?.12f
                :s.depression()==io.github.safedecimal.decayingaftermath.medical.DepressionType.PSYCHOTIC?.08f
                :s.depression()==io.github.safedecimal.decayingaftermath.medical.DepressionType.SITUATIONAL?.05f:0;
        float ptsdPenalty=s.ptsdFlashback()?.08f:s.ptsd()?.04f:0;
        double survival=active?(SurvivalMovementPolicy.isOverloaded(snapshot)?1:
                Math.min(.95,ItemMassPolicy.movementPenalty(s.encumbrance())+SurvivalMovementPolicy.muscleMovementPenalty(snapshot)
                        +s.thermalStress()*.18+s.fatigue()*.10+depressionPenalty+ptsdPenalty)):0;
        transientPenalty(player,Attributes.MOVEMENT_SPEED,SURVIVAL_SPEED,survival);
        boolean euphoric = active && !immobilized && io.github.safedecimal.decayingaftermath.medical.MedicalPhysiology.isEuphoric(snapshot);
        AttributeInstance speedInst = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedInst != null) {
            if (!euphoric) speedInst.removeModifier(MOOD_SPEED);
            else if (speedInst.getModifier(MOOD_SPEED) == null) {
                speedInst.addOrUpdateTransientModifier(new AttributeModifier(MOOD_SPEED, 0.10,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
    }
    private static void transientPenalty(ServerPlayer player, Holder<Attribute> attribute, Identifier id, double penalty) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        if (penalty <= .0001) { instance.removeModifier(id); return; }
        AttributeModifier existing = instance.getModifier(id);
        if (existing != null && Math.abs(existing.amount() + penalty) <= .00001) return;
        instance.addOrUpdateTransientModifier(new AttributeModifier(id, -penalty,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static boolean tryBodyTotem(ServerPlayer player, DamageSource source) {
        final boolean[] saved = {false};
        bridge(() -> saved[0] = owner(player).decayingAftermath$tryTotem(source));
        if (!saved[0]) return false;
        owner(player).decayingAftermath$setBody(get(player).reviveWithTotem());
        return true;
    }

    private record BodyHit(BodyPart part, TorsoRegion region, int site) {
        BodyHit(BodyPart part) { this(part,TorsoRegion.UNKNOWN,LimbState.UNKNOWN); }
    }

    private static BodyHit resolveHit(ServerPlayer player, DamageSource source) {
        if (source.is(DamageTypeTags.DAMAGES_HELMET)) return new BodyHit(BodyPart.HEAD);
        if (source.getEntity()==null && !source.is(DamageTypeTags.IS_PROJECTILE) && TaczImpact.current(player,source)==null)
            return new BodyHit(BodyPart.TORSO);
        var hit = io.github.safedecimal.decayingaftermath.anatomy.Anatomy.impact(player,source);
        var bone = hit.segment();
        Vec3 local = bone.toLocal(hit.point());
        if (bone.part()==BodyPart.TORSO) {
            var region = bone.name().equals("upper_torso")
                    ? (local.x >= 0 ? TorsoRegion.LEFT_CHEST : TorsoRegion.RIGHT_CHEST)
                    : (local.x >= 0 ? TorsoRegion.LEFT_ABDOMEN : TorsoRegion.RIGHT_ABDOMEN);
            return new BodyHit(BodyPart.TORSO,region,LimbState.UNKNOWN);
        }
        // The hinge spans one skin pixel on either side, even when the limb is bent or horizontal.
        int site = switch (bone.name()) {
            case "left_thigh","right_thigh","left_upper_arm","right_upper_arm" ->
                    local.y <= -bone.half().y * 2 / 3 ? LimbState.JOINT : LimbState.UPPER;
            case "left_shin","right_shin","left_lower_arm","right_lower_arm" ->
                    local.y >= bone.half().y * .5 ? LimbState.JOINT : LimbState.LOWER;
            case "left_hand","right_hand","left_foot","right_foot" -> LimbState.END;
            default -> LimbState.UNKNOWN;
        };
        return new BodyHit(bone.part(),TorsoRegion.UNKNOWN,site);
    }

    public static void save(ServerPlayer player, ValueOutput output) {
        ServerAftermathSystem.save(player,output);
        BodyModel.SavedState saved = ServerAftermathSystem.persistentBody(player).saveState(); BodySnapshot body = saved.snapshot();
        ValueOutput node = output.child(SAVE_KEY);
        node.putInt("version", SurvivalPersistence.SAVE_VERSION); node.putFloat("blood", body.blood()); node.putFloat("oxygen", body.oxygen());
        node.putFloat("energy", body.energy()); node.putFloat("consciousness", body.consciousness());
        node.putFloat("brain_health",body.brainHealth());
        node.putFloat("drug", body.drug()); node.putFloat("bpm", body.bpm()); node.putInt("mode", body.mode().ordinal());
        node.putFloat("progress", body.consciousnessProgress()); node.putInt("cardiac_ticks", body.cardiacTicks());
        node.putIntArray("care", saved.careTicks()); node.putIntArray("regeneration", saved.regenerationTicks());
        node.putIntArray("tourniquet_time", saved.tourniquetTicks());
        node.putBoolean("last_standing_spent", saved.lastStandingSpent()); node.putInt("stable_ticks", saved.stableTicks());
        node.putInt("last_standing_intro", saved.lastStandingTicks());
        node.putInt("last_standing_boost", saved.lastStandingBoostTicks()); node.putInt("dying_ticks", saved.dyingTicks());
        node.putIntArray("disinfection_time", saved.disinfectionTicks());
        node.putIntArray("anesthetic_time", saved.anestheticTicks()); node.putIntArray("infection_age", saved.infectionAgeTicks());
        SurvivalPersistence.save(node,saved);
        ServerFoodAppetite.save(player, node);
    }
    public static void load(ServerPlayer player, ValueInput input) {
        var optional = input.child(SAVE_KEY);
        if (optional.isEmpty()) optional = input.child("decaying_aftermath_body");
        BodyModel model = new BodyModel();
        if (optional.isPresent()) {
            ValueInput node = optional.get(); PartSnapshot[] parts = new PartSnapshot[BodyPart.values().length];
            float[] skinCare = new float[parts.length], bleedCare = new float[parts.length], rawPain = new float[parts.length];
            for (BodyPart part : BodyPart.values()) {
                ValueInput p = node.childOrEmpty("part" + part.ordinal());
                parts[part.ordinal()] = new PartSnapshot(number(p, "integrity", 1, 1), number(p, "bleeding", 0, 1),
                        number(p, "pain", 0, 1), p.getBooleanOr("fractured", false), p.getBooleanOr("bandaged", false),
                        p.getBooleanOr("splinted", false), p.getBooleanOr("tourniquet", false),
                        number(p, "infection", 0, 1), false, false);
                skinCare[part.ordinal()] = number(p, "skin_care", 0, 10);
                bleedCare[part.ordinal()] = number(p, "bleed_care", 0, 10);
                rawPain[part.ordinal()] = number(p, "raw_pain", parts[part.ordinal()].pain(), 1);
            }
            Mode mode = Mode.values()[Math.clamp(node.getIntOr("mode", 0), 0, Mode.values().length - 1)];
            BodySnapshot body = new BodySnapshot(1, number(node, "blood", 1, 1), number(node, "oxygen", 1, 1), 0,
                    number(node, "drug", 0, 3), number(node, "bpm", 72, 220), mode, number(node, "progress", 1, 1),
                    number(node, "energy", 1, 1), number(node, "consciousness", 1, 1), parts)
                    .withCardiacTicks(node.getIntOr("cardiac_ticks", 0)).withBrainHealth(number(node,"brain_health",1,1));
            BodyModel.SavedState legacy = new BodyModel.SavedState(body, timers(node, "care"), timers(node, "regeneration"),
                    timers(node, "tourniquet_time"), node.getBooleanOr("last_standing_spent", mode != Mode.CONSCIOUS),
                    Math.clamp(node.getIntOr("stable_ticks", 0), 0, 1200),
                    Math.clamp(node.getIntOr("last_standing_intro", mode == Mode.LAST_STANDING
                            ? Math.round(body.consciousnessProgress() * BodyModel.LAST_STANDING_TICKS) : 0), 0, BodyModel.LAST_STANDING_TICKS),
                    Math.clamp(node.getIntOr("last_standing_boost", node.getBooleanOr("last_standing_spent", mode != Mode.CONSCIOUS)
                            ? BodyModel.LAST_STANDING_BOOST_TICKS : 0), 0, BodyModel.LAST_STANDING_BOOST_TICKS),
                    Math.clamp(node.getIntOr("dying_ticks", mode == Mode.DYING
                            ? Math.round(body.consciousnessProgress() * BodyModel.DYING_TICKS) : -1), -1, BodyModel.DYING_TICKS),
                    timers(node, "disinfection_time"), timers(node, "anesthetic_time"), timers(node, "infection_age"), skinCare, bleedCare, rawPain);
            model=BodyModel.restoreState(SurvivalPersistence.load(node,legacy));
            ServerFoodAppetite.load(player, node);
        }
        owner(player).decayingAftermath$setBody(model); mirrorHealth(player);
        ServerAftermathSystem.load(player,input);
        ServerAftermathSystem.rememberMood(player,model.snapshot());
    }
    private static float number(ValueInput node, String key, float fallback, float maximum) {
        float value = node.getFloatOr(key, fallback);
        return Float.isFinite(value) ? Math.clamp(value, 0, maximum) : fallback;
    }
    private static int[] timers(ValueInput node, String key) {
        int[] values = node.getIntArray(key).orElse(new int[BodyPart.values().length]);
        if (values.length != BodyPart.values().length) return new int[BodyPart.values().length];
        for (int i = 0; i < values.length; i++) values[i] = Math.clamp(values[i], 0, 1_000_000);
        return values;
    }
}
