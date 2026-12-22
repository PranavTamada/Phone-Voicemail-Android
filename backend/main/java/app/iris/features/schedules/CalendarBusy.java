package app.iris;

import android.content.ContentUris;
import android.database.Cursor;
import android.provider.CalendarContract;
import app.iris.domain.Resolver;
import java.time.ZonedDateTime;

final class CalendarBusy {
    static void query(android.content.Context m,Resolver.Context context,ZonedDateTime when,int days){
        if(m.checkSelfPermission(android.Manifest.permission.READ_CALENDAR)!=0)throw new SecurityException();
        android.net.Uri.Builder builder=CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(builder,when.toInstant().toEpochMilli());ContentUris.appendId(builder,when.plusDays(days).toInstant().toEpochMilli());
        try(Cursor cursor=m.getContentResolver().query(builder.build(),new String[]{"begin","end"},
            "availability = ? AND visible = 1",new String[]{"0"},null)){
            if(cursor==null)throw new IllegalStateException();
            while(cursor.moveToNext()){
                if(context.busy.size()>=20000)throw new IllegalStateException();
                context.busy.add(new long[]{cursor.getLong(0),cursor.getLong(1)});
            }
        }
    }
}
