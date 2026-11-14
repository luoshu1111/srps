package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;

// 对照原版顶点输出验证缓存渲染，并提供真实模型的无窗口提交基准。
public final class ErosionBranchMeshChecks {
    public static void main(String[] args) throws Exception {
        net.luoshu.srps.neoforge.registry.SrpsRegistries.bootstrapContent();
        ErosionCrackChecks.run();
        net.luoshu.srps.neoforge.system.path.abundance.ErosionChecks.run();
        System.out.println("Erosion geometry, growth and effect budget checks passed");
        if(args.length>0 && args[0].equals("benchmark"))benchmark();
    }
    static void run() {
        outlineLod();
        var quads=new ArrayList<BakedQuad>();
        for(int normal:new int[]{0,0x305060}) {
            var data=new int[32];
            for(int i=0;i<4;i++) {
                int at=i*8;data[at]=Float.floatToIntBits(i%2);data[at+1]=Float.floatToIntBits(i/2);data[at+2]=Float.floatToIntBits(.25F);
                data[at+3]=-1;data[at+4]=Float.floatToIntBits(i*.2F);data[at+5]=Float.floatToIntBits(.75F);
                data[at+6]=i*16|((3-i)*16<<16);data[at+7]=normal;
            }
            quads.add(new BakedQuad(data,-1,Direction.SOUTH,null,true));
        }
        var mesh=new ErosionBranchMesh(quads);
        for(float scale:new float[]{1,.25F,-1}) {
            var pose=new PoseStack();pose.translate(4,5,6);pose.mulPose(Axis.YP.rotation(.63F));pose.scale(scale,.5F,2);
            try(var a=new ByteBufferBuilder(1024);var b=new ByteBufferBuilder(1024)) {
                var vanilla=new BufferBuilder(a,VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY);
                var cached=new BufferBuilder(b,VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY);
                for(var quad:quads)vanilla.putBulkData(pose.last(),quad,1,1,1,1,0x200010,OverlayTexture.NO_OVERLAY);
                mesh.render(pose.last(),cached,0x200010);
                try(var first=vanilla.buildOrThrow();var second=cached.buildOrThrow()) {
                    if(!first.vertexBuffer().equals(second.vertexBuffer()))throw new AssertionError("Cached vertices must preserve positions, UV, normals, light and overlay byte for byte");
                }
            }
        }
        if(ErosionCrackLayer.visibleBranches(4,255)!=4 || ErosionCrackLayer.visibleBranches(4,256)!=2
            || ErosionCrackLayer.visibleBranches(4,1024)!=1 || ErosionCrackLayer.visibleBranches(4,4096)!=0
            || ErosionCrackLayer.visibleBranches(1,512)!=1)throw new AssertionError("Distance detail never exceeds erosion stage");
    }
    static ErosionBranchMesh outlineLod() {
        try(var reader=new java.io.InputStreamReader(java.util.Objects.requireNonNull(ErosionBranchMeshChecks.class.getResourceAsStream(
            "/assets/srps/models/entity/erosion_branch.json")),java.nio.charset.StandardCharsets.UTF_8)) {
            var boxes=ErosionBranchClearance.branchBounds(reader).entrySet().stream().filter(entry -> entry.getKey().startsWith("negative_outline_"))
                .map(java.util.Map.Entry::getValue).toList();
            var id=net.minecraft.resources.ResourceLocation.parse("srps:entities/erosion_branch");
            try(var contents=new net.minecraft.client.renderer.texture.SpriteContents(id,new net.minecraft.client.resources.metadata.animation.FrameSize(32,48),
                new com.mojang.blaze3d.platform.NativeImage(32,48,false),net.minecraft.server.packs.resources.ResourceMetadata.EMPTY);
                var memory=new ByteBufferBuilder(65536)) {
                var sprite=new net.minecraft.client.renderer.texture.TextureAtlasSprite(id,contents,32,48,0,0) {};
                var mesh=ErosionBranchMesh.outlineLod(boxes,sprite);var out=new BufferBuilder(memory,VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY);
                mesh.render(new PoseStack().last(),out,0);
                try(var built=out.buildOrThrow()) {
                    if(boxes.size()!=14 || built.drawState().vertexCount()!=14*6*4)throw new AssertionError("LOD preserves all fourteen negative shells using 84 faces");
                    var data=built.vertexBuffer();
                    for(int face=0;face<84;face++) {
                        var points=new org.joml.Vector3f[4];var center=new org.joml.Vector3f();
                        for(int i=0;i<4;i++) {
                            int at=(face*4+i)*36;points[i]=new org.joml.Vector3f(data.getFloat(at),data.getFloat(at+4),data.getFloat(at+8));center.add(points[i]);
                            float u=data.getFloat(at+16),v=data.getFloat(at+20);
                            if(u<24.5F/32-1E-6F || u>31.5F/32+1E-6F || v<.5F/48-1E-6F || v>45.5F/48+1E-6F)
                                throw new AssertionError("LOD uses only the warm-white animated shell strip");
                        }
                        var normal=new org.joml.Vector3f(points[1]).sub(points[0]).cross(new org.joml.Vector3f(points[2]).sub(points[0]));
                        if(normal.dot(center.mul(.25F).sub(boxes.get(face/6).center()))>=0)throw new AssertionError("LOD shells retain inverted winding");
                    }
                }
                return mesh;
            }
        } catch(java.io.IOException exception) {throw new AssertionError(exception);}
    }
    static List<BakedQuad> asset() throws Exception {
        var positions=new ArrayList<float[]>();var uv=new ArrayList<float[]>();var normals=new ArrayList<float[]>();var result=new ArrayList<BakedQuad>();
        int tint=-1;
        try(var reader=new java.io.BufferedReader(new java.io.InputStreamReader(java.util.Objects.requireNonNull(
            ErosionBranchMeshChecks.class.getResourceAsStream("/assets/srps/models/entity/erosion_branch.obj")),java.nio.charset.StandardCharsets.UTF_8))) {
            for(String line;(line=reader.readLine())!=null;) {
                var parts=line.split("\\s+");
                if(parts[0].equals("usemtl"))tint=parts[1].equals("outline")?1:-1;
                if(parts[0].equals("v") || parts[0].equals("vn") || parts[0].equals("vt")) {
                    var point=new float[parts.length-1];for(int i=1;i<parts.length;i++)point[i-1]=Float.parseFloat(parts[i]);
                    (parts[0].equals("v")?positions:parts[0].equals("vt")?uv:normals).add(point);
                } else if(parts[0].equals("f")) {
                    var data=new int[32];
                    for(int i=0;i<4;i++) {
                        var indices=parts[Math.min(i+1,parts.length-1)].split("/");var point=positions.get(Integer.parseInt(indices[0])-1);
                        var texture=uv.get(Integer.parseInt(indices[1])-1);var normal=normals.get(Integer.parseInt(indices[2])-1);int at=i*8;
                        for(int axis=0;axis<3;axis++)data[at+axis]=Float.floatToIntBits(point[axis]);
                        data[at+3]=-1;data[at+4]=Float.floatToIntBits(texture[0]);data[at+5]=Float.floatToIntBits(texture[1]);data[at+6]=0xF000F0;
                        data[at+7]=((byte)(normal[0]*127)&255)|(((byte)(normal[1]*127)&255)<<8)|(((byte)(normal[2]*127)&255)<<16);
                    }
                    result.add(new BakedQuad(data,tint,Direction.UP,null,true));
                }
            }
        }
        return result;
    }
    private static void benchmark() throws Exception {
        var quads=asset();var mesh=new ErosionBranchMesh(quads);var pose=new PoseStack();pose.translate(1,2,3);pose.mulPose(Axis.XP.rotation(.4F));
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        try(var memory=new ByteBufferBuilder(quads.size()*4*36*400)) {
            for(int mode=0;mode<3;mode++) {
                var times=new long[20];var allocations=new long[20];int branches=0;
                for(int frame=0;frame<30;frame++) {
                    var out=new BufferBuilder(memory,VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY);
                    long allocated=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();branches=0;
                    for(int entity=0;entity<100;entity++) {
                        double distance=4+entity*.6;int count=mode==2?ErosionCrackLayer.visibleBranches(4,distance*distance):4;
                        branches+=count;
                        for(int i=0;i<count;i++) {
                            if(mode==0)for(var quad:quads)out.putBulkData(pose.last(),quad,1,1,1,1,0xF000F0,OverlayTexture.NO_OVERLAY);
                            else mesh.render(pose.last(),out,0xF000F0);
                        }
                    }
                    long elapsed=System.nanoTime()-start,bytes=bean.getThreadAllocatedBytes(thread)-allocated;
                    try(var built=out.buildOrThrow()) {
                        if(built.drawState().vertexCount()!=branches*quads.size()*4)throw new AssertionError("All requested branch vertices must be submitted");
                    }
                    if(frame>=10) {times[frame-10]=elapsed;allocations[frame-10]=bytes;}
                }
                java.util.Arrays.sort(times);java.util.Arrays.sort(allocations);
                System.out.printf(java.util.Locale.ROOT,"%s: %d entities, %d branches, %d quads, median %.3f ms, %.3f MiB allocated/frame%n",
                    new String[]{"Vanilla bulk","Cached full detail","Cached distance detail"}[mode],100,branches,branches*quads.size(),times[10]/1e6,allocations[10]/1048576.0);
            }
        }
    }
}
