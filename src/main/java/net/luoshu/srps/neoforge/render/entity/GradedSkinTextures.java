package net.luoshu.srps.neoforge.render.entity;

import java.util.HashMap;
import java.util.Map;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

// 缓存按目标色重映射的皮肤贴图，资源重载时释放显存与像素副本。
public final class GradedSkinTextures {
    private record Key(ResourceLocation source,int color) {}
    private static final Map<Key,ResourceLocation> CACHE=new HashMap<>();
    private GradedSkinTextures() {}
    public static ResourceLocation get(ResourceLocation source,int color) {
        RenderSystem.assertOnRenderThread();
        var key=new Key(source,color&0xffffff);var cached=CACHE.get(key);
        if(cached!=null)return cached;
        var textures=Minecraft.getInstance().getTextureManager();
        int previous=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            textures.getTexture(source).bind();
            int width=GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D,0,GL11.GL_TEXTURE_WIDTH);
            int height=GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D,0,GL11.GL_TEXTURE_HEIGHT);
            if(width<=0 || height<=0)return source;
            var pixels=new NativeImage(width,height,false);
            try {
                pixels.downloadTexture(0,false);
                for(int y=0;y<height;y++)for(int x=0;x<width;x++)
                    pixels.setPixelRGBA(x,y,SkinColorGrade.map(pixels.getPixelRGBA(x,y),key.color()));
                var location=ResourceLocation.fromNamespaceAndPath("srps","graded_skin/"+Integer.toHexString(key.color())+"/"+source.getNamespace()+"/"+source.getPath());
                textures.register(location,new DynamicTexture(pixels));
                CACHE.put(key,location);
                return location;
            } catch(RuntimeException | Error failure) {pixels.close();throw failure;}
        } finally {RenderSystem.bindTexture(previous);}
    }
    public static void clear() {
        var textures=Minecraft.getInstance().getTextureManager();
        CACHE.values().forEach(textures::release);CACHE.clear();
    }
}
