package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.*;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.render.entity.TransfiguredBlockRenderer.Mesh;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

final class StationaryBlockBatch {
    private static final Map<RenderType,Long2ObjectOpenHashMap<Section>> layers=new IdentityHashMap<>();
    private static ClientLevel level;
    private static Vec3 camera;
    private static boolean active;

    private static final class Section {
        final BlockPos origin;
        Mesh[] meshes=new Mesh[16];
        int[] versions=new int[16];
        double[] positions=new double[48];
        int count,previousCount,stable;
        boolean changed;
        VertexBuffer buffer;
        Section(BlockPos pos) {origin=SectionPos.of(pos).origin();}
        void add(Mesh mesh,double x,double y,double z) {
            if(count==meshes.length) {
                meshes=Arrays.copyOf(meshes,count*2);
                positions=Arrays.copyOf(positions,count*6);versions=Arrays.copyOf(versions,count*2);
            }
            int i=count*3;
            if(meshes[count]!=mesh || versions[count]!=mesh.version || positions[i]!=x || positions[i+1]!=y || positions[i+2]!=z) {
                meshes[count]=mesh;versions[count]=mesh.version;positions[i]=x;positions[i+1]=y;positions[i+2]=z;changed=true;
            }
            count++;
        }
        void close() {if(buffer!=null) {buffer.close();buffer=null;}}
        void draw(RenderType type) {
            if(changed || count!=previousCount) {close();stable=0;}
            else stable++;
            if(buffer==null && stable>=2 && count>=8) {
                int vertices=0;
                for(int i=0;i<count;i++)vertices+=meshes[i].size;
                try(var memory=new ByteBufferBuilder(vertices*type.format().getVertexSize())) {
                    var builder=new BufferBuilder(memory,type.mode(),type.format());
                    emit(builder,null,origin.getX(),origin.getY(),origin.getZ());
                    buffer=new VertexBuffer(VertexBuffer.Usage.STATIC);
                    buffer.bind();buffer.upload(builder.buildOrThrow());VertexBuffer.unbind();
                }
            }
            if(buffer==null) {
                var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
                emit(buffers.getBuffer(type),buffers,camera.x,camera.y,camera.z);
            } else {
                type.setupRenderState();
                try {
                    var shader=RenderSystem.getShader();
                    if(shader!=null && shader.CHUNK_OFFSET!=null) {
                        shader.CHUNK_OFFSET.set((float)(origin.getX()-camera.x),(float)(origin.getY()-camera.y),(float)(origin.getZ()-camera.z));
                        try {
                            buffer.bind();buffer.drawWithShader(RenderSystem.getModelViewMatrix(),RenderSystem.getProjectionMatrix(),shader);
                        } finally {shader.CHUNK_OFFSET.set(0F,0F,0F);}
                    } else {
                        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
                        emit(buffers.getBuffer(type),buffers,camera.x,camera.y,camera.z);
                    }
                } finally {VertexBuffer.unbind();type.clearRenderState();}
            }
            if(count<previousCount)Arrays.fill(meshes,count,previousCount,null);
            previousCount=count;count=0;changed=false;
        }
        void emit(VertexConsumer out,MultiBufferSource buffers,double x,double y,double z) {
            var pose=new PoseStack().last();
            for(int i=0;i<count;i++) {
                int at=i*3;
                pose.pose().translation((float)(positions[at]-x),(float)(positions[at+1]-y),(float)(positions[at+2]-z));
                var mesh=meshes[i];
                if(buffers==null || mesh.batch==null || !mesh.batch.enqueue(pose,buffers))mesh.render(pose,out);
            }
        }
    }

    static void clear() {
        for(var sections:layers.values())for(var section:sections.values())section.close();
        layers.clear();level=null;active=false;
    }
    static void begin(ClientLevel next,Camera eye) {
        if(next!=level) {clear();level=next;}
        camera=eye.getPosition();active=true;
    }
    static boolean enqueue(TransfiguredBlockEntity entity,BlockPos offset,List<Mesh> meshes,PoseStack.Pose pose,MultiBufferSource buffers) {
        if(!active || level!=entity.level()
            || buffers!=Minecraft.getInstance().renderBuffers().bufferSource()
            || (pose.pose().properties() & Matrix4fc.PROPERTY_TRANSLATION)==0)return false;
        double x=entity.getX()+offset.getX()-.5,y=entity.getY()+offset.getY(),z=entity.getZ()+offset.getZ()-.5;
        if(Math.abs(pose.pose().m30()-(entity.getX()-camera.x))>1e-4 || Math.abs(pose.pose().m31()-(entity.getY()-camera.y))>1e-4
            || Math.abs(pose.pose().m32()-(entity.getZ()-camera.z))>1e-4)return false;
        var pos=entity.blockPosition().offset(offset);
        long key=SectionPos.asLong(pos);
        for(int i=0;i<meshes.size();i++) {
            var mesh=meshes.get(i);
            var sections=layers.computeIfAbsent(mesh.type,layer -> new Long2ObjectOpenHashMap<>());
            var section=sections.get(key);
            if(section==null) {section=new Section(pos);sections.put(key,section);}
            section.add(mesh,x,y,z);
        }
        return true;
    }
    static void flush() {
        active=false;
        for(var layer:layers.entrySet()) {
            var iterator=layer.getValue().values().iterator();
            while(iterator.hasNext()) {
                var section=iterator.next();
                if(section.count==0) {section.close();iterator.remove();}
                else section.draw(layer.getKey());
            }
        }
    }
    private StationaryBlockBatch() {}
}
