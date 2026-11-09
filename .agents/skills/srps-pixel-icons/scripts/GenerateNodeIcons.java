import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import javax.imageio.ImageIO;

// 按统一色板导出能力节点基础像素图和审阅图。
public final class GenerateNodeIcons {
    private static final LinkedHashMap<String,String[]> ART=new LinkedHashMap<>();
    private static final LinkedHashMap<String,String> NAMES=new LinkedHashMap<>();
    private static final int[] PALETTE={0x101923,0x536b7d,0x9db4c5,0xe4eff5,0xd5b77b};
    private static void add(String id,String name,String rows) {
        ART.put(id,rows.split("/",-1));NAMES.put(id,name);
    }
    private static void variant(String id,String name,String base,String badge) {
        char[][] pixels=new char[14][14];
        for(var row:pixels)java.util.Arrays.fill(row,'.');
        var source=ART.get(base);
        for(int y=0;y<source.length;y++)for(int x=0;x<source[y].length();x++)pixels[y][x]=source[y].charAt(x);
        var rows=badge.split("/",-1);
        for(int y=0;y<rows.length;y++)for(int x=0;x<rows[y].length();x++)if(rows[y].charAt(x)!='.')pixels[9+y][9+x]=rows[y].charAt(x);
        var result=new String[14];for(int y=0;y<14;y++)result[y]=new String(pixels[y]);
        ART.put(id,result);NAMES.put(id,name);
    }
    private static void sources() {
        add("affix_long_jump","奋跃",".......hh...../......hmh...../.......ss...../.....hh......./...hhmhhhh..../..hms..mmms.../......hm....../....hhm..aaa../...hms...aa.../..hm....a.a.../.ss.........../..aaaaaaaaaa../..............");
        add("affix_climbing","攀援","..h......m..../..hhhhhhhm..../..h......m..../..h..aa..m..../..hhahhahm..../..h..aa..m..../..h..aa..m..../..hhhahhhm..../..h..a...m..../..h......m..../..hhhhhhhm..../..h......s..../..............");
        add("affix_air_steer","空中转向","......hhhh..../....hhmmms..../...hm......a../..hm......aa../.hm....aaaaa../.hm.......aa../.hm........a../..hm........./..hmm....h.../...hmmmmms.../....sssss..../..............");
        add("tb_moving","行进中","............../............../....hh......../....hh......../............../.....mm......./...mmh.mm..a../.mm.h....aaaa./....h......a../...h.hh......./...h...mmm..../..h.........../............../..............");
        add("tb_ascending","向上攀行","............../............../....hh......../....hh.....a../..........aaa./.....mm..a.a.a/...mmh.mm..a../.mm.h......a../....h......a../...h.hh......./...h...mmm..../..h.........../............../..............");
        add("tb_descending","向下行进","............../............../....hh......../....hh.....a../...........a../.....mm....a../...mmh.mma.a.a/.mm.h.....aaa./....h......a../...h.hh......./...h...mmm..../..h.........../............../..............");
        add("tb_sky","露天","............../.....a......../............../....hhhm....../..a.hhmm.a..../....hmmm....../....mmmm....../............../.....a......../............../............../............../.mmmmmmmmmmmm./..............");
        add("tb_shelter","遮蔽","............../............../......m......./.....h.mm...../...hh....m..../..h.......mm../.hhhhhhhhhhhm./...m......s.../...m......s.../...m......s.../...m......s.../...m......s.../...maaaaaas.../..............");
        add("tb_dark","暗处","............../............../....h........./...hh......a../...hh........./...hh........./...hh........./...hhm......../...hhmmmm.a.../...hhmmmm...../....hmmmm...../............../............../..............");
        add("tb_rain","雨中","............../............../......m......./.....h.mm...../...hh....m..../..h.......mm../.hhhhhhhhhhhm./............../...a...a...a../...a...a...a../..a...a...a.../..a...a...a.../............../..............");
        add("tb_climbing","攀附","............../...h......m.../...h......m.../...hmmammmm.../...h.aaa..m.../...ha.a.a.m.../...hmmammmm.../...h..a...m.../...h..a...m.../...hmmmmmmm.../...h......m.../...h......m.../...hmmmmmmm.../..............");
        add("tb_speed","行进速度","............../............../....hh...aaaa./....hh......../.........aaa../.....mm......./...mmh.mm...../.mm.h........./....h........./...h.hh......./...h...mmm..../..h.........../............../..............");
        add("tb_air","剩余氧气","............../.........hhm../...hhh...hmm../..h...m..mmm../.h.....m....../.h.....m....../.h.....m....../..m...m...a.../...mmm......../..........a.../.......hmmm.../.mm...h....mm./...mhh......../..............");
        add("tb_fall","坠落距离","............../............../......a....m../......a...hm../......a....m../....a.a.a..m../.....aaa..hm../......a....m../...........m../..........hm../............../............../..mmmmmmmmmm../..............");
        add("tb_altitude","世界高度","............../............../.aa.........../.a............/.a.......hhhh./.a.......h..../.aa......h..../.a.......h..../.a...hhhhh..../.a...h......../.a...h......../.....h......../.hhhhh......../..............");
        add("tb_food","饱食余量","............../............../............../....hhm......./...hhmmm....../..hhmmmmm...../..hmmmmmm...../..mmmmmmm...../...mmmmmh...../....mmm..h..../..........h.../...........hh./..aaaaa....h../..............");
        add("tb_light","环境亮度","............../.....a......../............../....hhhm....a./..a.hhmm.a..a./....hmmm....a./....mmmm....a./..........a.a./.....a....a.a./..........a.a./..........a.a./...ssssss.a.a./............../..............");
        add("tb_walk_distance","步行里程","............../............../....hh......../....hh......../............../.....mm......./...mmh.mm...../.mm.h........./....h........./...h.hh......./...h...mmm..../..h.........../.a.....a....a./.aaaaaaaaaaaa.");
        add("tb_swim_distance","游泳里程","............../.........hhm../...hhh...hmm../..h...m..mmm../.h.....m....../.h.....m....../.h.....m....../..m...m......./...mmm......../............../.......hmmm.../.mm...h....mm./...mhh.a....../.aaaaaaaaaaaa.");
        add("tb_step","越障","............../......a......./.....aaa....../....a.a.a...../......a..hhhh./......a..h..../......a..h..../.........h..../.....hhhhh..../.....h......../..m..h......../.....h......../.hhhhh......../..............");
        add("tb_cushion","落地缓冲","............../............../......a......./......a......./......a......./....a.a.a...../.....aaa....../......a......./............../..h......mm.../...hh.hhh..mm./.....h......../..mmmmmmmmmm../..............");
        add("tb_breathe","换气","............../.........hhm../...hhh...hmm../..h...m..mmm../.h.....m....../.h.....m..a.../.h.....m..a.../..m...m.aaaaa./...mmm....a.../..........a.../.......hmmm.../.mm...h....mm./...mhh......../..............");
        add("tb_extinguish","拂灭余火","............../............../.......m...a../.......m..a.a./.......m.a.a../......hma.a.../......hama..../......ama...../.....ahamm..../....ahammm..../...a.ahmmm..../..a.a........./...a........../..............");
        add("count","触发计数","............./..h...h...h../..hm..hm..hm./..hm..hm..hm./..hm..hm..hm./..hm..hm..hm./..hm..hm..hm./..hm..hm..hm./..ss..ss..ss./............./.aaaaaaaaaaa./.hmmmmmmmmms./.sssssssssss.");
        add("chance","概率触发",".....hhh...../....hmmmh..../...hmhhmmh.../..hmmhhmmmh../.hmmmmmmmmmh./.hmhhmmmhhms./.hmhhmmmhhms./.hmmmmmmmmms./..hmmhhmmms../...hmhhmms.../....hmmms..../.....sss...../......a......");
        add("event_value","伤害数值",".hhhhh......./.hmmms.....a./.h.ah.h...ha./.h.ah.h..has./.h.ah.h.has../.h.ah.hhas.../.h....hss..../.hhhhhh....../.sssss....h../........hha../..hhhhh.hsa../..hmmms..sa../..sssss......");
        add("ratio","比例换算","..hhh.....aa./.hmmmh...aa../.hm.hms.aa.../.hmmms.aa..../..sss.aa...../.....aa....../....aa......./...aa..hhh.../..aa..hmmmh../.aa...hm.hms./aa....hmmms../.......sss...");
        add("store","积攒","......a....../.....aha...../......a....../....a...a..../............./.hhhhhhhhhhh./.hmmmmmmmmms./.hmsssssssms./.hmaaaaaaams./.hmaaaaaaams./.hmaaaaaaams./.hmmmmmmmmms./..sssssssss..");
        add("self","自身",".....hhh...../....hmmmh..../....hmmms..../.....sss...../............./...hhhhhhh.../..hmmmmmmmh../..hmmmmmmms../..hmmmmmmms../..sssssssss../.....a......./....aha....../.....a.......");
        add("other","事件对方",".......hhh.../......hmmmh../......hmmms../.......sss.../............./a....hhhhhhh./aa..hmmmmmmmh/ahhhmmmmmmmms/aa..hmmmmmmms/a...sssssssss/............./.............");
        add("ally","附近队友","..hh.....hh../.hmmh...hmmh./.hmms...hmms./..ss.....ss../............./.hhhh...hhhh./hmmmms.hmmmms/hmmmms.hmmmms/ssssss.ssssss/......a....../.....aaa...../......a......");
        add("enemies","附近敌人","..hh.....hh../.hmmh...hmmh./.hmms...hmms./..ss.....ss../............./.hhhh...hhhh./hmmmms.hmmmms/hmmmms.hmmmms/ssssss.ssssss/.....a.a...../......a....../.....a.a.....");
        add("heal","治疗","..hhh...hhh../.hmmmh.hmmmh./hmmmmmhmmmmmh/hmmmmmammmmms/hmmmmaaammmms/hmmmmmammmmms/.hmmmmmmmmms./..hmmmmmmms../...hmmmmms.../....hmmms..../.....hms...../......s......");
        add("repair","修复",".........hh../........hms.h/.......hms.hm/.......hms.hm/........hmmm./.......hmss../......hms..../.....hms...../....hms....../...hms......./..hmshh....../..hmhmh....../...sss.......");
        add("affix","词条效果","......h....../.....hmh...../....hmmmh..../...hhmmmhh.../..hhmmammhh../.hhmmahammmh./.hmmmaham mms./..hmmmaamms../...hmmmmms.../....hmmms..../.....hms...../......s......".replace(" ",""));
        add("health","自身生命","..hhh...hhh../.hmmmh.hmmmh./hmmhhmhmmmmmh/hmmhmmmmmmmms/hmmmmmmmmmmms/hmmmmmmmmmmms/.hmmmmmmmmms./..hmmmmmmms../...hmmmmms.../....hmmms..../.....hms...../......s......");
        add("missing_health","自身缺血","..hhh...hhh../.hmmmh.hmmmh./hmsssmmsssmms/hmssssssssmms/hmssssssssmms/hmssssssssmms/.hmsssssssm s./..hmsssssms../...hmaaa ms.../....hmmms..../.....hms...../......s......".replace(" ",""));
        variant("target_health","生物生命","health","..a../.aaa./a.a.a/.aaa./..a..");
        variant("target_missing","生物缺血","missing_health","..a../.aaa./a.a.a/.aaa./..a..");
        add("energy","虚数能余量","......aaa..../.....ahha..../....ahha...../...ahha....../..ahhaaaaa.../.ahhhhhha..../.aaaaahha..../.....ahha..../....ahha...../...ahha....../..ahha......./.aaa.........");
        add("equipment","装备损耗","..hhh...hhh../.hmmmh.hmmmh./hmmmmmhmmmmmh/hmmmmsmmmmmms/hmhmmsmmmhmms/sshmmsmmmhss./..hmmssmmh.../..hmssmmmh.../..hmmsmmmh.../..hmmssmmh.../..hmmmsmmh.../..hhhhhhhh.../..ssssssss...");
        add("base_value","基础数字",".hhhhhhhhhhh./.hmmmmmmmmms./.hm..ah..hms./.hm.ahh..hms./.hm..hh..hms./.hm..hh..hms./.hm..hh..hms./.hm..hh..hms./.hm.ahhh.hms./.hm......hms./.hhhhhhhhhhh./..sssssssss..");
        add("strength","转为强度",".........a.../........aaa../.......a.a.a./...hh....a.../...hm....a.../...hm..hh..../...hm..hm..../hh.hm..hm..../hm.hm..hm..../hm.hm..hm..../hm.hm..hm..../ss.ss..ss..../.aaaaaaaaaaa.");
        add("below","比例上限",".....hh....../.....hm....../.....hm....../..h..hm..h.../..hh.hm.hh.../...hhhmhh..../....hmmh...../.....hm....../............./.aaaaaaaaaaa./.hmmmmmmmmms./.sssssssssss.");
        add("above","比例下限",".....hh....../....hhhh...../...hhmmhh..../..hh.hm.hh.../..h..hm..h.../.....hm....../.....hm....../.....ms....../............./.aaaaaaaaaaa./.hmmmmmmmmms./.sssssssssss.");
        add("interval","时间间隔","....hhhhh..../..hhmmmmmh.../.hmm.....mh../.hm...a..ms../hmm...a...ms./hm....a...ms./hm....aaa.ms./hm........ms./hmm.......ms./.hm......ms../.hmm....mms../..hmmmm mms.../....sssss....".replace(" ",""));
        add("distance","移动距离","...hh......../..hmmh......./..hmmh......./...mms..hh.../...mms.hmmh../..hmms.hmmh../..sss...mms../........mms../.......hmms../.......sss.../.aaaaaaaaaaa./.a..a..a..a..");
        add("affix_armor_repair","盔甲修复","..hhh...hhh../.hmmmh.hmmmh./hmmmmmhmmmmmh/hmhhmmmmmmmms/hmhmssmmmhmms/sshmssmmmhss./..hmmmmmmh.../..hmmmmmmh.../..hmmmmmmh.../..hmmmaamh.../..hmm aaamh.../..hhhhahhh.../..ssssssss...".replace(" ",""));
        add("affix_weapon_repair","武器修复","..........hhh/.........hhms/........hhms./.......hhms../......hhms.../.....hhms..../..h.hhms...../..hhmms....../...hms......./..smhhh...a../.smh..h..aaa./.mh.......a../aa...........");
        add("affix_shield_repair","盾牌修复",".hhhhhhhhhhh./.hmmmmmmmmms./.hmhhmmmmmms./.hmhmmammmms./.hmmmaaammms./.hmmmmammmms./.hmmmmmmmmms./..hmmmmmmms../..hmmmmmmms../...hmmmmms.../....hmmms..../.....hms...../......s......");
        add("affix_food","饱食恢复","..a...a...a../.ha..ha..ha../..s...s...s../............./.hhhhhhhhhhh./.hmmmmmmmmms./..hmmmmmmms../...hmmmmms.../....hmmms..../....hmmms..../...hhhhhhh.../....sssss....");
        add("affix_phase_step","虚数跃迁","..hh.....hh../.hm.......mh./hm.........ms/hm....a....ms/hm....aa...ms/hm.ahhhaa..ms/hm....aa...ms/hm....a....ms/hm.........ms/.hm.......ms./..hh.....hh../...s.....s...");
        add("affix_water_walk","水上行走","...hh......../...hms......./...hms......./...hms......./...hmmhhhh.../....hmmmmmh../.....ssssss../............./aa..aaa..aaa./.aaa...aaa.../..ss...sss...");
        add("affix_underwater_speed","水下加速","............./aa..aaa..aaa./.aaa...aaa.../............./..hh....a..../.hmmh...aa.../..ss.ahhhaa../...hmm..aa.../..hm.ms.a..../.hm...ms...../..ss...ss..../.............");
        variant("affix_armor_burst","护甲瞬间恢复","affix_armor_repair","..a../.aaa./aahaa/.aaa./..a..");
        variant("affix_shield_burst","盾牌瞬间恢复","affix_shield_repair","..a../.aaa./aahaa/.aaa./..a..");
        variant("affix_weapon_burst","武器瞬间恢复","affix_weapon_repair","..a../.aaa./aahaa/.aaa./..a..");
        add("affix_arrow_refund","箭矢返还","......aa...../.....aha...../....ahaa...../...ahaa....../..ahaa......./.ahaa....hh../aa.aa...hmms./...a...hms.../.......hmss../........hmmh./.........hh../.............");
        add("affix_homing","弹射物追踪",".......hh..../......hmmh.../.....hm..mh../.....hm..ms../......hmms.../.......ss..../...aaa......./..ah.a......./.ah..a...h.../.ah..aaa.h.../..ah....hh.../...ahhhhms.../.....sss.....");
        variant("affix_abundance_heal","丰饶概率回血","heal",".aaa./a...a/a.a.a/a...a/.aaa.");
        variant("affix_destruction_heal","毁灭概率回血","heal","a...a/.a.a./..a../.a.a./a...a");
        variant("affix_heal_spread","回血扩散","heal","..a../..aa./aaaaa/..aa./..a..");
        add("affix_growth","生机催化","........a..../.......aaa.../........a..../..hh........./.hmmh....hh../.hmmmh..hmms./..hmmh.hmmms./...hmmhmmms../....hmmmss.../.....hms...../.....hms...../...aaahaaa.../....sssss....");
        add("affix_thorns","反伤",".hhhhhhhhhhh./.hmmmmmmmmms./.hmmmaammmms./.hmmaa aammms./.hmmmaammmms./.hmmmmmmmmms./.hmmmaammmms./..hmaaam mms../...hmmm mms.../....hmmms..../.....hms...../......s......".replace(" ",""));
        variant("affix_thorns_spread","扩散反伤","affix_thorns","..a../..aa./aaaaa/..aa./..a..");
        add("affix_twins","意外繁育","...hhh.hhh.../..hmmmhmmmh../..hmmmsmmms../...sss.sss.../............./.hhh.....hhh./hmmmh...hmmmh/hmmmh...hmmmh/hmmms...hmmms/.sss..a..sss./.....aaa...../......a......");
        add("affix_inheritance","词条遗传","..hh.....hh../..hmm...hms../...hmm.hms.../....hmmms..../.....hms...../....hmmms..../...hm s.hms.../..hms...hms../..hm.....hm../...aaaaaaa.../....sssss....".replace(" ",""));
        add("affix_devour_entity","吞噬生物",".....hhh...../....hmmmh..../.....sss...../....hmmmh..../....sssss..../............./.h.........h./.hm.......ms./.hmha...ahms./..hmhaaahms../...hmmmmms.../....sssss....");
        add("affix_devour_block","吞噬方块","....hhhhh..../....hmmms..../....hmsms..../....hmmms..../....sssss..../............./.h.........h./.hm.......ms./.hmha...ahms./..hmhaaahms../...hmmmmms.../....sssss....");
        add("affix_devour_item","吞噬物品","......h....../.....hmh...../....hmmmh..../.....hms...../......s....../............./.h.........h./.hm.......ms./.hmha...ahms./..hmhaaahms../...hmmmmms.../....sssss....");
    }
    public static void main(String[] args) throws Exception {
        sources();
        var root=Path.of(args.length==0?".":args[0]).toAbsolutePath().normalize();
        var expected=new java.util.HashSet<String>();
        var definitions=root.resolve("src/main/java/net/luoshu/srps/neoforge/path/general/talent");
        var pattern=java.util.regex.Pattern.compile("[A-Z_]+\\(\"([a-z_]+)\",\"");
        for(var definition:new String[]{"PathAbilityDesign.java","AffixType.java"}) {
            var matches=pattern.matcher(Files.readString(definitions.resolve(definition)));
            while(matches.find()) {
                String id=matches.group(1);
                if(definition.equals("PathAbilityDesign.java")) {if(!java.util.Set.of("condition","harm").contains(id))expected.add(id);}
                else if(!java.util.Set.of("speed","defense","damage","healing").contains(id))expected.add("affix_"+id);
            }
        }
        if(!expected.equals(ART.keySet()))throw new IllegalArgumentException("Node enum/source coverage differs: expected "+expected+", actual "+ART.keySet());
        var target=root.resolve("src/main/resources/assets/srps/textures/ui/ability_nodes");
        var previews=root.resolve("assets-source/node-icons");
        Files.createDirectories(target);Files.createDirectories(previews);Files.createDirectories(root.resolve("assets-source/ability-rules"));
        int columns=8,rows=(ART.size()+columns-1)/columns;
        var sheet=new BufferedImage(1040,76+rows*126,BufferedImage.TYPE_INT_RGB);
        var g=sheet.createGraphics();
        g.setColor(new Color(0x0c121b));g.fillRect(0,0,sheet.getWidth(),sheet.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setFont(new Font("Microsoft YaHei",Font.BOLD,20));g.setColor(new Color(0xe4eff5));
        g.drawString("命途 · 能力节点像素图标",22,30);
        g.setFont(new Font("Microsoft YaHei",Font.PLAIN,12));g.setColor(new Color(0x9db4c5));
        g.drawString("16×16 原生网格 · 冰银与香槟金 · 上方 4× / 下方 1× · 每个图标一张基础图",22,54);
        int index=0;
        for(var entry:ART.entrySet()) {
            var pixels=entry.getValue();
            if(pixels.length>14)throw new IllegalArgumentException(entry.getKey()+": too many rows");
            for(var row:pixels)if(row.length()>14 || !row.matches("[.smha]*"))throw new IllegalArgumentException(entry.getKey()+": "+row);
            var icon=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
            for(int y=0;y<pixels.length;y++)for(int x=0;x<pixels[y].length();x++)if(pixels[y].charAt(x)!='.')
                for(int[] d:new int[][]{{-1,0},{1,0},{0,-1},{0,1}})icon.setRGB(x+1+d[0],y+1+d[1],0xff000000|PALETTE[0]);
            for(int y=0;y<pixels.length;y++)for(int x=0;x<pixels[y].length();x++) {
                int color=".smha".indexOf(pixels[y].charAt(x));if(color>0)icon.setRGB(x+1,y+1,0xff000000|PALETTE[color]);
            }
            int px=20+index%columns*130,py=76+index/columns*126;
            g.setColor(new Color(0x18222c));g.fillRect(px+27,py,64,64);g.drawImage(icon,px+27,py,64,64,null);
            g.setColor(new Color(0xe4eff5));g.setFont(new Font("Microsoft YaHei",Font.PLAIN,12));g.drawString(NAMES.get(entry.getKey()),px+4,py+82);
            g.drawImage(icon,px+50,py+92,null);
            ImageIO.write(icon,"PNG",target.resolve(entry.getKey()+".png").toFile());
            index++;
        }
        g.dispose();
        ImageIO.write(sheet,"PNG",previews.resolve("preview.png").toFile());
        var rules=root.resolve("src/main/resources/assets/srps/textures/ui/ability_rules");
        var ids=new String[]{"path","sprint","hit","hurt","sneaking","low_health","grounded","airborne","in_water","dry"};
        var atlas=new BufferedImage(160,16,BufferedImage.TYPE_INT_ARGB);
        var ag=atlas.createGraphics();
        var rulePreview=new BufferedImage(1080,190,BufferedImage.TYPE_INT_RGB);
        var rg=rulePreview.createGraphics();
        rg.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        rg.setColor(new Color(0x0c121b));rg.fillRect(0,0,1080,190);
        rg.setColor(new Color(0xe4eff5));rg.setFont(new Font("Microsoft YaHei",Font.BOLD,20));rg.drawString("触发器与条件 · 每个图标一张基础图",22,30);
        var names=new String[]{"命途检测","疾跑","造成伤害后","受到伤害后","下蹲","生命≤50%","地面","空中","水中","离水"};
        for(int i=0;i<ids.length;i++) {
            var icon=ImageIO.read(rules.resolve(ids[i]+".png").toFile());
            if(icon.getWidth()!=16 || icon.getHeight()!=16)throw new IllegalArgumentException("Invalid rule icon: "+ids[i]);
            ag.drawImage(icon,i*16,0,null);
            int x=24+i*106;
            rg.setColor(new Color(0x18222c));rg.fillRect(x+10,50,64,64);rg.drawImage(icon,x+10,50,64,64,null);
            rg.setColor(new Color(0xe4eff5));rg.setFont(new Font("Microsoft YaHei",Font.PLAIN,12));rg.drawString(names[i],x+4,137);
            rg.drawImage(icon,x+34,155,null);
        }
        ag.dispose();ImageIO.write(atlas,"PNG",rules.resolve("atlas.png").toFile());
        rg.dispose();ImageIO.write(rulePreview,"PNG",root.resolve("assets-source/ability-rules/preview.png").toFile());
        System.out.println("Generated "+ART.size()+" base node icons (16x16) and a single-row rule atlas (160x16).");
    }
}
