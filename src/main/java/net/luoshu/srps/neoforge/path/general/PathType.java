package net.luoshu.srps.neoforge.path.general;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

// 九种命途的稳定存储标识和显示名称。
public enum PathType implements StringRepresentable {
    DESTRUCTION("destruction", "毁灭"),
    HUNT("hunt", "巡猎"),
    ABUNDANCE("abundance", "丰饶"),
    NIHILITY("nihility", "虚无"),
    PRESERVATION("preservation", "存护"),
    ELATION("elation", "欢愉"),
    VORACITY("voracity", "贪饕"),
    PROPAGATION("propagation", "繁育"),
    TRAILBLAZE("trailblaze", "开拓");

    public static final java.util.List<PathType> ENABLED = java.util.List.of(
        // DESTRUCTION, HUNT, ABUNDANCE, NIHILITY, PRESERVATION, ELATION, VORACITY, PROPAGATION,
        TRAILBLAZE);

    public boolean enabled() { return ENABLED.contains(this); }

    public void requireEnabled() {
        if (!enabled()) throw new IllegalArgumentException("此命途暂时停用，正在重构");
    }

    public static final Codec<PathType> CODEC = StringRepresentable.fromEnum(PathType::values);

    private final String id;
    private final String displayName;

    PathType(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public static PathType byId(String id) {
        for (PathType path : values()) {
            if (path.id.equals(id)) return path;
        }
        throw new IllegalArgumentException("Unknown path: " + id);
    }
}
