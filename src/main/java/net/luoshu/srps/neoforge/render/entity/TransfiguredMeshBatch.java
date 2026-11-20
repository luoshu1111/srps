package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.io.IOException;
import java.util.*;
import net.luoshu.srps.neoforge.render.entity.TransfiguredBlockRenderer.Mesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4fc;
import java.nio.FloatBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

final class TransfiguredMeshBatch {
    private static FloatBuffer upload=BufferUtils.createFloatBuffer(384);
    private static int instanceBuffer,attribute;
    private static final Map<Key,Mesh> models=new HashMap<>();
    private static ShaderInstance shader;
    private static boolean worldPass;

    private record Key(Mesh mesh,int hash) {
        Key(Mesh mesh) {this(mesh,Arrays.hashCode(mesh.vertices)*31+Arrays.hashCode(mesh.attributes));}
        @Override public int hashCode() {return hash;}
        @Override public boolean equals(Object other) {
            return other instanceof Key key && mesh.size==key.mesh.size && mesh.type==key.mesh.type
                && Arrays.equals(mesh.vertices,key.mesh.vertices) && Arrays.equals(mesh.attributes,key.mesh.attributes);
        }
    }

    private final Mesh mesh;
    private VertexBuffer buffer;
    private int indices,count;
    private float[] offsets=new float[48];

    private TransfiguredMeshBatch(Mesh mesh) {this.mesh=mesh;}

    static void shaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),ResourceLocation.parse("srps:transfigured_solid"),DefaultVertexFormat.BLOCK),
            loaded -> {
                for(var mesh:models.values()) {
                    if(mesh.batch.buffer!=null)mesh.batch.buffer.close();
                    mesh.batch.retired=true;
                }
                models.clear();worldPass=false;
                if(instanceBuffer!=0)GL15.glDeleteBuffers(instanceBuffer);
                shader=GL.getCapabilities().GL_ARB_instanced_arrays || GL.getCapabilities().OpenGL33?loaded:null;
                instanceBuffer=shader==null?0:GL15.glGenBuffers();
                attribute=shader==null?-1:GL20.glGetAttribLocation(shader.getId(),"InstanceOffset");
            });
    }
    static Mesh share(Mesh mesh) {
        if(shader==null || attribute<0 || mesh.size>256)return mesh;
        var key=new Key(mesh);var existing=models.get(key);
        if(existing!=null)return existing;
        if(models.size()>=256)return mesh;
        mesh.batch=new TransfiguredMeshBatch(mesh);models.put(key,mesh);
        return mesh;
    }
    static void begin() {
        for(var mesh:models.values())mesh.batch.count=0;
        worldPass=true;
    }
    boolean enqueue(PoseStack.Pose pose,MultiBufferSource buffers) {
        var matrix=pose.pose();
        if(retired || !worldPass || buffers!=Minecraft.getInstance().renderBuffers().bufferSource()
            || (matrix.properties() & Matrix4fc.PROPERTY_TRANSLATION)==0)return false;
        int at=count++*3;
        if(at==offsets.length)offsets=Arrays.copyOf(offsets,at*2);
        offsets[at]=matrix.m30();offsets[at+1]=matrix.m31();offsets[at+2]=matrix.m32();
        return true;
    }
    private boolean retired;
    private void uploadMesh() {
        buffer=new VertexBuffer(VertexBuffer.Usage.STATIC);
        try(var memory=new ByteBufferBuilder(mesh.size*DefaultVertexFormat.BLOCK.getVertexSize())) {
            var builder=new BufferBuilder(memory,VertexFormat.Mode.QUADS,DefaultVertexFormat.BLOCK);
            mesh.render(new PoseStack().last(),builder);
            var data=builder.buildOrThrow();
            indices=data.drawState().indexCount();
            buffer.bind();buffer.upload(data);
        }
    }
    static void flush() {
        worldPass=false;
        if(shader==null)return;
        boolean active=false;
        try {
            for(var mesh:models.values()) {
                var batch=mesh.batch;
                if(batch.count==0)continue;
                if(!active) {
                    active=true;RenderType.solid().setupRenderState();
                    shader.setDefaultUniforms(VertexFormat.Mode.QUADS,RenderSystem.getModelViewMatrix(),
                        RenderSystem.getProjectionMatrix(),Minecraft.getInstance().getWindow());
                }
                if(batch.buffer==null)batch.uploadMesh();
                batch.buffer.bind();
                var indexType=RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type();
                int floats=batch.count*3;
                if(upload.capacity()<floats)upload=BufferUtils.createFloatBuffer(batch.offsets.length);
                upload.clear();upload.put(batch.offsets,0,floats).flip();
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,instanceBuffer);
                GL15.glBufferData(GL15.GL_ARRAY_BUFFER,upload,GL15.GL_STREAM_DRAW);
                GL20.glEnableVertexAttribArray(attribute);
                GL20.glVertexAttribPointer(attribute,3,GL11.GL_FLOAT,false,0,0L);
                if(GL.getCapabilities().OpenGL33)GL33.glVertexAttribDivisor(attribute,1);
                else ARBInstancedArrays.glVertexAttribDivisorARB(attribute,1);
                shader.apply();
                GL31.glDrawElementsInstanced(VertexFormat.Mode.QUADS.asGLMode,batch.indices,indexType.asGLType,0L,batch.count);
                batch.count=0;
            }
        } finally {
            if(active) {shader.clear();VertexBuffer.unbind();GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,0);RenderType.solid().clearRenderState();}
        }
    }
}
