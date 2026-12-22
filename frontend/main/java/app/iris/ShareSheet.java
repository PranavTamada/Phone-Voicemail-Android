package app.iris;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.widget.*;
import com.google.zxing.*;
import java.io.*;
import java.util.*;

/** Shows a contact as a QR code or shares it as a file. ShareCard serves the file. */
final class ShareSheet {
    static void show(Main m,String id,String fields){
        String value="BEGIN:VCARD\r\nVERSION:3.0\r\nFN:"+ShareCard.escape(m.name(id))+"\r\nN:"+ShareCard.escape(m.name(id))+";;;;\r\n"+fields+"END:VCARD\r\n";
        LinearLayout content=m.form();
        try{
            com.google.zxing.common.BitMatrix bits=new MultiFormatWriter().encode(value,BarcodeFormat.QR_CODE,600,600,Collections.singletonMap(EncodeHintType.CHARACTER_SET,"UTF-8"));
            int[] pixels=new int[360000];
            for(int y=0;y<600;y++)for(int x=0;x<600;x++)pixels[y*600+x]=bits.get(x,y)?Color.BLACK:Color.WHITE;
            ImageView qr=new ImageView(m);qr.setImageBitmap(Bitmap.createBitmap(pixels,600,600,Bitmap.Config.ARGB_8888));
            qr.setContentDescription("Contact QR code");m.put(content,qr,256);
        }catch(Exception e){m.wrap(content,"Too large for QR. Share the contact file instead.",14,m.SUB);}
        m.wrap(content,fields.replace("TEL:","").replace("EMAIL:","").trim(),14,m.INK);
        m.sheet().setTitle(m.name(id)).setView(m.scroll(content)).setNegativeButton("Close",null).setPositiveButton("Share vCard",(d,i)->{
            m.mail.run(()->{
                File dir=new File(m.getCacheDir(),"cards");dir.mkdirs();
                File[] old=dir.listFiles();if(old!=null)for(File f:old)if(f.lastModified()<System.currentTimeMillis()-86400000L)f.delete();
                File f=new File(dir,UUID.randomUUID()+".vcf");
                try(FileOutputStream out=new FileOutputStream(f)){out.write(value.getBytes("UTF-8"));}
                return Uri.parse("content://"+m.getPackageName()+".vcards/"+f.getName());
            },u->{
                if(!m.mail.resumed||!m.mail.lock.open)return;
                try{
                Intent send=new Intent(Intent.ACTION_SEND).setType("text/x-vcard").putExtra(Intent.EXTRA_STREAM,u)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);send.setClipData(ClipData.newRawUri("Contact",u));
                m.startActivity(Intent.createChooser(send,"Share contact"));
                }catch(Exception e){m.toast("Unable to share contact");}
            },()->m.toast("Unable to share contact"));
        }).show();
    }
}
