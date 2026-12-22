package app.iris;
import android.graphics.*;
import android.view.*;

/** The two halves of the play triangle separate into pause bars. */
final class AudioGlyph extends View {
    final Base b;final Paint p=new Paint(3);final Path path=new Path();
    float progress;int generation;
    AudioGlyph(Base b){super(b);this.b=b;setImportantForAccessibility(2);}
    void setPlaying(boolean playing){
        int ticket=++generation;float from=progress,to=playing?1:0;
        if(!b.fx.rich()||!isAttachedToWindow()){progress=to;invalidate();return;}
        b.fx.run(this,215,IrisMotion.FLOW,f->{if(ticket==generation){progress=from+(to-from)*f;invalidate();}},null);
    }
    protected void onDraw(Canvas c){
        float u=Math.min(getWidth(),getHeight())/48f;
        c.translate(getWidth()/2f,getHeight()/2f);c.scale(u,u);p.setColor(b.V);
        float f=progress;
        for(int i=0;i<2;i++){
            float left=i==0?-7:1+2*f,right=i==0?1-4*f:9-2*f;
            float h1=i==0?9:4.5f+4.5f*f,h2=i==0?4.5f+4.5f*f:9*f;
            path.reset();path.moveTo(left,-h1);path.lineTo(right,-h2);path.lineTo(right,h2);path.lineTo(left,h1);path.close();
            c.drawPath(path,p);
        }
    }
}
