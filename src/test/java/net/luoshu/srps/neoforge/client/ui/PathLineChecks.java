package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.client.utils.RenderBufferUtils;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.joml.Vector2f;

// 对照依赖原实现检查线段端点、宽度和渐变颜色。
public final class PathLineChecks {
    public static void main(String[] args) {
        var random=new java.util.Random(64);
        for(int i=0;i<4096;i++) {
            float x=random.nextFloat()*2000-500,y=random.nextFloat()*1500-500;
            float ex=i%4==0?x:random.nextFloat()*2000-500,ey=i%4==1?y:random.nextFloat()*1500-500;
            if(i%4==2) {ex=x;ey=y;}
            float width=.4f+random.nextFloat()*1.2f;
            int start=random.nextInt(),end=random.nextInt();
            var oldVertices=new ArrayList<float[]>();var newVertices=new ArrayList<float[]>();
            var pose=new PoseStack();
            RenderBufferUtils.drawColorLines(pose,consumer(oldVertices),List.of(new Vector2f(x,y),new Vector2f(ex,ey)),start,end,width);
            PathVisuals.lineVertices(consumer(newVertices),pose.last().pose(),x,y,ex,ey,width,start,end);
            if(oldVertices.isEmpty()) {
                if(!newVertices.isEmpty())throw new AssertionError("Zero-length line gained geometry");
                continue;
            }
            if(oldVertices.size()!=5 || newVertices.size()!=4)throw new AssertionError("Unexpected vertex count");
            int[] mapping={1,3,4,2};
            for(int v=0;v<4;v++)for(int c=0;c<7;c++)
                if(Math.abs(oldVertices.get(mapping[v])[c]-newVertices.get(v)[c])>.0001f)
                    throw new AssertionError("Line geometry/color mismatch at "+i+":"+v+":"+c);
        }
        System.out.println("Path line checks passed: 4096 horizontal, vertical, diagonal and zero-length lines match LDLib2 geometry/colors.");
    }
    private static VertexConsumer consumer(List<float[]> vertices) {
        return (VertexConsumer)Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),new Class<?>[]{VertexConsumer.class},(proxy,method,args) -> {
            if(method.getName().equals("addVertex")) {
                int offset=args.length==4?1:0;
                vertices.add(new float[]{(float)args[offset],(float)args[offset+1],(float)args[offset+2],0,0,0,0});
            } else if(method.getName().equals("setColor")) {
                var vertex=vertices.getLast();
                if(args.length==1) {
                    int color=(int)args[0];vertex[3]=(color>>16&255)/255f;vertex[4]=(color>>8&255)/255f;
                    vertex[5]=(color&255)/255f;vertex[6]=(color>>>24)/255f;
                } else for(int c=0;c<4;c++)vertex[3+c]=((Number)args[c]).floatValue();
            }
            return proxy;
        });
    }
}
