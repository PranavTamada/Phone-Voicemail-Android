package app.iris;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Only redraw the small signal surfaces, never the full caller photo. */
final class SignalTile extends View {
    final Phone host;
    String letters;
    final boolean live;
    final Paint p=new Paint(3);
    final ValueAnimator clock=ValueAnimator.ofFloat(0,1);
    final Path detail=new Path(),rim=new Path(),beam=new Path();
    final PathMeasure loop=new PathMeasure();
    final float[] tip=new float[2];
    final RenderNode surface=new RenderNode("Iris glass");
    final Typeface thin=Typeface.create("sans-serif-light",0);
    final int tone;
    Shader face,soft;
    float phase,r;
    SignalTile(Phone host,String letters,boolean live,int tone){
        super(host);this.host=host;this.letters=letters;this.live=live;this.tone=tone;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        clock.setDuration(2850);clock.setInterpolator(new LinearInterpolator());
        clock.setRepeatCount(ValueAnimator.INFINITE);
        clock.addUpdateListener(a->{phase=a.getAnimatedFraction();invalidate();});
    }
    boolean group;
    Bitmap portrait;
    void setInitials(String value){
        if(value.equals(letters))return;
        letters=value;surface.discardDisplayList();invalidate();
    }
    void setPortrait(Bitmap image){
        portrait=image;
        surface.discardDisplayList();
        invalidate();
    }
    void sync(){
        boolean run=live&&isAttachedToWindow()&&isShown()&&hasWindowFocus()&&getWindowVisibility()==VISIBLE&&host.fx.rich();
        if(run&&!clock.isStarted())clock.start();
        else if(!run&&clock.isStarted())clock.cancel();
    }
    protected void onAttachedToWindow(){super.onAttachedToWindow();sync();}
    public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);sync();}
    protected void onWindowVisibilityChanged(int v){super.onWindowVisibilityChanged(v);if(clock!=null)sync();}
    protected void onDetachedFromWindow(){clock.cancel();super.onDetachedFromWindow();}
    protected void onSizeChanged(int w,int h,int oldW,int oldH){
        surface.discardDisplayList();surface.setUseCompositingLayer(true,null);r=Math.max(1,Math.min(w*.35f,h*.352f));
        int paper=host.ui.card;
        face=new LinearGradient(-r,-r,r,r,new int[]{Aurora.mix(paper,host.ui.gleam,.39f),Aurora.mix(paper,host.ui.gleam,.15f),Aurora.mix(paper,host.ui.brand,.13f)},null,Shader.TileMode.CLAMP);
        soft=new RadialGradient(0,0,1,Aurora.alpha(tone,78),Aurora.alpha(tone,0),Shader.TileMode.CLAMP);
        Facet.build(rim,-r,-r,r,r,r*.29f);
        loop.setPath(rim,true);
    }
    // Two counter-moving lights. Only a small section of each outline needs a highlight.
    void trace(Canvas c,float t,float scale,int tone){
        c.save();c.scale(scale,scale);
        float length=loop.getLength(),end=t*length;
        p.setStrokeCap(Paint.Cap.ROUND);
        for(int i=0;i<3;i++){
            float start=end-(.22f-i*.092f)*length;
            beam.rewind();
            if(start<0)loop.getSegment(length+start,length,beam,true);
            loop.getSegment(Math.max(0,start),end,beam,true);
            p.setStrokeWidth(r*(i==0?.066f:.021f));p.setColor(Aurora.alpha(tone,i==0?37:i==1?150:255));
            c.drawPath(beam,p);
        }
        loop.getPosTan(end,tip,null);
        p.setColor(Aurora.mix(tone,Color.WHITE,.75f));p.setStrokeWidth(r*.032f);
        c.drawPoint(tip[0],tip[1],p);c.restore();
    }
    void square(Canvas c,float a){
        if(r<=0)return;
        if(a==r){c.drawPath(rim,p);return;}
        c.save();c.scale(a/r,a/r);c.drawPath(rim,p);c.restore();
    }
    protected void onDraw(Canvas c){
        c.translate(getWidth()*.5f,getHeight()*.5f);
        float lift=(float)Math.sin(phase*Math.PI);lift*=lift;
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(tone);
        if("<>".equals(letters)){
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(host.dp(1)*1.5f);p.setStrokeCap(Paint.Cap.ROUND);
            for(int i=-1;i<=1;i+=2){
                float x=host.dp(10)*i,y=i*host.dp(3)*(2*lift-1);
                p.setAlpha(125+(int)(110*lift));c.drawLine(x-host.dp(4),y-i*host.dp(2),x,y+i*host.dp(2),p);
                c.drawLine(x,y+i*host.dp(2),x+host.dp(4),y-i*host.dp(2),p);
            }
            return;
        }
        if(letters==null){
            for(int i=-2;i<=2;i++){
                float wave=(float)Math.cos(phase*4*Math.PI-i*.87);
                float x=i*host.dp(6),k=host.dp(2)+(wave+1)*host.dp(2);
                p.setAlpha((int)(160+90*wave));
                c.drawRoundRect(x-host.dp(1),-k,x+host.dp(1),k,1,1,p);
            }
            return;
        }
        c.scale(1+.025f*lift,1+.025f*lift);
        if(c.isHardwareAccelerated()){
            int n=getWidth()/2;
            if(!surface.hasDisplayList()){
                surface.setPosition(-n,-n,n,n);
                RecordingCanvas canvas=surface.beginRecording();
                canvas.translate(n,n);glass(canvas);surface.endRecording();
            }
            c.drawRenderNode(surface);
        }else glass(c);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,r*.011f));p.setColor(tone);
        if(live){

            p.setAlpha((int)(103*(1-phase)));square(c,r*(1.1f+.26f*phase));
            trace(c,phase,1.095f,tone);trace(c,1-phase,1,host.ui.gleam);
        }
    }
    void glass(Canvas c){
        p.setStyle(Paint.Style.FILL);p.setColor(tone);
        c.save();float size=r*1.36f;c.scale(size,size);
        p.setShader(soft);c.drawRect(-1,-1,1,1,p);c.restore();
        
        p.setShader(face);square(c,r);p.setShader(null);
        if(portrait!=null){
            float half=r*.943f;
            float scale=2*half/Math.min(portrait.getWidth(),portrait.getHeight());
            BitmapShader photo=new BitmapShader(portrait,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
            Matrix crop=new Matrix();crop.setScale(scale,scale);
            crop.postTranslate(-portrait.getWidth()*scale*.5f,-portrait.getHeight()*scale*.5f);
            photo.setLocalMatrix(crop);p.setShader(photo);
            Facet.paint(c,detail,-half,-half,half,half,half*.29f,p);
            p.setShader(new LinearGradient(-half,-half,half,half,new int[]{0x3fffffff,0x00ffffff,0x00000000,Aurora.alpha(host.ui.hue,45)},
                new float[]{0,.32f,.73f,1},Shader.TileMode.CLAMP));
            Facet.paint(c,detail,-half,-half,half,half,half*.29f,p);
            p.setShader(null);p.setStyle(Paint.Style.STROKE);
            p.setColor(0x59ffffff);p.setStrokeWidth(Math.max(1,r*.009f));
            Facet.paint(c,detail,-half,-half,half,half,half*.29f,p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1,r*.011f));
        p.setColor(Aurora.alpha(tone,94));square(c,r);p.setAlpha(51);square(c,r*1.095f);
        if(portrait!=null)return;
        p.setColor(host.INK);
        if(group){
            p.setStrokeWidth(r*.04f);
            for(int i=-1;i<=1;i+=2){
                c.save();c.translate(i*r*.3f,0);c.scale(.68f,.68f);
                Facet.paint(c,detail,-r*.2f,-r*.44f,r*.2f,-r*.04f,r*.07f,p);
                Facet.paint(c,detail,-r*.36f,r*.11f,r*.36f,r*.43f,r*.08f,p);c.restore();
            }
        }else if(letters.isEmpty()){
            p.setStrokeWidth(r*.04f);Facet.paint(c,detail,-r*.2f,-r*.44f,r*.2f,-r*.04f,r*.07f,p);
            Facet.paint(c,detail,-r*.4f,r*.11f,r*.4f,r*.43f,r*.08f,p);
        }else{
            p.setStyle(Paint.Style.FILL);p.setTypeface(thin);p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(r*(letters.length()>1?.67f:.87f));c.drawText(letters,0,-(p.ascent()+p.descent())*.5f,p);
        }
    }
}
