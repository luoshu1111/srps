package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

final class ErosionBranchGpu {
    private record Draw(PoseStack.Pose pose,int light) {}
    private static final ArrayList<Draw> draws=new ArrayList<>();
    private static VertexBuffer buffer;
    private static int indices;
    private static ShaderInstance shader;
    private static final float[] transforms=new float[16*16],normals=new float[16*9],lights=new float[16*2];
    private static final RenderType TYPE=RenderType.create("srps_branch_cached",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,1536,true,false,
        RenderType.CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
            .setTextureState(new RenderStateShard.TextureStateShard(TextureAtlas.LOCATION_BLOCKS,false,false))
            .setLightmapState(RenderStateShard.LIGHTMAP).setOverlayState(RenderStateShard.OVERLAY).createCompositeState(false));

    static void shaders(RegisterShadersEvent event) throws java.io.IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),ResourceLocation.parse("srps:erosion_branch"),DefaultVertexFormat.NEW_ENTITY),
            loaded -> shader=loaded);
    }
    static void upload(ErosionBranchMesh mesh) {
        draws.clear();
        if(buffer!=null)buffer.close();
        buffer=new VertexBuffer(VertexBuffer.Usage.STATIC);
        try(var memory=new ByteBufferBuilder(1<<20)) {
            var out=new BufferBuilder(memory,VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY);
            mesh.render(new PoseStack().last(),out,0);
            var data=out.build();
            indices=data==null?0:data.drawState().indexCount();
            if(data!=null) {buffer.bind();buffer.upload(data);VertexBuffer.unbind();}
        }
    }
    static boolean available() {return shader!=null && buffer!=null && !buffer.isInvalid();}
    static void reset() {draws.clear();}
    static void add(PoseStack.Pose pose,int light) {draws.add(new Draw(pose,light));}
    static void render() {
        if(draws.isEmpty() || !available())return;
        TYPE.setupRenderState();buffer.bind();
        try {
            shader.setDefaultUniforms(VertexFormat.Mode.QUADS,RenderSystem.getModelViewMatrix(),RenderSystem.getProjectionMatrix(),
                net.minecraft.client.Minecraft.getInstance().getWindow());
            var transform=java.util.Objects.requireNonNull(shader.getUniform("BranchMat"));
            var normal=java.util.Objects.requireNonNull(shader.getUniform("BranchNormalMat"));
            var light=java.util.Objects.requireNonNull(shader.getUniform("BranchLight"));
            for(int start=0;start<draws.size();start+=16) {
                int count=Math.min(16,draws.size()-start);
                for(int i=0;i<count;i++) {
                    var draw=draws.get(start+i);draw.pose().pose().get(transforms,i*16);draw.pose().normal().get(normals,i*9);
                    lights[i*2]=draw.light()&65535;lights[i*2+1]=draw.light()>>>16;
                }
                transform.set(transforms);normal.set(normals);light.set(lights);shader.apply();
                org.lwjgl.opengl.GL31.glDrawElementsInstanced(VertexFormat.Mode.QUADS.asGLMode,indices,
                    RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type().asGLType,0L,count);
            }
        } finally {
            shader.clear();VertexBuffer.unbind();TYPE.clearRenderState();draws.clear();
        }
    }
}
