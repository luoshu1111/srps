package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.style.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.registry.SrpsUiThemes;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;

public final class PathUiSkin {
    public enum Surface {
        PAGE_FRAME("path-page-frame"), PANEL_FRAME("path-panel-frame"), BUTTON_FRAME("path-button-frame");

        private final String styleClass;

        Surface(String styleClass) {
            this.styleClass = styleClass;
        }
    }
    public interface Renderer {
        IGuiTexture texture(Surface surface,UIElement element,IGuiTexture original);
        default void mount(UIElement decoration) {}
    }
    private static final ResourceLocation BASE=PathUiTheme.BASE_STYLESHEET;
    private static final ResourceLocation LAYOUT=ResourceLocation.parse("srps:lss/paths.lss");
    private static final ResourceLocation GRAPH=ResourceLocation.parse("srps:lss/ability_graph.lss");
    private static final PathUiTheme FALLBACK=new PathUiTheme("srps.theme.astral",BASE,ResourceLocation.parse("srps:astral"));
    private static final Map<ResourceLocation,Renderer> RENDERERS=new LinkedHashMap<>();
    private static final Map<ResourceLocation,PathUiTheme> JAVA_THEMES=new LinkedHashMap<>();
    static {
        registerRenderer(ResourceLocation.parse("srps:astral"),(surface,element,original) -> original);
        registerRenderer(ResourceLocation.parse("srps:plain"),(surface,element,original) -> IGuiTexture.EMPTY);

    }
    private static final Map<PathUiTheme,ThemeSheets> THEME_SHEETS=new WeakHashMap<>();

    private record ThemeSheets(Stylesheet palette, Stylesheet overrides) {
        ThemeSheets() {
            this(new Stylesheet(List.of()), new Stylesheet(List.of()));
        }

        void reload(PathUiTheme theme, List<Stylesheet> defaults) {
            palette.clear();
            palette.merge(Stylesheet.parse(PathUiPalette.rules(theme)));
            overrides.clear();
            if (theme.stylesheet().equals(BASE)) return;
            var authored = StylesheetManager.INSTANCE.getStylesheetSafe(theme.stylesheet());
            if (authored.rules.isEmpty()) return;
            int highestDefault = palette.rules.stream().mapToInt(StyleRule::getSpecificity).max().orElse(0);
            for (var sheet : defaults) {
                for (var rule : sheet.rules) highestDefault = Math.max(highestDefault, rule.getSpecificity());
            }
            int authorPriority = highestDefault + 1;
            String highlight = String.format(Locale.ROOT, "#%06x", theme.color("highlight", 0xD5B77B));
            for (var rule : authored.rules) {
                var properties = new HashMap<>(rule.properties);
                properties.replaceAll((property, value) -> value.rawValue.contains("var(--srps-highlight)")
                    ? property.valueParser.parse(value.rawValue.replace("var(--srps-highlight)", highlight)) : value);
                overrides.addRule(new StyleRule(rule.matcher, Map.copyOf(properties)) {
                    @Override public int getSpecificity() {
                        return authorPriority + rule.getSpecificity();
                    }
                });
            }
        }
    }
    private PathUiSkin() {}
    public static boolean reducedMotion() {return Boolean.getBoolean("srps.ui.reducedMotion") || !current().animated();}
    public static int color(String role,int fallback) {return current().color(role,fallback);}
    public static int patternColor(String pattern,int original) {return current().patternColor(pattern,original);}
    public static void reloadPalettes() {
        PathTooltipBackdrop.clear();
        PathUiIconTextures.clear();
        var defaults = baseStylesheets();
        THEME_SHEETS.forEach((theme, sheets) -> sheets.reload(theme, defaults));
    }
    public static void registerTheme(ResourceLocation id,PathUiTheme theme) {
        if(JAVA_THEMES.putIfAbsent(Objects.requireNonNull(id),Objects.requireNonNull(theme))!=null)
            throw Texts.error("srps.path_ui_skin.text_2", id);
    }
    public static void registerRenderer(ResourceLocation id,Renderer renderer) {
        if(RENDERERS.putIfAbsent(id,Objects.requireNonNull(renderer))!=null)
            throw Texts.error("srps.path_ui_skin.text_1", id);
    }
    static List<ResourceLocation> rendererIds() {
        return RENDERERS.keySet().stream().sorted().toList();
    }

