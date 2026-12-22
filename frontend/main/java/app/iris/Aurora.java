package app.iris;

import android.graphics.*;
import android.graphics.drawable.*;
import android.content.*;
import android.animation.*;
import android.view.*;
import android.view.animation.*;

final class Aurora {
    static final int VOID=0xff08090d,OBS=0xff161722,IRIS=0xffa78bfa,BLUE=0xff60a5fa,TEAL=0xff65f4d0,
        PEARL=0xfff4f4f5,MIST=0xff9295a5,RED=0xfffb7185,GREEN=0xff34d399,BLACK=0xff000000,
        LILAC=0xffc4adff,INDIGO=0xff6366f1,GRAPHITE=0xff262832;
    static final int FIELD=15, PANEL=23, LABEL=14, DIALOG_PAD=21;
    static final int GUTTER=22,UNIT=8,RADIUS=29,SMALL=15,TOUCH=48,DISPLAY=33,TITLE=21,BODY=16,META=12,
        SHORT=165,MEDIUM=305,FADE=640;
    static final android.view.animation.Interpolator EASE=new PathInterpolator(.18f,.73f,.2f,1);
    static final android.view.animation.Interpolator SPRING=new OvershootInterpolator(1.1f);
    static final int[] palette={IRIS,GREEN,BLUE,INDIGO,TEAL,LILAC,RED,GRAPHITE};
    static final String[] names={"Iris","Emerald","Glacier","Indigo","Aurora","Lilac","Crimson","Graphite"};
    static final int[] styles={R.style.Theme0,R.style.Theme1,R.style.Theme2,R.style.Theme3,R.style.Theme4,R.style.Theme5,R.style.Theme6,R.style.Theme7,R.style.Theme8,R.style.Theme9,R.style.Theme10,R.style.Theme11,R.style.Theme12,R.style.Theme13,R.style.Theme14,R.style.Theme15,R.style.Theme16,R.style.Theme17,R.style.Theme18,R.style.Theme19,R.style.Theme20,R.style.Theme21,R.style.Theme22,R.style.Theme23,R.style.Theme24};
    static final String[] themes={"Obsidian · Aurora Mint","Iris Purple · White","AMOLED · Mint + Iris","Crimson Obsidian","Crimson Porcelain","Glacial Aurora","Glacial Pearl","Liquid Titanium","Silver Platinum","Obsidian Emerald","Jade Porcelain","Scarlet Monochrome","Scarlet Ivory","Phantom Teal","Aqua Mist","Solar Obsidian","Solar Ivory","Blood Moon","Rose Porcelain","Electric Cobalt","Cobalt Pearl","Cyber Lime","Lime Frost","Absolute Monochrome","Pure Monochrome"};
    static final int[][] colors={
        {0xff08090D,0xff161722,0xff65F4D0,0xffA78BFA},
        {0xffFFFFFF,0xffF8F6FF,0xff6630C9,0xff211538},
        {0xff000000,0xff101014,0xff65F4D0,0xffA78BFA},
        {0xff080808,0xff161616,0xffE63946,0xffF5F5F5},
        {0xffFAF7F7,0xffF1E5E6,0xffC62838,0xff202020},
        {0xff050A10,0xff101D2B,0xff38BDF8,0xff5EEAD4},
        {0xffF3F9FC,0xffDFEFF5,0xff007CA8,0xff142C3B},
        {0xff080808,0xff343438,0xffA1A1AA,0xffFAFAFA},
        {0xffF5F5F7,0xffE4E4E9,0xff64646E,0xff18181B},
        {0xff050B09,0xff101F1A,0xff10B981,0xff6EE7B7},
        {0xffF3FAF6,0xffDDEFE5,0xff047857,0xff142C22},
        {0xff000000,0xff141414,0xffFF003C,0xffFFFFFF},
        {0xffFFFFFF,0xffF2F2F2,0xffD00032,0xff080808},
        {0xff040C0E,0xff102024,0xff14B8A6,0xff67E8F9},
        {0xffF1FAFA,0xffDDF0F0,0xff0F766E,0xff102F32},
        {0xff0C0906,0xff211910,0xffF59E0B,0xffFF6B35},
        {0xffFFFAF0,0xffF9ECD5,0xffB45309,0xff332414},
        {0xff090608,0xff1C1014,0xffB91C35,0xffF87171},
        {0xffFFF5F6,0xffF5E0E5,0xffA61938,0xff32141E},
        {0xff050508,0xff11182C,0xff4169FF,0xffF5F7FF},
        {0xffF4F6FF,0xffE1E7FC,0xff2849C7,0xff151D38},
        {0xff080A05,0xff1A2010,0xffBFFF00,0xffF5F5F5},
        {0xffF8FBEF,0xffE9F2D5,0xff527A00,0xff202B12},
        {0xff000000,0xff202020,0xff808080,0xffFFFFFF},
        {0xffFFFFFF,0xffEEEEEE,0xff444444,0xff000000},
    };
    final boolean light,black,mono;
    final int index,base,ink,muted,panel,border,brand,card,hue,gleam,readable;
    static int legible(int c,int bg,int ink){
        double a=Color.luminance(bg)+.05;
        for(int step=0;step<=20;step++){
            int candidate=mix(c,ink,step/20f);
            double b=Color.luminance(candidate)+.05;
            if(Math.max(a,b)/Math.min(a,b)>=4.5)return candidate;
        }
        return ink;
    }
    Aurora(SharedPreferences p,String status,boolean call){
        int id=p.getInt("theme",0);index=id>=0&&id<colors.length?id:0;
        int[] set=colors[index];
        base=set[0];card=set[1];brand=set[2];
        light=Color.luminance(base)>.5;black=base==BLACK;mono=index>=23;
        int red=Color.red(set[3]),green=Color.green(set[3]),blue=Color.blue(set[3]);
        boolean second=!light&&Math.max(red,Math.max(green,blue))-Math.min(red,Math.min(green,blue))>40;
        ink=second?PEARL:set[3];
        gleam=second?set[3]:index==1?0xff008676:mix(brand,set[3],.34f);
        hue=second?gleam:brand;
        readable=legible(brand,card,ink);
        muted=mix(ink,card,light?.30f:.27f);
        panel=alpha(card,235);border=alpha(ink,light?38:41);
    }
    int statusTone(SharedPreferences prefs,String state){
        return index<3||prefs.contains("tint."+state)?color(prefs,state):brand;
    }
    static boolean moves(){return ValueAnimator.areAnimatorsEnabled();}
    static int alpha(int c,int a){return (c&0xffffff)|(a<<24);}
    static int mix(int c,int d,float t){
        return Color.argb((int)(Color.alpha(c)*(1-t)+Color.alpha(d)*t),(int)(Color.red(c)*(1-t)+Color.red(d)*t),
           (int)(Color.green(c)*(1-t)+Color.green(d)*t),(int)(Color.blue(c)*(1-t)+Color.blue(d)*t));
    }
    int accent(){return readable;}
    static int color(SharedPreferences p,String status){
        if(p.contains("tint."+status)){
            int saved=p.getInt("tint."+status,IRIS);
            for(int choice:palette)if(choice==saved)return saved;
            return LILAC;
        }
        switch(status.toLowerCase(java.util.Locale.ROOT)){
            case "available":return GREEN;
            case "sleeping":return INDIGO;
            case "gaming":return 0xff9c69ff;
            case "driving":return LILAC;
            case "in a meeting":return 0xffd77c91;
            case "do not disturb":return GRAPHITE;
            case "working":case "working out":case "studying":return BLUE;
            case "unavailable":return MIST;
            default:return IRIS;
        }
    }
    GradientDrawable glass(int radius,boolean hero){
        int a=hero?mix(card,hue,light?.12f:.19f):mix(panel,ink,light?.014f:.035f);
        GradientDrawable g=new Facet(GradientDrawable.Orientation.TL_BR,
            new int[]{alpha(a,hero?209:178),alpha(panel,hero?115:175),alpha(mix(card,brand,hero?.08f:.018f),218)});
        g.setCornerRadius(radius);g.setStroke(1,border);return g;
    }
    static class Sky extends Drawable {
        final Aurora a;
        int tone;boolean animate=true;float drift;
        final Paint p=new Paint(3);
        ValueAnimator anim;
        Sky(Aurora a){this.a=a;tone=a.hue;mint=new RadialGradient(0,0,1,a.brand,alpha(a.brand,0),Shader.TileMode.CLAMP);}
        void shift(int next){
            
            if(next==tone)return;
            if(anim!=null)anim.cancel();
            if(!animate||!moves()){tone=next;invalidateSelf();return;}
            anim=ValueAnimator.ofArgb(tone,next);anim.setDuration(FADE);
            anim.addUpdateListener(v->{tone=(int)v.getAnimatedValue();invalidateSelf();});anim.start();
        }
        RadialGradient shader;int last;final RadialGradient mint;
        void glow(Canvas c,float x,float y,float size,int color,int opacity){
            if(color!=a.brand&&(shader==null||last!=color)){last=color;shader=new RadialGradient(0,0,1,color,alpha(color,0),Shader.TileMode.CLAMP);}
            p.setShader(color==a.brand?mint:shader);p.setAlpha(opacity);c.save();c.translate(x,y);c.scale(size,size);c.drawCircle(0,0,1,p);c.restore();
        }
        public void draw(Canvas c){
            float w=getBounds().width(),h=getBounds().height();if(w<1||h<1)return;
            c.drawColor(a.base);if(a.black)return;
            float s=Math.min(w,h);
            glow(c,w*(.86f+drift),-h*.05f,s*.93f,tone,a.light?34:57);
            glow(c,w*.12f,h*.13f,s*.78f,a.brand,a.light?29:22);
            glow(c,w*(.75f-drift),h*.99f,s*.78f,a.brand,a.light?31:16);
        }
        public int getOpacity(){return PixelFormat.OPAQUE;}
        public void setAlpha(int x){}
        public void setColorFilter(ColorFilter f){}
    }

