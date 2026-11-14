package net.luoshu.srps.neoforge.i18n;

import com.google.gson.stream.JsonReader;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePathScanner;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.tools.ToolProvider;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;

public final class LocalizationChecks {
    private static final Path LANG=Path.of("src/main/resources/assets/srps/lang");
    private static final Pattern PLACEHOLDER=Pattern.compile("%%|%(?:(\\d+)\\$)?s");
    private static final Pattern PROSE=Pattern.compile("[A-Za-z]{2,} [A-Za-z]{2,}");
    private static final Pattern TEXT_KEY=Pattern.compile("srps\\.(?:.*\\.(?:text|format)_\\d+|parameter\\..+|unit\\..+|error\\..+|theme\\..+|test\\..+|command\\..+|node\\..+|trigger\\..+)");

    public static void main(String[] args) throws Exception {
        var source=read(LANG.resolve("zh_cn.json"));
        var fallback=read(LANG.resolve("en_us.json"));
        require(source.keySet().equals(fallback.keySet()),"language_key_parity");
        source.forEach((key,value) -> require(parameters(value).equals(parameters(fallback.get(key))),"placeholder_parity:"+key));
        scan(source);
        components(source);
        net.luoshu.srps.neoforge.registry.SrpsRegistries.bootstrapContent();
        for(var path:net.luoshu.srps.neoforge.system.path.general.PathType.values()) {
            var milestones=path.definition().milestones().stream().map(value ->
                new net.luoshu.srps.neoforge.ui.tree.PathSkillTreeUI.Node(value.level(),value.title(),value.description())).toList();
            for(int level:java.util.List.of(1,10,20,50,100))
                require(!net.luoshu.srps.neoforge.ui.tree.PathSkillTreeUI.describe(path,level,level,true,milestones).contains("srps."),"rendered_tree:"+path.getSerializedName());
        }
        for(var kind:net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Kind.availableTypes()) {
            var node=net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Node.module("localization",kind,0,0);
            for(var value:java.util.List.of(node.label(),kind.definition().summary(node),kind.definition().configurable()?kind.definition().parameterText(node):""))
                require(!Texts.resolve(value).contains("srps."),"rendered_node:"+kind.getSerializedName());
        }
        net.luoshu.srps.neoforge.ui.AbilityParameterFeedbackChecks.run();
        net.luoshu.srps.neoforge.system.path.general.ability.PathNodeRegistrationChecks.run();
        net.luoshu.srps.neoforge.system.path.general.ability.ContentExtensionChecks.run();
        for(var name:net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityPresets.trialPresets().keySet())
            net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets.name(name);
        System.out.println("localization_checks_passed:"+source.size());
    }

    private static Map<String,String> read(Path path) throws Exception {
        var entries=new LinkedHashMap<String,String>();
        try(var reader=new JsonReader(Files.newBufferedReader(path))) {
            reader.beginObject();
            while(reader.hasNext()) {
                var key=reader.nextName();var value=reader.nextString();
                require(entries.putIfAbsent(key,value)==null,"duplicate_key:"+key);
                require(!value.isBlank(),"empty_translation:"+key);
                parameters(value);
            }
            reader.endObject();
        }
        return entries;
    }

    private static Set<Integer> parameters(String value) {
        var parameters=new java.util.HashSet<Integer>();
        int automatic=0;
        for(int offset=0;(offset=value.indexOf('%',offset))>=0;) {
            var matcher=PLACEHOLDER.matcher(value);matcher.region(offset,value.length());
            require(matcher.lookingAt(),"invalid_placeholder:"+value);
            if(!matcher.group().equals("%%"))parameters.add(matcher.group(1)==null?++automatic:Integer.parseInt(matcher.group(1)));
            offset=matcher.end();
        }
        return parameters;
    }

