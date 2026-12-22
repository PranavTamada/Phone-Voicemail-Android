package app.iris;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.widget.*;
import android.content.Context;

/** Shared silhouette. The NE and SW diagonals have matching horizontal and vertical runs. */
final class Facet extends GradientDrawable {
    static void build(Path p,float l,float t,float r,float b,float cut){
        p.rewind();
        if(r<=l||b<=t)return;
        float d=Math.max(0,Math.min(cut,Math.min(r-l,b-t)*.26f)),a=d*.62f;
        p.moveTo(l+a,t);p.lineTo(r-d,t);p.lineTo(r,t+d);p.lineTo(r,b-a);
        p.quadTo(r,b,r-a,b);p.lineTo(l+d,b);p.lineTo(l,b-d);p.lineTo(l,t+a);
        p.quadTo(l,t,l+a,t);p.close();
    }
    static void paint(Canvas c,Path path,float l,float t,float r,float b,float cut,Paint pen){
        build(path,l,t,r,b,cut);c.drawPath(path,pen);
    }
    final Path shape=new Path();
    final Paint rim=new Paint(Paint.ANTI_ALIAS_FLAG);
    float cut;
    int thickness,tint;
    Facet(){super();}
    Facet(Orientation o,int[] colors){super(o,colors);}
    public void setCornerRadius(float radius){cut=radius*.78f;rebuild();invalidateSelf();}
    public void setStroke(int width,int color){
        tint=color;thickness=width;rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(width*2);invalidateSelf();
    }
    protected void onBoundsChange(Rect box){super.onBoundsChange(box);rebuild();}
    void rebuild(){
        Rect b=getBounds();
        if(shape!=null)build(shape,b.left,b.top,b.right,b.bottom,cut);
    }
    public void getOutline(Outline o){
        if(shape.isEmpty()){o.setEmpty();return;}
        o.setConvexPath(shape);o.setAlpha(.65f);
    }
    public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    public void draw(Canvas c){
        if(shape.isEmpty())return;
        int n=c.save();c.clipPath(shape);super.draw(c);
        if(thickness>0){rim.setColor(tint);c.drawPath(shape,rim);}
        c.restoreToCount(n);
    }
    // Path clipping for Android versions without arbitrary outline clipping.
    static abstract class Button extends android.graphics.drawable.Drawable { final Path path=new Path(); }
    static final class Photo extends ImageView {
        Photo(Context c){super(c);}
        protected void onDraw(Canvas c){
            int save=c.save();
            if(getBackground() instanceof Facet)c.clipPath(((Facet)getBackground()).shape);
            super.onDraw(c);c.restoreToCount(save);
        }
    }
    static final class Panel extends FrameLayout {
        Panel(Context c){super(c);}
        protected void dispatchDraw(Canvas c){
            int save=c.save();
            if(getBackground() instanceof Facet)c.clipPath(((Facet)getBackground()).shape);
            super.dispatchDraw(c);c.restoreToCount(save);
        }
    }
}
