package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.ArrayList;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

final class ErosionBranchMesh implements VertexConsumer {
    private final float[] vertices;
    private final int[] lights;
    private final boolean[] bakedNormals;
    private final Vector3f transformed=new Vector3f();
    private int size;

    ErosionBranchMesh(List<BakedQuad> quads) {
        vertices=new float[quads.size()*32];lights=new int[quads.size()*4];bakedNormals=new boolean[lights.length];
        var pose=new PoseStack().last();
        for(var quad:quads) {
            boolean baked=false;
            for(int i=0;i<4;i++) {baked|=(quad.getVertices()[i*8+7]&0xFFFFFF)!=0;bakedNormals[size+i]=baked;}
            putBulkData(pose,quad,1,1,1,1,0,OverlayTexture.NO_OVERLAY);
        }
    }
    static ErosionBranchMesh outlineLod(List<ErosionBranchClearance.Box> boxes,TextureAtlasSprite sprite) {
        var quads=new ArrayList<BakedQuad>();float height=0;
        for(var box:boxes)height=Math.max(height,box.center().y+box.half().length());
        for(var box:boxes)for(int axis=0;axis<3;axis++)for(int sign:new int[]{-1,1}) {
            var data=new int[32];var normal=new Vector3f(box.axes()[axis]).mul(-sign);
            var origin=new Vector3f(box.center()).fma(sign*box.half().get(axis),box.axes()[axis]);
            int horizontal=(axis+1)%3,vertical=(axis+2)%3;
            for(int i=0;i<4;i++) {
                int corner=sign>0?(4-i)%4:i;float u=corner==1 || corner==2?1:0,v=corner>=2?1:0;
                var point=new Vector3f(origin).fma((u*2-1)*box.half().get(horizontal),box.axes()[horizontal])
                    .fma((v*2-1)*box.half().get(vertical),box.axes()[vertical]);int at=i*8;
                data[at]=Float.floatToIntBits(point.x);data[at+1]=Float.floatToIntBits(point.y);data[at+2]=Float.floatToIntBits(point.z);
                data[at+3]=-1;data[at+4]=Float.floatToIntBits(sprite.getU((24.5F+u*7)/32));
                data[at+5]=Float.floatToIntBits(sprite.getV((.5F+45*Math.clamp(point.y/height,0,1))/48));data[at+6]=0xF000F0;
                data[at+7]=((byte)(normal.x*127)&255)|(((byte)(normal.y*127)&255)<<8)|(((byte)(normal.z*127)&255)<<16);
            }
            quads.add(new BakedQuad(data,1,Direction.getNearest(normal.x,normal.y,normal.z),sprite,false));
        }
        return new ErosionBranchMesh(quads);
    }
    @Override public void addVertex(float x,float y,float z,int color,float u,float v,int overlay,int light,float nx,float ny,float nz) {
        int at=size*8;lights[size++]=light;
        vertices[at]=x;vertices[at+1]=y;vertices[at+2]=z;vertices[at+3]=u;vertices[at+4]=v;
        vertices[at+5]=nx;vertices[at+6]=ny;vertices[at+7]=nz;
    }
    void render(PoseStack.Pose pose,VertexConsumer out,int light) {
        for(int i=0;i<size;i++) {
            int at=i*8;
            pose.pose().transformPosition(vertices[at],vertices[at+1],vertices[at+2],transformed);
            float x=transformed.x,y=transformed.y,z=transformed.z;
            if(bakedNormals[i])pose.normal().transform(vertices[at+5],vertices[at+6],vertices[at+7],transformed);
            else pose.transformNormal(vertices[at+5],vertices[at+6],vertices[at+7],transformed);
            int combined=Math.max(light&65535,lights[i]&65535)|(Math.max(light>>>16,lights[i]>>>16)<<16);
            out.addVertex(x,y,z,-1,vertices[at+3],vertices[at+4],OverlayTexture.NO_OVERLAY,combined,
                transformed.x,transformed.y,transformed.z);
        }
    }
    @Override public VertexConsumer addVertex(float x,float y,float z) {throw new UnsupportedOperationException();}
    @Override public VertexConsumer setColor(int r,int g,int b,int a) {throw new UnsupportedOperationException();}
    @Override public VertexConsumer setUv(float u,float v) {throw new UnsupportedOperationException();}
    @Override public VertexConsumer setUv1(int u,int v) {throw new UnsupportedOperationException();}
    @Override public VertexConsumer setUv2(int u,int v) {throw new UnsupportedOperationException();}
    @Override public VertexConsumer setNormal(float x,float y,float z) {throw new UnsupportedOperationException();}
}