    private static void scan(Map<String,String> translations) throws Exception {
        java.util.List<Path> paths;
        try(var files=Files.walk(Path.of("src"))) {
            paths=files.filter(path -> path.toString().endsWith(".java")).toList();
        }
        try(var files=Files.walk(Path.of("src"))) {
            for(var path:files.filter(Files::isRegularFile).filter(path -> !path.toString().replace('\\','/').contains("/lang/"))
                .filter(path -> path.toString().matches(".*\\.(java|json|lss|xml|properties|toml|mcmeta|vert|frag)$")).toList())
                require(Files.readString(path).codePoints().noneMatch(value -> Character.UnicodeScript.of(value)==Character.UnicodeScript.HAN),"source_han:"+path);
        }
        var compiler=ToolProvider.getSystemJavaCompiler();
        try(var files=compiler.getStandardFileManager(null,null,java.nio.charset.StandardCharsets.UTF_8)) {
            var task=(JavacTask)compiler.getTask(null,files,null,java.util.List.of("-proc:none"),null,files.getJavaFileObjectsFromPaths(paths));
            for(var unit:task.parse()) {
                boolean production=unit.getSourceFile().getName().replace('\\','/').contains("src/main/");
                new TreePathScanner<Void,Void>() {
                    @Override public Void visitLiteral(LiteralTree node,Void ignored) {
                        if(node.getValue() instanceof String value) {
                            require(value.codePoints().noneMatch(c -> Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN),"escaped_han:"+unit.getSourceFile().getName());
                            boolean command=unit.getSourceFile().getName().replace('\\','/').endsWith("/command/PathCommands.java")
                                && getCurrentPath().getParentPath().getLeaf() instanceof VariableTree variable && variable.getName().contentEquals("OPEN_UI");
                            if(production && !command)require(!PROSE.matcher(value).find(),"source_prose:"+unit.getSourceFile().getName()+":"+value);
                            if(TEXT_KEY.matcher(value).matches())require(translations.containsKey(value),"missing_key:"+value);
                        }
                        return super.visitLiteral(node,ignored);
                    }
                    @Override public Void visitMethodInvocation(MethodInvocationTree node,Void ignored) {
                        String method=node.getMethodSelect().toString();
                        if(production && (method.endsWith(".sendCommand") || method.endsWith(".literal") || method.endsWith(".fieldOf")
                            || method.endsWith(".optionalFieldOf") || method.endsWith(".sendMessage") || method.endsWith(".onMessage") || method.endsWith(".setId"))) {
                            if(!node.getArguments().isEmpty()) {
                                var argument=node.getArguments().getFirst();
                                require(!argument.toString().contains("Texts."),"localized_protocol:"+method);
                                if(argument instanceof LiteralTree literal && literal.getValue() instanceof String value)
                                    require(!translations.containsKey(value),"translation_key_in_protocol:"+method+":"+value);
                            }
                        }
                        if(production && (method.endsWith(".setText") || method.endsWith(".setTitle") || method.endsWith(".translation") || method.endsWith(".translatable"))) {
                            if(!node.getArguments().isEmpty() && node.getArguments().getFirst() instanceof LiteralTree literal && literal.getValue() instanceof String value)
                                require(value.chars().noneMatch(Character::isLetter) || translations.containsKey(value) || Language.getInstance().has(value),"display_literal:"+value);
                        }
                        return super.visitMethodInvocation(node,ignored);
                    }
                }.scan(unit,null);
            }
        }
    }

    private static void components(Map<String,String> translations) {
        var original=Language.getInstance();
        try {
            var label=Texts.component("srps.parameter.number");
            var message=Texts.message(Texts.error("srps.ability_node_tooltip.text_6","srps.parameter.number"));
            require(message.getContents() instanceof TranslatableContents,"exception_component");
            var decoded=message.copy();
            require(((TranslatableContents)decoded.getContents()).getArgs()[0] instanceof Component,"nested_translation_argument");
            Language.inject(language(translations,original));
            require(label.getString().equals(translations.get("srps.parameter.number")),"source_language");
            var alternative=new LinkedHashMap<>(translations);
            alternative.put("srps.parameter.number","N");
            alternative.put("srps.ability_node_tooltip.text_6","[%s]");
            Language.inject(language(alternative,original));
            require(label.getString().equals("N"),"reload_cached_component");
            require(decoded.getString().equals("[N]"),"nested_component_translation");
            require(Texts.component("srps.ability_node_tooltip.text_7",25).getString().contains("25%"),"escaped_percent");
            for(var entry:translations.entrySet()) {
                int count=parameters(entry.getValue()).stream().mapToInt(Integer::intValue).max().orElse(0);
                var values=new Object[count];java.util.Arrays.fill(values,7);
                var rendered=Texts.component(entry.getKey(),values).getString();
                require(!rendered.contains("%s") && !rendered.matches("(?s).*%\\d+\\$s.*"),"unresolved_arguments:"+entry.getKey());
            }
        } finally {Language.inject(original);}
    }

    private static Language language(Map<String,String> translations,Language original) {
        return new Language() {
            @Override public String getOrDefault(String key,String fallback) {return translations.getOrDefault(key,fallback);}
            @Override public boolean has(String key) {return translations.containsKey(key);}
            @Override public boolean isDefaultRightToLeft() {return false;}
            @Override public FormattedCharSequence getVisualOrder(FormattedText text) {return original.getVisualOrder(text);}
        };
    }

    private static void require(boolean condition,String id) {if(!condition)throw new AssertionError(id);}
}
