package net.luoshu.srps.neoforge.i18n;

import java.util.*;
import net.minecraft.network.chat.*;
import com.google.gson.JsonParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import net.minecraft.network.chat.contents.TranslatableContents;

public final class Texts {
    private static final Map<String,String> FALLBACKS=loadFallbacks();
    private Texts() {}

    public static MutableComponent component(String key, Object... arguments) {
        return Component.translatableWithFallback(key,FALLBACKS.get(key), Arrays.stream(arguments).map(value ->
            value instanceof String text && FALLBACKS.containsKey(text) ? component(text) : value).toArray());
    }

    public static String resolve(String key) {return component(key).getString();}
    public static String format(String key, Object... arguments) {return component(key, arguments).getString();}
    public static MutableComponent component(Component value) {return value.copy();}
    public static Component list(String separator, Iterable<String> keys) {
        var result=Component.empty();
        boolean first=true;
        for(var key:keys) {
            if(!first)result.append(separator);
            result.append(component(key));first=false;
        }
        return result;
    }
    public static List<Component> lines(String... keys) {
        return Arrays.stream(keys).<Component>map(Texts::component).toList();
    }

    public static String join(String separator, Iterable<String> keys) {return list(separator,keys).getString();}

    public static IllegalArgumentException error(String key, Object... arguments) {
        return new LocalizedException(component(key, arguments));
    }

    public static Component message(Throwable error) {
        return error instanceof LocalizedException localized ? localized.message
            : error.getMessage()!=null && FALLBACKS.containsKey(error.getMessage()) ? component(error.getMessage()) : component("srps.error.operation_failed");
    }

    private static Map<String,String> loadFallbacks() {
        var entries=new LinkedHashMap<String,String>();
        for(var language:List.of("zh_cn","en_us")) {
            try(var stream=Texts.class.getResourceAsStream("/assets/srps/lang/"+language+".json")) {
                if(stream==null)throw new IllegalStateException(language);
                var json=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
                json.entrySet().forEach(entry -> entries.put(entry.getKey(),entry.getValue().getAsString()));
            } catch(IOException error) {throw new ExceptionInInitializerError(error);}
        }
        return Map.copyOf(entries);
    }

    private static final class LocalizedException extends IllegalArgumentException {
        private final Component message;
        private LocalizedException(Component message) {
            super(((TranslatableContents)message.getContents()).getKey());
            this.message=message;
        }
    }
}
