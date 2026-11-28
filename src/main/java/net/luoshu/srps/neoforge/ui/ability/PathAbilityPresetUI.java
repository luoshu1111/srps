package net.luoshu.srps.neoforge.ui.ability;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.List;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets;
import net.luoshu.srps.neoforge.ui.common.PresetPanel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class PathAbilityPresetUI {
    private PathAbilityPresetUI() {}

    public static UIElement create(Player player, PathType path, Component[] message, UIElement root) {
        return PresetPanel.create(player, message, root, Texts.component(path.displayName()), 16, "srps.preset.replace_warning", new PresetPanel.Library() {
            public List<String> names() { return PathAbilityPresets.names(player, path); }
            public String save(ServerPlayer server, String name, CompoundTag request) {
                return PathAbilityPresets.store(server, path, name, PathAbilityPresets.capture(server, path));
            }
            public String importCode(ServerPlayer server, String name, String code) {
                return PathAbilityPresets.importShare(server, path, name, code);
            }
            public String share(ServerPlayer server, String name) { return PathAbilityPresets.share(server, path, name); }
            public void delete(ServerPlayer server, String name) { PathAbilityPresets.delete(server, path, name); }
            public PresetPanel.Apply prepare(ServerPlayer server, String name, CompoundTag response) {
                var target = PathAbilityPresets.prepare(server, path, name);
                response.putInt("nodes", target.skippedNodes());
                response.putInt("edges", target.skippedEdges());
                response.putInt("rules", target.skippedRules());
                return (backup, request, result) -> PathAbilityPresets.applyConfirmed(server, path, target, backup);
            }
        });
    }
}
