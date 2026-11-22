package net.luoshu.srps.neoforge.config;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.minecraft.resources.ResourceLocation;

public final class PathUiConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue SCALE;
    public static final ModConfigSpec.DoubleValue SUB_UI_SCALE;
    public static final ModConfigSpec.BooleanValue GALAXY_ROTATION;
    public static final ModConfigSpec.BooleanValue OTHER_PLAYER_PARTICLES, OTHER_PLAYER_AUDIO;
    public static final EnergyHud ENERGY_HUD;
    public static final ModConfigSpec.ConfigValue<String> THEME;
    static {
        var builder=new ModConfigSpec.Builder();
        SCALE=builder.defineInRange("pathUiScale",1.0,0.5,2.0);
        SUB_UI_SCALE=builder.defineInRange("subUiScale",1.0,0.25,2.0);
        GALAXY_ROTATION=builder.define("galaxyRotation",true);
        OTHER_PLAYER_PARTICLES=builder.define("showOtherPlayerParticles",true);
        OTHER_PLAYER_AUDIO=builder.define("playOtherPlayerAudio",true);
        ENERGY_HUD=new EnergyHud(builder);
        THEME=builder.define("theme","srps:astral",value -> value instanceof String id && ResourceLocation.tryParse(id)!=null);
        SPEC=builder.build();
    }
    private PathUiConfig() {}

    public static final class EnergyHud {
        private static final double MIN_SCALE = .65, MAX_SCALE = 2.5;
        private final ModConfigSpec.DoubleValue x, y, scale;

        private EnergyHud(ModConfigSpec.Builder builder) {
            x = builder.defineInRange("energyHudX", 0.0, 0.0, 1.0);
            y = builder.defineInRange("energyHudY", .86, 0.0, 1.0);
            scale = builder.defineInRange("energyHudScale", 1.0, MIN_SCALE, MAX_SCALE);
        }

        public double x() { return x.get(); }
        public double y() { return y.get(); }
        public double scale() { return scale.get(); }

        public static double clampScale(double value) { return Math.clamp(value, MIN_SCALE, MAX_SCALE); }

        public void save(double x, double y, double scale) {
            this.x.set(x);
            this.y.set(y);
            this.scale.set(scale);
            SPEC.save();
        }
    }
}
