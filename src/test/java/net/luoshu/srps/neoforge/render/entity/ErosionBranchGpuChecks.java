package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;

// 在隐藏的 OpenGL 上下文中验证显卡缓存与原版变换的颜色和位置一致。
public final class ErosionBranchGpuChecks {
    public static void main(String[] args) throws Exception {
        if(!glfwInit())throw new AssertionError("Cannot initialize hidden OpenGL verification");
        glfwDefaultWindowHints();glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);glfwWindowHint(GLFW_FOCUSED,GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,2);
        glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
        long window=glfwCreateWindow(64,64,"srps hidden shader check",0,0);
        if(window==0) {glfwTerminate();throw new AssertionError("Cannot create hidden OpenGL context");}
        try {
            glfwMakeContextCurrent(window);org.lwjgl.opengl.GL.createCapabilities();RenderSystem.initRenderThread();
            try(var zip=new java.util.zip.ZipFile(args[0]);var pack=new PathPackResources(new PackLocationInfo("srps-check",
                net.minecraft.network.chat.Component.literal("srps check"),PackSource.BUILT_IN,Optional.empty()),Path.of("src/main/resources"))) {
                ResourceProvider resources=id -> {
                    String name="assets/"+id.getNamespace()+"/"+id.getPath();
                    var local=ErosionBranchGpuChecks.class.getResource("/"+name);
                    if(local!=null)return Optional.of(new Resource(pack,local::openStream));
                    var entry=zip.getEntry(name);
                    return entry==null?Optional.empty():Optional.of(new Resource(pack,() -> zip.getInputStream(entry)));
                };
                try(var original=new ShaderInstance(resources,ResourceLocation.parse("minecraft:rendertype_entity_cutout"),DefaultVertexFormat.NEW_ENTITY);
                    var cached=new ShaderInstance(resources,ResourceLocation.parse("srps:erosion_branch"),DefaultVertexFormat.NEW_ENTITY)) {
                    verify(original,cached);
                }
            }
        } finally {glfwDestroyWindow(window);glfwTerminate();}
    }
    private static void verify(ShaderInstance original,ShaderInstance cached) throws Exception {
        int[] data=new int[32];float[][] corners={{-.5F,-.5F,0},{.5F,-.5F,0},{.5F,.5F,0},{-.5F,.5F,0}};
        for(int i=0;i<4;i++) {
            int at=i*8;for(int axis=0;axis<3;axis++)data[at+axis]=Float.floatToIntBits(corners[i][axis]);
            data[at+3]=-1;data[at+4]=Float.floatToIntBits(.5F);data[at+5]=Float.floatToIntBits(.5F);data[at+7]=0x7F0000;
        }
        var mesh=new ErosionBranchMesh(List.of(new net.minecraft.client.renderer.block.model.BakedQuad(data,-1,Direction.SOUTH,null,true)));
        int texture=glGenTextures();glBindTexture(GL_TEXTURE_2D,texture);
        var pixels=org.lwjgl.BufferUtils.createByteBuffer(16*16*4);while(pixels.hasRemaining())pixels.put((byte)255);pixels.flip();
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,16,16,0,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        for(int i=0;i<3;i++)RenderSystem.setShaderTexture(i,texture);
        RenderSystem.setShaderLights(new Vector3f(0,1,0),new Vector3f(1,0,0));
        RenderSystem.setShaderFogStart(100);RenderSystem.setShaderFogEnd(200);RenderSystem.enableDepthTest();RenderSystem.disableCull();glViewport(0,0,64,64);
        try {
            for(float angle:new float[]{0,.4F,1.1F})for(int count:new int[]{1,16}) {
                var pose=new PoseStack();pose.translate(.1,.1,0);pose.mulPose(Axis.XP.rotation(angle));pose.mulPose(Axis.YP.rotation(.4F));pose.scale(.7F,1.1F,.8F);
                var expected=draw(original,mesh,pose,false,count);var actual=draw(cached,mesh,pose,true,count);int visible=0;
                for(int i=0;i<expected.length;i++) {
                    if(Math.abs(expected[i]-actual[i])>2)throw new AssertionError("GPU transform changed raster output at byte "+i+": "+expected[i]+" vs "+actual[i]);
                    if(i%4==3 && expected[i]>0)visible++;
                }
                if(visible<100)throw new AssertionError("Shader check must render visible geometry");
            }
            if(glGetError()!=GL_NO_ERROR)throw new AssertionError("OpenGL reported an error");
            System.out.println("GPU shader checks passed: native JSON/import loading, transforms, light, overlay, fog and raster output; "+glGetString(GL_RENDERER));
            benchmark(cached);
        } finally {glDeleteTextures(texture);}
    }
    private static int[] draw(ShaderInstance shader,ErosionBranchMesh mesh,PoseStack pose,boolean gpu,int count) {
        glClearColor(0,0,0,0);glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
        try(var memory=new ByteBufferBuilder(4096);var buffer=new VertexBuffer(VertexBuffer.Usage.STATIC)) {
            var out=new BufferBuilder(memory,VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY);
            var transforms=new float[256];var normals=new float[144];var lights=new float[32];
            for(int i=0;i<count;i++) {
                var instance=new PoseStack();
                if(count>1) {instance.translate((i%4-1.5)*.45,(i/4-1.5)*.45,0);instance.scale(.35F,.35F,.35F);}
                instance.mulPose(pose.last().pose());instance.last().pose().get(transforms,i*16);instance.last().normal().get(normals,i*9);
                lights[i*2]=80;lights[i*2+1]=32;
                if(!gpu)mesh.render(instance.last(),out,0x200050);
            }
            if(gpu)mesh.render(new PoseStack().last(),out,0);
            buffer.bind();var geometry=out.buildOrThrow();int indices=geometry.drawState().indexCount();buffer.upload(geometry);
            shader.setDefaultUniforms(VertexFormat.Mode.QUADS,new Matrix4f(),new Matrix4f(),null);
            if(gpu) {
                java.util.Objects.requireNonNull(shader.getUniform("BranchMat")).set(transforms);
                java.util.Objects.requireNonNull(shader.getUniform("BranchNormalMat")).set(normals);
                java.util.Objects.requireNonNull(shader.getUniform("BranchLight")).set(lights);
            }
            shader.apply();
            if(gpu)org.lwjgl.opengl.GL31.glDrawElementsInstanced(VertexFormat.Mode.QUADS.asGLMode,indices,
                RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type().asGLType,0L,count);
            else buffer.draw();
            shader.clear();VertexBuffer.unbind();glFinish();
            var pixels=org.lwjgl.BufferUtils.createByteBuffer(64*64*4);glReadPixels(0,0,64,64,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
            var result=new int[pixels.remaining()];for(int i=0;i<result.length;i++)result[i]=pixels.get(i)&255;return result;
        }
    }
    private static void benchmark(ShaderInstance shader) throws Exception {
        var quads=ErosionBranchMeshChecks.asset();
        var solid=new ErosionBranchMesh(quads.stream().filter(quad -> quad.getTintIndex()!=1).toList());
        var glow=new ErosionBranchMesh(quads.stream().filter(quad -> quad.getTintIndex()==1).toList());
        var simple=ErosionBranchMeshChecks.outlineLod();
        int glowQuads=(int)quads.stream().filter(quad -> quad.getTintIndex()==1).count();
        var pose=new PoseStack();pose.translate(0,-.8,0);pose.scale(.2F,.2F,.2F);
        var transform=java.util.Objects.requireNonNull(shader.getUniform("BranchMat"));
        var normal=java.util.Objects.requireNonNull(shader.getUniform("BranchNormalMat"));
        var light=java.util.Objects.requireNonNull(shader.getUniform("BranchLight"));
        var transforms=new float[256];var normals=new float[144];var lights=new float[32];java.util.Arrays.fill(lights,240);
        for(int i=0;i<16;i++) {pose.last().pose().get(transforms,i*16);pose.last().normal().get(normals,i*9);}
        light.set(lights);
        try(var memory=new ByteBufferBuilder(1<<20);var buffer=new VertexBuffer(VertexBuffer.Usage.STATIC);
            var glowMemory=new ByteBufferBuilder(glowQuads*4*36*400)) {
            var out=new BufferBuilder(memory,VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY);
            solid.render(new PoseStack().last(),out,0);buffer.bind();var geometry=out.buildOrThrow();int indices=geometry.drawState().indexCount();buffer.upload(geometry);
            shader.setDefaultUniforms(VertexFormat.Mode.QUADS,new Matrix4f(),new Matrix4f(),null);
            for(boolean distance:new boolean[]{false,true}) {
                var times=new long[20];int branches=0;
                for(int frame=0;frame<30;frame++) {
                    var glowOut=new BufferBuilder(glowMemory,VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY);
                    long start=System.nanoTime();branches=0;
                    for(int entity=0;entity<100;entity++) {
                        double range=4+entity*.6;int count=distance?ErosionCrackLayer.visibleBranches(4,range*range):4;branches+=count;
                        for(int i=0;i<count;i++) {
                            (entity<16 && (!distance || range<16)?glow:simple).render(pose.last(),glowOut,0xF000F0);
                        }
                    }
                    for(int startInstance=0;startInstance<branches;startInstance+=16) {
                        transform.set(transforms);normal.set(normals);light.set(lights);shader.apply();
                        org.lwjgl.opengl.GL31.glDrawElementsInstanced(VertexFormat.Mode.QUADS.asGLMode,indices,
                            RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type().asGLType,0L,Math.min(16,branches-startInstance));
                    }
                    try(var built=glowOut.buildOrThrow()) {built.sortQuads(glowMemory,VertexSorting.DISTANCE_TO_ORIGIN);}
                    glFinish();if(frame>=10)times[frame-10]=System.nanoTime()-start;
                }
                java.util.Arrays.sort(times);
                System.out.printf(java.util.Locale.ROOT,"GPU cached solids + sorted glow submission%s: 100 entities, %d branches, median %.3f ms (excludes glow upload/draw and the rest of the game)%n",
                    distance?" with distance detail":"",branches,times[10]/1e6);
            }
            shader.clear();VertexBuffer.unbind();
        }
    }
}
