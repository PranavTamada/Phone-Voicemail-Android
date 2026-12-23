package app.iris;

import android.graphics.*;
import android.os.Bundle;
import android.text.TextPaint;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;
import java.util.function.IntConsumer;

/**
 * One circle for a ringing call. Drag it from the centre: up answers, down declines, left sends a
 * message, right asks for voicemail. Nothing happens before the finger lifts past the marked distance.
 */
final class CallWheel extends View {
    static final int NONE=-1,UP=0,DOWN=1,LEFT=2,RIGHT=3;
    /** How far the finger must travel, in dp. */
    static final int REACH=72;
    static final int[] ACTIONS={0x7f0f0001,0x7f0f0002,0x7f0f0003,0x7f0f0004};
    private static final int GRIP=30,TARGET=19;
    private static final String[] ICONS={"Phone","End","Chat","Voicemail"};
    final Phone host;
    final String[] labels,spoken,why;
    final int[] tones;
    boolean dragging;
    int armed=NONE;
    float dx,dy;
    private final IntConsumer choice;
    private final Runnable settled;
    private final View[] icons=new View[4];
    private final TextPaint type=new TextPaint(3);
    private final Paint p=new Paint(3);
    private final RectF[] boxes={new RectF(),new RectF(),new RectF(),new RectF()};
    private float startX,startY;
    private int pointer=-1;

