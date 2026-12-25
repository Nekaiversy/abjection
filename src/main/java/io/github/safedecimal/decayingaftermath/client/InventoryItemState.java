package io.github.safedecimal.decayingaftermath.client;

import com.mojang.math.Quadrant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.CuboidFace.UVs;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Inventory-only mesh. Keep the resolved layer's original tint, glint, transformations and atlas. */
final class InventoryItemState extends ItemStackRenderState {
    private static final Map<CuboidItemModelWrapper, ItemQuads> CACHE = new WeakHashMap<>();
    private static final RandomSource SINGLE_LAYER = RandomSource.create(0);
    private static final ModelBaker.Interner INTERNER = new ModelBaker.Interner() {
        @Override public Vector3fc vector(Vector3fc vector) { return vector; }
        @Override public BakedQuad.MaterialInfo materialInfo(BakedQuad.MaterialInfo info) { return info; }
    };
    private CuboidItemModelWrapper model;
    private LayerRenderState layer;
    private int layers;
    private boolean relief;
    private float depthScale;

    static InventoryItemState resolve(ItemStack stack) {
        var client = Minecraft.getInstance();
        var state = new InventoryItemState();
        client.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GROUND, client.level, client.player, 0);
        state.depthScale = state.shape(stack.get(DataComponents.ITEM_MODEL));
        return state;
    }

    static boolean hasRelief(ItemStack stack) { return resolve(stack).relief; }

    float depthScale() { return depthScale; }

    @Override public void appendModelIdentityElement(Object element) {
        if (element instanceof CuboidItemModelWrapper cuboid) model = cuboid;
    }

    @Override public LayerRenderState newLayer() {
        layers++;
        return layer = super.newLayer();
    }

    /** Returns a depth multiplier for generated items which cannot be safely re-meshed. */
    private float shape(Identifier id) {
        var box = getModelBoundingBox();
        double width = box.getXsize();
        // A generated flat sprite has a square face and 1/16 depth. Additional texture
        // layers add a small offset to the sides. Never replace those or special models.
        if (model == null || usesBlockLight() || width <= 0 ||
                Math.abs(width - box.getYsize()) > .0001 || box.getZsize() / width > .07) return 1;
        if (layers != 1 || id == null || Math.abs(box.getZsize() / width - 1.0 / 16) > .00001) return 3;
        Material.Baked material = pickParticleMaterial(SINGLE_LAYER);
        if (material == null || material.forceTranslucent()) return 3;
        var sprite = material.sprite().contents();
        if (!sprite.name().equals(id.withPrefix("item/")) || sprite.isAnimated() ||
                sprite.width() != sprite.height() || sprite.width() > 32 ||
                material.sprite().transparency().hasTranslucent()) return 3;
        // Model keys expire on resource reload. Values contain only the resulting geometry.
        ItemQuads quads = CACHE.computeIfAbsent(model, ignored -> bake(material));
        if (quads.isEmpty()) return 3;
        layer.setQuads(quads);
        relief = true;
        return 1;
    }

    private static ItemQuads bake(Material.Baked material) {
        var sprite = material.sprite().contents();
        int n = sprite.width();
        float texel = 16f / n;
        boolean[][] solid = new boolean[n][n];
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++) solid[y][x] = !sprite.isTransparent(0, x, y);
        int[][] depth = ItemRelief.depth(solid);
        var faces = new ArrayList<BakedQuad>();
        var info = BakedQuad.MaterialInfo.of(material, material.sprite().transparency(), 0, null, 0);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (!solid[y][x]) continue;
                float d = ItemRelief.halfDepth(depth[y + 1][x + 1], texel);
                float u = x * texel, v = y * texel;
                // Sample inside this texel on every face, including the two exposed risers.
                var uv = new UVs(u + .1f * texel, v + .1f * texel, u + .9f * texel, v + .9f * texel);
                var pixel = new Pixel(faces, info, uv, u, 16 - v - texel, texel);
                pixel.face(Direction.NORTH, -d, d);
                pixel.face(Direction.SOUTH, -d, d);
                pixel.edge(Direction.WEST, d, depth[y + 1][x]);
                pixel.edge(Direction.EAST, d, depth[y + 1][x + 2]);
                pixel.edge(Direction.UP, d, depth[y][x + 1]);
                pixel.edge(Direction.DOWN, d, depth[y + 2][x + 1]);
            }
        }
        return ItemQuads.split(faces);
    }

    private record Pixel(List<BakedQuad> faces, BakedQuad.MaterialInfo material, UVs uv, float x, float y, float size) {
        void face(Direction normal, float near, float far) {
            var from = new Vector3f(x, y, 8 + near);
            var to = new Vector3f(x + size, y + size, 8 + far);
            faces.add(FaceBakery.bakeQuad(INTERNER, from, to, uv, Quadrant.R0, material,
                    normal, BlockModelRotation.IDENTITY, null));
        }

        void edge(Direction normal, float depth, int neighbour) {
            float adjacent = ItemRelief.halfDepth(neighbour, size);
            if (adjacent == 0) face(normal, -depth, depth);
            else if (adjacent < depth) {
                face(normal, -depth, -adjacent);
                face(normal, adjacent, depth);
            }
        }
    }
}
