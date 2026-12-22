package app.iris;

import android.graphics.*;

import android.view.*;
import android.widget.*;

/** One continuous, non-button swipe guide. The activity owns the gesture. */
final class CallGuide extends LinearLayout {
    final Phone host;
    final boolean small;
    final View grip;
    final TextView up,down;
    CallGuide(Phone phone,boolean compact){
        super(phone);host=phone;small=compact;
        setOrientation(VERTICAL);setGravity(Gravity.CENTER);
        String downAction=phone.mailGesture()?"voicemail":"decline";
        setContentDescription("Swipe up to answer. Swipe down for "+downAction+".");
        int mint=phone.ui.accent();
        up=caption("Swipe up to answer",mint);
        down=caption(phone.mailGesture()?"Swipe down for voicemail":"Swipe down to decline",phone.danger());
        grip=new View(phone){
            final Path detail=new Path();final Paint ink=new Paint(3);
            Shader line,edge,glass;
            protected void onSizeChanged(int w,int h,int oldW,int oldH){
                line=new LinearGradient(0,0,w,0,new int[]{0,Aurora.alpha(mint,118),Aurora.alpha(host.ui.gleam,142),0},null,Shader.TileMode.CLAMP);
                edge=new LinearGradient(0,0,w,0,new int[]{mint,Aurora.alpha(host.INK,105),host.ui.gleam},null,Shader.TileMode.CLAMP);
                glass=new LinearGradient(0,0,w,h,new int[]{Aurora.alpha(mint,50),Aurora.alpha(host.INK,21),Aurora.alpha(host.ui.gleam,67)},null,Shader.TileMode.CLAMP);
            }
            protected void onDraw(Canvas c){
                float w=getWidth(),y=getHeight()*.5f,x=w*.5f,s=Math.min(w/235f,getHeight()/40f);
                float r=9*s,a=42*s,b=13*s;
                ink.setShader(line);ink.setStrokeWidth(Math.max(1,s*.56f));
                c.drawLine(0,y,x-a-7*s,y,ink);c.drawLine(x+a+7*s,y,w,y,ink);
                ink.setStyle(Paint.Style.FILL);ink.setShader(glass);
                Facet.paint(c,detail,x-a,y-b,x+a,y+b,r,ink);
                ink.setStyle(Paint.Style.STROKE);ink.setShader(edge);ink.setStrokeWidth(.76f*s);
                Facet.paint(c,detail,x-a,y-b,x+a,y+b,r,ink);
                ink.setStyle(Paint.Style.FILL);ink.setShader(null);ink.setColor(Aurora.alpha(host.INK,216));
                c.drawRoundRect(x-16*s,y-1.55f*s,x+16*s,y+1.55f*s,1.5f*s,1.5f*s,ink);
            }
        };
        addView(up,new LayoutParams(-2,-2));
        addView(grip,new LayoutParams(-1,phone.dp(small?27:44)));
        addView(down,new LayoutParams(-2,-2));
        for(int i=0;i<3;i++)getChildAt(i).setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        if(phone.fx.rich()&&!compact)phone.fx.ready(this,()->{
            // Two brief directional demonstrations, then rest.
            phone.fx.run(this,3000,IrisMotion.FLOW,t->{
                float offset=(float)(-Math.sin(t*4*Math.PI)*Math.sin(Math.PI*t));
                grip.setTranslationY(phone.dp(6)*offset);
                up.setTranslationY(Math.min(offset,0)*phone.dp(5));
                down.setTranslationY(Math.max(0,offset)*phone.dp(5));
            },null);
        });
    }
    TextView caption(String message,int tone){
        TextView t=host.center(message,small?13:15,host.INK,true);
        t.setSingleLine(false);t.setMinimumHeight(host.dp(small?22:31));
        boolean rising=message.contains("up");
        android.graphics.drawable.Drawable arrow=new android.graphics.drawable.Drawable(){
            final Paint pen=new Paint(3);
            public void draw(Canvas c){
                c.save();c.translate(getBounds().exactCenterX(),getBounds().exactCenterY());
                float unit=getBounds().width()/20f;c.scale(unit,rising?unit:-unit);
                pen.setColor(tone);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeWidth(1.9f);
                for(int i=0;i<2;i++){
                    pen.setAlpha(i==0?255:120);
                    c.drawLine(-5,0,0,-5,pen);c.drawLine(0,-5,5,0,pen);c.translate(0,5);
                }
                c.restore();
            }
            public int getOpacity(){return PixelFormat.TRANSLUCENT;}
            public void setAlpha(int a){}
            public void setColorFilter(ColorFilter f){}
        };
        int side=host.dp(19);arrow.setBounds(0,0,side,side);
        t.setCompoundDrawablePadding(host.dp(6));
        t.setCompoundDrawables(arrow,null,null,null);
        // Wrap the line so the chevron travels with the centered text.
        t.setGravity(Gravity.CENTER_VERTICAL|Gravity.CENTER_HORIZONTAL);
        return t;
    }
}
