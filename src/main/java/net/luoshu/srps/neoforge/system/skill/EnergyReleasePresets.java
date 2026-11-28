package net.luoshu.srps.neoforge.system.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets;
import net.luoshu.srps.neoforge.system.preset.PresetShareCode;
import net.minecraft.server.level.ServerPlayer;

public record EnergyReleasePresets(List<Entry> entries) {
    public static final int LIMIT = 8;
    public static final EnergyReleasePresets EMPTY = new EnergyReleasePresets(List.of());

    public record Entry(String name, EnergyReleaseSettings settings) {
        private static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(Entry::name),
            EnergyReleaseSettings.CODEC.fieldOf("energy_release").forGetter(Entry::settings)
        ).apply(i, Entry::new));

        public Entry {
            PathAbilityPresets.name(name);
            if (!settings.valid()) throw Texts.error("srps.energy_config.invalid");
        }

        public String share() {
            var json = CODEC.encodeStart(JsonOps.INSTANCE, this).getOrThrow().getAsJsonObject();
            json.addProperty("version", 2);
            return PresetShareCode.encode(json);
        }

        public static Entry readShare(String code) {
            var json = PresetShareCode.decode(code);
            if (!json.has("version") || Codec.intRange(2, 2).parse(JsonOps.INSTANCE, json.get("version")).result().isEmpty())
                throw Texts.error("srps.path_ability_presets.text_6");
            var entry = CODEC.parse(JsonOps.INSTANCE, json).result()
                .orElseThrow(() -> Texts.error("srps.path_ability_presets.text_6"));
            if (!new EnergyPathGrid().appendPath(entry.settings.path())) throw Texts.error("srps.energy_config.invalid_path");
            return entry;
        }
    }

    public static final Codec<EnergyReleasePresets> CODEC = Entry.CODEC.sizeLimitedListOf(LIMIT)
        .xmap(EnergyReleasePresets::new, EnergyReleasePresets::entries);

    public EnergyReleasePresets {
        entries = List.copyOf(entries);
        if (entries.size() > LIMIT) throw Texts.error("srps.energy_preset.limit", LIMIT);
        var names = new HashSet<String>();
        for (var entry : entries) {
            if (!names.add(entry.name)) throw Texts.error("srps.path_ability_presets.text_2");
        }
    }

    public Entry get(String name) {
        return entries.stream().filter(entry -> entry.name.equals(name)).findFirst()
            .orElseThrow(() -> Texts.error("srps.path_ability_presets.text_1"));
    }

    public static String store(ServerPlayer player, String name, EnergyReleaseSettings settings) {
        var entries = new ArrayList<>(player.getData(SrpsPathData.ENERGY_RELEASE_PRESETS).entries);
        if (name.isBlank()) name = PathAbilityPresets.nextName(entries.stream().map(Entry::name).collect(Collectors.toSet()));
        entries.add(new Entry(name, settings));
        player.setData(SrpsPathData.ENERGY_RELEASE_PRESETS, new EnergyReleasePresets(entries));
        return name;
    }

    public static void delete(ServerPlayer player, String name) {
        var before = player.getData(SrpsPathData.ENERGY_RELEASE_PRESETS);
        var updated = new ArrayList<>(before.entries);
        updated.remove(before.get(name));
        player.setData(SrpsPathData.ENERGY_RELEASE_PRESETS, new EnergyReleasePresets(updated));
    }

    public static Optional<String> apply(ServerPlayer player, Entry target, Optional<EnergyReleaseSettings> backup) {
        if (!player.getData(SrpsPathData.ENERGY_RELEASE_PRESETS).get(target.name).equals(target))
            throw Texts.error("srps.preset.selection_changed");
        var saved = backup.map(settings -> store(player, "", settings));
        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, target.settings);
        return saved;
    }
}
