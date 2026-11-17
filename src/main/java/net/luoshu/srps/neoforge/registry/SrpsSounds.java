package net.luoshu.srps.neoforge.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.*;

public final class SrpsSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS=DeferredRegister.create(Registries.SOUND_EVENT,"srps");
    public static final DeferredHolder<SoundEvent,SoundEvent> OPEN=register("open"),CLOSE=register("close"),CLICK=register("click"),MOUSE_HOVER=register("mouse_hover");
    public static final DeferredHolder<SoundEvent,SoundEvent> CHARGING=register("charging"),CHARGING_END=register("charging_end");
    private SrpsSounds() {}
    private static DeferredHolder<SoundEvent,SoundEvent> register(String id) {return SOUNDS.register(id,() -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("srps",id)));}
}
