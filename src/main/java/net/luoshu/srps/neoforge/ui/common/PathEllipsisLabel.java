package net.luoshu.srps.neoforge.ui.common;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.utils.TextUtilities;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

public final class PathEllipsisLabel extends Label {
    private boolean fitting;

    @Override public void recompute() {
        if(fitting)return;
        if(!LDLib2.isClient()) {super.recompute();return;}
        var original=getText();
        fitting=true;
        try {
            var font=getFont();
            var styled=TextUtilities.withFont(original,getTextStyle().font());
            int width=(int)Math.max(0,getContentWidth()*font.lineHeight/getTextStyle().fontSize());
            if(font.width(styled)>width) {
                var suffix=TextUtilities.withFont(Component.literal("..."),getTextStyle().font());
                var shortened=Component.empty();
                if(width>=font.width(suffix)) {
                    font.substrByWidth(styled,width-font.width(suffix)).visit((style,text) -> {
                        shortened.append(Component.literal(text).withStyle(style));
                        return Optional.empty();
                    },Style.EMPTY);
                    shortened.append(suffix);
                }
                super.setText(shortened);
            }
            super.recompute();
        } finally {
            super.setText(original);
            fitting=false;
        }
    }
}
