package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

final class ErosionCrackPatch {
    record Corner(float u,float v,float[] weights) {}
    record Fragment(int face,List<Corner> corners) {}
    final List<Fragment> fragments;
    ErosionCrackPatch(List<Fragment> fragments) {this.fragments=List.copyOf(fragments);}

    void draw(ErosionCrackLayer.SurfaceVertices vertices,VertexConsumer output,int frame) {
        for(var fragment:fragments) {
            var corners=fragment.corners();
            for(int i=1;i<corners.size()-1;i++) {
                vertex(fragment.face(),corners.getFirst(),vertices,output,frame);
                vertex(fragment.face(),corners.get(i),vertices,output,frame);
                vertex(fragment.face(),corners.get(i+1),vertices,output,frame);
                vertex(fragment.face(),corners.get(i+1),vertices,output,frame);
            }
        }
    }
    private static void vertex(int face,Corner corner,ErosionCrackLayer.SurfaceVertices vertices,VertexConsumer output,int frame) {
        float x=0,y=0,z=0,nx=0,ny=0,nz=0;
        for(int i=0;i<4;i++) {
            int offset=face*24+i*6;float weight=corner.weights()[i];
            x+=vertices.data[offset]*weight;y+=vertices.data[offset+1]*weight;z+=vertices.data[offset+2]*weight;
            nx+=vertices.data[offset+3]*weight;ny+=vertices.data[offset+4]*weight;nz+=vertices.data[offset+5]*weight;
        }
        float length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
        if(length>0) {nx/=length;ny/=length;nz/=length;}
        float u=(.5F+corner.u()*31)/32,v=((frame&7)*32+.5F+corner.v()*31)/256;
        output.addVertex(x+nx*.001F,y+ny*.001F,z+nz*.001F,-1,u,v,OverlayTexture.NO_OVERLAY,LightTexture.FULL_BRIGHT,nx,ny,nz);
    }

    // 从局部落点展开相接表面，统一尺度裁出纸片，再以顶点权重固定到动画模型。
    static final class Mesh {
        private record Position(int x,int y,int z) {
            Position(Vector3f point) {this(Math.round(point.x*10000),Math.round(point.y*10000),Math.round(point.z*10000));}
        }
        private record Edge(int a,int b) {}
        private record Side(int face,int edge) {}
        private record Unfolded(int face,Vector2f[] uv) {}
        private record Bridge(int face,int edge,float from,float to,Vector3f origin) {}
        final Vector3f[][] faces;
        private final int[][] neighbors;
        private final float[] areas;
        private final int[] components;
        private final HashMap<Integer,List<Bridge>> bridges=new HashMap<>();
        private final float size,totalArea;

