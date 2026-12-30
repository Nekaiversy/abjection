package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.util.zip.ZipInputStream;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureResources;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;

/** Stream the original 30 fps sequence with a single reusable texture. */
final class DeathSurprise implements AutoCloseable {
    static final long DURATION_NANOS=19_715_000_000L;
    static final int FRAMES=590, SIZE=384;
    static final String RESOURCE="/assets/abjection/afterlife/death_surprise.zip";
    private final ZipInputStream frames;
    private final NativeImage image;
    private TextureResources texture;
    private int index=-1;

    DeathSurprise() throws IOException {
        var stream=DeathSurprise.class.getResourceAsStream(RESOURCE);
        if(stream==null) throw new IOException("Missing "+RESOURCE);
        frames=new ZipInputStream(new BufferedInputStream(stream));
        image=new NativeImage(SIZE,SIZE,false);
    }

    static int frameAt(long nanos) {
        return Math.min(FRAMES-1,(int)(Math.clamp(nanos,0L,DURATION_NANOS)*30/1_000_000_000));
    }

    void draw(GuiGraphicsExtractor g,long nanos) throws IOException {
        int target=frameAt(nanos);
        if(target>index) {
            // Skip late frames without decoding them. Never advance on render count.
            while(index<target) {
                if(frames.getNextEntry()==null) throw new IOException("Missing frame "+target);
                index++;
            }
            decode();
            if(texture==null) texture=TextureResources.from2dImage(()->"Abjection death animation",image,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            else image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(),texture.texture());
        }
        int size=Math.min(g.guiWidth(),g.guiHeight())*32/45;
        int x=(g.guiWidth()-size)/2, y=(g.guiHeight()-size)/2;
        g.blit(texture.textureView(),texture.sampler(),x,y,x+size,y+size,0,1,0,1);
    }

    private void decode() throws IOException {
        byte[] jpeg=frames.readNBytes(32_769);
        if(jpeg.length==0 || jpeg.length>32_768) throw new IOException("Invalid frame size at "+index);
        try(var stack=MemoryStack.stackPush()) {
            var data=stack.malloc(jpeg.length).put(jpeg).flip();
            var width=stack.mallocInt(1);
            var height=stack.mallocInt(1);
            var pixels=STBImage.stbi_load_from_memory(data,width,height,stack.mallocInt(1),4);
            if(pixels==null) throw new IOException("Invalid frame "+index);
            try {
                if(width.get(0)!=SIZE || height.get(0)!=SIZE) throw new IOException("Wrong frame dimensions");
                // stbi_image_free takes the buffer's current address. Copy without
                // advancing its position, so the allocator gets the original pointer.
                image.getPixelBytes().put(0,pixels,0,pixels.remaining());
            } finally {
                STBImage.stbi_image_free(pixels);
            }
        }
    }

    @Override public void close() {
        if(texture!=null) texture.close();
        image.close();
        try { frames.close(); }
        catch(IOException ex) { DecayingAftermath.LOGGER.warn("Closing death animation",ex); }
    }
}
