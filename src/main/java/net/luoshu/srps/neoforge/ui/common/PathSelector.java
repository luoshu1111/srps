package net.luoshu.srps.neoforge.ui.common;

import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;

// 为参数与预设下拉框统一根层弹出列表和选中状态。
public final class PathSelector<T> extends Selector<T> {
    public PathSelector() {
        addClass("path-selector");
        getStyle().backgroundTexture(null);
        buttonIcon.addClass("path-selector-arrow");buttonIcon.getStyle().backgroundTexture(null);
        display.addClass("path-selector-display");
        display.layout(l -> l.paddingAll(0).paddingLeft(4).paddingRight(4));
        dialog.addClass("path-selector-popup");
        dialog.getStyle().backgroundTexture(null);
        listView.layout(l -> l.paddingAll(0));
        scrollerView.viewPort.layout(l -> l.paddingAll(0));
        selectorStyle(s -> s.focusOverlay(com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture.EMPTY)
            .maxItemCount(4).scrollerViewHeight(64).closeAfterSelect(true).showOverlay(true));
        scrollerView.scrollerStyle(s -> s.scrollerViewStyle(3));
        dialog.style(s -> s.zIndex(PathUiLayers.DROPDOWN));
    }

    @Override protected void updateDialogPosition() {
        super.updateDialogPosition();
        if(getModularUI()==null || getSizeWidth()<=0)return;
        var root=getModularUI().ui.rootElement;
        var left=root.worldToLocal(localToWorld(new org.joml.Vector2f(getPositionX(),getPositionY())));
        var right=root.worldToLocal(localToWorld(new org.joml.Vector2f(getPositionX()+getSizeWidth(),getPositionY())));
        float scale=left.distance(right)/getSizeWidth();
        dialog.transform(t -> t.pivot(0,0).scale(scale));
    }

    @Override public Selector<T> setValue(T value,boolean notify) {
        super.setValue(value,notify);
        candidateButtons.forEach((candidate,button) -> {
            button.addClass("path-selector-option-overlay");
            button.buttonStyle(s -> s.baseTexture(null).hoverTexture(null).pressedTexture(null));
            if(java.util.Objects.equals(candidate,value))button.addClass("selected-option");
            else button.removeClass("selected-option");
        });
        return this;
    }
}