        Mesh(ErosionCrackLayer.SurfaceVertices vertices,Matrix4f inverse) {
            int count=vertices.count/4;faces=new Vector3f[count][4];neighbors=new int[count][4];areas=new float[count];
            var ids=new HashMap<Position,Integer>();var edges=new HashMap<Edge,List<Side>>();
            var minimum=new Vector3f(Float.POSITIVE_INFINITY);var maximum=new Vector3f(Float.NEGATIVE_INFINITY);
            float total=0;
            for(int face=0;face<count;face++) {
                Arrays.fill(neighbors[face],-1);int[] corners=new int[4];
                for(int vertex=0;vertex<4;vertex++) {
                    int offset=face*24+vertex*6;
                    var point=inverse.transformPosition(new Vector3f(vertices.data[offset],vertices.data[offset+1],vertices.data[offset+2]));
                    faces[face][vertex]=point;minimum.min(point);maximum.max(point);
                    corners[vertex]=ids.computeIfAbsent(new Position(point),key -> ids.size());
                }
                var points=faces[face];
                areas[face]=new Vector3f(points[1]).sub(points[0]).cross(new Vector3f(points[3]).sub(points[0])).length();
                if(areas[face]<1E-8F) {areas[face]=0;continue;}
                total+=areas[face];
                for(int edge=0;edge<4;edge++) {
                    int a=corners[edge],b=corners[(edge+1)%4];
                    edges.computeIfAbsent(new Edge(Math.min(a,b),Math.max(a,b)),key -> new ArrayList<>()).add(new Side(face,edge));
                }
            }
            for(var shared:edges.values())if(shared.size()==2) {
                var a=shared.get(0);var b=shared.get(1);
                neighbors[a.face()][a.edge()]=b.face();neighbors[b.face()][b.edge()]=a.face();
            }
            var extent=maximum.sub(minimum);
            size=count==0?0:Math.max(extent.x,Math.max(extent.y,extent.z))*.34F;totalArea=total;
            components=new int[count];Arrays.fill(components,-1);
            for(int face=0;face<count;face++)if(components[face]<0) {
                var pending=new ArrayDeque<Integer>();pending.add(face);components[face]=face;
                while(!pending.isEmpty())for(int neighbor:neighbors[pending.removeFirst()])
                    if(neighbor>=0 && components[neighbor]<0) {components[neighbor]=face;pending.add(neighbor);}
            }
        }
        ErosionCrackPatch[] scatter(long seed) {
            var random=new Random(seed);var patches=new ErosionCrackPatch[4];
            for(int i=0;i<patches.length;i++) {
                if(totalArea==0) {patches[i]=new ErosionCrackPatch(List.of());continue;}
                float target=random.nextFloat()*totalArea;int face=0;
                while(face<areas.length-1 && (areas[face]==0 || target>=areas[face]))target-=areas[face++];
                patches[i]=wrap(face,random.nextFloat(),random.nextFloat(),random.nextFloat()*(float)(Math.PI*2),size);
            }
            return patches;
        }
        ErosionCrackPatch wrap(int face,float along,float across,float angle,float side) {
            if(side<=0 || areas[face]<1E-8F)return new ErosionCrackPatch(List.of());
            var points=faces[face];var x=new Vector3f(points[1]).sub(points[0]);var y=new Vector3f(points[3]).sub(points[0]);
            var center=new Vector3f(points[0]).fma(along,x).fma(across,y);x.normalize();y.fma(-y.dot(x),x).normalize();
            float cos=(float)Math.cos(angle),sin=(float)Math.sin(angle);var uv=new Vector2f[4];
            for(int i=0;i<4;i++) {
                var delta=new Vector3f(points[i]).sub(center);float u=delta.dot(x),v=delta.dot(y);
                uv[i]=new Vector2f(.5F+(u*cos-v*sin)/side,.5F+(u*sin+v*cos)/side);
            }
            var pending=new ArrayDeque<Unfolded>();pending.add(new Unfolded(face,uv));
            var visited=new boolean[faces.length];visited[face]=true;var fragments=new ArrayList<Fragment>();
            while(!pending.isEmpty()) {
                var current=pending.removeFirst();var clipped=clip(current.uv());
                if(clipped.size()<3)continue;
                fragments.add(new Fragment(current.face(),clipped));
                for(int edge=0;edge<4;edge++) {
                    int neighbor=neighbors[current.face()][edge];
                    if(neighbor<0 || visited[neighbor] || !crosses(current.uv()[edge],current.uv()[(edge+1)%4]))continue;
                    visited[neighbor]=true;pending.add(new Unfolded(neighbor,unfold(current,edge,neighbor,side,faces[current.face()][edge])));
                }
                for(var bridge:bridges.computeIfAbsent(current.face(),this::bridgesFrom)) {
                    if(visited[bridge.face()])continue;
                    var a=current.uv()[bridge.edge()];var b=current.uv()[(bridge.edge()+1)%4];
                    if(!crosses(new Vector2f(a).lerp(b,bridge.from()),new Vector2f(a).lerp(b,bridge.to())))continue;
                    var next=unfold(current,bridge.edge(),bridge.face(),side,bridge.origin());
                    if(clip(next).size()<3)continue;
                    visited[bridge.face()]=true;pending.add(new Unfolded(bridge.face(),next));
                }
            }
            return new ErosionCrackPatch(fragments);
        }
        private List<Bridge> bridgesFrom(int face) {
            var result=new ArrayList<Bridge>();
            if(areas[face]==0)return result;
            var normal=new Vector3f(faces[face][1]).sub(faces[face][0]).cross(new Vector3f(faces[face][3]).sub(faces[face][0])).normalize();
            for(int neighbor=0;neighbor<faces.length;neighbor++) {
                if(components[neighbor]==components[face] || areas[neighbor]==0)continue;
                var otherNormal=new Vector3f(faces[neighbor][1]).sub(faces[neighbor][0])
                    .cross(new Vector3f(faces[neighbor][3]).sub(faces[neighbor][0])).normalize();
                if(normal.dot(otherNormal)<-.01F)continue;
                for(int edge=0;edge<4;edge++) {
                    var start=faces[face][edge];var tangent=new Vector3f(faces[face][(edge+1)%4]).sub(start);
                    float length=tangent.length();tangent.div(length);
                    var inward=center(face).sub(start);inward.fma(-inward.dot(tangent),tangent).normalize();
                    for(int other=0;other<4;other++) {
                        var a=faces[neighbor][other];var b=faces[neighbor][(other+1)%4];
                        if(Math.abs(new Vector3f(b).sub(a).normalize().dot(tangent))<.9999F)continue;
                        float first=new Vector3f(a).sub(start).dot(tangent),last=new Vector3f(b).sub(start).dot(tangent);
                        float from=Math.max(0,Math.min(first,last)),to=Math.min(length,Math.max(first,last));
                        if(to-from<1E-5F)continue;
                        var origin=new Vector3f(a).fma(-first,tangent);var gap=new Vector3f(origin).sub(start);
                        if(gap.length()>size*.25F || gap.dot(inward)>1E-4F)continue;
                        var otherInward=center(neighbor).sub(origin);otherInward.fma(-otherInward.dot(tangent),tangent).normalize();
                        if(inward.dot(otherInward)>.25F || gap.dot(otherInward)<-1E-4F)continue;
                        result.add(new Bridge(neighbor,edge,from/length,to/length,origin));
                    }
                }
            }
            return result;
        }
        private Vector3f center(int face) {
            var center=new Vector3f();for(var point:faces[face])center.add(point);return center.mul(.25F);
        }
        private Vector2f[] unfold(Unfolded parent,int edge,int neighbor,float side,Vector3f origin) {
            var start=faces[parent.face()][edge];var end=faces[parent.face()][(edge+1)%4];
            var tangent=new Vector3f(end).sub(start).normalize();var inward=new Vector3f();
            for(var point:faces[neighbor])inward.add(point);
            inward.mul(.25F).sub(origin);inward.fma(-inward.dot(tangent),tangent).normalize();
            var a=parent.uv()[edge];var direction=new Vector2f(parent.uv()[(edge+1)%4]).sub(a).normalize();
            var center=new Vector2f();for(var point:parent.uv())center.add(point);center.mul(.25F).sub(a);
            float sign=direction.x*center.y-direction.y*center.x>0?-1:1;
            var result=new Vector2f[4];
            for(int i=0;i<4;i++) {
                var delta=new Vector3f(faces[neighbor][i]).sub(start);
                float u=delta.dot(tangent)/side,v=(new Vector3f(faces[neighbor][i]).sub(origin).dot(inward)+origin.distance(start))*sign/side;
                result[i]=new Vector2f(a.x+direction.x*u-direction.y*v,a.y+direction.y*u+direction.x*v);
            }
            return result;
        }
        private static boolean crosses(Vector2f a,Vector2f b) {
            float low=0,high=1;
            for(int axis=0;axis<2;axis++) {
                float start=axis==0?a.x:a.y,delta=(axis==0?b.x:b.y)-start;
                if(Math.abs(delta)<1E-8F) {if(start<0 || start>1)return false;continue;}
                float first=-start/delta,last=(1-start)/delta;
                low=Math.max(low,Math.min(first,last));high=Math.min(high,Math.max(first,last));
            }
            return high-low>1E-6F;
        }
        private static List<Corner> clip(Vector2f[] uv) {
            List<Corner> polygon=new ArrayList<>();
            for(int i=0;i<4;i++) {var weights=new float[4];weights[i]=1;polygon.add(new Corner(uv[i].x,uv[i].y,weights));}
            for(int boundary=0;boundary<4 && !polygon.isEmpty();boundary++) {
                var clipped=new ArrayList<Corner>();var previous=polygon.getLast();float before=distance(previous,boundary);
                for(var current:polygon) {
                    float after=distance(current,boundary);
                    if((before>=0)!=(after>=0)) {
                        float t=before/(before-after);var weights=new float[4];
                        for(int i=0;i<4;i++)weights[i]=previous.weights()[i]+t*(current.weights()[i]-previous.weights()[i]);
                        float u=previous.u()+t*(current.u()-previous.u()),v=previous.v()+t*(current.v()-previous.v());
                        if(boundary<2)u=boundary;else v=boundary-2;
                        clipped.add(new Corner(u,v,weights));
                    }
                    if(after>=0)clipped.add(current);
                    previous=current;before=after;
                }
                polygon=clipped;
            }
            return polygon;
        }
        private static float distance(Corner point,int boundary) {
            return switch(boundary) {case 0 -> point.u();case 1 -> 1-point.u();case 2 -> point.v();default -> 1-point.v();};
        }
    }
}
