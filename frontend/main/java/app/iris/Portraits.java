package app.iris;

import android.graphics.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * Loads contact pictures away from the main thread. A photo chosen in Iris wins over the one in the
 * phone's contacts. A picture that is missing, damaged or refused simply stays absent.
 */
final class Portraits {
    private static final int LARGEST=16<<20;
    private static final ExecutorService WORK=Executors.newFixedThreadPool(2,job->{
        Thread t=new Thread(job,"IrisPortraits");t.setDaemon(true);return t;
    });
    private final Base host;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<String,Bitmap>(12<<20){
        @Override protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}
    };
    /** Requests under way, so a list that redraws while it loads asks only once. */
    private final Map<String,List<Consumer<Bitmap>>> waiting=new HashMap<>();
    private final Set<String> missing=new HashSet<>();
    /** Raised when pictures may have changed, so an older answer is not kept. */
    private int generation;
    Portraits(Base host){this.host=host;}

    private static String key(String id,int size){return size+"|"+id;}
    Bitmap cached(String id,int size){return cache.get(key(id,size));}
    /** False when there is nothing to look for, so the initials can be drawn without waiting. */
    boolean possible(String id,int size){
        return host.hasPhoto(id) || !missing.contains(key(id,size)) && !PhoneBook.key(id).isEmpty()
            && host.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0;
    }
    /** Call on the main thread. The answer arrives there too, and only when there is a picture. */
    void load(String id,int size,Consumer<Bitmap> found){
        File own=host.photo(id);
        request(key(id,size),size,()->{
            if(own.isFile())return source(new FileInputStream(own));
            Uri contact=PhoneBook.photo(host,id);
            return contact==null?null:source(host.getContentResolver().openInputStream(contact));
        },found);
    }
    /** A picture the phone's contacts named directly. */
    void open(String uri,int size,Consumer<Bitmap> found){
        request(key(uri,size),size,()->source(host.getContentResolver().openInputStream(Uri.parse(uri))),found);
    }
    /** Read in full first, so a slow or failing provider never stalls the decoder. */
    private static ImageDecoder.Source source(InputStream opened)throws IOException{
        if(opened==null)return null;
        try(InputStream in=opened){
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] part=new byte[16384];
            for(int n;(n=in.read(part))>0;){
                if(out.size()+n>LARGEST)throw new IOException("Too large");
                out.write(part,0,n);
            }
            return ImageDecoder.createSource(ByteBuffer.wrap(out.toByteArray()));
        }
    }
    private void request(String key,int size,Callable<ImageDecoder.Source> open,Consumer<Bitmap> found){
        Bitmap ready=cache.get(key);
        if(ready!=null){found.accept(ready);return;}
        if(missing.contains(key))return;
        List<Consumer<Bitmap>> others=waiting.get(key);
        if(others!=null){others.add(found);return;}
        List<Consumer<Bitmap>> views=new ArrayList<>(Collections.singletonList(found));
        waiting.put(key,views);
        int asked=generation;
        WORK.execute(()->{
            Bitmap image=null;
            try{
                ImageDecoder.Source source=open.call();
                if(source!=null){image=square(source,size);image.prepareToDraw();}
            }catch(Exception|OutOfMemoryError refused){image=null;}
            Bitmap result=image;
            main.post(()->finish(key,views,asked,result));
        });
    }
    private void finish(String key,List<Consumer<Bitmap>> views,int asked,Bitmap image){
        if(asked==generation){
            waiting.remove(key);
            if(image==null)missing.add(key);else cache.put(key,image);
        }
        if(image==null||host.isDestroyed())return;
        for(Consumer<Bitmap> view:views)view.accept(image);
    }
    private static Bitmap square(ImageDecoder.Source source,int target)throws IOException{
        return ImageDecoder.decodeBitmap(source,(decoder,info,src)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight(),edge=Math.min(target,Math.min(w,h));
            float factor=edge/(float)Math.min(w,h);
            int tw=Math.max(edge,Math.round(w*factor)),th=Math.max(edge,Math.round(h*factor));
            decoder.setTargetSize(tw,th);
            int x=(tw-edge)/2,y=(th-edge)/2;
            decoder.setCrop(new Rect(x,y,x+edge,y+edge));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }
    /** After a picture or a permission changed, or while the app was away. */
    void refresh(){
        generation++;
        cache.evictAll();missing.clear();waiting.clear();
    }
}
