package net.luoshu.srps.neoforge.client.ui;

import java.util.LinkedHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

final class ItemTooltipCache<K, V> {
    private final LinkedHashMap<K, V> panels = new LinkedHashMap<>(16, .75f, true);
    private final Function<K, V> build;
    private final Consumer<V> dispose;

    ItemTooltipCache(Function<K, V> build, Consumer<V> dispose) {
        this.build = build;
        this.dispose = dispose;
    }

    V get(K key) {
        var panel = panels.computeIfAbsent(key, build);
        if (panels.size() > 12) dispose.accept(panels.pollFirstEntry().getValue());
        return panel;
    }

    void clear() {
        panels.values().forEach(dispose);
        panels.clear();
    }
}
