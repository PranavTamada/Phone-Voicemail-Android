package app.iris;

import android.net.Uri;
import app.iris.domain.Catalog;

/** One row of the inbox. It is a local message, or a carrier message when local is null. */
final class InboxItem {
    Catalog.Message local;
    String key,id,body;
    long date,duration;
    Uri audio;
    InboxItem(String key,String id,String body,long date,Uri audio,long duration){
        this.key=key;
        this.id=id;
        this.body=body;
        this.date=date;
        this.audio=audio;
        this.duration=duration;
    }
}