    static int sample(Bitmap b){
        int r=0,g=0,bl=0;
        for(int y=1;y<=5;y++)for(int x=1;x<=5;x++){
            int pixel=b.getPixel(x*b.getWidth()/6,y*b.getHeight()/6);
            r+=Color.red(pixel);g+=Color.green(pixel);bl+=Color.blue(pixel);
        }
        return Color.rgb(r/25,g/25,bl/25);
    }
    // Stationary light contours. No timer or fabricated sound input.
    static class Ribbon extends View {
        final int tone;
        final Paint p=new Paint(3);
        Ribbon(Context c,int color){super(c);tone=color;setImportantForAccessibility(2);}
        protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();
            c.translate(.9f*w,.32f*h);c.rotate(-34);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.3f);
            for(int i=0;i<31;i++){
                p.setColor(alpha(mix(tone,PEARL,i/48f),175-i*5));
                float x=w*(.27f+i*.009f),y=h*(.17f+i*.013f);
                c.drawOval(-x,-y,x,y,p);c.rotate(2);
            }
        }
    }
    static class Halo extends View {
        final Path detail=new Path();
        final int tone;
        final Paint p=new Paint(3);
        Halo(Context c,int color){super(c);tone=color;setImportantForAccessibility(2);}
        protected void onDraw(Canvas c){
            float r=Math.min(getWidth(),getHeight())*.48f;
            if(r<=0)return;
            c.translate(getWidth()/2f,getHeight()/2f);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(0,0,r,new int[]{alpha(tone,5),alpha(tone,64),alpha(tone,0)},new float[]{0,.57f,1},Shader.TileMode.CLAMP));
            c.drawCircle(0,0,r,p);p.setShader(null);p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1,r*.008f));
            for(int i=0;i<6;i++){
                float a=r*(.54f+.065f*i);
                p.setColor(alpha(tone,144-22*i));Facet.paint(c,detail,-a,-a,a,a,r*.16f,p);
            }
        }
    }
}
