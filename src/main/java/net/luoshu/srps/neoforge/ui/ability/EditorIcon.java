package net.luoshu.srps.neoforge.ui.ability;

import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLEnvironment;

public enum EditorIcon {
    BACK(stroke(11,6, 1,6, 6,1), stroke(1,6, 6,11)),
    UPGRADE(stroke(6,11, 6,1, 1,6), stroke(6,1, 11,6)),
    ADD(stroke(6,1, 6,11), stroke(1,6, 11,6)),
    FOLDER(stroke(1,10, 1,2, 5,2, 7,4, 11,4, 11,10, 1,10)),
    RECENTER(stroke(1,5, 1,1, 5,1), stroke(7,11, 11,11, 11,7), stroke(4,6, 8,6), stroke(6,4, 6,8)),
    COLLAPSE(stroke(2,1, 6,5, 10,1), stroke(2,11, 6,7, 10,11)),
    CONFIRM(stroke(1,6, 4,9, 11,2)),
    CLOSE(stroke(2,2, 10,10), stroke(2,10, 10,2)),
    CLEAR(stroke(1,6, 5,2, 11,2, 11,10, 5,10, 1,6), stroke(6,4, 9,8), stroke(6,8, 9,4)),
    COMPLETE(stroke(1,11, 7,5), stroke(8,1, 8,5), stroke(6,3, 10,3), stroke(10,7, 10,11), stroke(8,9, 12,9));

    private final int[][] strokes;

    EditorIcon(int[]... strokes) { this.strokes = strokes; }

    private static int[] stroke(int... points) { return points; }

    public Button button(String key) { return apply(new Button(), Texts.component(key)); }

    Button apply(Button button, Component tooltip) {
        button.setText(tooltip).noText();
        button.addClass("editor-icon-action");
        button.style(style -> style.tooltips(tooltip));
        if (FMLEnvironment.dist.isClient()) PathVisuals.actionIcon(button, strokes);
        return button;
    }
}
