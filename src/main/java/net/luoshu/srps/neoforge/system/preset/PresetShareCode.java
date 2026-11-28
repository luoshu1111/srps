package net.luoshu.srps.neoforge.system.preset;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.*;
import net.luoshu.srps.neoforge.i18n.Texts;

public final class PresetShareCode {
    public static final String PREFIX = "SRPS2:";
    public static final int MAX_LENGTH = 45000;

    private PresetShareCode() {}

    public static String encode(JsonElement value) {
        byte[] json = value.toString().getBytes(StandardCharsets.UTF_8);
        if(json.length>32768)throw Texts.error("srps.path_ability_presets.text_7");
        try {
            var bytes=new ByteArrayOutputStream();
            try(var gzip=new GZIPOutputStream(bytes)) {gzip.write(json);}
            return PREFIX+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
        } catch(IOException error) {throw Texts.error("srps.path_ability_presets.text_10");}
    }

    public static JsonObject decode(String code) {
        if(code==null || code.length()>MAX_LENGTH)throw Texts.error("srps.path_ability_presets.text_9");
        code=code.strip();
        if(!code.startsWith(PREFIX))throw Texts.error("srps.path_ability_presets.text_8");
        byte[] bytes;
        try(var gzip=new GZIPInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(code.substring(PREFIX.length()))))) {
            bytes=gzip.readNBytes(32769);
        } catch(IOException | IllegalArgumentException error) {throw Texts.error("srps.path_ability_presets.text_6");}
        if(bytes.length>32768)throw Texts.error("srps.path_ability_presets.text_7");
        try {
            var json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            checkDepth(json, 0);
            return json;
        } catch (RuntimeException invalid) {
            throw Texts.error("srps.path_ability_presets.text_6");
        }
    }

    private static void checkDepth(JsonElement value,int depth) {
        if(depth>64)throw Texts.error("srps.path_ability_presets.text_6");
        if(value.isJsonArray())value.getAsJsonArray().forEach(child -> checkDepth(child,depth+1));
        if(value.isJsonObject())value.getAsJsonObject().asMap().values().forEach(child -> checkDepth(child,depth+1));
    }
}
