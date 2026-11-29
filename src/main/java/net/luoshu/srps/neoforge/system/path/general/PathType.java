package net.luoshu.srps.neoforge.system.path.general;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import java.util.*;
import net.minecraft.resources.ResourceLocation;

public final class PathType implements StringRepresentable {
    public static final ContentRegistry<PathType> REGISTRY=new ContentRegistry<>(PathType::getSerializedName);
    public static final Codec<PathType> CODEC=REGISTRY.codec();
    private final String id;
    private final PathDefinition definition;
    private PathType(String id,PathDefinition definition) {this.id=id;this.definition=definition;}
    public static PathType register(String id,PathDefinition definition) {return REGISTRY.register(new PathType(id,Objects.requireNonNull(definition)));}
    public PathDefinition definition() {return definition;}
    public boolean enabled() {return definition.enabled();}
    public boolean acceptsNodesFrom(PathType owner) {
        return owner==null || owner==this || !definition.abilityAccess().incompatibleNodePaths().contains(owner)
            && !owner.definition.abilityAccess().incompatibleNodePaths().contains(this);
    }
    public void requireEnabled() {if(!enabled())throw Texts.error("srps.path_type.text_1");}
    @Override public String getSerializedName() {return id;}
    public String elementId() {return ContentRegistry.elementId(id);}
    public ResourceLocation resourceId() {return ContentRegistry.resourceId(id);}
    public String displayName() {return definition.label();}
    public static PathType byId(String id) {return REGISTRY.require(id);}
    public static PathType[] values() {return REGISTRY.values().toArray(PathType[]::new);}
    public static List<PathType> enabledValues() {return REGISTRY.values().stream().filter(PathType::enabled).toList();}
    public int ordinal() {return REGISTRY.values().indexOf(this);}
}
