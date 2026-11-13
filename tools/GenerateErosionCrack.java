import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.metadata.IIOMetadataNode;

// 在原生像素网格绘制细裂缝和分级流光，导出八帧贴图与最近邻预览。
public final class GenerateErosionCrack {
    private static final int SIZE=32,FRAMES=8;
    private static final int[] PALETTE={0xFF438C84,0xFF5FAE99,0xFF74BCA3,0xFF81CBAE,
        0xFFAEEAC8,0xFFD4C69A,0xFFE8AD65,0xFFF6A64B,0xFFFFC965,0xFFFFE780,
        0xFFFCFA7F,0xFFFFF2A0,0xFFFFF8C5,0xFFFFFDE3};
    private static final int[][] STROKES={
        {15,16, 15,14, 16,13, 16,11, 14,9, 14,7, 13,6, 14,4, 13,2},
        {15,16, 17,15, 18,13, 20,12, 20,10, 22,9, 22,7, 25,5, 26,3},
        {15,16, 18,17, 20,16, 22,17, 24,16, 25,14, 28,13, 30,13},
        {15,16, 16,18, 18,20, 18,22, 20,23, 20,25, 23,27, 24,30},
        {15,16, 13,18, 12,20, 10,21, 10,23, 8,25, 8,27, 5,29},
        {15,16, 13,15, 11,15, 9,13, 7,14, 5,12, 3,12, 1,10},
        {14,9, 12,8, 11,6, 9,5},
        {20,12, 23,12, 25,10, 27,10},
        {24,16, 26,18, 28,18, 29,20},
        {18,22, 16,24, 16,27, 15,29},
        {10,21, 7,21, 5,23, 3,23},
        {9,13, 9,11, 7,9, 5,9},
        {16,11, 18,10, 18,8},
        {12,20, 13,22, 12,24},
        {20,25, 22,24, 24,24},
        {22,7, 21,5, 22,3},
        {8,27, 6,26, 3,27},
        {7,21, 7,19, 5,18}
    };
    public static void main(String[] args) throws Exception {
        Path root=Path.of(args.length==0?".":args[0]);
        Path texture=root.resolve("src/main/resources/assets/srps/textures/entities/erosion_crack.png");
        Path previews=root.resolve("assets-source/erosion-crack");Files.createDirectories(previews);
        byte[][] mask=new byte[SIZE][SIZE];
        for(int branch=0;branch<STROKES.length;branch++) {
            var stroke=STROKES[branch];byte depth=(byte)(branch<6?1:branch<20?2:3);
            for(int i=2;i<stroke.length;i+=2)line(mask,depth,stroke[i-2],stroke[i-1],stroke[i],stroke[i+1]);
        }
        for(int y=1;y<SIZE-1;y++)for(int x=1;x<SIZE-1;x++)if(mask[y][x]==1 && Math.hypot(x-15,y-16)<=8) {
            int nx=x+(Math.abs(x-15)<=Math.abs(y-16)?1:0),ny=y+(Math.abs(x-15)>Math.abs(y-16)?1:0);
            if(mask[ny][nx]==0)mask[ny][nx]=4;
        }
        var frames=new BufferedImage[FRAMES];var sheet=new BufferedImage(SIZE,SIZE*FRAMES,BufferedImage.TYPE_INT_ARGB);
        for(int frame=0;frame<FRAMES;frame++) {
            frames[frame]=new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_ARGB);
            for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++)if(mask[y][x]!=0) {
                double distance=Math.hypot(x-15,y-16);
                double wave=Math.cos(frame*Math.PI*2/FRAMES-distance*.28);
                double brightness=.96-.8*Math.min(1,distance/18)+.16*wave-.055*(mask[y][x]-1);
                int color=PALETTE[(int)Math.round(Math.clamp(brightness,0,1)*(PALETTE.length-1))];
                frames[frame].setRGB(x,y,color);sheet.setRGB(x,y+frame*SIZE,color);
            }
        }
        verify(sheet);
        Files.createDirectories(texture.getParent());ImageIO.write(sheet,"png",texture.toFile());
        var contact=new BufferedImage(4*SIZE*6,2*SIZE*6,BufferedImage.TYPE_INT_ARGB);
        var graphics=contact.createGraphics();graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        for(int i=0;i<FRAMES;i++)graphics.drawImage(frames[i],(i%4)*SIZE*6,(i/4)*SIZE*6,SIZE*6,SIZE*6,null);
        graphics.dispose();ImageIO.write(contact,"png",previews.resolve("frames-6x.png").toFile());
        gif(frames,previews.resolve("animated-6x.gif"));
        System.out.println("Verified: eight distinct 32x32 frames; thicker main cracks and fine branches; mint/orange/gold palette; binary alpha; smooth wraparound; 0.8-second loop.");
    }
    private static void line(byte[][] mask,byte depth,int x,int y,int endX,int endY) {
        int dx=Math.abs(endX-x),dy=-Math.abs(endY-y),sx=x<endX?1:-1,sy=y<endY?1:-1,error=dx+dy;
        while(true) {
            if(mask[y][x]==0 || mask[y][x]>depth)mask[y][x]=depth;
            if(x==endX && y==endY)return;
            int twice=error*2;
            if(twice>=dy) {error+=dy;x+=sx;}
            if(twice<=dx) {error+=dx;y+=sy;}
        }
    }
    private static void verify(BufferedImage sheet) {
        if(sheet.getWidth()!=SIZE || sheet.getHeight()!=SIZE*FRAMES)throw new AssertionError("Invalid frame sheet size");
        var hashes=new HashSet<Integer>();
        for(int frame=0;frame<FRAMES;frame++) {
            int[] pixels=sheet.getRGB(0,frame*SIZE,SIZE,SIZE,null,0,SIZE);var colors=new HashSet<Integer>();
            for(int pixel:pixels) {
                if(pixel!=0 && Arrays.stream(PALETTE).noneMatch(color -> color==pixel))throw new AssertionError("Unexpected palette entry");
                colors.add(pixel);
            }
            if(colors.size()<7 || !hashes.add(Arrays.hashCode(pixels)))throw new AssertionError("Insufficient gradient or duplicate frame: "+frame+", colors="+colors.size());
            if(!colors.contains(0xFFF6A64B))throw new AssertionError("Orange accent missing from frame "+frame);
            for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++) {
                int current=sheet.getRGB(x,frame*SIZE+y),next=sheet.getRGB(x,((frame+1)%FRAMES)*SIZE+y);
                if((current==0)!=(next==0))throw new AssertionError("Crack geometry flickers");
                if(current!=0 && Math.abs(index(current)-index(next))>3)throw new AssertionError("Abrupt palette jump between frames");
            }
        }
    }
    private static int index(int color) {
        for(int i=0;i<PALETTE.length;i++)if(PALETTE[i]==color)return i;
        throw new AssertionError("Unknown color");
    }
    private static void gif(BufferedImage[] frames,Path output) throws Exception {
        var writer=ImageIO.getImageWritersByFormatName("gif").next();
        try(var stream=ImageIO.createImageOutputStream(output.toFile())) {
            writer.setOutput(stream);writer.prepareWriteSequence(null);
            for(int i=0;i<frames.length;i++) {
                var enlarged=new BufferedImage(SIZE*6,SIZE*6,BufferedImage.TYPE_INT_ARGB);var graphics=enlarged.createGraphics();
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                graphics.drawImage(frames[i],0,0,SIZE*6,SIZE*6,null);graphics.dispose();
                var metadata=writer.getDefaultImageMetadata(javax.imageio.ImageTypeSpecifier.createFromRenderedImage(enlarged),writer.getDefaultWriteParam());
                String format=metadata.getNativeMetadataFormatName();var tree=(IIOMetadataNode)metadata.getAsTree(format);
                var control=(IIOMetadataNode)tree.getElementsByTagName("GraphicControlExtension").item(0);
                control.setAttribute("delayTime","10");control.setAttribute("disposalMethod","restoreToBackgroundColor");
                if(i==0) {
                    var extensions=new IIOMetadataNode("ApplicationExtensions");var loop=new IIOMetadataNode("ApplicationExtension");
                    loop.setAttribute("applicationID","NETSCAPE");loop.setAttribute("authenticationCode","2.0");loop.setUserObject(new byte[]{1,0,0});
                    extensions.appendChild(loop);tree.appendChild(extensions);
                }
                metadata.setFromTree(format,tree);writer.writeToSequence(new IIOImage(enlarged,null,metadata),writer.getDefaultWriteParam());
            }
            writer.endWriteSequence();
        } finally {writer.dispose();}
    }
}
