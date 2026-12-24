package app.iris;
import android.graphics.*;
import android.view.*;
import android.widget.*;

final class GlassDock extends LinearLayout {
    static final int[] ORDER={4,1,2,0};
    static int index(int tab){for(int i=0;i<ORDER.length;i++)if(ORDER[i]==tab)return i;return -1;}
    final Paint p=new Paint(3);final RectF box=new RectF();final Path contour=new Path();
    final Base b;int to=-1,generation;float from,t=1,drag;
    int width;
    LinearGradient skin,reflection;
    final Shader edge=new LinearGradient(-1,0,1,0,new int[]{0,0x99ffffff,0x19ffffff,0},new float[]{0,.3f,.71f,1},Shader.TileMode.CLAMP);
    final Shader focus=new RadialGradient(0,0,1,Color.WHITE,0,Shader.TileMode.CLAMP);
    final Matrix transform=new Matrix();
    GlassDock(Base b){
        super(b);this.b=b;setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        setWillNotDraw(false);
    }
    void selectTab(int tab){
        int next=index(tab);
        if(next==to)return;
        int ticket=++generation;
        from=to<0?next:from+(to-from)*t;to=next;drag=0;t=1;
        for(int i=0;i<getChildCount();i++){
            LinearLayout item=(LinearLayout)getChildAt(i);
            item.setSelected(i==to);
            View glyph=item.getChildAt(0);
            glyph.setTranslationY(0);
            glyph.setTag(i==to?b.ui.accent():b.SUB);glyph.invalidate();
            ((TextView)item.getChildAt(1)).setTextColor(i==to?b.ui.accent():b.SUB);
        }
        invalidate();
        if(to>=0&&from!=to&&b.fx.rich()){
            t=0;
            View target=((ViewGroup)getChildAt(to)).getChildAt(0);
            b.fx.run(this,405,IrisMotion.FLOW,f->{
                if(ticket!=generation)return;
                t=f;target.setTranslationY(-b.dp(4)*(float)Math.sin(Math.PI*f));invalidate();
            },null);
        }
    }
    protected void onDraw(Canvas c){
        super.onDraw(c);if(to<0)return;
        float h=getHeight(),cell=(getWidth()-getPaddingLeft()-getPaddingRight())/(float)ORDER.length;
        float stretch=(float)Math.sin(Math.PI*t);
        float x=getPaddingLeft()+cell*(.5f+from+(to-from)*t+drag);
        float w=cell*(.47f+stretch*.15f);
        box.set(x-w,b.dp(4)+stretch*b.dp(3),x+w,h-b.dp(4)-stretch*b.dp(3));
        Facet.build(contour,box.left,box.top,box.right,box.bottom,b.dp(8));
        if(width!=getWidth()){
            width=getWidth();
            reflection=new LinearGradient(-1,0,1,0,new int[]{0,Aurora.alpha(b.ui.gleam,96),0},null,Shader.TileMode.CLAMP);
            skin=new LinearGradient(0,0,0,h,new int[]{Aurora.alpha(b.ui.hue,78),Aurora.alpha(b.ui.hue,29),Aurora.alpha(b.ui.hue,42)},null,Shader.TileMode.CLAMP);
        }
        p.setStyle(Paint.Style.FILL);p.setAlpha(255);p.setShader(skin);c.drawPath(contour,p);p.setShader(null);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,b.dp(1)*.56f));
        p.setColor(Aurora.alpha(b.V,118));c.drawPath(contour,p);
        p.setColor(Aurora.alpha(b.INK,91));
        transform.setScale(w,1);transform.postTranslate(x,0);edge.setLocalMatrix(transform);
        p.setShader(edge);p.setAlpha(255);
        c.drawPath(contour,p);p.setShader(null);
        transform.setScale(w*.64f,1);transform.postTranslate(x+w*(1.3f*t-.89f),0);
        reflection.setLocalMatrix(transform);p.setStyle(Paint.Style.FILL);p.setShader(reflection);
        p.setAlpha(115);c.drawPath(contour,p);p.setShader(null);
        if(t<1){
            float light=x+w*(2*t-1);
            transform.setScale(w,w);transform.postTranslate(light,box.top);focus.setLocalMatrix(transform);
            p.setShader(focus);p.setAlpha((int)(107*stretch));
            p.setStyle(Paint.Style.FILL);c.drawPath(contour,p);p.setShader(null);
        }
    }
}
