package io.github.safedecimal.decayingaftermath.compat;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import io.github.safedecimal.decayingaftermath.client.CoopRagdollAim;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;

/** Native physics thread receives queued removal; game thread handles identity and visibility. */
public final class ClientMedicalRagdolls {
    private record Owned(UUID uuid, int serial) {}
    private record Api(Method get, Method hide, Method remove, Method persistent, Method serial,
            Method uuid, Method level, Method transform, Method hitPart, Class<?> part,
            Method attachCamera, Method detachCameraById, Object headPart, Object defaultCamOpts) {}
    public record AimHit(BodyPart part, double distance) {}
    private static final Map<Integer, Owned> OWNED = new HashMap<>();
    private static int attachedCameraId = -1;
    private static Object level;
    private static Api api;
    private static boolean broken;
    private ClientMedicalRagdolls() {}
    private static Api api() throws ReflectiveOperationException {
        if (api == null) {
            Class<?> manager = Class.forName("com.raiiiden.ragdollified.client.ClientRagdollManager");
            Class<?> body = Class.forName("com.raiiiden.ragdollified.client.ClientRagdoll");
            Class<?> part = Class.forName("com.raiiiden.ragdollified.RagdollPart");
            Class<?> ragApi = Class.forName("com.raiiiden.ragdollified.api.RagdollifiedApi");
            Class<?> camOpts = Class.forName("com.raiiiden.ragdollified.api.CameraOptions");
            Object headPart = part.getField("HEAD").get(null);
            Object defaultCamOpts = camOpts.getField("DEFAULT").get(null);
            Class<?> vector3f = Class.forName("javax.vecmath.Vector3f");
            api = new Api(manager.getMethod("get", int.class), manager.getMethod("setEntityHidden", int.class, boolean.class),
                    manager.getMethod("requestRemoveRagdoll", int.class), manager.getMethod("setPersistent", int.class, boolean.class),
                    body.getMethod("getBodySerial"), body.getMethod("getPlayerUUID"), body.getMethod("getLevel"),
                    body.getMethod("getSmoothedTransform", part), body.getMethod("findHitPart", vector3f, vector3f), part,
                    ragApi.getMethod("attachCamera", int.class, part, camOpts),
                    ragApi.getMethod("detachCamera", int.class),
                    headPart, defaultCamOpts);
        }
        return api;
    }
    public static boolean isCameraAttached() { return attachedCameraId >= 0; }
    public static void tick() {
        if (broken || !OptionalMedicalCompatibility.ragdollifiedSupported()) return;
        var client = Minecraft.getInstance();
        if (level != client.level) { reset(); level = client.level; }
        if (client.level == null || client.isPaused()) return;
        try {
            Api port = api();
            for (Player player : client.level.players()) {
                int id = player.getId(); var visual = ClientMedicalVisuals.forLiving(player);
                boolean collapse = visual != null && visual.collapsed() && visual.ragdollSerial() > 0 && !player.isSleeping();
                Object body = port.get().invoke(null, id); Owned owned = OWNED.get(id);
                boolean matches = body != null && player.getUUID().equals(port.uuid().invoke(body)) && port.level().invoke(body) == client.level;
                if (collapse && matches && visual.ragdollSerial() == (int)port.serial().invoke(body)) {
                    port.persistent().invoke(null, id, true); port.hide().invoke(null, id, true);
                    OWNED.put(id, new Owned(player.getUUID(), (int)port.serial().invoke(body)));
                    if (player == client.player && attachedCameraId != id) {
                        if ((boolean) port.attachCamera().invoke(null, id, port.headPart(), port.defaultCamOpts())) {
                            attachedCameraId = id;
                        }
                    }
                } else if (owned != null) {
                    port.hide().invoke(null, id, false);
                    if (attachedCameraId == id) {
                        port.detachCameraById().invoke(null, id);
                        attachedCameraId = -1;
                    }
                    // Keep real death bodies, changed serials and reused entity identities untouched.
                    if (player.isAlive() && matches && owned.uuid().equals(player.getUUID())
                            && owned.serial() == (int)port.serial().invoke(body)) port.remove().invoke(null, id);
                    OWNED.remove(id);
                }
            }
            var iterator = OWNED.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next(); var entity = client.level.getEntity(entry.getKey());
                if (entity == null || !entry.getValue().uuid().equals(entity.getUUID())) {
                    port.hide().invoke(null, entry.getKey(), false);
                    if (attachedCameraId == entry.getKey()) {
                        port.detachCameraById().invoke(null, entry.getKey());
                        attachedCameraId = -1;
                    }
                    iterator.remove();
                }
            }
        } catch (ReflectiveOperationException | LinkageError error) { fail(error); }
    }
    public static void reset() {
        if (api != null && !broken) {
            try {
                for (int id : OWNED.keySet()) api.hide().invoke(null, id, false);
                if (attachedCameraId >= 0) api.detachCameraById().invoke(null, attachedCameraId);
            }
            catch (ReflectiveOperationException | LinkageError error) { fail(error); }
        }
        attachedCameraId = -1;
        OWNED.clear(); level = null;
    }
    public static Vec3 origin(LivingEntity entity, BodyPart part) {
        if (broken || !OptionalMedicalCompatibility.ragdollifiedSupported()) return null;
        try {
            Api port = api(); Object body = port.get().invoke(null, entity.getId());
            if (body == null || !entity.getUUID().equals(port.uuid().invoke(body)) || port.level().invoke(body) != entity.level()) return null;
            Object nativePart = port.part().getField(part.name()).get(null);
            Object transform = port.transform().invoke(body, nativePart);
            if (transform == null) return null;
            Object position = transform.getClass().getField("position").get(transform);
            Class<?> vector = position.getClass();
            double x = vector.getField("x").getFloat(position), y = vector.getField("y").getFloat(position), z = vector.getField("z").getFloat(position);
            return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z) ? new Vec3(x, y, z) : null;
        } catch (ReflectiveOperationException | LinkageError error) { fail(error); return null; }
    }

    /** Finds the native physical body part intersected by the player's view ray. */
    public static AimHit aimedPart(Player player, Vec3 start, Vec3 end, double reach) {
        if (broken || player == null || start == null || end == null
                || !OptionalMedicalCompatibility.ragdollifiedSupported() || player.isSleeping()) return null;
        var visual = ClientMedicalVisuals.forLiving(player);
        if (visual == null || !visual.collapsed() || visual.ragdollSerial() <= 0) return null;
        try {
            Api port = api();
            Object body = port.get().invoke(null, player.getId());
            if (body == null || !player.getUUID().equals(port.uuid().invoke(body))
                    || port.level().invoke(body) != player.level()
                    || visual.ragdollSerial() != (int) port.serial().invoke(body)) return null;
            Class<?> vector = Class.forName("javax.vecmath.Vector3f");
            var constructor = vector.getConstructor(float.class, float.class, float.class);
            Object from = constructor.newInstance((float) start.x, (float) start.y, (float) start.z);
            Object to = constructor.newInstance((float) end.x, (float) end.y, (float) end.z);
            Object nativePart = port.hitPart().invoke(body, from, to);
            if (!(nativePart instanceof Enum<?> part)) return null;
            BodyPart selected = BodyPart.valueOf(part.name());
            Vec3 center = origin(player, selected);
            if (center == null) return null;
            double distance = CoopRagdollAim.hitDistance(start, end, center, .5, reach);
            return Double.isFinite(distance) ? new AimHit(selected, distance) : null;
        } catch (ReflectiveOperationException | LinkageError error) {
            fail(error);
            return null;
        }
    }
    public static void detachDeathCamera() {
        if (broken || !OptionalMedicalCompatibility.ragdollifiedSupported()) return;
        try {Class.forName("com.raiiiden.ragdollified.api.RagdollifiedApi").getMethod("detachCamera").invoke(null);}
        catch(ReflectiveOperationException | LinkageError error) {fail(error);}
    }
    public static boolean pinDeath(int id, UUID uuid) {
        if (broken || uuid==null || !OptionalMedicalCompatibility.ragdollifiedSupported()) return false;
        try {
            Api port=api(); Object body=port.get().invoke(null,id);
            if (body==null || !uuid.equals(port.uuid().invoke(body)) || port.level().invoke(body)!=Minecraft.getInstance().level) return false;
            port.persistent().invoke(null,id,true); return true;
        } catch (ReflectiveOperationException | LinkageError error) {fail(error); return false;}
    }
    public static Vec3 deathOrigin(int id, UUID uuid, BodyPart part) {
        if (!pinDeath(id,uuid)) return null;
        try {
            Api port=api();Object body=port.get().invoke(null,id);
            Object transform=port.transform().invoke(body,port.part().getField(part.name()).get(null));
            if (transform==null) return null;
            Object position=transform.getClass().getField("position").get(transform);Class<?> vector=position.getClass();
            double x=vector.getField("x").getFloat(position),y=vector.getField("y").getFloat(position),z=vector.getField("z").getFloat(position);
            return Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(z)?new Vec3(x,y,z):null;
        } catch (ReflectiveOperationException | LinkageError error) {fail(error); return null;}
    }
    /** Computes the top of the Ragdollified torso (severed neck stump) in world space. */
    public static Vec3 neckOrigin(int id, UUID uuid) {
        if (broken || uuid==null || !OptionalMedicalCompatibility.ragdollifiedSupported()) return null;
        try {
            Api port=api(); Object body=port.get().invoke(null,id);
            if (body==null || !uuid.equals(port.uuid().invoke(body)) || port.level().invoke(body)!=Minecraft.getInstance().level) return null;
            Object transform=port.transform().invoke(body,port.part().getField("TORSO").get(null));
            if (transform==null) return null;
            Object pos=transform.getClass().getField("position").get(transform);
            Object rot=transform.getClass().getField("rotation").get(transform);
            Class<?> vec=pos.getClass(); Class<?> quat=rot.getClass();
            double px=vec.getField("x").getFloat(pos), py=vec.getField("y").getFloat(pos), pz=vec.getField("z").getFloat(pos);
            double qx=quat.getField("x").getFloat(rot), qy=quat.getField("y").getFloat(rot),
                   qz=quat.getField("z").getFloat(rot), qw=quat.getField("w").getFloat(rot);
            double upY = 0.40;
            double ux = 2.0 * (qx * qy - qw * qz) * upY;
            double uy = (1.0 - 2.0 * (qx * qx + qz * qz)) * upY;
            double uz = 2.0 * (qy * qz + qw * qx) * upY;
            double nx = px + ux, ny = py + uy, nz = pz + uz;
            return Double.isFinite(nx) && Double.isFinite(ny) && Double.isFinite(nz) ? new Vec3(nx, ny, nz) : null;
        } catch (ReflectiveOperationException | LinkageError error) { fail(error); return null; }
    }
    /** Normalized torso-up direction out of the severed neck stump. */
    public static Vec3 neckDirection(int id, UUID uuid) {
        if (broken || uuid==null || !OptionalMedicalCompatibility.ragdollifiedSupported()) return new Vec3(0, 1, 0);
        try {
            Api port=api(); Object body=port.get().invoke(null,id);
            if (body==null || !uuid.equals(port.uuid().invoke(body)) || port.level().invoke(body)!=Minecraft.getInstance().level) return new Vec3(0, 1, 0);
            Object transform=port.transform().invoke(body,port.part().getField("TORSO").get(null));
            if (transform==null) return new Vec3(0, 1, 0);
            Object rot=transform.getClass().getField("rotation").get(transform);
            Class<?> quat=rot.getClass();
            double qx=quat.getField("x").getFloat(rot), qy=quat.getField("y").getFloat(rot),
                   qz=quat.getField("z").getFloat(rot), qw=quat.getField("w").getFloat(rot);
            double ux = 2.0 * (qx * qy - qw * qz);
            double uy = 1.0 - 2.0 * (qx * qx + qz * qz);
            double uz = 2.0 * (qy * qz + qw * qx);
            Vec3 v = new Vec3(ux, uy, uz);
            return v.lengthSqr() > 1e-6 ? v.normalize() : new Vec3(0, 1, 0);
        } catch (ReflectiveOperationException | LinkageError error) { fail(error); return new Vec3(0, 1, 0); }
    }
    public static void unpinDeath(int id, UUID uuid) {
        if (broken || uuid==null || !OptionalMedicalCompatibility.ragdollifiedSupported()) return;
        try {
            Api port=api();Object body=port.get().invoke(null,id);
            if(body!=null&&uuid.equals(port.uuid().invoke(body))&&port.level().invoke(body)==Minecraft.getInstance().level)
                port.persistent().invoke(null,id,false);
        } catch (ReflectiveOperationException | LinkageError error) {fail(error);}
    }
    private static void fail(Throwable error) {
        broken = true;
        System.getLogger("abjection.compat").log(System.Logger.Level.WARNING, "Medical client ragdoll bridge disabled: " + error);
    }
}
