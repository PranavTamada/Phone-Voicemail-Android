package app.iris;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;

public class ShareCard extends ContentProvider {
    static String escape(String v){return v.replace("\\","\\\\").replace(";","\\;").replace(",","\\,").replace("\r","").replace("\n","\\n");}
    public boolean onCreate(){return true;}
    public String getType(Uri uri){return "text/x-vcard";}
    File file(Uri uri){
        String path=uri.getLastPathSegment();
        if(path==null||!path.matches("[a-f0-9-]{36}\\.vcf"))throw new IllegalArgumentException();
        return new File(new File(getContext().getCacheDir(),"cards"),path);
    }
    public Cursor query(Uri u,String[] cols,String sel,String[] args,String order){
        if(cols==null)cols=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor c=new MatrixCursor(cols);MatrixCursor.RowBuilder row=c.newRow();
        for(String col:cols)row.add(col.equals(OpenableColumns.DISPLAY_NAME)?"Contact.vcf":col.equals(OpenableColumns.SIZE)?file(u).length():null);
        return c;
    }
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String a,String[] b){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String a,String[] b){throw new UnsupportedOperationException();}
}
