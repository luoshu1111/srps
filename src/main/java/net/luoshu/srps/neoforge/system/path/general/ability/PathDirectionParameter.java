package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.world.phys.Vec3;

public record PathDirectionParameter(Vec3 vector,boolean positional,boolean horizontal,boolean reversed) {
    public PathDirectionParameter {
        if(vector==null || !PathAbilityMovement.finite(vector))throw Texts.error("srps.path_direction_parameter.text_1");
    }
    public static PathDirectionParameter fixed(Vec3 vector) {return new PathDirectionParameter(vector,false,false,false);}
    public static PathDirectionParameter toward(Vec3 position) {return new PathDirectionParameter(position,true,false,false);}
    public PathDirectionParameter horizontally() {return new PathDirectionParameter(vector,positional,true,reversed);}
    public PathDirectionParameter reverse() {return new PathDirectionParameter(vector,positional,horizontal,!reversed);}
    public Vec3 resolve(Vec3 origin) {
        var result=positional?vector.subtract(origin):vector;
        if(horizontal)result=result.multiply(1,0,1);
        return reversed?result.scale(-1):result;
    }
}
