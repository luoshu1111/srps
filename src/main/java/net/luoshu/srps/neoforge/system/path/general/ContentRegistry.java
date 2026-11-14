package net.luoshu.srps.neoforge.system.path.general;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.*;
import java.util.function.Function;

public final class ContentRegistry<T> {
    private final Map<String,T> entries=new LinkedHashMap<>();
    private final Function<T,String> id;
    private boolean frozen;
    public ContentRegistry(Function<T,String> id) {this.id=Objects.requireNonNull(id);}
    public T register(T value) {
        checkRegistration(value);
        entries.put(id.apply(value),value);
        return value;
    }
    public void checkRegistration(T value) {
        Objects.requireNonNull(value);String key=id.apply(value);
        if(frozen)throw new IllegalStateException("srps.content_registry.text_5");
        if(key==null || !key.matches("([a-z0-9_.-]+:)?[a-z0-9_./-]+"))throw Texts.error("srps.content_registry.text_4", key);
        if(entries.keySet().stream().anyMatch(existing -> resourceId(existing).equals(resourceId(key))))throw Texts.error("srps.content_registry.text_3", key);
    }
    public T require(String key) {
        var value=entries.get(key);
        if(value==null)throw Texts.error("srps.content_registry.text_2", key);
        return value;
    }
    public List<T> values() {return List.copyOf(entries.values());}
    public static String elementId(String id) {
        return java.util.regex.Pattern.compile("[-.:/]").matcher(id).replaceAll(match -> "-"+Integer.toHexString(match.group().charAt(0))+"-");
    }
    public static net.minecraft.resources.ResourceLocation resourceId(String id) {
        return net.minecraft.resources.ResourceLocation.parse(id.contains(":")?id:"srps:"+id);
    }
    public void freeze() {frozen=true;}
    public Codec<T> codec() {
        return codec(Codec.STRING);
    }
    public Codec<T> codec(Codec<String> keys) {
        return keys.flatXmap(key -> {
            var value=entries.get(key);
            return value==null?DataResult.error(() -> Texts.format("srps.content_registry.text_2", key)):DataResult.success(value);
        },value -> entries.get(id.apply(value))==value?DataResult.success(id.apply(value)):DataResult.error(() -> "srps.content_registry.text_1"));
    }
}
