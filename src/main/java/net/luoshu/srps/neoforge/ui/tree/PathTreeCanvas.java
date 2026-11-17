package net.luoshu.srps.neoforge.ui.tree;

import com.lowdragmc.lowdraglib2.gui.ui.elements.GraphView;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;

public final class PathTreeCanvas extends GraphView {
    public static final float TREE_WIDTH=2620;
    private int focusedLevel=1;
    private float branchTop=0,treeWidth=TREE_WIDTH;
    public void branchBounds(float top,float width) {branchTop=top;treeWidth=width;}

    private float lastWidth=-1,lastHeight=-1;
    private final boolean preview;
    public PathTreeCanvas() {this(false);}
    public PathTreeCanvas(boolean preview) {
        this.preview=preview;
        setId("path-tree-canvas");addClass("skill-tree");
        graphViewStyle(s -> s.allowPan(true).allowZoom(true).minScale(.4f).maxScale(1.6f).gridLineColor(0x082E3944).gridAccentColor(0x122E3944));
        contentRoot.setAllowHitTest(false);
        contentRoot.setOverflowVisible(true);
        contentRoot.layout(l -> l.left(0).top(0).width(TREE_WIDTH).height(240));
        if(preview)graphViewStyle(s -> s.allowPan(false).allowZoom(false).minScale(.01f));
    }
    @Override public void screenTick() {if(!preview)super.screenTick();}
    public void focusLevel(int level) {
        focusedLevel=level;
        if(preview) {
            setScale(Math.min(.7f,Math.max(1,getContentHeight())/48));
            setOffsetX(Math.clamp(24+24*(level-1)-getContentWidth()/getScale()/2,-12,Math.max(-12,2424-getContentWidth()/getScale())));
            setOffsetY(124-getContentHeight()/getScale()*.35f);
            refreshContentTransform();return;
        }
        setScale(1);
        setOffsetX(Math.max(0,24+24*(level-1)-getContentWidth()*.35f/getScale()));setOffsetY(124-getContentHeight()*.72f);
        constrain();refreshContentTransform();
    }
    @Override protected void refreshContentTransform() {
        contentRoot.transform(t -> t.pivot(0,0).translate(-getOffsetX()*getScale(),-getOffsetY()*getScale()).scale(getScale()));
    }
    @Override protected void onLayoutChanged() {
        super.onLayoutChanged();
        if(isDisplayed() && getContentHeight()>0 && getContentWidth()>0
            && (lastWidth!=getContentWidth() || lastHeight!=getContentHeight())) {
            boolean initial=lastWidth<0;
            lastWidth=getContentWidth();lastHeight=getContentHeight();
            if(initial || preview)focusLevel(Math.max(1,focusedLevel));
        }
    }
    public void panTo(float x,float y) {setOffsetX(x);setOffsetY(y);constrain();refreshContentTransform();}
    @Override protected void onMouseWheel(UIEvent event) {
        if(!getGraphViewStyle().allowZoom() || !isMouseOverContent(event.x,event.y))return;
        float scale=getScale();
        float next=Math.clamp(scale+event.deltaY*.1f,getGraphViewStyle().minScale(),getGraphViewStyle().maxScale());
        if(next!=scale) {
            var local=getLocalMouse(event.x,event.y);
            float factor=1/scale-1/next;
            setOffsetX(getOffsetX()+(local.x-getContentX())*factor);
            setOffsetY(getOffsetY()+(local.y-getContentY())*factor);
            setScale(next);
            constrain();
        }
        event.stopPropagation();
    }
    private void constrain() {
        float x=Math.clamp(getOffsetX(),-getContentWidth()/getScale(),treeWidth);
        float y=Math.clamp(getOffsetY(),branchTop-getContentHeight()/getScale(),240);
        if(x!=getOffsetX() || y!=getOffsetY()) {setOffsetX(x);setOffsetY(y);refreshContentTransform();}
    }
    @Override protected void onDragSourceUpdate(UIEvent event) {super.onDragSourceUpdate(event);constrain();}
}

