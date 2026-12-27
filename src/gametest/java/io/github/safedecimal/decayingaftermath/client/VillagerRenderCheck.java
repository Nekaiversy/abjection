package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.ragdola.RagClient;
import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Exercise the dispatcher hook with a real renderer and a server-synchronized
 * corpse. Looking only at the physics pose would miss the upright proxy bug. */
final class VillagerRenderCheck {
    private VillagerRenderCheck() {}
    private static final boolean FRESH="1".equals(System.getenv("ABJECTION_FRESH_ANIMATIONS"));
    private static final String PACK="file/FreshAnimations_v1.11.3_26.1+.zip";
    private static final String PLAYER="file/FA+Player-v1.1.zip";
    private static final boolean ADDON="1".equals(System.getenv("ABJECTION_PLAYER_PACK"));

    static void loadPack(ClientGameTestContext context) {
        if (!FRESH) return;
        for (String mod:List.of("entity_model_features","entity_texture_features"))
            if (!FabricLoader.getInstance().isModLoaded(mod)) throw new AssertionError("Missing "+mod);
        if (ADDON) for (String mod:List.of("emf_compat_core","notenoughanimations","player_animation_library"))
            if (!FabricLoader.getInstance().isModLoaded(mod)) throw new AssertionError("Missing "+mod);
        var reload=context.computeOnClient(mc->{
            var repository=mc.getResourcePackRepository();
            repository.reload();
            if (!repository.getAvailableIds().contains(PACK)) throw new AssertionError("Missing "+PACK);
            var packs=new ArrayList<>(repository.getSelectedIds());
            if (!packs.contains(PACK)) packs.add(PACK);
            if (ADDON && !packs.contains(PLAYER)) packs.add(PLAYER);
            repository.setSelected(packs);
            return mc.reloadResourcePacks();
        });
        context.waitFor(mc->reload.isDone(),1200);
        reload.join();
        context.runOnClient(mc->{
            if (!mc.getResourcePackRepository().getSelectedIds().contains(PACK))
                throw new AssertionError("Pack disabled during reload");
            if (ADDON && !mc.getResourcePackRepository().getSelectedIds().contains(PLAYER))
                throw new AssertionError("Player pack disabled during reload");
        });
    }

    static void check(Minecraft mc,List<Integer> villagers) {
        for (var id:villagers) {
            var body=RagWorld.bodies(mc.level).stream().filter(b->b.appearance().entity()==id)
                    .findFirst().orElseThrow(()->new AssertionError("Missing villager on client "+id));
            var look=body.appearance();
            var pose=body.renderPose(mc.level.getGameTime(),.5f);
            var root=pose.getFirst();
            if (root.rotate(Vec3.Y_AXIS).y>=.65 || root.center().y>=180.85)
                throw new AssertionError("Client torso stayed upright "+look.type()+" "+root);
            var type=BuiltInRegistries.ENTITY_TYPE.getValue(look.type());
            if (!(type.create(mc.level,EntitySpawnReason.LOAD) instanceof Mob proxy))
                throw new AssertionError("Invalid proxy "+look.type());
            proxy.setId(-30_000_000-id);
            proxy.setUUID(look.owner());
            proxy.getEntityData().assignValues(look.variant());
            proxy.setHealth(proxy.getMaxHealth());
            proxy.setPos(root.center());
            proxy.setOldPosAndRot();
            var dispatch=mc.getEntityRenderDispatcher();
            var state=dispatch.extractEntity(proxy,.5f);
            state.setData(RagClient.DRAW,new RagClient.Draw(pose,look,1,false));
            var storage=new SubmitNodeStorage();
            var stack=new PoseStack();
            dispatch.submit(state,new CameraRenderState(),0,0,0,stack,storage);
            int[] counts={0,0,0};
            storage.drainPhases(phase->phase.sortInto((node,last)->{
                if (!(node instanceof ModelFeatureRenderer.Submit<?> draw) || draw.renderType().isOutline()) return;
                if (draw.model() instanceof EntityModel<?>)
                    throw new AssertionError("Standing entity model submitted for "+look.type());
                if (draw.state()!=state) throw new AssertionError("Lost texture context "+look.type());
                counts[0]++;
                draw.model().root().visit(new PoseStack(),(matrix,path,index,cube)->{
                    if (cube.getClass().getName().startsWith("traben.entity_model_features.")) counts[2]++;
                    for (var polygon:cube.polygons) if (polygon!=null) for (var v:polygon.vertices()) {
                        var pt=draw.pose().pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        if (!pt.isFinite() || pt.length()>4)
                            throw new AssertionError("Exploded villager mesh "+look.type()+" "+pt);
                        counts[1]++;
                    }
                });
            }));
            if (counts[0]<4 || counts[1]<64)
                throw new AssertionError("Incomplete villager mesh "+look.type()+" "+counts[0]+" draws");
            if (FRESH && id.equals(villagers.getFirst()) && counts[2]==0)
                throw new AssertionError("Fresh Animations villager did not contribute custom geometry");
            System.out.println("ABJECTION_VILLAGER_FALL "+look.type()+" up="+root.rotate(Vec3.Y_AXIS).y
                    +" y="+root.center().y+" draws="+counts[0]+" vertices="+counts[1]+" emf="+counts[2]);
        }
        if (FRESH) System.out.println("ABJECTION_FRESH_ANIMATIONS_PASS "+PACK);
    }
}
