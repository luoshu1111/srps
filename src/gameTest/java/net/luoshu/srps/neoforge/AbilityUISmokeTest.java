package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.path.general.talent.PathTalentRules;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.GraphView;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.AffixType;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentLoadout;
import net.luoshu.srps.neoforge.path.general.talent.PathAbilityRule;
import net.luoshu.srps.neoforge.path.general.talent.PathDetectorTalents;
import net.luoshu.srps.neoforge.ui.PathAbilityMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.function.Consumer;

// 验证接口浮层、规则草稿、原子连接、隐藏接口和缩放交互。
@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class AbilityUISmokeTest {
    private static int stage,ticks,visibilityAttempts;
    private static int originalGuiScale;
    private static Vector2f expectedDrag;
    private static String draggedId;
    private static int purchaseCost;
    private AbilityUISmokeTest() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.abilitySmoke") && !Boolean.getBoolean("srps.dynamicAbilitySmoke"))return;
        if(Boolean.getBoolean("srps.holdPurchaseSmoke") || Boolean.getBoolean("srps.exclusiveSmoke") || Boolean.getBoolean("srps.earlyPathsSmoke"))return;
        HoldPurchaseUISmokeTest.advanceInput();dynamicTick();
    }

    private static void next() { stage++; ticks = 0; visibilityAttempts = 0; }
    private static void dynamicTick() {
        var mc=Minecraft.getInstance();
        if(++ticks>1800)throw new IllegalStateException("Compact ability UI timeout at "+stage);
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<(stage==0?100:stage==118?12:stage==120?50:35))return;
        if(stage==0) {
            originalGuiScale=mc.options.guiScale().get();
            server(p -> {
                PathRewards.unlock(p,path());PathData.setLevel(p,path(),40);PathData.setPathExp(p,path(),500);
                MainPathManager.select(p,path());p.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);
                PathDetectorTalents.purchaseBulk(p,path(),AffixType.DAMAGE,1);
                PathDetectorTalents.install(p,path(),0,AffixType.DAMAGE,1);PathAbilityMenu.open(p,path());
            });stage=100;ticks=0;return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        if(!ensureVisible(screen)) {ticks=0;return;}
        switch(stage) {
            case 100 -> {
                require(element(screen,"#ability-interface-row-1").isDisplayed(),"Unlocked interface hidden");
                require(!element(screen,"#ability-interface-row-2").isDisplayed(),"Locked interface visible");
                require(!element(screen,"#ability-link-editor").isDisplayed(),"Editor initially visible");
                shot("compact-overview");click(screen,"#ability-interface-0");
            }
            case 101 -> {
                require(element(screen,"#ability-link-editor").isDisplayed(),"Interface did not open editor");
                click(screen,"#ability-interface-0");
                stage=90;ticks=0;return;
            }
            case 90 -> {
                require(!element(screen,"#ability-link-editor").isDisplayed(),"Repeated trigger click did not close editor");
                click(screen,"#ability-conditions-0");
            }
            case 91 -> {
                require(element(screen,"#ability-link-editor").isDisplayed(),"Conditions did not open editor");
                click(screen,"#ability-conditions-0");
            }
            case 92 -> {
                require(!element(screen,"#ability-link-editor").isDisplayed(),"Repeated condition click did not close editor");
                click(screen,"#ability-interface-0");
            }
            case 93 -> {
                selectTrigger(screen,PathAbilityRule.Trigger.HIT);
                stage=102;ticks=0;return;
            }
            case 102 -> {
                require(entry().connections().get(0).rule().equals(PathAbilityRule.DEFAULT),"Draft changed server state before confirm");
                shot("compact-editor");click(screen,"#ability-link-cancel");
            }
            case 103 -> {
                require(entry().connections().get(0).rule().equals(PathAbilityRule.DEFAULT),"Cancel changed server rule");click(screen,"#ability-interface-0");
            }
            case 104 -> {
                selectTrigger(screen,PathAbilityRule.Trigger.HIT);click(screen,"#ability-link-confirm");
            }
            case 105 -> {
                require(entry().connections().get(0).rule().trigger()==PathAbilityRule.Trigger.HIT
                    && entry().connections().get(0).rule().modifiers().isEmpty(),"Atomic connection did not synchronize");
                server(p -> PathAbilityMenu.open(p,path()));
            }
            case 106 -> {require(entry().connections().get(0).rule().trigger()==PathAbilityRule.Trigger.HIT,"Reopen lost rule");click(screen,"#ability-interface-0");}
            case 107 -> {selectTrigger(screen,PathAbilityRule.Trigger.PATH);click(screen,"#ability-link-confirm");}
            case 108 -> {require(entry().connections().get(0).rule().equals(PathAbilityRule.DEFAULT),"Default rule not restored");click(screen,"#ability-link-cancel");stage=94;ticks=0;return;}
            case 94 -> {click(screen,"#ability-unlink-0");stage=109;ticks=0;return;}
            case 109 -> {require(entry().connections().get(0).isEmpty(),"Unlink failed");click(screen,"#affix-toggle-damage");}
            case 110 -> {
                click(screen,"#affix-tier-damage-1");
                drag(screen,center(screen,element(screen,"#ability-port-0")),center(screen,element(screen,"#affix-input-damage")),0);
            }
            case 111 -> {
                require(element(screen,"#ability-link-editor").isDisplayed(),"Drag did not open connection settings");
                require(entry().connections().get(0).isEmpty(),"Drag committed before confirmation");
                ((com.lowdragmc.lowdraglib2.gui.ui.elements.Slider)element(screen,"#ability-slider-damage")).setValue(1f);click(screen,"#ability-link-confirm");
            }
            case 112 -> {
                assertSlot(0,AffixType.DAMAGE,1);require(points()==470,"Connection edits spent unlock points");
                server(p -> {PathData.setLevel(p,path(),20);PathAbilityMenu.open(p,path());});
            }
            case 113 -> {
                require(!element(screen,"#ability-interface-row-1").isDisplayed(),"Lowering level did not hide interface");shot("compact-level20");
                mc.options.guiScale().set(2);mc.resizeDisplay();click(screen,"#ability-interface-0");
            }
            case 114 -> {
                require(element(screen,"#ability-link-editor").isDisplayed(),"Editor failed at GUI scale 2");shot("compact-editor-gui2");
                click(screen,"#ability-link-cancel");mc.options.guiScale().set(originalGuiScale);mc.resizeDisplay();
                server(p -> PathData.setLevel(p,path(),40));click(screen,"#ability-conditions-0");
            }
            case 115 -> {
                click(screen,"#ability-link-modifier-low_health");click(screen,"#ability-link-confirm");stage=1150;ticks=0;return;
            }
            case 1150 -> {
                click(screen,"#ability-conditions-0");stage=1151;ticks=0;return;
            }
            case 1151 -> {
                beginDragCheck(screen,"ability-editor-title",24,0);stage=116;ticks=0;return;

            }
            case 116 -> {
                assertDragCheck(screen);shot("conditions-draggable");
                require(entry().connections().get(0).rule().modifiers().contains(PathAbilityRule.Modifier.LOW_HEALTH),"Condition did not synchronize");
                if(Boolean.getBoolean("srps.ruleIconSmoke")) {
                    System.out.println("Rule icon UI smoke completed: trigger and condition rendering, selected state, GUI scale 2 and editor dragging verified.");
                    mc.stop();return;
                }
                var slider=(com.lowdragmc.lowdraglib2.gui.ui.elements.Slider)element(screen,"#ability-slider-damage");
                var from=center(screen,slider.handle);var track=slider.trackContainer;
                var end=rendered(screen,track.localToWorld(new Vector2f(track.getContentX()+track.getContentWidth(),track.getContentY()+track.getContentHeight()/2)));
                drag(screen,from,end,0);
            }
            case 117 -> {
                var slider=(com.lowdragmc.lowdraglib2.gui.ui.elements.Slider)element(screen,"#ability-slider-damage");
                require(slider.getValue()==slider.getMaxValue(),"Slider did not reach locked tier");
                require(points()==470,"Preview spent points");assertSlot(0,AffixType.DAMAGE,1);
                shot("locked-tier-preview");
                purchaseCost=PathDetectorTalents.bulkPrice(mc.player,path(),AffixType.DAMAGE,2);
                HoldPurchaseUISmokeTest.press(screen,"affix-buy-damage-2");
            }
            case 118 -> {HoldPurchaseUISmokeTest.release();require(points()==470,"Early hold spent points");}
            case 119 -> {
                require(points()==470 && PathDetectorTalents.unlockedTier(mc.player,path(),AffixType.DAMAGE)==1,"Release failed to cancel");
                HoldPurchaseUISmokeTest.press(screen,"affix-buy-damage-2");
            }
            case 120 -> {
                HoldPurchaseUISmokeTest.release();
                require(points()==470-purchaseCost,"Hold did not charge exactly once");assertSlot(0,AffixType.DAMAGE,2);shot("unlocked-and-applied");
                ((com.lowdragmc.lowdraglib2.gui.ui.elements.Slider)element(screen,"#ability-slider-damage")).setValue(1f);
            }
            case 121 -> {click(screen,"#affix-buy-damage-1");}
            case 122 -> {
                assertSlot(0,AffixType.DAMAGE,1);require(points()==470-purchaseCost,"Using owned tier spent points");
                mc.options.guiScale().set(2);mc.resizeDisplay();
            }
            case 123 -> beginDragCheck(screen,"ability-editor-title",24,0);
            case 124 -> {assertDragCheck(screen);beginDragCheck(screen,"ability-editor-title",-24,0);}
            case 125 -> {
                assertDragCheck(screen);click(screen,"#ability-link-cancel");
                mc.options.guiScale().set(originalGuiScale);mc.resizeDisplay();
                canvas(screen).setScale(.5f);
            }
            case 126 -> beginDragCheck(screen,"detector-header",24,12);
            case 127 -> {assertDragCheck(screen);beginDragCheck(screen,"detector-header",-24,-12);}
            case 128 -> {
                assertDragCheck(screen);
                System.out.println("Ability UI smoke completed: exact repeated dragging at GUI scales, scaled node movement, trigger and condition sync, slider preview, hold and owned click verified.");mc.stop();return;
            }
            default -> throw new IllegalStateException("Unknown compact ability stage "+stage);
        }
        next();
    }
    @SuppressWarnings("unchecked")
    private static void selectTrigger(ModularUIContainerScreen screen,PathAbilityRule.Trigger trigger) {
        click(screen,"#ability-trigger-"+trigger.getSerializedName());
    }
    private static void beginDragCheck(ModularUIContainerScreen screen,String id,float dx,float dy) {
        draggedId=id;var before=center(screen,element(screen,"#"+id));expectedDrag=new Vector2f(before).add(dx,dy);
        drag(screen,before,expectedDrag,0);
    }
    private static void assertDragCheck(ModularUIContainerScreen screen) {
        var actual=center(screen,element(screen,"#"+draggedId));
        require(actual.distance(expectedDrag)<1.5f,"Drag must follow pointer exactly: "+draggedId+" expected "+expectedDrag+", got "+actual);
    }
    private static PathType path() { return PathType.TRAILBLAZE; }
    private static double points() { return PathData.getPathExp(Minecraft.getInstance().player, path()); }
    private static PathTalentLoadout.Entry entry() { return Minecraft.getInstance().player.getData(SrpsPathData.TALENTS).entry(path()); }
    private static void require(boolean value, String message) { if (!value) {HoldPurchaseUISmokeTest.release();throw new IllegalStateException("Ability UI stage " + stage + ": " + message);} }
    private static void assertSlot(int index, AffixType type, int tier) {
        var slot = entry().connections().get(index);
        require(slot.affix() == type && slot.tier() == tier, "Slot " + index + " expected " + type + "/" + tier + ", got " + slot);
    }
    private static void server(Consumer<ServerPlayer> action) {
        var mc = Minecraft.getInstance(); var id = mc.player.getUUID();
        mc.getSingleplayerServer().execute(() -> action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id)));
    }
    private static UIElement element(ModularUIContainerScreen screen, String selector) {
        return screen.getMenu().getModularUI().select(selector).findFirst().orElseThrow(() -> new IllegalStateException("Missing " + selector));
    }
    private static GraphView canvas(ModularUIContainerScreen screen) { return (GraphView) element(screen, "#ability-canvas"); }
    private static boolean ensureVisible(ModularUIContainerScreen screen) {
        String[] targets = switch (stage) {
            case 126 -> new String[]{"detector-header"};
            case 100,103,106,113 -> new String[]{"ability-interface-0"};
            case 108 -> new String[]{"ability-unlink-0"};
            case 109 -> new String[]{"affix-toggle-damage"};
            case 110 -> new String[]{"affix-tier-damage-1","ability-port-0","affix-input-damage"};
            default -> new String[0];
        };
        if (targets.length == 0) return true;
        var topLeft = canvasPoint(screen, 0, 0);
        var bottomRight = canvasPoint(screen, 1, 1);
        float left = topLeft.x + 12, top = topLeft.y + 12, right = bottomRight.x - 12, bottom = bottomRight.y - 12;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (String target : targets) {
            var point = center(screen, element(screen, "#" + target));
            minX = Math.min(minX, point.x); maxX = Math.max(maxX, point.x);
            minY = Math.min(minY, point.y); maxY = Math.max(maxY, point.y);
        }
        if (minX >= left && maxX <= right && minY >= top && maxY <= bottom) return true;
        require(++visibilityAttempts < 20, "Cannot bring target controls into canvas: " + java.util.Arrays.toString(targets));
        var canvas = canvas(screen);
        if ((maxX - minX > right - left || maxY - minY > bottom - top) && canvas.getScale() > .351f) {
            canvas.setScale(Math.max(.35f, canvas.getScale() * .8f));
            return false;
        }
        float dx = minX < left ? left - minX : maxX > right ? right - maxX : 0;
        float dy = minY < top ? top - minY : maxY > bottom ? bottom - maxY : 0;
        dx = Math.clamp(dx, -(right - left) * .3f, (right - left) * .3f);
        dy = Math.clamp(dy, -(bottom - top) * .3f, (bottom - top) * .3f);
        var start = canvasPoint(screen, .5f, .5f);
        drag(screen, start, new Vector2f(start).add(dx, dy), 2);
        return false;
    }
    private static Vector2f rendered(ModularUIContainerScreen screen, Vector2f local) {
        var point = screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new Vector3f(local.x, local.y, 0));
        return new Vector2f(point.x, point.y);
    }
    private static Vector2f center(ModularUIContainerScreen screen, UIElement element) {
        return rendered(screen, element.localToWorld(new Vector2f(element.getPositionX() + element.getSizeWidth() / 2, element.getPositionY() + element.getSizeHeight() / 2)));
    }
    private static Vector2f canvasPoint(ModularUIContainerScreen screen, float x, float y) {
        var canvas = canvas(screen);
        return rendered(screen, canvas.localToWorld(new Vector2f(canvas.getContentX() + canvas.getContentWidth() * x, canvas.getContentY() + canvas.getContentHeight() * y)));
    }
    private static void hover(ModularUIContainerScreen screen, Vector2f point) {
        var ui = screen.getMenu().getModularUI();
        var local = new Matrix4f(ui.getLastDrawPose()).invert().transformPosition(new Vector3f(point.x, point.y, 0));
        screen.mouseMoved(point.x, point.y); ui.refreshHoveredElement(local.x, local.y);
    }
    private static void click(ModularUIContainerScreen screen, String selector) {
        var point = center(screen, element(screen, selector)); hover(screen, point);
        screen.mouseClicked(point.x, point.y, 0); screen.mouseReleased(point.x, point.y, 0);
    }
    private static void drag(ModularUIContainerScreen screen, Vector2f from, Vector2f to, int button) {
        hover(screen, from); screen.mouseClicked(from.x, from.y, button);
        var previous = new Vector2f(from);
        for (int i = 1; i <= 8; i++) {
            var point = new Vector2f(from).lerp(to, i / 8f); hover(screen, point);
            screen.mouseDragged(point.x, point.y, button, point.x - previous.x, point.y - previous.y); previous = point;
        }
        hover(screen, to); screen.mouseReleased(to.x, to.y, button);
    }
    private static void rightClick(ModularUIContainerScreen screen) {
        var point = canvasPoint(screen, .95f, .9f);
        var event = new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre(screen, point.x, point.y, 1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        require(event.isCanceled(), "Right-click navigation was not consumed");
    }
    private static void shot(String name) {
        var mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, "ability-" + path().getSerializedName() + "-" + name + ".png", mc.getMainRenderTarget(), message -> {});
    }
}
