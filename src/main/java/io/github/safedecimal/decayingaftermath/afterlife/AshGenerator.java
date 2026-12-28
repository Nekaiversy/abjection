package io.github.safedecimal.decayingaftermath.afterlife;

import com.mojang.serialization.MapCodec;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** A self-contained stratum. No Overworld carvers, aquifers, veins, structures or feature passes. */
public final class AshGenerator extends ChunkGenerator {
    public static final MapCodec<AshGenerator> CODEC = Biome.CODEC.fieldOf("biome")
            .xmap(AshGenerator::new, generator -> generator.biome);
    private final Holder<Biome> biome;

    public static void register() {
        Registry.register(BuiltInRegistries.CHUNK_GENERATOR,
                Identifier.fromNamespaceAndPath("abjection","ash_plain"),CODEC);
    }

    public AshGenerator(Holder<Biome> biome) {
        super(new FixedBiomeSource(biome));
        this.biome=biome;
    }

    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override public int getSpawnHeight(LevelHeightAccessor level) { return AshPlain.FLOOR; }
    @Override public int getMinY() { return 0; }
    @Override public int getGenDepth() { return 128; }
    @Override public int getSeaLevel() { return 32; }
    @Override public void spawnOriginalMobs(WorldGenRegion region) {}
    @Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {}
    @Override public void addDebugScreenInfo(BiConsumer<String,String> output, RandomState random,
                                              BlockPos pos, SamplerContext context) {
        output.accept("Ash plain",Integer.toString(AshPlain.height(pos.getX(),pos.getZ())));
    }
    @Override public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState random, long seed) {
        return ChunkGeneratorStructureState.createForFlat(random,seed,getOrigin(random),biomeSource,Stream.empty());
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor level,RandomState random) {
        int height=AshPlain.height(x,z);
        var column=new NoiseColumn(0,height);
        for(int y=0;y<height;y++) column.setSolid(y);
        return column;
    }

    @Override public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender,
            RandomState random, StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> biomes) {
        int ox=chunk.getPos().getMinBlockX(), oz=chunk.getPos().getMinBlockZ();
        var cursor=new BlockPos.MutableBlockPos();
        for(int x=ox;x<ox+16;x++) for(int z=oz;z<oz+16;z++) {
            int y=AshPlain.height(x,z), hash=AshPlain.hash(x,z);
            for(int i=0;i<y-1;i++) {
                var block=i==0?Blocks.BEDROCK:i<y-5?Blocks.TUFF:Blocks.TERRACOTTA;
                chunk.setBlockState(cursor.set(x,i,z),block.defaultBlockState());
            }
            boolean track=AshPlain.path(x,z);
            var site=AshPlain.site(Math.floorDiv(x,8),Math.floorDiv(z,8));
            boolean clear=site!=null && site.near(x,z) || (long)x*x+(long)z*z<30;
            boolean arch=Math.abs(x)<=4 && Math.abs(z-AshPlain.ARCH)<=2;
            Block surface=ground(x,z,hash,track);
            chunk.setBlockState(cursor.set(x,y-1,z),surface.defaultBlockState());
            if(!track && !clear && !arch && surface==Blocks.COARSE_DIRT && (hash>>>8&7)==0) {
                Block shrub=(hash&1)==0?Blocks.DEAD_BUSH:(hash&2)==0?Blocks.SHORT_DRY_GRASS:Blocks.TALL_DRY_GRASS;
                chunk.setBlockState(cursor.set(x,y,z),shrub.defaultBlockState());
            }
            if(arch) arch(chunk,x,z);
        }
        for(int x=ox;x<ox+16;x+=8) for(int z=oz;z<oz+16;z+=8) {
            var site=AshPlain.site(x/8,z/8);
            if(site==null || !site.tree()) continue;
            tree(chunk,site);
        }
        return CompletableFuture.completedFuture(chunk);
    }

    static Block ground(int x,int z,int seed,boolean track) {
        if(track) return (seed&3)==0?Blocks.GRAVEL:Blocks.PACKED_MUD;
        double patch=Math.sin(.38*x+.11*z)+Math.cos(.31*z-.14*x)+((seed&15)-7)*.068;
        if(patch>1.43) return Blocks.SOUL_SOIL;
        if(patch< -1.36) return (seed&3)==0?Blocks.GRAVEL:Blocks.TUFF;
        return (seed&7)==0?Blocks.ROOTED_DIRT:Blocks.COARSE_DIRT;
    }

    private static void tree(ChunkAccess chunk,AshPlain.Site s) {
        int bits=s.variant(), x=s.x(), z=s.z(), ground=AshPlain.height(x,z);
        int h=4+((bits>>>11)&3);
        boolean pale=(bits&0x4000)!=0;
        var bark=pale?Blocks.PALE_OAK_WOOD:Blocks.DARK_OAK_WOOD;
        var twig=pale?Blocks.PALE_OAK_FENCE:Blocks.DARK_OAK_FENCE;
        for(int i=0;i<h;i++) set(chunk,x,ground+i,z,bark);
        int start=(bits>>>15)&3;
        for(int arm=0;arm<3;arm++) {
            if(arm==2 && (bits&0x40000)==0) break;
            var d=Direction.from2DDataValue((start+arm*2+arm/2)&3);
            int dx=d.getStepX(), dz=d.getStepZ();
            int y=ground+h-1-arm;
            set(chunk,x+dx,y,z+dz,bark);
            if(arm==0 || (bits&0x80000)!=0) {
                set(chunk,x+dx,y+1,z+dz,bark);
                // Chunk generation skips neighbour updates. Join the fence
                // to the branch explicitly so its tip is not suspended.
                var joint=switch(d) {
                    case EAST -> BlockStateProperties.WEST;
                    case WEST -> BlockStateProperties.EAST;
                    case SOUTH -> BlockStateProperties.NORTH;
                    case NORTH -> BlockStateProperties.SOUTH;
                    default -> throw new IllegalArgumentException("Vertical branch");
                };
                chunk.setBlockState(new BlockPos(x+2*dx,y+1,z+2*dz),twig.defaultBlockState().setValue(joint,true));
                set(chunk,x+2*dx,y+2,z+2*dz,twig);
            } else set(chunk,x+dx,y+1,z+dz,twig);
        }
        if((bits&0x100000)!=0) set(chunk,x,ground+h,z,twig);
    }

    /** The only landmark on the two intersecting paths. Build each column in its own chunk. */
    private static void arch(ChunkAccess chunk,int x,int z) {
        int y=AshPlain.FLOOR, d=Math.abs(x), depth=Math.abs(z-AshPlain.ARCH);
        if(depth==1 && d==3) {
            set(chunk,x,y,z,Blocks.TUFF_BRICKS);
            set(chunk,x,y+1,z,Blocks.POLISHED_TUFF_SLAB);
        }
        if(depth!=0) return;
        if(d==3) {
            for(int i=0;i<6;i++) set(chunk,x,y+i,z,i==1||i==5?Blocks.CHISELED_TUFF_BRICKS:Blocks.TUFF_BRICKS);
        }
        if(d==2) set(chunk,x,y+5,z,Blocks.CHISELED_TUFF);
        if(d<=3) set(chunk,x,y+6,z,Blocks.POLISHED_TUFF);
        if(d<=2) set(chunk,x,y+7,z,d==0?Blocks.CHISELED_TUFF_BRICKS:Blocks.TUFF_BRICK_SLAB);
        if(d==0) {
            set(chunk,x,y+5,z,Blocks.IRON_CHAIN);
            chunk.setBlockState(new BlockPos(x,y+4,z),Blocks.SOUL_LANTERN.defaultBlockState()
                    .setValue(BlockStateProperties.HANGING,true));
        }
    }

    private static void set(ChunkAccess chunk,int x,int y,int z,Block block) {
        chunk.setBlockState(new BlockPos(x,y,z),block.defaultBlockState());
    }
}
