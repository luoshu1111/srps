package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.style.Stylesheet;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.registry.SrpsUiThemes;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

public final class PathUiSkin {
    public enum Surface { PAGE_FRAME, PANEL_FRAME, BUTTON_FRAME }
    public interface Renderer {
        IGuiTexture texture(Surface surface,UIElement element,IGuiTexture original);
        default void mount(UIElement decoration) {}
    }
    private static final ResourceLocation BASE=ResourceLocation.parse("srps:lss/path_theme.lss");
    private static final PathUiTheme FALLBACK=new PathUiTheme("srps.theme.astral",BASE,ResourceLocation.parse("srps:astral"));
    private static final Map<ResourceLocation,Renderer> RENDERERS=new LinkedHashMap<>();
    private static final Map<ResourceLocation,PathUiTheme> JAVA_THEMES=new LinkedHashMap<>();
    static {
        registerRenderer(ResourceLocation.parse("srps:astral"),(surface,element,original) -> original);
        registerRenderer(ResourceLocation.parse("srps:plain"),(surface,element,original) -> IGuiTexture.EMPTY);

    }
    private static final Map<PathUiTheme,Stylesheet> PALETTES=new java.util.WeakHashMap<>();
    private PathUiSkin() {}
    public static boolean reducedMotion() {return Boolean.getBoolean("srps.ui.reducedMotion") || !current().animated();}
    public static int color(String role,int fallback) {return current().color(role,fallback);}
    public static int patternColor(String pattern,int original) {return current().patternColor(pattern,original);}
    private static Stylesheet palette(PathUiTheme theme) {
        return PALETTES.computeIfAbsent(theme,key -> {
            var rules=new StringBuilder();
            String[][] roles={
                {"port",".ability-port","base-background"},{"port_hover",".ability-port","hover-background"},
                {"port_pressed",".ability-port","pressed-background"},
                {"port_selected",".ability-port.selected-source","base-background"},
                {"port_disconnect",".ability-port.disconnect-pending","base-background"},
                {"slider_track",".ability-slider .__slider_track__","background"},
                {"slider_fill",".ability-slider .__slider_fill__","background"},
                {"slider_handle",".ability-slider .__slider_handle__","base-background"},
                {"slider_hover",".ability-slider .__slider_handle__","hover-background"},
                {"slider_pressed",".ability-slider .__slider_handle__","pressed-background"},
                {"slider_tick",".ability-slider-tick","background"}
            };
            for(var role:roles)if(key.colors().containsKey(role[0])) {
                var value=String.format(java.util.Locale.ROOT,"#%06x",key.colors().get(role[0]));
                var properties=role[0].equals("port_selected") || role[0].equals("port_disconnect")
                    ?java.util.List.of("base-background","hover-background","pressed-background"):java.util.List.of(role[2]);
                for(var property:properties)rules.append(".path-themed.path-themed ").append(role[1]).append(" { ")
                    .append(property).append(": rect(").append(value).append("); }\n");
            }
            return Stylesheet.parse(rules.toString());
        });
    }
    public static void registerTheme(ResourceLocation id,PathUiTheme theme) {
        if(JAVA_THEMES.putIfAbsent(java.util.Objects.requireNonNull(id),java.util.Objects.requireNonNull(theme))!=null)
            throw Texts.error("srps.path_ui_skin.text_2", id);
    }
    public static void registerRenderer(ResourceLocation id,Renderer renderer) {
        if(RENDERERS.putIfAbsent(id,java.util.Objects.requireNonNull(renderer))!=null)
            throw Texts.error("srps.path_ui_skin.text_1", id);
    }
    public static Map<ResourceLocation,PathUiTheme> themes() {
        var result=new LinkedHashMap<ResourceLocation,PathUiTheme>();
        result.put(SrpsUiThemes.DEFAULT,FALLBACK);
        result.putAll(JAVA_THEMES);
        var connection=Minecraft.getInstance().getConnection();
        if(connection!=null)connection.registryAccess().registry(SrpsUiThemes.KEY).ifPresent(registry ->
            registry.entrySet().stream().sorted(java.util.Comparator.comparing(entry -> entry.getKey().location().toString()))
                .forEach(entry -> result.put(entry.getKey().location(),entry.getValue())));
        return result;
    }
    public static boolean available(PathUiTheme theme) {
        return RENDERERS.containsKey(theme.renderer()) && StylesheetManager.INSTANCE.hasStylesheet(theme.stylesheet());
    }
    public static PathUiTheme current() {
        var id=ResourceLocation.tryParse(PathUiConfig.THEME.get());
        var connection=Minecraft.getInstance().getConnection();
        var theme=connection==null || id==null?null:connection.registryAccess().registry(SrpsUiThemes.KEY)
            .map(registry -> registry.get(id)).orElse(null);
        if(theme==null)theme=JAVA_THEMES.get(id);
        return theme!=null && available(theme)?theme:FALLBACK;
    }
    public static IGuiTexture texture(Surface surface,UIElement element,IGuiTexture original) {
        PathUiTheme[] previous={null};IGuiTexture[] selected={original};
        return (g,mx,my,x,y,w,h,pt) -> {
            var theme=current();
            if(!theme.equals(previous[0])) {
                selected[0]=java.util.Objects.requireNonNull(RENDERERS.get(theme.renderer()).texture(surface,element,original));previous[0]=theme;
            }
            selected[0].draw(g,mx,my,x,y,w,h,pt);
        };
    }
    public static List<Stylesheet> stylesheets() {
        var manager=StylesheetManager.INSTANCE;
        var sheets=new java.util.ArrayList<>(List.of(manager.getStylesheetSafe(StylesheetManager.MC),
            manager.getStylesheetSafe(ResourceLocation.parse("srps:lss/paths.lss")),
            manager.getStylesheetSafe(ResourceLocation.parse("srps:lss/ability_graph.lss")),manager.getStylesheetSafe(BASE)));
        var selected=current().stylesheet();
        if(!selected.equals(BASE))sheets.add(manager.getStylesheetSafe(selected));
        sheets.add(palette(current()));
        return sheets;
    }
    public static void attach(ModularUI ui,UIElement shell) {
        ui.ui.rootElement.addClass("path-themed");
        var decoration=new UIElement().addClass("path-theme-decoration");decoration.setAllowHitTest(false);
        shell.addChildAt(decoration,0);
        PathUiTheme[] previous={null};List<?>[] previousSheets={null};
        Runnable refresh=() -> {
            var theme=current();var sheets=stylesheets();
            if(!sheets.equals(previousSheets[0])) {
                var engine=ui.getStyleEngine();
                if(previousSheets[0]!=null)for(var sheet:previousSheets[0])engine.removeStylesheet((Stylesheet)sheet);
                else for(var sheet:List.copyOf(engine.globalSheets))engine.removeStylesheet(sheet);
                engine.addStylesheets(sheets);previousSheets[0]=sheets;
            }
            if(!theme.equals(previous[0])) {
                decoration.clearAllChildren();RENDERERS.get(theme.renderer()).mount(decoration);previous[0]=theme;
            }
            if(theme.solidBackground())shell.addClass("path-solid");else shell.removeClass("path-solid");
            ui.select("#main-page-navigation").forEach(navigation -> {
                if(theme.solidBackground())navigation.addClass("path-solid");else navigation.removeClass("path-solid");
            });
            PathPageTransition.themeReady(shell);
        };
        refresh.run();ui.ui.rootElement.addEventListener(UIEvents.TICK,event -> refresh.run());
        PathThemeSettings.install(shell);
    }
}
