package app.iris;

import android.content.*;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.*;
import app.iris.core.audio.Reply;
import app.iris.core.audio.Wave;
import app.iris.data.Vault;
import app.iris.data.PcmFile;
import java.nio.*;
import app.iris.domain.Catalog;
import java.util.*;

/** Interchange with user-selected Iris 5.1 and 5.2 files. No temporary plaintext copies. */
final class ReplyFiles {
    static boolean legacy(String name){
        return name.equals("reply.wav") ||
            name.matches("reply-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.]wav");
    }
    static void validate(byte[] wav)throws IOException {
        if(Wave.rate(wav)!=Reply.RATE)throw new IOException("Invalid Iris reply");
    }
    static PcmFile.Item read(Vault vault,InputStream stream)throws Exception{
        if(stream==null)throw new IOException("Missing reply");
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(stream))){
            byte[] h=new byte[44];in.readFully(h);
            boolean large=h[0]=='R' && h[1]=='F';
            if(large){h=Arrays.copyOf(h,80);in.readFully(h,44,36);}
            ByteBuffer b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
            long bytes=large?b.getLong(28):Integer.toUnsignedLong(b.getInt(40));
            int rate=b.getInt(large?60:24);
            if(bytes<=0 || bytes%2!=0 || bytes>Long.MAX_VALUE/500 || rate<8000 || rate>48000 ||
                !Arrays.equals(h,Wave.header(bytes/2,rate)))throw new IOException("Invalid Iris WAV");
            byte[] block=new byte[PcmFile.BLOCK];
            try(PcmFile.Writer out=vault.create(rate)){
                while(bytes>0){
                    int n=(int)Math.min(block.length,bytes);
                    in.readFully(block,0,n);out.bytes(block,0,n);bytes-=n;
                }
                if(in.read()!=-1)throw new IOException("Unexpected data");
                return out.finish(out.frames());
            }finally{Arrays.fill(block,(byte)0);}
        }
    }
    static String name(long date){
        return "Iris-"+new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date(date))+".wav";
    }
    static void export(ContentResolver resolver,Vault vault,String id)throws Exception{
        Catalog.Message source=vault.load().messages.get(id);
        if(source==null || source.deleted!=0)throw new IOException("Unavailable");
        ContentValues values=new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,name(source.date));
        values.put(MediaStore.MediaColumns.MIME_TYPE,"audio/wav");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/Iris/");
        values.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri u=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
        if(u==null)throw new IOException("Downloads unavailable");
        boolean ok=false;
        try{
            try(OutputStream stream=resolver.openOutputStream(u,"w")){vault.export(source.audio,stream);}
            values.clear();values.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(resolver.update(u,values,null,null)!=1)throw new IOException("Export failed");
            ok=true;
        }finally{if(!ok)resolver.delete(u,null,null);}
    }
}
