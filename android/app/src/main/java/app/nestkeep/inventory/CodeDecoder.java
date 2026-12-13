package app.nestkeep.inventory;

import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import java.util.EnumMap;
import java.util.Map;

public final class CodeDecoder {
    private static Result read(LuminanceSource source) throws NotFoundException {
        Map<DecodeHintType,Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.TRY_HARDER, true); hints.put(DecodeHintType.CHARACTER_SET, "UTF-8");
        MultiFormatReader reader = new MultiFormatReader();
        try { return reader.decode(new BinaryBitmap(new HybridBinarizer(source)), hints); }
        finally { reader.reset(); }
    }
    public static String argb(int[] pixels,int width,int height) throws NotFoundException { return read(new RGBLuminanceSource(width,height,pixels)).getText(); }
    public static String camera(byte[] data,int width,int height) throws NotFoundException {
        try { return read(new PlanarYUVLuminanceSource(data,width,height,0,0,width,height,false)).getText(); }
        catch(NotFoundException first) { byte[] rotated=new byte[width*height];for(int y=0;y<height;y++)for(int x=0;x<width;x++)rotated[x*height+height-y-1]=data[y*width+x];return read(new PlanarYUVLuminanceSource(rotated,height,width,0,0,height,width,false)).getText(); }
    }
}
