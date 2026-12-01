package net.luoshu.srps.neoforge.system.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.StringRepresentable;

public record EnergyReleaseSettings(double energy, double strength, double frequency, double radius, double speed, EnergyFlightPath path, Frame frame, boolean curvedBeam, int beamArgb) {
    public static final int DEFAULT_BEAM_ARGB = 0xFFFFFFFF;
    public static final EnergyReleaseSettings DEFAULT = new EnergyReleaseSettings(2, 1, 1, 1, 1);

    public EnergyReleaseSettings(double energy, double strength, double frequency, double radius, double speed) {
        this(energy, strength, frequency, radius, speed, EnergyFlightPath.STRAIGHT);
    }

    public EnergyReleaseSettings(double energy, double strength, double frequency, double radius, double speed, EnergyFlightPath path) {
        this(energy, strength, frequency, radius, speed, path, Frame.VIEW);
    }

    public EnergyReleaseSettings(double energy, double strength, double frequency, double radius, double speed, EnergyFlightPath path, Frame frame) {
        this(energy, strength, frequency, radius, speed, path, frame, false);
    }

    public EnergyReleaseSettings(double energy, double strength, double frequency, double radius, double speed, EnergyFlightPath path, Frame frame, boolean curvedBeam) {
        this(energy, strength, frequency, radius, speed, path, frame, curvedBeam, DEFAULT_BEAM_ARGB);
    }

    public enum Frame implements StringRepresentable {
        VIEW("view"), RELATIVE("relative");

        private static final Codec<Frame> CODEC = StringRepresentable.fromEnum(Frame::values);
        private final String id;

        Frame(String id) { this.id = id; }
        @Override public String getSerializedName() { return id; }
        public String label() { return "srps.energy_config.frame." + id; }
    }

    public static double remainingEnergy(double initialEnergy, double strength, int flightTicks) {
        return Math.max(strength, initialEnergy - flightTicks * 0.1);
    }

    public enum Axis {
        ENERGY("initial_energy", 1, 40),
        STRENGTH("particle_strength", 0, 10),
        FREQUENCY("frequency", 1, 5),
        RADIUS("radius", 0, 5),
        SPEED("initial_speed", 0.1, 2);

        public final String id;
        public final double min, max;

        Axis(String id, double min, double max) {
            this.id = id;
            this.min = min;
            this.max = max;
        }

        public String label() { return "srps.energy_config." + id; }

        private Codec<Double> codec() { return Codec.doubleRange(min, max); }
    }

    public static final Codec<EnergyReleaseSettings> CODEC = codec(Axis.FREQUENCY.codec(), Axis.SPEED.codec());
    public static final Codec<EnergyReleaseSettings> STORAGE_CODEC = Codec.withAlternative(CODEC,
        codec(Codec.doubleRange(1, 20).xmap(frequency -> (double) Math.min(Math.round(frequency), Axis.FREQUENCY.max), frequency -> frequency),
            Codec.doubleRange(Axis.SPEED.min, 3).xmap(speed -> Math.min(speed, Axis.SPEED.max), speed -> speed)));

    private static Codec<EnergyReleaseSettings> codec(Codec<Double> frequencyCodec, Codec<Double> speedCodec) {
        return RecordCodecBuilder.<EnergyReleaseSettings>create(instance -> instance.group(
            Axis.ENERGY.codec().fieldOf("initial_energy").forGetter(EnergyReleaseSettings::energy),
            Axis.STRENGTH.codec().fieldOf("particle_strength").forGetter(EnergyReleaseSettings::strength),
            frequencyCodec.fieldOf("frequency").forGetter(EnergyReleaseSettings::frequency),
            Axis.RADIUS.codec().fieldOf("radius").forGetter(EnergyReleaseSettings::radius),
            speedCodec.fieldOf("initial_speed").forGetter(EnergyReleaseSettings::speed),
            EnergyFlightPath.CODEC.optionalFieldOf("flight_path", EnergyFlightPath.STRAIGHT).forGetter(EnergyReleaseSettings::path),
            Frame.CODEC.optionalFieldOf("launch_frame", Frame.VIEW).forGetter(EnergyReleaseSettings::frame),
            Codec.BOOL.optionalFieldOf("curved_beam", false).forGetter(EnergyReleaseSettings::curvedBeam),
            Codec.INT.optionalFieldOf("beam_argb", DEFAULT_BEAM_ARGB).forGetter(EnergyReleaseSettings::beamArgb)
        ).apply(instance, EnergyReleaseSettings::new)).validate(settings -> settings.valid()
            ? DataResult.success(settings) : DataResult.error(() -> "srps.energy_config.invalid"));
    }
    public boolean valid() {
        if (energy <= strength || frequency != Math.rint(frequency) || !path.valid()) return false;
        for (var axis : Axis.values()) {
            double value = value(axis);
            if (!Double.isFinite(value) || value < axis.min || value > axis.max) return false;
        }
        return true;
    }

    public double value(Axis axis) {
        return switch (axis) {
            case ENERGY -> energy;
            case STRENGTH -> strength;
            case FREQUENCY -> frequency;
            case RADIUS -> radius;
            case SPEED -> speed;
        };
    }

    public CompoundTag encode() {
        return (CompoundTag) CODEC.encodeStart(NbtOps.INSTANCE, this).getOrThrow();
    }

    public static DataResult<EnergyReleaseSettings> decode(CompoundTag tag) {
        return CODEC.parse(NbtOps.INSTANCE, tag);
    }
}
