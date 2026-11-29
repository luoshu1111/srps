package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.system.path.voracity.VoracityRewards;
import net.luoshu.srps.neoforge.system.path.trailblaze.TrailblazeRewards;
import net.luoshu.srps.neoforge.system.path.propagation.PropagationRewards;
import net.luoshu.srps.neoforge.system.path.preservation.*;
import net.luoshu.srps.neoforge.system.path.nihility.NihilityRewards;
import net.luoshu.srps.neoforge.system.path.hunt.HuntRewards;
import net.luoshu.srps.neoforge.system.path.general.ability.PathNodeAffinities;
import net.luoshu.srps.neoforge.system.path.elation.ElationRewards;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.erudition.EruditionRewards;
import net.luoshu.srps.neoforge.system.path.destruction.DestructionRewards;
import net.luoshu.srps.neoforge.system.path.abundance.*;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.*;
import net.minecraft.resources.ResourceLocation;

public final class SrpsPaths {
    private SrpsPaths() {}
    public static void bootstrap() {}
    public static final PathDefinition.Parameter RANDOM_NUMBER=new PathDefinition.Parameter(ResourceLocation.parse("srps:random_number"),"srps.parameter.random_number",0,
        node -> 0,(player,points) -> {},level -> 0,level -> Texts.resolve("srps.elation.random_number.effect"),
        (node,player) -> node.kind().definition().randomizeNumbers(node,player.getRandom()));
    public static final PathDefinition.Parameter EROSION=new PathDefinition.Parameter(ResourceLocation.parse("srps:erosion"),"srps.parameter.erosion",0,
        AbundanceErosion::contribution,AbundanceErosion::add,
        level -> 0,AbundanceErosion::levelDescription);
    public static final PathDefinition.Parameter AMBER_CRYSTAL=new PathDefinition.Parameter(ResourceLocation.parse("srps:amber_crystal"),"srps.parameter.amber_crystal",0,
        node -> 0,(player,points) -> {},AmberCrystals::capacity);
    public static final PathType DESTRUCTION=destruction();
    public static final PathType HUNT=hunt();
    public static final PathType ABUNDANCE=abundance();
    public static final PathType NIHILITY=nihility();
    public static final PathType PRESERVATION=preservation();
    public static final PathType ELATION=elation();
    public static final PathType VORACITY=voracity();
    public static final PathType PROPAGATION=propagation();
    public static final PathType TRAILBLAZE=trailblaze();
    public static final PathType ERUDITION=erudition();

    private static PathType erudition() {
        return PathType.register("erudition",new PathDefinition("srps.srps_paths.text_111",ResourceLocation.parse("srps:textures/path_logo/erudition.png"),true,true,
            List.of(10, 10, 10, 30, 30),true,List.of("srps.erudition.unlock.iron_tools", "srps.erudition.unlock.redstone"),List.of("srps.erudition.points.recipe_unlock"),List.of(
                new PathDefinition.Milestone(20,"srps.srps_paths.text_109","srps.srps_paths.text_108"),
                new PathDefinition.Milestone(20,"srps.srps_paths.text_107","srps.srps_paths.text_106"),
                new PathDefinition.Milestone(20,"srps.srps_paths.text_105","srps.srps_paths.text_104")),
            EruditionRewards::register,Optional.of(new PathDefinition.Palette(0xFF0036,0x354354,0x668AA0,List.of(2,1,1,0,0,1,1,2))),PathNodeAffinities.Status.POOR,List.of(),new PathDefinition.AbilityAccess(true,true,true)));
    }

