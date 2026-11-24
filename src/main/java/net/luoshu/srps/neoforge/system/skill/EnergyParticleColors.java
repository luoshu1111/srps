package net.luoshu.srps.neoforge.system.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

public record EnergyParticleColors(int red, int green, int blue) {
    public static final EnergyParticleColors DEFAULT = new EnergyParticleColors(1, 1, 1);
    private static final Codec<Integer> CHANNEL = Codec.intRange(0, 255);
    public static final Codec<EnergyParticleColors> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            CHANNEL.fieldOf("red").forGetter(EnergyParticleColors::red),
            CHANNEL.fieldOf("green").forGetter(EnergyParticleColors::green),
            CHANNEL.fieldOf("blue").forGetter(EnergyParticleColors::blue)
    ).apply(instance, EnergyParticleColors::new));

    private static final ResourceLocation RED_FX = ResourceLocation.parse("eff_energy_r:eff_energy_w");
    private static final ResourceLocation GREEN_FX = ResourceLocation.parse("eff_energy_g:eff_energy_w");
    private static final ResourceLocation BLUE_FX = ResourceLocation.parse("eff_energy_b:eff_energy_w");

    public static boolean validChannel(int value) {
        return value >= 0 && value <= 255;
    }

    public ResourceLocation chooseEffect(RandomSource random) {
        int total = red + green + blue;
        if (total == 0) return DEFAULT.chooseEffect(random);
        int roll = random.nextInt(total);
        if (roll < red) return RED_FX;
        if (roll < red + green) return GREEN_FX;
        return BLUE_FX;
    }
}
