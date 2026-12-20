package app.iris;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.View;
import android.widget.FrameLayout;
import android.view.animation.LinearInterpolator;
import java.util.Random;

/** The caller is on the z=0 plane. Draw the rear particles first and the near ones over the glass. */
final class OrbitScene extends FrameLayout {
    static final float D=2.75f, TAU=(float)(2*Math.PI);
    final Phone host;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final ValueAnimator clock=ValueAnimator.ofFloat(0,1);
    final Particle[] swarm;
    // Tilt, radius, flattening and angular velocity of each orbital plane.
    static final float[] TILT={-.34f,.35f,-.91f,.92f};
    static final float[] RADIUS={.81f,.755f,.68f,.705f};
    static final float[] SLOPE={.34f,.455f,.53f,.59f};
    static final float[] RATE={1.04f,-.88f,1.29f,-1.13f};
    // One prelit texture per tint. Bend it along the projected trail each frame.
    static final int STEPS=14;
    final Bitmap[] trails=new Bitmap[3],sprites=new Bitmap[6];
    final float[] vertices=new float[(STEPS+1)*4];
    final RectF sprite=new RectF();
    final Shader[] glows=new Shader[3];
    final Shader mist;
    float elapsed;
    int repeat;
    final int[] tones;

    static final class Particle {
        final float distance,slope,sin,cos,phase,speed,size,depth;
        final int tint;
        final boolean leader;
        float x,y,z,perspective,u,v;
        final float stepCos,stepSin,twinkle,offset;
        Particle(int i,Random random){
            int lane=i%4;
            leader=i<12;
            tint=lane<2?lane:(i/4)%3;
            float jitter=leader?.025f:.135f;
            float angle=TILT[lane]+jitter*(random.nextFloat()-.5f);
            sin=(float)Math.sin(angle);cos=(float)Math.cos(angle);
            distance=RADIUS[lane]+jitter*(random.nextFloat()-.5f);
            slope=SLOPE[lane]+jitter*(random.nextFloat()-.5f);
            depth=(float)Math.sqrt(1-slope*slope);
            // Keep three bright heads spaced evenly in each plane. Dust drifts past them.
            phase=leader?(i/4)*TAU/3+lane*1.15f+.3f:random.nextFloat()*TAU;
            speed=RATE[lane]*(leader?1f:.68f+random.nextFloat()*.62f);
            stepCos=(float)Math.cos(speed*.026f);stepSin=(float)Math.sin(speed*.026f);
            size=leader?.0115f+random.nextFloat()*.004f:.0033f+random.nextFloat()*.0048f;
            twinkle=2.2f+random.nextFloat()*2.8f;
            offset=random.nextFloat()*TAU;
        }
        void project(float time){
            float a=phase+speed*time;u=distance*(float)Math.cos(a);v=distance*(float)Math.sin(a);
            z=v*depth;perspective=D/(D-z);
            x=(u*cos-v*slope*sin)*perspective;
            y=(u*sin+v*slope*cos)*perspective;
        }
    }
    OrbitScene(Phone phone,SignalTile card){
        super(phone);host=phone;
        setWillNotDraw(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(card,new LayoutParams(1,1,android.view.Gravity.CENTER));
        tones=new int[]{host.ui.brand,host.ui.gleam,Aurora.mix(host.ui.brand,host.ui.ink,.48f)};
        for(int i=0;i<3;i++){
            int color=tones[i];
            glows[i]=new RadialGradient(0,0,1,new int[]{color,Aurora.alpha(color,146),Aurora.alpha(color,43),Aurora.alpha(color,0)},
                new float[]{0,.15f,.44f,1},Shader.TileMode.CLAMP);
        }
        p.setFilterBitmap(true);
        for(int i=0;i<3;i++){
            int color=tones[i];
            Bitmap trail=trails[i]=Bitmap.createBitmap(64,128,Bitmap.Config.ARGB_8888);
            for(int y=0;y<128;y++){
                float f=1-y/128f;
                for(int x=0;x<64;x++){
                    float dx=Math.abs(x-31.5f)/31.5f;
                    float core=Math.max(0,1-dx/.30f);
                    int alpha=(int)(70*f*f*(1-dx*dx)+180*f*Math.min(1,core*3));
                    trail.setPixel(x,y,Aurora.alpha(color,alpha));
                }
            }
            for(int k=0;k<2;k++){
                Bitmap image=sprites[i+3*k]=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);
                Canvas canvas=new Canvas(image);canvas.translate(48,48);canvas.scale(48,48);
                p.setShader(glows[i]);p.setAlpha(238);canvas.drawRect(-1,-1,1,1,p);p.setShader(null);
                float r=1/(k==1?6.1f:3.7f);
                p.setColor(color);canvas.drawCircle(0,0,r,p);
                if(k==1){p.setColor(Color.WHITE);canvas.drawCircle(0,0,r*.55f,p);}
            }
        }
        mist=new RadialGradient(0,0,.94f,new int[]{0,Aurora.alpha(host.ui.hue,38),0},new float[]{0,.48f,1},Shader.TileMode.CLAMP);
        swarm=new Particle[host.fx.level()==3?196:144];
        Random random=new Random(12);
        for(int i=0;i<swarm.length;i++)swarm[i]=new Particle(i,random);
        clock.setDuration(60000);clock.setRepeatCount(ValueAnimator.INFINITE);clock.setInterpolator(new LinearInterpolator());
        clock.addListener(new android.animation.AnimatorListenerAdapter(){
            public void onAnimationRepeat(android.animation.Animator a){repeat++;}
        });
        clock.addUpdateListener(a->{elapsed=repeat*60+a.getAnimatedFraction()*60;invalidate();});
    }
    protected void onMeasure(int w,int h){
        LayoutParams lp=(LayoutParams)getChildAt(0).getLayoutParams();
        int side=Math.min(MeasureSpec.getSize(h)*71/100,MeasureSpec.getSize(w)*56/100);
        lp.width=lp.height=side;super.onMeasure(w,h);
    }
    void sync(){
        boolean run=isAttachedToWindow()&&isShown()&&hasWindowFocus()&&getWindowVisibility()==VISIBLE&&host.fx.rich();
        if(run&&!clock.isStarted()){repeat=0;clock.start();}
        else if(!run&&clock.isStarted())clock.cancel();
    }
    protected void onAttachedToWindow(){super.onAttachedToWindow();sync();}
    public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);sync();}
    protected void onWindowVisibilityChanged(int v){super.onWindowVisibilityChanged(v);if(clock!=null)sync();}
    protected void onDetachedFromWindow(){clock.cancel();super.onDetachedFromWindow();}


    void drawParticle(Canvas c,Particle b){
        float x=b.x,y=b.y,k=b.perspective;
        float pulse=.5f+.5f*(float)Math.sin(elapsed*b.twinkle+b.offset);
        float strength=(.78f+.265f*b.z)*(b.leader?1f:.66f+.34f*pulse);
        float radius=b.size*k*(b.leader?1f:.8f+.52f*pulse);
        // Fade the foreground through the center to leave faces and initials clear.
        float edge=Math.max(Math.abs(x),Math.abs(y));
        if(edge<.37f)strength*=Math.max(.18f,(edge-.17f)*5f);
        p.setAlpha((int)(255*strength));
        if(b.leader){
            float u=b.u,v=b.v;
            for(int i=0;i<=STEPS;i++){
                float scale=D/(D-v*b.depth),a=u*scale,d=v*b.slope*scale;
                float px=a*b.cos-d*b.sin,py=a*b.sin+d*b.cos;
                // Analytic tangent of the perspective ellipse, up to a positive scale.
                float du=b.depth*b.distance*b.distance/D-v,dv=u*b.slope;
                float width=radius*(1-.76f*i/STEPS)/(float)Math.sqrt(du*du+dv*dv);
                float nx=-(du*b.sin+dv*b.cos)*width,ny=(du*b.cos-dv*b.sin)*width;
                int j=i*4;
                vertices[j]=px-nx;vertices[j+1]=py-ny;vertices[j+2]=px+nx;vertices[j+3]=py+ny;
                float next=u*b.stepCos+v*b.stepSin;
                v=v*b.stepCos-u*b.stepSin;u=next;
            }
            c.drawBitmapMesh(trails[b.tint],1,STEPS,vertices,0,null,0,p);
        }
        float extent=radius*(b.leader?6.1f:3.7f);
        sprite.set(x-extent,y-extent,x+extent,y+extent);
        c.drawBitmap(sprites[b.tint+(b.leader?3:0)],null,sprite,p);
    }
    void camera(Canvas c){
        float scale=Math.min(getWidth()*.49f,getHeight()*.68f);
        c.translate(getWidth()*.5f,getHeight()*.5f);c.scale(scale,scale);
    }
    protected void dispatchDraw(Canvas c){
        c.save();camera(c);
        p.setColor(Color.WHITE);p.setShader(mist);
        c.save();c.scale(1,.72f);c.drawRect(-1,-1,1,1,p);c.restore();p.setShader(null);
        for(int i=0;i<swarm.length;i++){
            Particle b=swarm[i];b.project(elapsed);
            int j=i;while(j>0&&swarm[j-1].z>b.z){swarm[j]=swarm[j-1];j--;}swarm[j]=b;
        }
        int split=0;
        while(split<swarm.length&&swarm[split].z<0)drawParticle(c,swarm[split++]);
        c.restore();
        super.dispatchDraw(c);
        c.save();camera(c);
        for(int i=split;i<swarm.length;i++)drawParticle(c,swarm[i]);
        c.restore();
    }
}
