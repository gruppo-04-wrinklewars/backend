package com.wrinklewars.services;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.Semaphore;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Validates static catalog artwork before it reaches persistence. No file names or URLs are dereferenced. */
public final class CatalogImageValidator {
    public static final long MAX_BYTES=10L*1024*1024;
    private static final byte[] PNG={(byte)137,80,78,71,13,10,26,10};
    // Bound the number of simultaneous full-size decodes; never queue unbounded decoded images.
    private static final Semaphore DECODER=new Semaphore(1);
    private CatalogImageValidator() {}
    public record Validated(byte[] data,String type) {}
    private static ResponseStatusException bad(){return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Immagine non valida o danneggiata (16–4000 px)");}
    private static ResponseStatusException unsupported(){return new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"Carica un'immagine PNG, JPEG o WebP statica");}
    public static void checkSize(long size){
        if(size<=0)throw bad();
        if(size>MAX_BYTES)throw new ResponseStatusException(HttpStatus.valueOf(413),"Immagine oltre 10 MB");
    }
    private static boolean ascii(byte[] b,int at,String s){
        byte[] expected=s.getBytes(StandardCharsets.US_ASCII);
        return at>=0&&at+expected.length<=b.length&&Arrays.equals(b,at,at+expected.length,expected,0,expected.length);
    }
    private static long unsigned32(byte[] b,int p,boolean little){
        long n=0;for(int k=0;k<4;k++)n=(n<<8)|(b[p+(little?3-k:k)]&255);return n;
    }
    private static void pngStructure(byte[] b){
        int p=8;boolean first=true,ended=false,hasData=false;
        while(p<=b.length-12){
            long len=unsigned32(b,p,false),end=p+12L+len;
            if(end>b.length)throw bad();
            if(first&&(!ascii(b,p+4,"IHDR")||len!=13))throw bad();
            if(!first&&ascii(b,p+4,"IHDR"))throw bad();
            first=false;
            if(ascii(b,p+4,"acTL")||ascii(b,p+4,"fcTL")||ascii(b,p+4,"fdAT"))throw unsupported();
            if(ascii(b,p+4,"IDAT"))hasData=true;
            var crc=new CRC32();crc.update(b,p+4,4+(int)len);
            if(crc.getValue()!=unsigned32(b,p+8+(int)len,false))throw bad();
            if(ascii(b,p+4,"IEND")) {if(len!=0||end!=b.length)throw bad();ended=true;break;}
            p=(int)end;
        }
        if(!ended||!hasData)throw bad();
    }
    private static void webpStructure(byte[] b){
        if(b.length<20||unsigned32(b,4,true)+8!=b.length)throw bad();
        int p=12;boolean image=false;
        while(p<=b.length-8){
            long len=unsigned32(b,p+4,true),end=p+8L+len+(len&1);
            if(end>b.length)throw bad();
            if(ascii(b,p,"ANIM")||ascii(b,p,"ANMF"))throw unsupported();
            if(ascii(b,p,"VP8X")){if(len!=10)throw bad();if((b[p+8]&2)!=0)throw unsupported();}
            if(ascii(b,p,"VP8 ")||ascii(b,p,"VP8L")){if(image||len==0)throw bad();image=true;}
            p=(int)end;
        }
        if(p!=b.length||!image)throw bad();
    }
    private static String detected(byte[] b){
        if(b.length>=8&&Arrays.equals(b,0,8,PNG,0,8)){pngStructure(b);return "image/png";}
        if(b.length>=4&&(b[0]&255)==255&&(b[1]&255)==216){
            if((b[b.length-2]&255)!=255||(b[b.length-1]&255)!=217)throw bad();return "image/jpeg";
        }
        if(ascii(b,0,"RIFF")&&ascii(b,8,"WEBP")){webpStructure(b);return "image/webp";}
        throw unsupported();
    }
    /** Accept actual supported raster data only; retain validated bytes to avoid lossy card-art conversion. */
    public static Validated validate(byte[] bytes,String declaredType){
        if(bytes==null)throw bad();checkSize(bytes.length);
        String type=detected(bytes);
        if(declaredType!=null&&!declaredType.isBlank()&&!declaredType.equals("application/octet-stream")&&!type.equalsIgnoreCase(declaredType))throw unsupported();
        if(!DECODER.tryAcquire())throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Validazione immagini occupata, riprova");
        try(var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))){
            var readers=ImageIO.getImageReaders(stream);
            if(!readers.hasNext())throw unsupported();
            ImageReader reader=readers.next();
            try {
                String format=reader.getFormatName().toLowerCase(Locale.ROOT);
                if(!type.equals("image/"+format)&&!(type.equals("image/jpeg")&&format.equals("jpg")))throw unsupported();
                reader.setInput(stream,true,true);
                int w=reader.getWidth(0),h=reader.getHeight(0);
                if(w<16||h<16||w>4000||h>4000)throw bad();
                // Reject decoder warnings (notably partial/truncated JPEG images).
                boolean[] warned={false};reader.addIIOReadWarningListener((r,message)->warned[0]=true);
                BufferedImage decoded=reader.read(0);
                if(decoded==null||warned[0]||decoded.getWidth()!=w||decoded.getHeight()!=h)throw bad();
                decoded.flush();
            } finally {reader.dispose();}
        } catch(ResponseStatusException ex){throw ex;}
        catch(IOException|RuntimeException ex){throw bad();}
        finally {DECODER.release();}
        return new Validated(bytes,type);
    }
}