    /** A null reason means the choice is available. */
    CallWheel(Phone phone,String[] labels,String[] spoken,String[] why,IntConsumer choice,Runnable settled){
        super(phone);
        host=phone;this.labels=labels;this.spoken=spoken;this.why=why;this.choice=choice;this.settled=settled;
        tones=new int[]{phone.ui.accent(),phone.danger(),phone.INK,phone.ui.gleam};
        type.setTypeface(Typeface.create("sans-serif-medium",0));type.setTextAlign(Paint.Align.CENTER);
        for(int i=0;i<4;i++){
            icons[i]=phone.icon(ICONS[i],why[i]==null?Aurora.legible(tones[i],phone.ui.card,phone.INK):phone.SUB);
            icons[i].layout(0,0,dp(2*TARGET),dp(2*TARGET));
        }
        StringBuilder text=new StringBuilder("Incoming call. Drag the circle up to answer, down to decline, left for a message or right for voicemail.");
        for(int i=0;i<4;i++)if(why[i]!=null)text.append(' ').append(spoken[i]).append(" is unavailable. ").append(why[i]).append('.');
        setContentDescription(text);
        setFocusable(true);
        // A finger never lands here: onTouchEvent takes it. This serves TalkBack, switches and keyboards.
        setOnClickListener(v->phone.listChoices(this));
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    /** The direction a drag means, or NONE when it is short or runs between two directions. */
    static int way(float dx,float dy,float reach){
        float x=Math.abs(dx),y=Math.abs(dy);
        if(Math.max(x,y)<reach)return NONE;
        if(y>x*1.4f)return dy<0?UP:DOWN;
        if(x>y*1.4f)return dx<0?LEFT:RIGHT;
        return NONE;
    }
    void choose(int way){
        if(why[way]!=null)host.toast(spoken[way]+" is unavailable. "+why[way]+".");
        else choice.accept(way);
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
        super.onInitializeAccessibilityNodeInfo(info);
        for(int i=0;i<4;i++)info.addAction(new AccessibilityNodeInfo.AccessibilityAction(ACTIONS[i],
            why[i]==null?spoken[i]:spoken[i]+", unavailable"));
    }
    @Override public boolean performAccessibilityAction(int action,Bundle args){
        for(int i=0;i<4;i++)if(action==ACTIONS[i]){choose(i);return true;}
        return super.performAccessibilityAction(action,args);
    }

    @Override public boolean onTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                float reach=dp(GRIP+14);
                if(Math.hypot(e.getX()-getWidth()/2f,e.getY()-getHeight()/2f)>reach)return false;
                getParent().requestDisallowInterceptTouchEvent(true);
                pointer=e.getPointerId(0);startX=e.getX();startY=e.getY();dx=dy=0;armed=NONE;dragging=true;
                invalidate();return true;
            case MotionEvent.ACTION_MOVE:
                if(!dragging)return true;
                move(e);return true;
            case MotionEvent.ACTION_UP:
                if(!dragging)return true;
                move(e);
                int way=armed;
                release();
                if(way!=NONE){
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    choose(way);
                }
                settled.run();
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                // A second finger or an interrupted drag is never a choice.
                if(dragging){release();settled.run();}
                return true;
            default:return true;
        }
    }
    private void move(MotionEvent e){
        int index=e.findPointerIndex(pointer);
        if(index<0)return;
        dx=e.getX(index)-startX;dy=e.getY(index)-startY;
        int now=way(dx,dy,dp(REACH));
        if(now!=armed){armed=now;performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);}
        invalidate();
    }
    private void release(){
        dragging=false;armed=NONE;pointer=-1;
        float fromX=dx,fromY=dy;
        if(!host.fx.rich()){dx=dy=0;invalidate();return;}
        host.fx.run(this,180,IrisMotion.OUT,t->{
            if(!dragging){dx=fromX*(1-t);dy=fromY*(1-t);invalidate();}
        },null);
    }

    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        super.onLayout(changed,l,t,r,b);
        // Back and home gestures begin at a screen edge. The circle does not, and this keeps them apart.
        setSystemGestureExclusionRects(Collections.singletonList(new Rect(0,0,r-l,b-t)));
        place();
    }
    float textSize=0,across,above;
    boolean symbols;
    /** Finds a size at which no label touches the circle, another label or the edge. */
    private void place(){
        float w=getWidth(),h=getHeight();
        if(w==0||h==0)return;
        textSize=14*getResources().getDisplayMetrics().scaledDensity;
        float least=dp(9),side;
        for(;;textSize-=1){
            type.setTextSize(textSize);
            side=0;
            for(int i=LEFT;i<=RIGHT;i++)for(String line:lines(i))side=Math.max(side,type.measureText(line));
            float row=type.getFontSpacing();
            // On a wide screen the side targets stay within a thumb's reach.
            across=Math.min(dp(140),w/2-dp(6)-Math.max(side/2,dp(TARGET+2)));
            boolean wide=across-side/2>=dp(GRIP+5);
            boolean tall=h/2-dp(4)-row-dp(GRIP+3)>=0&&2*(dp(TARGET+4)+3*row)<=h;
            if(wide&&tall||textSize<=least)break;
        }
        float row=type.getFontSpacing();
        symbols=h/2-row-dp(6)-dp(2*TARGET)>=dp(GRIP+4);
        above=symbols?h/2-row-dp(6)-dp(TARGET):h/2-row/2-dp(3);
        for(int i=0;i<4;i++){
            float x=w/2+(i==LEFT?-across:i==RIGHT?across:0),wide=0;
            String[] text=lines(i);
            for(String line:text)wide=Math.max(wide,type.measureText(line));
            float top;
            if(i==UP)top=0;
            else if(i==DOWN)top=h-row-dp(2);
            else top=h/2+dp(TARGET+3);
            boxes[i].set(x-wide/2,top,x+wide/2,top+row*text.length);
        }
    }
    /** The label, then a short note when it cannot be used. Long labels take one line per word. */
    String[] lines(int way){
        if(way==UP||way==DOWN)return new String[]{labels[way]};
        List<String> all=new ArrayList<>(Arrays.asList(labels[way].split(" ")));
        if(why[way]!=null)all.add("Off");
        return all.toArray(new String[0]);
    }
    /** For the layout test: the area each label takes, and the circle at rest. */
    RectF label(int way){return new RectF(boxes[way]);}
    RectF circle(){
        float r=dp(GRIP);return new RectF(getWidth()/2f-r,getHeight()/2f-r,getWidth()/2f+r,getHeight()/2f+r);
    }

    @Override protected void onDraw(Canvas c){
        float cx=getWidth()/2f,cy=getHeight()/2f;
        int toward=dragging||dx!=0||dy!=0?way(dx,dy,dp(10)):NONE;
        for(int i=0;i<4;i++){
            boolean off=why[i]!=null,hot=armed==i&&!off;
            float x=cx+(i==LEFT?-across:i==RIGHT?across:0),y=cy+(i==UP?-above:i==DOWN?above:0);
            if(i>=LEFT||symbols){
                p.setStyle(Paint.Style.FILL);
                p.setColor(Aurora.alpha(off?host.SUB:tones[i],hot?150:off?14:toward==i?70:34));
                c.drawCircle(x,y,dp(hot?TARGET+3:TARGET),p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,dp(1)));
                p.setColor(Aurora.alpha(off?host.SUB:tones[i],off?60:150));
                c.drawCircle(x,y,dp(hot?TARGET+3:TARGET),p);
                int saved=c.save();
                c.translate(x-dp(TARGET),y-dp(TARGET));
                if(off)c.saveLayerAlpha(0,0,dp(2*TARGET),dp(2*TARGET),120);
                c.scale(.8f,.8f,dp(TARGET),dp(TARGET));
                icons[i].draw(c);c.restoreToCount(saved);
            }
            type.setTextSize(textSize);type.setColor(off?host.SUB:host.INK);
            float base=boxes[i].top-type.getFontMetrics().ascent;
            for(String line:lines(i)){c.drawText(line,boxes[i].centerX(),base,type);base+=type.getFontSpacing();}
        }
        // The circle follows the finger as far as its target, along the direction it is taking.
        float x=dx,y=dy;
        if(toward==UP||toward==DOWN){x*=.25f;y=Math.max(-above,Math.min(above,y));}
        else if(toward==LEFT||toward==RIGHT){y*=.25f;x=Math.max(-across,Math.min(across,x));}
        int tone=toward==NONE||why[toward]!=null?host.ui.hue:tones[toward];
        float r=dp(GRIP);
        p.setStyle(Paint.Style.FILL);p.setColor(Aurora.mix(host.ui.card,tone,armed==NONE?.35f:.7f));
        c.drawCircle(cx+x,cy+y,r,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(Aurora.alpha(host.INK,isFocused()?230:120));
        c.drawCircle(cx+x,cy+y,r,p);
        p.setStyle(Paint.Style.FILL);p.setColor(host.INK);
        for(int i=0;i<4;i++){
            float a=dp(15),dotX=i==LEFT?-a:i==RIGHT?a:0,dotY=i==UP?-a:i==DOWN?a:0;
            c.drawCircle(cx+x+dotX,cy+y+dotY,dp(2),p);
        }
    }
}