    public static Map<ResourceLocation,PathUiTheme> themes() {
        var result=new LinkedHashMap<ResourceLocation,PathUiTheme>();
        result.put(SrpsUiThemes.DEFAULT,FALLBACK);
        result.putAll(JAVA_THEMES);
        var connection=Minecraft.getInstance().getConnection();
        if(connection!=null)connection.registryAccess().registry(SrpsUiThemes.KEY).ifPresent(registry ->
            registry.entrySet().stream().sorted(Comparator.comparing(entry -> entry.getKey().location().toString()))
                .forEach(entry -> result.put(entry.getKey().location(),entry.getValue())));
        result.putAll(PathUiResources.THEMES.entries());
        return result;
    }
    public static boolean available(PathUiTheme theme) {
        return RENDERERS.containsKey(theme.renderer()) && StylesheetManager.INSTANCE.hasStylesheet(theme.stylesheet());
    }
    public static PathUiTheme current() {
        var id=ResourceLocation.tryParse(PathUiConfig.THEME.get());
        if (id == null) return FALLBACK;
        var local = PathUiResources.THEMES.entries().get(id);
        if (local != null) return available(local) ? local : FALLBACK;
        var connection=Minecraft.getInstance().getConnection();
        var theme=connection==null?null:connection.registryAccess().registry(SrpsUiThemes.KEY)
            .map(registry -> registry.get(id)).orElse(null);
        if(theme==null)theme=JAVA_THEMES.get(id);
        return theme!=null && available(theme)?theme:FALLBACK;
    }
    public static void applyFrame(Surface surface, UIElement element, IGuiTexture original) {
        for (var other : Surface.values()) {
            if (other != surface) element.removeClass(other.styleClass);
        }
        element.addClass(surface.styleClass);
        element.getStyle().setDefault(PropertyRegistry.OVERLAY, texture(surface, element, original));
    }
    public static IGuiTexture texture(Surface surface,UIElement element,IGuiTexture original) {
        PathUiTheme[] previous={null};IGuiTexture[] selected={original};
        return (g,mx,my,x,y,w,h,pt) -> {
            var theme=current();
            if(!theme.equals(previous[0])) {
                selected[0]=Objects.requireNonNull(RENDERERS.get(theme.renderer()).texture(surface,element,original));previous[0]=theme;
            }
            selected[0].draw(g,mx,my,x,y,w,h,pt);
        };
    }
    public static List<Stylesheet> stylesheets() {
        return stylesheets(current());
    }

    static CompletableFuture<Void> prepare(PathUiTheme theme) {
        stylesheets(theme);
        return theme.backgroundImage()
            .map(image -> Minecraft.getInstance().getTextureManager().preload(image, Util.backgroundExecutor()))
            .orElseGet(() -> CompletableFuture.completedFuture(null));
    }
    private static List<Stylesheet> baseStylesheets() {
        var manager = StylesheetManager.INSTANCE;
        return List.of(manager.getStylesheetSafe(StylesheetManager.MC), manager.getStylesheetSafe(LAYOUT),
            manager.getStylesheetSafe(GRAPH), manager.getStylesheetSafe(BASE));
    }
    static List<Stylesheet> stylesheets(PathUiTheme theme) {
        var sheets = new ArrayList<>(baseStylesheets());
        var layers = THEME_SHEETS.computeIfAbsent(theme, key -> {
            var result = new ThemeSheets();
            result.reload(key, sheets);
            return result;
        });
        sheets.add(layers.palette());
        if (!theme.stylesheet().equals(BASE)) sheets.add(layers.overrides());
        return sheets;
    }
    public static void attach(ModularUI ui,UIElement shell) {
        ui.ui.rootElement.addClass("path-themed");
        var decoration=new UIElement().addClass("path-theme-decoration");decoration.setAllowHitTest(false);
        shell.addChildAt(decoration,0);
        PathUiTheme[] previous={null};List<?>[] previousSheets={ui.ui.stylesheets};
        Runnable refresh=() -> {
            var theme=current();var sheets=stylesheets(theme);
            if(!sheets.equals(previousSheets[0])) {
                var engine=ui.getStyleEngine();
                var oldSheets=previousSheets[0];
                int shared=0;
                while(shared<oldSheets.size() && shared<sheets.size() && oldSheets.get(shared)==sheets.get(shared))shared++;
                for(int i=oldSheets.size()-1;i>=shared;i--)engine.removeStylesheet((Stylesheet)oldSheets.get(i));
                engine.addStylesheets(sheets.subList(shared,sheets.size()));previousSheets[0]=sheets;
            }
            if(!theme.equals(previous[0])) {
                decoration.clearAllChildren();RENDERERS.get(theme.renderer()).mount(decoration);previous[0]=theme;
                if(theme.solidBackground())shell.addClass("path-solid");else shell.removeClass("path-solid");
                ui.select("#main-page-navigation").forEach(navigation -> {
                    if(theme.solidBackground())navigation.addClass("path-solid");else navigation.removeClass("path-solid");
                });
            }
            PathPageTransition.themeReady(shell);
        };
        refresh.run();ui.ui.rootElement.addEventListener(UIEvents.TICK,event -> refresh.run());
        PathThemeSettings.install(shell);
    }
}
