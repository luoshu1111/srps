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
    private static void sources() {
        add("ex_nihilo","无中生有","......a....../.....aha...../......a....../............./....hhhhh..../..hh.....hh../.hm...a...ms./.hm..aha..ms./.hm...a...ms./..hs.....ss../....sssss..../............./...a.....a...");
        add("current_erosion","侵蚀读取","..hhhhhhh..../..hmmamms..../..hmammms..../..hmmaams..../..hmmamms..../..hmammms..../..sssssss..../......a....../.....aaa...../......a....../..hhhhhhh..../..hmh.mms..../..hmh.mms..../..sssssss..");
        add("condensation","凝结",".....hhh...../....hmmms..../....hshss..../.....mms...../..hh.hmh.hh../..hmhmmmhms../...hmmmms..../....hmms...../.a..hms...a../..a.hms..a.../...aaaaaa..../.hhhhhhhhhhh./..sssssssss..");
        add("erosion_transfer","侵蚀转移","..hh.....hh../.hmmh...hmms./..ss.....ss../.hmmh...hmms./.hmmh...hmms./..ms.....ms../............./....a......../.aaaaaaa...../....a...a..../.......aaa.../......ahmha../.......aaa...");
        add("last_reprieve","回光返照","......a....../..a..aha..a../...a..a..a.../.....hhh...../...hhmmmhh.../..hmmmmmmms../..hmmahmmms../..hmmammmms../..hmmaaamms../...hmmmms..../....hhhs...../......s......");
        add("wait_trigger","等待触发",".hhhhhhhhhhh./..hmmmmmmms../..h.aaaa.s.../...h.aa.s..../....h.as...../.....hs....../.....hm....../....haas...../...haaaas..../..haaaaaas.../..hmmmmmmms../.sssssssssss.");
        add("ignore_collision","无视碰撞",".....hms...../.....hms...../..hh.hms...../..mm.hms..a../.....hms..aa./.aaaaaaaaaaa./.....hms..aa./..hm.hms..a../..ms.hms...../..m..hms...../.hs..hms...../.....hms.....");
        add("transfigure","幻化",".........a.../..hhhhhhaha../..hmmmmmsa.../..hmmmmms..../..hmmmmms..../..sssssss..../............./...a...a...../...a...a...../..aaa.aaa..../...a...a...../............./..sssssss....");
        add("entity_block","生物方块","...hhh......./...hms......./....s......../..hhmhh....../..hmmms....../...hms......./...h.h......./..hs.hs....../.....a......./....aaa....../..hhhhhhh..../..hmmmmms..../..sssssss....");
        add("block_range","范围方块","....aaaaa..../..aa.....aa../.a.........a./a..hhh.hhh..a/a..hms.hms..a/a..sss.sss..a/a...........a/a..hhh.hhh..a/a..hms.hms..a/.a.sss.sss.a./..aa.....aa../....aaaaa....");
        add("entity_position","生物位置","...hhh......./...hms......./....s......../..hhmhh....../..hmmms....../...hms......./...h.h......./..hs.hs....../.......aaa.../......ahmha../......ahmha../.......aaa.../........a....");
        add("entity_type_filter","筛选生物","..hh...hh..../..ms...ms..../.hmms.hmms.../............./.hhhhhhhhhhh./..hmmmmmmms../...hmmmmms.../....hmmms..../.....hms...../.....hms...../.....aaa...../......a......");
        add("block","方块","..hhhhhhh..../..hmmmmas..../..hmmmamas.../..hmmaaamas../..hmmmamas.../..hmmmmms..../..sssssss..../......a....../.....aha...../......a......");
        add("sneaking","下蹲","............../............../.......hhh..../.......hms..../.......sss..../.....hh......./....hmmhh...../...hmms.hh..../...hmhhhhh..../....mmms....../.......ms...../...hmmmmms..../...sssssss..../.aaaaaaaaaaa..");
        add("sprinting","疾跑",".........hhh./........hmms./.........ss../......hhh..../.aa..hmmshh../aaa.hmmss..h./....hmms...../...hhhmmh..../..hms..hms.../.hms....hm.../.ss......hms./..aaa.....ss./.aaa.........");
        add("jumping","跳跃","......a....../.....aha...../......a....../..hhh.a....../..hms.a....../...sh.a....../.h.hmh.h...../..hmmmh....../...hmsh....../..hms.hms..../..ss...ss..../............./.aaaaaaaaaaa.");
        add("count","触发计数","............./..h...h...h../..hm..hm..hm./..hm..hm..hm./..hm..hm..hm./..hm..hm..hm./..hm..hm..hm./..hm..hm..hm./..ss..ss..ss./............./.aaaaaaaaaaa./.hmmmmmmmmms./.sssssssssss.");
        add("event_value","事件数值",".hhhhh......./.hmmms.....a./.h.ah.h...ha./.h.ah.h..has./.h.ah.h.has../.h.ah.hhas.../.h....hss..../.hhhhhh....../.sssss....h../........hha../..hhhhh.hsa../..hmmms..sa../..sssss......");
        add("ratio","比例换算","..hhh.....aa./.hmmmh...aa../.hm.hms.aa.../.hmmms.aa..../..sss.aa...../.....aa....../....aa......./...aa..hhh.../..aa..hmmmh../.aa...hm.hms./aa....hmmms../.......sss...");
        add("store","积攒","......a....../.....aha...../......a....../....a...a..../............./.hhhhhhhhhhh./.hmmmmmmmmms./.hmsssssssms./.hmaaaaaaams./.hmaaaaaaams./.hmaaaaaaams./.hmmmmmmmmms./..sssssssss..");
        add("self","自身",".....hhh...../....hmmmh..../....hmmms..../.....sss...../............./...hhhhhhh.../..hmmmmmmmh../..hmmmmmmms../..hmmmmmmms../..sssssssss../.....a......./....aha....../.....a.......");
        add("other","事件中的任何生物",".......hhh.../......hmmmh../......hmmms../.......sss.../............./a....hhhhhhh./aa..hmmmmmmmh/ahhhmmmmmmmms/aa..hmmmmmmms/a...sssssssss/............./.............");
        add("heal","治疗","..hhh...hhh../.hmmmh.hmmmh./hmmmmmhmmmmmh/hmmmmmammmmms/hmmmmaaammmms/hmmmmmammmmms/.hmmmmmmmmms./..hmmmmmmms../...hmmmmms.../....hmmms..../.....hms...../......s......");
        add("read","读取",".hhhhhhhhhhh./.hmmmmmmmmms./.hm..h..hmms./.hm..h..hmms./.hmhhhhhhmms./.hm..h..hmms./.hmhhhhhhmms./.hm..h..hmms./.hm..h..hmms./.hmmmmmmmmms./.hmaaaaaaams./.sssssssssss.");
        add("constant","常数",".hhhhhhhhhhh./.hmmmmmmmmms./.hmhhhhhmmms./.hmhssshmmms./.hmm..hmmmms./.hmm.hmmmams./.hm.hmmmaaas./.hmhhhhmmams./.hmmmmmmmmms./.sssssssssss.");
        add("direction","方向","......a....../.....aha...../....ahmha..../......h....../......h....../.s....h....s./.mhhhhahhhhm./.s....h....s./......h....../......h....../.....sss.....");
        add("range","范围","....aaaaa..../..aa.....aa../.a...hh....a./a...hmms....a/a....ss.....a/a..hh...hh..a/a.hmms.hmms.a/.a.ss...ss.a./..aa.....aa../....aaaaa....");
        add("filter","筛选",".a...hh...a../............./.hhhhhhhhhhh./..hmmmmmmms../...hmmmmms.../....hmmms..../.....hms...../.....hms...../.....hms...../......a....../.....aha...../......a......");
        add("motion","施加运动","............./a.......hhhhh/aa......hmmms/ahhhha..hmmms/aa......hmmms/a.......hmmms/........sssss/.hhh........./..hh........./...h.........");
        add("support","承托","....hhh....../....hms....../....hmshh..../....hmmmms.../....ssssss.../............./.aaaaaaaaaaa./.hmmmmmmmmms./.sssssssssss./......h....../.....hhh...../....hhhhh....");
        add("health_change","血量变动","..hhh...hhh../.hmmmh.hmmmh./hmmmmmhmmmmmh/hmmmammmmmmms/hmmamahmmmmas/aaamamaaamaa./.hmaaammmms../..hmmmmmmms../...hmmmmms.../....hmmms..../.....hms...../......s......");
        add("move","移动","......hhh..../.....hmmms.../......sss..../..hh..hh...../..ss.hmma..../....hmmaaa.../....hms.a..../...hhmsh...../..hmss.hm..../..ss....hm.../.aaa....ss.../aaa..........");
    }
    public static void main(String[] args) throws Exception {
        sources();
        var root=Path.of(args.length==0?".":args[0]).toAbsolutePath().normalize();
        var expected=new java.util.HashSet<String>();
        var definitions=root.resolve("src/main/java/net/luoshu/srps/neoforge/system/path/general");
        var pattern=java.util.regex.Pattern.compile("[A-Z_]+\\(\"([a-z_]+)\",\"");
        var matches=pattern.matcher(Files.readString(definitions.resolve("../content/BuiltinNode.java")));
        while(matches.find())if(!matches.group(1).equals("harm"))expected.add(matches.group(1));
        expected.addAll(java.util.Set.of("move","health_change","entity_position","entity_type_filter","entity_block","block_range","block","transfigure","ignore_collision","direction","wait_trigger","last_reprieve","erosion_transfer","condensation","current_erosion","ex_nihilo"));
        if(!expected.equals(ART.keySet()))throw new IllegalArgumentException("Builtin node/source coverage differs: expected "+expected+", actual "+ART.keySet());
        var target=root.resolve("src/main/resources/assets/srps/textures/ui/ability_nodes");
        var previews=root.resolve("assets-source/node-icons");
        Files.createDirectories(root.resolve("src/main/resources/assets/srps/textures/mob_effect"));Files.createDirectories(target);Files.createDirectories(previews);Files.createDirectories(root.resolve("assets-source/ability-rules"));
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
            ImageIO.write(icon,"PNG",(entry.getKey().equals("last_reprieve")?root.resolve("src/main/resources/assets/srps/textures/mob_effect/last_reprieve.png"):java.util.Set.of("move","health_change","block").contains(entry.getKey())?root.resolve("src/main/resources/assets/srps/textures/ui/ability_rules/"+entry.getKey()+".png"):target.resolve(entry.getKey()+".png")).toFile());
            index++;
        }
        g.dispose();
        ImageIO.write(sheet,"PNG",previews.resolve("preview.png").toFile());
        var rules=root.resolve("src/main/resources/assets/srps/textures/ui/ability_rules");
        var ids=new String[]{"none","hit","hurt","move","health_change","block","sneaking","sprinting","jumping"};
        var rulePreview=new BufferedImage(1080,190,BufferedImage.TYPE_INT_RGB);
        var rg=rulePreview.createGraphics();
        rg.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        rg.setColor(new Color(0x0c121b));rg.fillRect(0,0,1080,190);
        rg.setColor(new Color(0xe4eff5));rg.setFont(new Font("Microsoft YaHei",Font.BOLD,20));rg.drawString("触发器与条件 · 每个图标一张基础图",22,30);
        var names=new String[]{"选择触发器","造成伤害后","受到伤害后","移动","血量变动","方块","下蹲","疾跑","跳跃"};
        for(int i=0;i<ids.length;i++) {
            var icon=ImageIO.read((i<6?rules:target).resolve(ids[i]+".png").toFile());
            if(icon.getWidth()!=16 || icon.getHeight()!=16)throw new IllegalArgumentException("Invalid rule icon: "+ids[i]);
            int x=24+i*106;
            rg.setColor(new Color(0x18222c));rg.fillRect(x+10,50,64,64);rg.drawImage(icon,x+10,50,64,64,null);
            rg.setColor(new Color(0xe4eff5));rg.setFont(new Font("Microsoft YaHei",Font.PLAIN,12));rg.drawString(names[i],x+4,137);
            rg.drawImage(icon,x+34,155,null);
        }
        rg.dispose();ImageIO.write(rulePreview,"PNG",root.resolve("assets-source/ability-rules/preview.png").toFile());
        System.out.println("Generated "+ART.size()+" base node icons (16x16) and current rule previews.");
    }
}
