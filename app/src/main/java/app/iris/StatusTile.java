package app.iris;
import android.service.quicksettings.*;
import android.content.*;
import android.app.*;
import android.os.*;
public class StatusTile extends TileService {
    public void onStartListening(){
        Rules r=new Rules(this);r.resolve();Tile t=getQsTile();
        if(t!=null){t.setLabel("Iris");t.setSubtitle(r.active);t.setState(Tile.STATE_ACTIVE);t.updateTile();}
    }
    public void onClick(){
        Intent i=new Intent(this,Main.class).setAction("app.iris.STATUS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(PendingIntent.getActivity(this,6,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        else startActivityAndCollapse(i);
    }
}
