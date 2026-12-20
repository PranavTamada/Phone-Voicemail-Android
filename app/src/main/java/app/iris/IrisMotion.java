package app.iris;

import android.animation.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.view.animation.*;
import android.view.animation.Interpolator;
import android.widget.*;
import java.util.*;
import java.util.function.*;

/** Short-lived effects only. The only animation clock is Android's animator. */
final class IrisMotion {
    static final String[] modes={"Still","Minimal","Ethereal","Immersive","System"};
    static final Interpolator SETTLE=new OvershootInterpolator(1.6f);
    static final Interpolator OUT=new PathInterpolator(.17f,.82f,.24f,1);
    static final Interpolator FLOW=new PathInterpolator(.35f,.02f,.15f,1);
    final Base b;
    final Set<Animator> active=new HashSet<>();
    int mode;
    IrisMotion(Base b){this.b=b;mode=b.prefs.getInt("motion",2);}
    int level(){
        if(mode==0||!Aurora.moves())return 0;
        if(mode==4)return android.provider.Settings.Global.getFloat(b.getContentResolver(),"animator_duration_scale",1f)<1?1:2;
        return mode;
    }
    boolean rich(){return level()>1;}
    float gain(){return level()==3?1.45f:rich()?1:0;}
    void stop(){for(Animator a:new ArrayList<>(active))a.end();active.clear();}
    void run(View owner,int ms,Interpolator easing,Consumer<Float> draw,Runnable end){
        if(level()==0||!owner.isAttachedToWindow()){draw.accept(1f);if(end!=null)end.run();return;}
        ValueAnimator a=ValueAnimator.ofFloat(0,1);active.add(a);
        a.setDuration(level()==1?Math.min(160,ms):ms);a.setInterpolator(easing);
        View.OnAttachStateChangeListener detach=new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){a.end();}
        };
        owner.addOnAttachStateChangeListener(detach);
        a.addUpdateListener(v->draw.accept((Float)v.getAnimatedValue()));
        a.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator anim){
                owner.removeOnAttachStateChangeListener(detach);active.remove(a);
                if(end!=null)end.run();
            }
        });
        draw.accept(0f);a.start();
    }
    void ready(View v,Runnable r){
        if(level()==0)return;
        v.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
            public boolean onPreDraw(){
                if(v.getViewTreeObserver().isAlive())v.getViewTreeObserver().removeOnPreDrawListener(this);
                if(v.isAttachedToWindow()&&level()>0)r.run();
                return true;
            }
        });
    }
    void appear(View v,int delay,int lift){
        if(level()==0)return;
        ready(v,()->{
            float dy=b.dp(lift)*gain();
            v.setAlpha(.12f);v.setTranslationY(dy);
            v.animate().alpha(1).translationY(0).setDuration(rich()?320:155).setStartDelay(rich()?delay:0).setInterpolator(OUT)
                .withEndAction(()->v.animate().setStartDelay(0)).start();
        });
    }
    void pop(View v){
        if(!rich())return;
        v.animate().cancel();v.setScaleX(.79f);v.setScaleY(.79f);
        v.animate().scaleX(1).scaleY(1).setStartDelay(0).setInterpolator(new OvershootInterpolator(2)).setDuration(310).start();
    }
    void nudge(View v){
        if(rich())run(v,280,new LinearInterpolator(),t->v.setTranslationX((float)Math.sin(4*Math.PI*t)*b.dp(6)*(1-t)),null);
    }
    void touch(View v){
        v.setOnTouchListener((x,e)->{
            if(!x.isEnabled()||!rich())return false;
            int a=e.getActionMasked();
            if(a==0){
                float s=x.getWidth()>b.dp(180)?.982f:level()==3?.908f:.944f;
                float tilt=x.getWidth()>b.dp(180)?.6f:2.8f;
                float rx=tilt*(1-2*e.getY()/Math.max(1,x.getHeight()));
                float ry=tilt*(2*e.getX()/Math.max(1,x.getWidth())-1);
                x.animate().setStartDelay(0).rotationX(rx).rotationY(ry).scaleX(s).scaleY(s).setInterpolator(OUT).setDuration(105).start();
                Shine light=new Shine(x,b.ui.brand,e.getX(),e.getY(),false);
                x.getOverlay().add(light);
                run(x,530,FLOW,t->{light.t=t;light.invalidateSelf();},()->x.getOverlay().remove(light));
            }
            if(a==1||a==3)x.animate().rotationX(0).rotationY(0).scaleX(1).scaleY(1).setStartDelay(0).setInterpolator(SETTLE).setDuration(235).start();
            return false;
        });
    }
    void sweep(View v,int tone){
        if(!rich())return;
        ready(v,()->{
            Shine s=new Shine(v,tone,0,0,true);v.getOverlay().add(s);
            run(v,790,FLOW,t->{s.t=t;s.invalidateSelf();},()->v.getOverlay().remove(s));
        });
    }
    static class Shine extends Drawable {
        final Paint p=new Paint(3);
        final Path path=new Path(),beam=new Path();
        final PathMeasure loop=new PathMeasure();
        final Paint edge=new Paint(3);
        float length,origin;
        final Shader light;final int tone,w,h;final float x,y;final boolean sweep;
        float t;
        Shine(View v,int c,float x,float y,boolean sweep){
            this.tone=c;this.sweep=sweep;
            w=v.getWidth();h=v.getHeight();setBounds(0,0,w,h);
            light=sweep?new LinearGradient(0,0,Math.max(1,w*.48f),h*.11f,new int[]{0,Aurora.alpha(tone,14),0x30ffffff,0},new float[]{0,.46f,.68f,1},Shader.TileMode.CLAMP):
                new RadialGradient(0,0,1,new int[]{0x42ffffff,Aurora.alpha(tone,51),0},null,Shader.TileMode.CLAMP);
            p.setShader(light);
            float r=Math.min(h*.23f,14*v.getResources().getDisplayMetrics().density);
            Drawable bg=v.getBackground();
            if(bg instanceof InsetDrawable)bg=((InsetDrawable)bg).getDrawable();
            if(bg instanceof RippleDrawable&&((RippleDrawable)bg).getNumberOfLayers()>0)bg=((RippleDrawable)bg).getDrawable(0);
            if(bg instanceof Facet)path.set(((Facet)bg).shape);
            if(bg instanceof Facet.Button)path.set(((Facet.Button)bg).path);
            if(path.isEmpty())Facet.build(path,0,0,w,h,r*.78f);
            RectF bounds=new RectF();path.computeBounds(bounds,true);
            this.x=x<w*.5f?bounds.left:bounds.right;
            this.y=y<h*.5f?bounds.top:bounds.bottom;
            if(!sweep){
                loop.setPath(path,true);length=loop.getLength();
                float[] pos=new float[2];float best=Float.MAX_VALUE;
                for(int i=0;i<48;i++){
                    float distance=length*i/48;
                    if(!loop.getPosTan(distance,pos,null))break;
                    float dx=pos[0]-this.x,dy=pos[1]-this.y;
                    if(dx*dx+dy*dy<best){best=dx*dx+dy*dy;origin=distance;}
                }
                edge.setStyle(Paint.Style.STROKE);edge.setStrokeWidth(2.2f*v.getResources().getDisplayMetrics().density);
            }
        }
        public void draw(Canvas c){
            if(w==0||h==0)return;
            c.save();c.clipPath(path);
            if(sweep){
                float u=w*(1.9f*t-.6f);
                c.translate(u,0);c.drawRect(0,0,w*.49f,h,p);
            }else{
                float size=Math.max(1,Math.min(w,h*2)*(.18f+t));p.setAlpha((int)(255*(1-t)));
                c.translate(x,y);c.scale(size,size);c.drawRect(-1,-1,1,1,p);
            }
            c.restore();
            if(length>0&&t<1){
                float start=(origin+t*length)%length,end=start+length*.16f;
                beam.rewind();loop.getSegment(start,Math.min(length,end),beam,true);
                if(end>length)loop.getSegment(0,end-length,beam,true);
                edge.setColor(Aurora.alpha(tone,(int)(210*(1-t))));
                c.save();c.clipPath(path);c.drawPath(beam,edge);c.restore();
            }
        }
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        public void setAlpha(int a){}public void setColorFilter(ColorFilter f){}
    }
    void bloom(int color,float x,float y,boolean inward){
        if(!rich())return;
        class Bloom extends View {
            Bloom(){super(b);}
            final Paint p=new Paint(3);
            float scale;
            final Shader halo=new RadialGradient(0,0,1,new int[]{Aurora.alpha(color,60),Aurora.alpha(color,91),0},new float[]{0,.64f,1},Shader.TileMode.CLAMP);
            protected void onDraw(Canvas c){
                float radius=Math.max(1,scale*Math.max(getWidth(),getHeight())*1.24f);
                p.setShader(halo);c.translate(x,y);c.scale(radius,radius);c.drawRect(-1,-1,1,1,p);
            }
        };
        Bloom layer=new Bloom();layer.layout(0,0,b.stage.getWidth(),b.stage.getHeight());
        b.stage.getOverlay().add(layer);
        run(b.stage,560,OUT,t->{float k=inward?1-.95f*t:.06f+.94f*t;layer.scale=k;layer.setAlpha(1-t);layer.invalidate();},()->b.stage.getOverlay().remove(layer));
    }
    void loading(View owner){
        if(!rich())return;
        Shine s=new Shine(owner,b.ui.hue,0,0,true);owner.getOverlay().add(s);
        run(owner,1000,FLOW,t->{s.t=t;s.invalidateSelf();},()->owner.getOverlay().remove(s));
    }
    // Retain a single text layout. Only the changed cells move.
    static final class Roll extends android.text.style.ReplacementSpan {
        final String old;
        float t;
        Roll(String previous){old=previous;}
        public int getSize(Paint p,CharSequence s,int start,int end,Paint.FontMetricsInt fm){
            if(fm!=null)p.getFontMetricsInt(fm);
            return Math.round(p.measureText(s,start,end));
        }
        public void draw(Canvas c,CharSequence s,int start,int end,float x,int top,int y,int bottom,Paint p){
            int a=p.getAlpha();float distance=p.getTextSize()*.65f;
            c.save();c.clipRect(x-1,top,x+p.measureText(s,start,end)+1,bottom);
            if(old!=null){p.setAlpha((int)(a*(1-t)));c.drawText(old,x,y-t*distance,p);}
            p.setAlpha((int)(a*t));c.drawText(s,start,end,x,y+(1-t)*distance,p);p.setAlpha(a);c.restore();
        }
    }
    void timeChange(TextView label,String next){
        String prev=label.getText().toString();
        if(!rich()||prev.length()!=next.length()||!label.hasWindowFocus()){label.setText(next);return;}
        android.text.SpannableString line=new android.text.SpannableString(next);
        ArrayList<Roll> changes=new ArrayList<>();
        for(int i=0;i<next.length();i++)if(prev.charAt(i)!=next.charAt(i)){
            Roll r=new Roll(prev.substring(i,i+1));changes.add(r);line.setSpan(r,i,i+1,33);
        }
        if(changes.isEmpty())return;
        label.setText(line);
        run(label,255,OUT,t->{for(int i=0;i<changes.size();i++)changes.get(i).t=t;label.invalidate();},null);
    }
    void symbol(View logo){
        if(!rich())return;
        ready(logo,()->{
            logo.setPivotX(0);logo.setPivotY(logo.getHeight()/2f);
            logo.setScaleX(.6f);logo.setAlpha(.1f);
            logo.animate().scaleX(1).alpha(1).setDuration(510).setInterpolator(OUT).start();
        });
    }
    void result(String message,Runnable undo){
        LinearLayout row=b.box(true);row.setBackground(b.surface(25));row.setElevation(b.dp(6));b.pad(row,14,3);
        View mark=new View(b){
            final Path detail=new Path();
            final Paint p=new Paint(3);
            protected void onDraw(Canvas c){
                float k=getWidth()/26f; c.scale(k,k);
                p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(2);p.setStyle(Paint.Style.STROKE);p.setColor(b.V);
                float t=getAlpha();Facet.paint(c,detail,2,2,24,24,4,p);
                c.drawLine(7,13,7+4*t,13+4*t,p);if(t>.45f)c.drawLine(11,17,11+7*(t-.45f)/.55f,17-8*(t-.45f)/.55f,p);
            }
        };
        b.add(row,mark,24,24,0);b.gap(row,10);
        TextView label=b.text(message,14,b.INK,true);label.setSingleLine(false);b.add(row,label,0,-2,1);
        Runnable close=()->b.stage.removeView(row);
        if(undo!=null)b.add(row,b.button("Undo",()->{close.run();undo.run();}),-2,48,0);
        row.setMinimumHeight(b.dp(52));row.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        lp.setMargins(b.dp(24),0,b.dp(24),b.root.getPaddingBottom()+b.dp(92));
        b.stage.addView(row,lp);appear(row,0,14);
        run(row,360,OUT,t->{mark.setAlpha(.01f+.99f*t);mark.invalidate();},null);
        row.postDelayed(()->{if(row.isAttachedToWindow())run(row,160,OUT,t->row.setAlpha(1-t),close);},undo==null?1700:6500);
    }
}