    private static PathType destruction() {
        return PathType.register("destruction",new PathDefinition("srps.srps_paths.text_103",ResourceLocation.parse("srps:textures/path_logo/destruction.png"),false,false,
            List.of(30, 45, 15, 0, 0),true,List.of("srps.srps_paths.text_102", "srps.srps_paths.text_101", "srps.srps_paths.text_100"),List.of(
                "srps.srps_paths.text_99",
                "srps.srps_paths.text_98",
                "srps.srps_paths.text_40",
                "srps.srps_paths.text_39"),
            List.of(
            new PathDefinition.Milestone(10, "srps.srps_paths.text_97", "srps.srps_paths.text_96"),
            new PathDefinition.Milestone(20, "srps.srps_paths.text_95", "srps.srps_paths.text_94"),
            new PathDefinition.Milestone(30, "srps.srps_paths.text_4", "srps.srps_paths.text_17"),
            new PathDefinition.Milestone(40, "srps.srps_paths.text_2", "srps.srps_paths.text_93")),DestructionRewards::register,Optional.empty(),PathNodeAffinities.Status.GOOD));
    }
    private static PathType hunt() {
        return PathType.register("hunt",new PathDefinition("srps.srps_paths.text_92",ResourceLocation.parse("srps:textures/path_logo/hunt.png"),true,true,
            List.of(15, 60, 0, 0, 15),true,List.of("srps.srps_paths.text_91", "srps.srps_paths.text_90"),List.of(
                "srps.srps_paths.text_89",
                "srps.srps_paths.text_88",
                "srps.srps_paths.text_87",
                "srps.srps_paths.text_57"),
            List.of(
            new PathDefinition.Milestone(10, "srps.srps_paths.text_86", "srps.srps_paths.text_85"),
            new PathDefinition.Milestone(20, "srps.srps_paths.text_84", "srps.srps_paths.text_83"),
            new PathDefinition.Milestone(30, "srps.srps_paths.text_4", "srps.srps_paths.text_17"),
            new PathDefinition.Milestone(40, "srps.srps_paths.text_2", "srps.srps_paths.text_82")),HuntRewards::register,Optional.of(new PathDefinition.Palette(0x2C2236,0x72ACEA,0xD6E4EF)),PathNodeAffinities.Status.GOOD));
    }
    private static PathType abundance() {
        return PathType.register("abundance",new PathDefinition("srps.srps_paths.text_81",ResourceLocation.parse("srps:textures/path_logo/abundance.png"),true,true,
            List.of(50, 0, 0, 10, 30),true,List.of("srps.srps_paths.text_80", "srps.srps_paths.text_79", "srps.srps_paths.text_78"),List.of(
                "srps.srps_paths.text_77",
                "srps.srps_paths.text_76",
                "srps.srps_paths.text_75",
                "srps.srps_paths.text_74"),
            List.of(
            new PathDefinition.Milestone(20, "srps.srps_paths.text_73", "srps.srps_paths.text_72")),AbundanceRewards::register,Optional.of(new PathDefinition.Palette(0x7B7B01,0xCBC004,0xFFEEA9)),PathNodeAffinities.Status.POOR,List.of(EROSION),
            new PathDefinition.AbilityAccess(true,false,true,Set.of(HUNT))));
    }
    private static PathType nihility() {
        return PathType.register("nihility",new PathDefinition("srps.srps_paths.text_71",ResourceLocation.parse("srps:textures/path_logo/nihility.png"),false,false,
            List.of(0, 0, 0, 75, 15),false,List.of("srps.srps_paths.text_70", "srps.srps_paths.text_69"),List.of(
                "srps.srps_paths.text_68",
                "srps.srps_paths.text_67",
                "srps.srps_paths.text_66"),
            List.of(
            new PathDefinition.Milestone(0, "srps.srps_paths.text_65", "srps.srps_paths.text_64")),NihilityRewards::register,Optional.empty(),PathNodeAffinities.Status.GOOD));
    }
    private static PathType preservation() {
        return PathType.register("preservation",new PathDefinition("srps.srps_paths.text_63",ResourceLocation.parse("srps:textures/path_logo/preservation.png"),true,true,
            List.of(10, 10, 50, 10, 10),true,List.of("srps.srps_paths.text_62","srps.srps_paths.text_61"),
            List.of("srps.srps_paths.text_60","srps.srps_paths.text_59","srps.srps_paths.text_58","srps.srps_paths.text_57"),
            List.of(new PathDefinition.Milestone(20,"srps.parameter.amber_crystal","srps.amber.milestone")),
            PreservationRewards::register,Optional.of(new PathDefinition.Palette(0xF08C49,0xFFFF87,0xFFFFD5)),PathNodeAffinities.Status.GOOD,List.of(AMBER_CRYSTAL)));
    }
    private static PathType elation() {
        return PathType.register("elation",new PathDefinition("srps.srps_paths.text_49",ResourceLocation.parse("srps:textures/path_logo/elation.png"),true,true,
            List.of(10, 10, 0, 20, 50),true,List.of("srps.srps_paths.text_48", "srps.srps_paths.text_47", "srps.srps_paths.text_46"),List.of(
                "srps.srps_paths.text_44",
                "srps.srps_paths.text_43",
                "srps.srps_paths.text_42",
                "srps.srps_paths.text_41",
                "srps.srps_paths.text_40",
                "srps.srps_paths.text_39"),
            List.of(
            new PathDefinition.Milestone(0, "srps.srps_paths.text_38", "srps.srps_paths.text_37")),ElationRewards::register,Optional.of(new PathDefinition.Palette(0x54232C,0xC4392D,0xFFB27B)),PathNodeAffinities.Status.POOR,List.of(RANDOM_NUMBER)));
    }
    private static PathType voracity() {
        return PathType.register("voracity",new PathDefinition("srps.srps_paths.text_36",ResourceLocation.parse("srps:textures/path_logo/voracity.png"),false,false,
            List.of(45, 30, 0, 15, 0),true,List.of("srps.srps_paths.text_35", "srps.srps_paths.text_34", "srps.srps_paths.text_33"),List.of(
                "srps.srps_paths.text_32",
                "srps.srps_paths.text_31",
                "srps.srps_paths.text_30"),
            List.of(
            new PathDefinition.Milestone(10, "srps.srps_paths.text_29", "srps.srps_paths.text_28"),
            new PathDefinition.Milestone(20, "srps.srps_paths.text_27", "srps.srps_paths.text_26"),
            new PathDefinition.Milestone(30, "srps.srps_paths.text_4", "srps.srps_paths.text_17"),
            new PathDefinition.Milestone(40, "srps.srps_paths.text_2", "srps.srps_paths.text_25")),VoracityRewards::register,Optional.empty(),PathNodeAffinities.Status.GOOD));
    }
    private static PathType propagation() {
        return PathType.register("propagation",new PathDefinition("srps.srps_paths.text_24",ResourceLocation.parse("srps:textures/path_logo/propagation.png"),false,false,
            List.of(50, 0, 20, 20, 0),true,List.of("srps.srps_paths.text_23"),List.of(
                "srps.srps_paths.text_22"),
            List.of(
            new PathDefinition.Milestone(10, "srps.srps_paths.text_21", "srps.srps_paths.text_20"),
            new PathDefinition.Milestone(20, "srps.srps_paths.text_19", "srps.srps_paths.text_18"),
            new PathDefinition.Milestone(30, "srps.srps_paths.text_4", "srps.srps_paths.text_17"),
            new PathDefinition.Milestone(40, "srps.srps_paths.text_2", "srps.srps_paths.text_16")),PropagationRewards::register,Optional.empty(),PathNodeAffinities.Status.GOOD));
    }
    private static PathType trailblaze() {
        return PathType.register("trailblaze",new PathDefinition("srps.srps_paths.text_15",ResourceLocation.parse("srps:textures/path_logo/trailblaze.png"),true,true,
            List.of(20, 20, 10, 20, 20),true,List.of("srps.srps_paths.text_14", "srps.srps_paths.text_13"),List.of(
                "srps.srps_paths.text_12",
                "srps.srps_paths.text_11"),
            List.of(
            new PathDefinition.Milestone(0, "srps.srps_paths.text_10", "srps.srps_paths.text_9"),
            new PathDefinition.Milestone(10, "srps.srps_paths.text_8", "srps.srps_paths.text_7"),
            new PathDefinition.Milestone(20, "srps.srps_paths.text_6", "srps.srps_paths.text_5"),
            new PathDefinition.Milestone(30, "srps.srps_paths.text_4", "srps.srps_paths.text_3"),
            new PathDefinition.Milestone(40, "srps.srps_paths.text_2", "srps.srps_paths.text_1")),TrailblazeRewards::register,Optional.of(new PathDefinition.Palette(0xFEC860,0xAA672D,0x40403E)),PathNodeAffinities.Status.POOR));
    }
}
