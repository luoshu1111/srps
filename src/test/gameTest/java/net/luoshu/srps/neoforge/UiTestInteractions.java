package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.ui.tree.PathTreeCanvas;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.GraphView;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import java.util.Arrays;

public final class UiTestInteractions {
    private static int panAttempts;
    private UiTestInteractions() {}
    static void resetPan() {panAttempts=0;}
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
    static UIElement element(ModularUIContainerScreen screen,String id) {
        return screen.getMenu().getModularUI().select("#"+id).findFirst().orElseThrow(() -> new IllegalStateException("Missing exclusive UI element "+id));
    }
    private static PathTreeCanvas tree(ModularUIContainerScreen screen) {return (PathTreeCanvas)element(screen,"path-tree-canvas");}
    private static GraphView canvas(ModularUIContainerScreen screen) {
        return screen.getMenu().getModularUI().select("#ability-canvas").findFirst().map(e -> (GraphView)e).orElseGet(() -> tree(screen));
    }
    static boolean ensureVisible(ModularUIContainerScreen screen,String[] ids) {
        var topLeft=canvasPoint(screen,0,0);var bottomRight=canvasPoint(screen,1,1);
        float left=topLeft.x+14,top=topLeft.y+14,right=bottomRight.x-14,bottom=bottomRight.y-14;
        float minX=Float.MAX_VALUE,minY=Float.MAX_VALUE,maxX=-Float.MAX_VALUE,maxY=-Float.MAX_VALUE;
        for(var id:ids) {
            var point=center(screen,element(screen,id));minX=Math.min(minX,point.x);maxX=Math.max(maxX,point.x);minY=Math.min(minY,point.y);maxY=Math.max(maxY,point.y);
        }
        if(minX>=left && maxX<=right && minY>=top && maxY<=bottom)return true;
        require(++panAttempts<=60,"Cannot bring "+Arrays.toString(ids)+" into canvas");
        var canvas=canvas(screen);float minimum=canvas instanceof PathTreeCanvas?.4f:.35f;
        if((maxX-minX>right-left || maxY-minY>bottom-top) && canvas.getScale()>minimum+.001f) {
            var point=canvasPoint(screen,.9f,.85f);hover(screen,point);screen.mouseScrolled(point.x,point.y,0,-1);return false;
        }
        float dx=minX<left?left-minX:maxX>right?right-maxX:0,dy=minY<top?top-minY:maxY>bottom?bottom-maxY:0;
        dx=Math.clamp(dx,-50,50);dy=Math.clamp(dy,-50,50);
        var from=canvasPoint(screen,.5f,.5f);drag(screen,from,new Vector2f(from).add(dx,dy),2);return false;
    }
    private static Vector2f rendered(ModularUIContainerScreen screen,Vector2f local) {
        var point=screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new Vector3f(local.x,local.y,0));return new Vector2f(point.x,point.y);
    }
    static Vector2f center(ModularUIContainerScreen screen,UIElement element) {
        return rendered(screen,element.localToWorld(new Vector2f(element.getPositionX()+element.getSizeWidth()/2,element.getPositionY()+element.getSizeHeight()/2)));
    }
    private static Vector2f canvasPoint(ModularUIContainerScreen screen,float x,float y) {
        var canvas=canvas(screen);return rendered(screen,canvas.localToWorld(new Vector2f(canvas.getContentX()+canvas.getContentWidth()*x,canvas.getContentY()+canvas.getContentHeight()*y)));
    }
    static void hover(ModularUIContainerScreen screen,Vector2f point) {
        var ui=screen.getMenu().getModularUI();var local=new Matrix4f(ui.getLastDrawPose()).invert().transformPosition(new Vector3f(point.x,point.y,0));
        screen.mouseMoved(point.x,point.y);ui.refreshHoveredElement(local.x,local.y);
    }
    static void click(ModularUIContainerScreen screen,String id) {
        click(screen,element(screen,id));
    }
    static void click(ModularUIContainerScreen screen,UIElement element) {
        var point=center(screen,element);hover(screen,point);screen.mouseClicked(point.x,point.y,0);screen.mouseReleased(point.x,point.y,0);
    }
    private static void drag(ModularUIContainerScreen screen,Vector2f from,Vector2f to,int button) {
        hover(screen,from);screen.mouseClicked(from.x,from.y,button);var previous=new Vector2f(from);
        for(int i=1;i<=8;i++) {
            var point=new Vector2f(from).lerp(to,i/8f);hover(screen,point);screen.mouseDragged(point.x,point.y,button,point.x-previous.x,point.y-previous.y);previous=point;
        }
        hover(screen,to);screen.mouseReleased(to.x,to.y,button);
    }
}
