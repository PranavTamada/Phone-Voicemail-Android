package app.iris;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.os.*;
import android.text.TextUtils;
import java.io.*;
import java.util.*;

class Base extends Activity {
    final int W=-1;
    int INK,SUB,V,DARK,PALE,LILAC,LINE,LIGHT,MID;
    Aurora ui;
    Aurora.Sky sky;
    FrameLayout stage;
    IrisMotion fx;
    boolean motion(){return fx!=null&&fx.level()>0;}
    protected void onStop(){fx.stop();if(sky.anim!=null)sky.anim.end();super.onStop();}
    GradientDrawable glass(int r){return ui.glass(dp(r),false);}
    TextView mono(String s,int size,int color){
        TextView t=text(s,size,color,false);t.setTypeface(Typeface.MONOSPACE);return t;
    }
    TextView caption(String label){TextView t=mono(label.toUpperCase(Locale.ROOT),11,ui.accent());t.setLetterSpacing(.13f);return t;}
    int danger(){return ui.mono?INK:ui.light?0xffa0193d:Aurora.RED;}
    GradientDrawable surface(int radius){
        GradientDrawable d=bg(radius,Aurora.mix(ui.card,INK,ui.light?.025f:.026f),ui.card);
        d.setStroke(1,ui.border);return d;
    }
    AlertDialog.Builder sheet(){
        return new AlertDialog.Builder(this){
            public AlertDialog create(){
                AlertDialog dialog=super.create();
                if(Base.this instanceof Main){
                    dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                    ((Main)Base.this).mail.lock.track(dialog);
                }
                dialog.setOnShowListener(x->finishSheet(dialog));
                return dialog;
            }
        };
    }
    void finishSheet(AlertDialog d){
        Window w=d.getWindow();if(w==null)return;
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        w.setDimAmount(.54f);
        View decor=w.getDecorView();
        if(fx.rich()){
            w.setWindowAnimations(R.style.GlassMotion);
            fx.appear(decor,0,13);decor.setScaleX(.966f);decor.setScaleY(.966f);
            decor.animate().scaleX(1).scaleY(1).setDuration(305).setInterpolator(IrisMotion.OUT).start();
        }else if(!motion())w.setWindowAnimations(0);
        GradientDrawable paper=surface(Aurora.PANEL);
        paper.setPadding(dp(5),dp(6),dp(5),dp(6));
        if(Build.VERSION.SDK_INT>=31&&!ui.black&&getSystemService(WindowManager.class).isCrossWindowBlurEnabled()){
            w.setBackgroundBlurRadius(dp(18));
            paper.setColor(Aurora.alpha(ui.card,234));
        }
        w.setBackgroundDrawable(paper);
        w.setLayout(Math.min(dp(480),Math.max(dp(230),getResources().getDisplayMetrics().widthPixels-dp(28))),-2);
        for(int i:new int[]{-3,-2,-1}){
            Button b=d.getButton(i);if(b==null)continue;
            b.setAllCaps(false);b.setTextSize(Aurora.LABEL);b.setLetterSpacing(0);
            b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setTextColor(SUB);pad(b,11,0);
            String label=b.getText().toString();
            boolean remove=label.startsWith("Remove")||label.equals("Clear")||label.equals("Unpair");
            if(i==-1)styleButton(b,remove?danger():ui.hue,true);
            else if(remove)b.setTextColor(danger());
        }
        ListView list=d.getListView();
        if(list!=null){list.setDividerHeight(0);list.setPadding(dp(4),0,dp(4),0);}
    }
    LinearLayout form(){
        LinearLayout f=box(false);pad(f,Aurora.DIALOG_PAD,8);return f;
    }
    ScrollView scroll(View v){ScrollView sc=new ScrollView(this);sc.setDefaultFocusHighlightEnabled(false);sc.addView(v);return sc;}
    void input(LinearLayout f,EditText e,String label,String example){
        if(e.getId()==View.NO_ID)e.setId(View.generateViewId());
        TextView l=text(label,Aurora.LABEL,INK,true);l.setLabelFor(e.getId());put(f,l,31);
        e.setTextSize(Aurora.BODY);e.setTextColor(INK);e.setHintTextColor(SUB);e.setHint(example);
        e.setBackground(surface(Aurora.FIELD));pad(e,13,11);e.setMinimumHeight(dp(50));put(f,e,-2);gap(f,8);
    }
    String initials(String id){
        return monogram(name(id));
    }
    String monogram(String label){
        String value=label.trim();if(value.isEmpty())return "?";
        if(!Rules.number(value).isEmpty()||value.matches("[+0-9 ]+"))return "#";
        String[] words=value.split(" +");String first=words[0],last=words[words.length-1];
        return (first.substring(0,first.offsetByCodePoints(0,1))+(words.length>1?last.substring(0,last.offsetByCodePoints(0,1)):"")).toUpperCase(Locale.ROOT);
    }
    String state="";
    void scene(String active){
        state=active;
        int next=prefs.contains("tint."+active)?Aurora.mix(ui.hue,Aurora.color(prefs,active),.45f):ui.hue;
        sky.animate=fx.rich();sky.shift(next);V=ui.accent();DARK=ui.accent();
    }
    void breathe(View v){
        if(!fx.rich())return;
        android.animation.ObjectAnimator a=android.animation.ObjectAnimator.ofFloat(v,"alpha",1,.56f,1);
        a.setDuration(2600);a.setRepeatCount(2);
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View x){}
            public void onViewDetachedFromWindow(View x){a.cancel();}
        });a.start();
    }
    void enter(View v){
        fx.appear(v,0,9);
    }
    SharedPreferences prefs;
    LinearLayout root;
    public void onCreate(Bundle b){
        prefs=getSharedPreferences("iris",0);fx=new IrisMotion(this);
        Rules rules=new Rules(this);rules.resolve();
        ui=new Aurora(prefs,rules.active,this instanceof Phone);sky=new Aurora.Sky(ui);
        INK=ui.ink;SUB=ui.muted;V=ui.accent();DARK=ui.accent();PALE=ui.panel;LILAC=ui.border;LINE=ui.border;LIGHT=ui.muted;MID=ui.hue;
        boolean day=ui.light;
        setTheme(Aurora.styles[ui.index]);
        super.onCreate(b);
        Window win=getWindow();
        Display display=getWindowManager().getDefaultDisplay();
        Display.Mode current=display.getMode();
        float hz=0;
        for(Display.Mode mode:display.getSupportedModes())
            if(mode.getPhysicalWidth()==current.getPhysicalWidth()&&mode.getPhysicalHeight()==current.getPhysicalHeight()
                &&mode.getRefreshRate()<=120.5f)hz=Math.max(hz,mode.getRefreshRate());
        if(hz>90&&current.getRefreshRate()<=120.5f){
            WindowManager.LayoutParams params=win.getAttributes();params.preferredRefreshRate=hz;win.setAttributes(params);
        }
        win.setStatusBarColor(0);win.setNavigationBarColor(0);
        win.setNavigationBarContrastEnforced(false);win.setStatusBarContrastEnforced(false);
        if(Build.VERSION.SDK_INT>=30)win.setDecorFitsSystemWindows(false);
        win.getDecorView().setSystemUiVisibility(1792|(day?8208:0));
        stage=new FrameLayout(this);stage.setBackground(sky);
        root=box(false);stage.addView(root);
        stage.setOnApplyWindowInsetsListener((v,i)->{
            if(Build.VERSION.SDK_INT>=30){
                Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                root.setPadding(x.left,x.top,x.right,x.bottom);
            }else root.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        setContentView(stage);
    }
    View tool(String glyph,String desc,Runnable action){
        View v=icon(glyph,INK);v.setContentDescription(desc);v.setBackground(disc(7,ui.ink,false));click(v,action);return v;
    }
    // Size the background from the controls, even inside a fillViewport ScrollView.
    FrameLayout layers(){
        return new FrameLayout(this){
            protected void onMeasure(int ws,int hs){
                if(getChildCount()==0){super.onMeasure(ws,hs);return;}
                View front=getChildAt(getChildCount()-1);
                measureChild(front,ws,hs);
                int height=resolveSize(front.getMeasuredHeight(),hs);
                super.onMeasure(ws,MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
            }
        };
    }
    Runnable heroMotion;
    void hero(LinearLayout container,LinearLayout child,int h){
        FrameLayout f=new Facet.Panel(this);f.setBackground(ui.glass(dp(Aurora.RADIUS),true));f.setClipToOutline(true);
        Aurora.Ribbon ribbon=new Aurora.Ribbon(this,ui.hue);
        ribbon.setAlpha(.19f);heroMotion=null;
        f.addView(ribbon,new FrameLayout.LayoutParams(-1,-1));
        if(fx.rich()){
            int index=java.util.Arrays.asList("Sleeping","Working out","Studying","In a meeting","Driving","Gaming","Unavailable","Personal time","Available").indexOf(state);
            int kind=index<0?Math.floorMod(state.hashCode(),9):index;
            int color=ui.statusTone(prefs,state);
            View air=new View(this){
                final Paint p=new Paint(3);
                final Shader lobe=new RadialGradient(0,0,1,Aurora.alpha(color,88),0,Shader.TileMode.CLAMP);
                protected void onDraw(Canvas c){
                    float width=getWidth();c.translate(width*.5f,getHeight()*.5f);
                    c.scale(width*.64f,width*.64f);p.setShader(lobe);c.drawRect(-1,-1,1,1,p);
                }
            };
            f.addView(air,new FrameLayout.LayoutParams(-1,-1));
            int[] durations={2900,1040,2100,1750,1150,1350,1100,2300,1570};
            heroMotion=()->{fx.sweep(f,ui.hue);fx.ready(air,()->fx.run(air,durations[kind],IrisMotion.FLOW,t->{
                float wave=(float)Math.sin(Math.PI*t),x=.28f*(1-t),y=0,scale=.65f+.4f*t,angle=6*(1-t);
                switch(kind){
                    case 0:y=.26f*t;scale=.6f+.44f*wave;break;
                    case 1:scale=.56f+.6f*Math.abs((float)Math.sin(2*Math.PI*t));break;
                    case 2:x=.24f;scale=1.25f-.83f*t;break;
                    case 3:x=.48f*(1-t);y=-.2f*(1-t);angle=-12*(1-t);break;
                    case 4:x=1.7f*t-.85f;angle=0;break;
                    case 5:angle=18*(1-t);y=.16f*(float)Math.sin(4*Math.PI*t);break;
                    case 6:wave*=.28f;scale=1-.65f*t;break;
                    case 7:y=.2f-.45f*t;angle=10*wave;break;
                    default:scale=.34f+t;
                }
                air.setTranslationX(air.getWidth()*x);air.setTranslationY(air.getHeight()*y);
                air.setScaleX(scale);air.setScaleY(scale);air.setAlpha(wave);
                ribbon.setRotation(angle);ribbon.setTranslationX(dp(32)*x);ribbon.setAlpha(.18f+.13f*wave);
            },null));};heroMotion.run();
        }
        f.addView(child,new FrameLayout.LayoutParams(-1,-2));put(container,f,h);
    }
    int dp(int n){return n<0?n:Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean row){
        LinearLayout l=new LinearLayout(this);l.setOrientation(row?0:1);
        l.setGravity(row?Gravity.CENTER_VERTICAL:Gravity.CENTER_HORIZONTAL);return l;
    }
    void add(LinearLayout l,View v,int w,int h,float weight){
        if(v.isClickable()&&h>0)h=Math.max(Aurora.TOUCH,h);
        if(v.isClickable()&&h==-2)v.setMinimumHeight(Math.max(v.getMinimumHeight(),dp(Aurora.TOUCH)));
        if(v instanceof TextView&&h>0&&h<=80&&getResources().getConfiguration().fontScale>1.1f)
            h=Math.max(h,(int)Math.ceil(((TextView)v).getLineHeight()/getResources().getDisplayMetrics().density)+8);
        l.addView(v,new LinearLayout.LayoutParams(dp(w),dp(h),weight));
    }
    void put(LinearLayout l,View v,int h){add(l,v,-1,h,0);}
    void gap(LinearLayout l,int n){add(l,new Space(this),n,n,0);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    GradientDrawable bg(int radius,int... colors){
        GradientDrawable g=new Facet();
        if(colors.length==1)g.setColor(colors[0]);
        else {g.setOrientation(GradientDrawable.Orientation.TL_BR);g.setColors(colors);}
        g.setCornerRadius(dp(radius));return g;
    }
    TextView text(String s,int size,int c,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(c);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",0));
        t.setGravity(Gravity.CENTER_VERTICAL);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);t.setHorizontallyScrolling(false);
        return t;
    }
    TextView center(String s,int size,int c,boolean b){
        TextView t=text(s,size,c,b);t.setGravity(Gravity.CENTER);return t;
    }
    int keyHeight(){
        android.content.res.Configuration conf=getResources().getConfiguration();
        int normal=Math.max(58,Math.min(64,conf.screenHeightDp/12));
        return Math.max(normal,(int)Math.ceil(48*conf.fontScale)+9);
    }
    void insertDigit(EditText e,String digit){
        int a=Math.max(0,e.getSelectionStart()),b=Math.max(0,e.getSelectionEnd());
        e.getText().replace(Math.min(a,b),Math.max(a,b),digit);
    }
    void keySurface(View key){
        GradientDrawable g=bg(13,Aurora.alpha(ui.light?ui.brand:INK,ui.light?14:16),
            Aurora.alpha(ui.light?ui.brand:ui.hue,ui.light?6:11));
        g.setStroke(Math.max(1,dp(1)/2),Aurora.alpha(ui.light?ui.brand:INK,ui.light?28:21));
        key.setBackground(new InsetDrawable(g,dp(4),dp(4),dp(4),dp(4)));
    }
    void click(View v,Runnable r){
        v.setOnClickListener(x->r.run());
        fx.touch(v);
        Drawable background=v.getBackground(),mask=bg(10,W);
        if(background instanceof InsetDrawable){
            Rect padding=new Rect();background.getPadding(padding);
            mask=new InsetDrawable(bg(13,W),padding.left,padding.top,padding.right,padding.bottom);
        }else if(background instanceof Facet)((Facet)mask).setCornerRadius(((Facet)background).cut/.78f);
        v.setForeground(new RippleDrawable(android.content.res.ColorStateList.valueOf(Aurora.alpha(ui.hue,42)),null,mask));
    }
    // Compact surfaces sit inside the original hit targets.
    Drawable disc(int inset,int color,boolean vivid){
        GradientDrawable g=bg(9,Aurora.alpha(color,vivid?49:18),Aurora.alpha(color,vivid?22:6));
        g.setStroke(Math.max(1,dp(1)/2),Aurora.alpha(color,vivid?117:42));
        return new InsetDrawable(g,dp(inset));
    }
    /** Lets a long name or label take the lines it needs instead of being cut off. */
    TextView lines(TextView t){
        t.setSingleLine(false);
        t.setMaxLines(Integer.MAX_VALUE);
        t.setEllipsize(null);
        return t;
    }
    TextView button(String s,Runnable r){
        TextView t=center(s,14,INK,true);
        t.setMinWidth(dp(48));t.setMinHeight(dp(48));pad(t,10,0);
        click(t,r);styleButton(t,ui.hue,false);return t;
    }
    void styleButton(TextView t,int tone,boolean primary){
        int fg=primary?Aurora.legible(tone,Aurora.mix(ui.card,tone,.21f),INK):INK;
        t.setTextColor(primary&&tone==Aurora.GRAPHITE?INK:fg);
        Drawable surface=new Facet.Button(){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            final RectF rect=new RectF();
            public void draw(Canvas c){
                Rect b=getBounds();float x=b.exactCenterX(),y=b.exactCenterY();
                float w=Math.min(b.width()-dp(2),Math.max(dp(72),t.getPaint().measureText(t.getText().toString())+dp(30)))/2f;
                float h=Math.min(b.height()-dp(2),Math.max(dp(34),t.getLineHeight()+dp(12)))/2f;
                if(w<=0||h<=0)return;
                rect.set(x-w,y-h,x+w,y+h);
                p.setStyle(Paint.Style.FILL);
                float r=Math.min(h,dp(13));
                p.setShader(new LinearGradient(rect.left,rect.top,rect.right,rect.bottom,Aurora.alpha(primary?tone:ui.ink,primary?63:21),Aurora.alpha(primary?ui.gleam:ui.ink,primary?24:7),Shader.TileMode.CLAMP));
                Facet.paint(c,path,rect.left,rect.top,rect.right,rect.bottom,r*.63f,p);p.setShader(null);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,dp(1)*.55f));
                p.setColor(Aurora.alpha(primary?tone:ui.ink,primary?90:30));Facet.paint(c,path,rect.left,rect.top,rect.right,rect.bottom,r*.63f,p);
            }
            public void setAlpha(int a){}
            public void setColorFilter(ColorFilter f){}
            public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        };
        t.setBackground(surface);
        t.setForeground(null);
        t.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(Aurora.alpha(tone,46)),surface,null));
    }
    public void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    String name(String id){return prefs.getString("name"+id,id);}
    Set<String> ids(){return PhoneBook.saved(prefs);}
    private final Map<String,String> cards=new HashMap<>();
    private Set<String> cardSource;
    /** Remembers each answer until the saved cards change. Comparing one number with every card is slow. */
    String lookup(String n){
        // Android returns the same set until a new one is stored.
        Set<String> now=prefs.getStringSet("people",Collections.emptySet());
        if(now!=cardSource){cardSource=now;cards.clear();}
        return cards.computeIfAbsent(n,number->PhoneBook.lookup(prefs,number));
    }
    final Set<String> photos=new HashSet<>();
    String photoName(String id){return "p"+android.net.Uri.encode(id);}
    File photo(String id){return new File(getFilesDir(),photoName(id));}
    boolean hasPhoto(String id){return photos.contains(photoName(id));}
    final Portraits portraits=new Portraits(this);
    /** Pictures come in two sizes: rows share one, the contact page has its own. */
    int portraitSize(boolean large){
        android.util.DisplayMetrics screen=getResources().getDisplayMetrics();
        return large?Math.min(1080,Math.min(screen.widthPixels,screen.heightPixels)):dp(116);
    }
    private ImageView picture(Bitmap b,int radius){
        ImageView v=new Facet.Photo(this);v.setScaleType(ImageView.ScaleType.CENTER_CROP);v.setImageBitmap(b);
        v.setBackground(bg(radius,PALE));v.setClipToOutline(true);return v;
    }
    View avatar(String id,int size,int asked){
        int radius=Math.min(asked,size>=30?15:9),pixels=portraitSize(size>=90);
        Bitmap b=portraits.cached(id,pixels);
        if(b!=null || hasPhoto(id)){
            ImageView v=picture(b,radius);
            if(b==null)portraits.load(id,pixels,v::setImageBitmap);
            return v;
        }
        TextView t=center(initials(id),size,W,true);
        int hue=Aurora.mix(ui.gleam,ui.brand,.17f*Math.floorMod(id.hashCode(),5));
        t.setTextColor(ui.ink);t.setBackground(bg(radius,Aurora.mix(ui.card,hue,ui.light?.15f:.28f),ui.card));
        if(!portraits.possible(id,pixels))return t;
        // Initials now, and the phone contact's picture over them if there is one.
        FrameLayout both=new FrameLayout(this);both.addView(t,new FrameLayout.LayoutParams(-1,-1));
        portraits.load(id,pixels,image->{
            both.removeAllViews();both.addView(picture(image,radius),new FrameLayout.LayoutParams(-1,-1));
        });
        return both;
    }
    String time(long seconds){return String.format(Locale.US,"%d:%02d",seconds/60,seconds%60);}
    View icon(String type,int color){
        View v=new View(this){
            final Path shape=new Path(),detailCut=new Path();Paint p=new Paint(3);
            protected void onDraw(Canvas c){
                shape.rewind();float u=Math.min(dp(42),Math.min(getWidth(),getHeight()))/46f;c.translate(getWidth()/2f-12*u,getHeight()/2f-12*u);c.scale(u,u);
                p.setColor(getTag() instanceof Integer?(Integer)getTag():color);p.setStrokeWidth(1.65f);p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);
                switch(type){
                    case "Search":Facet.paint(c,detailCut,3,3,17,17,3,p);c.drawLine(15,15,21,21,p);break;
                    case "History":Facet.paint(c,detailCut,3,4,21,21,3,p);c.drawLine(7,2,7,6,p);c.drawLine(17,2,17,6,p);c.drawLine(12,7,12,12,p);c.drawLine(12,12,16,15,p);break;
                    case "Settings":
                        for(int i=0;i<3;i++){
                            float y=5+7*i,x=i==1?15:9;
                            c.drawLine(2,y,x-2.5f,y,p);c.drawLine(x+2.5f,y,22,y,p);
                            Facet.paint(c,detailCut,x-2.5f,y-2.5f,x+2.5f,y+2.5f,1,p);
                        }break;
                    case "Theme":
                        Facet.paint(c,detailCut,3,3,21,21,3,p);c.drawLine(12,3,12,21,p);
                        p.setStyle(Paint.Style.FILL);Facet.paint(c,detailCut,5,5,10,19,1,p);break;
                    case "Motion":
                        for(int i=0;i<5;i++){float a=i==2?9:i%2==0?2.5f:6;
                            c.drawLine(4+i*4,12-a,4+i*4,12+a,p);}break;
                    case "Photo":
                        Facet.paint(c,detailCut,2,3,22,21,3,p);Facet.paint(c,detailCut,6,7,9,10,1,p);
                        c.drawLine(3,18,9,13,p);c.drawLine(9,13,12,16,p);c.drawLine(12,16,17,10,p);c.drawLine(17,10,22,16,p);break;
                    case "Light":
                        Facet.paint(c,detailCut,8,8,16,16,2,p);
                        for(int i=0;i<8;i++){c.drawLine(12,1,12,4,p);c.rotate(45,12,12);}break;
                    case "Chat":
                        Facet.paint(c,detailCut,2,3,22,18,3,p);c.drawLine(6,18,6,22,p);c.drawLine(6,22,11,18,p);
                        c.drawLine(7,9,17,9,p);c.drawLine(7,13,13,13,p);break;
                    case "Chevron":c.drawLine(9,6,15,12,p);c.drawLine(15,12,9,18,p);break;
                    case "Erase":
                        shape.moveTo(2,12);shape.lineTo(8,5);shape.lineTo(22,5);shape.lineTo(22,19);shape.lineTo(8,19);shape.close();c.drawPath(shape,p);
                        c.drawLine(11,9,17,15,p);c.drawLine(17,9,11,15,p);break;
                    case "Delete":c.drawLine(4,6,20,6,p);c.drawLine(9,3,15,3,p);Facet.paint(c,detailCut,6,6,18,21,2,p);c.drawLine(10,10,10,17,p);c.drawLine(14,10,14,17,p);break;
                    case "Back":c.drawLine(3,12,21,12,p);c.drawLine(3,12,10,5,p);c.drawLine(3,12,10,19,p);break;
                    case "Star":if(isSelected())p.setStyle(Paint.Style.FILL);Path star=shape;for(int j=0;j<10;j++){double angle=j*Math.PI/5-Math.PI/2;float rr=j%2==0?10:5;float sx=12+rr*(float)Math.cos(angle),sy=12+rr*(float)Math.sin(angle);if(j==0)star.moveTo(sx,sy);else star.lineTo(sx,sy);}star.close();c.drawPath(star,p);break;
                    case "Mute":float fraction=getTag() instanceof Float?(float)getTag():isSelected()?1:0;
                        if(fraction>0)c.drawLine(3,3,3+18*fraction,3+18*fraction,p);Facet.paint(c,detailCut,9,2,15,15,3,p);c.drawArc(5,5,19,19,0,180,false,p);c.drawLine(12,19,12,22,p);break;
                    case "Bluetooth":
                        shape.moveTo(5,6);shape.lineTo(18,17);shape.lineTo(12,22);shape.lineTo(12,2);
                        shape.lineTo(18,7);shape.lineTo(5,18);c.drawPath(shape,p);break;
                    case "Headset":
                        c.drawArc(3,3,21,21,180,180,false,p);
                        Facet.paint(c,detailCut,3,11,8,20,1.5f,p);
                        Facet.paint(c,detailCut,16,11,21,20,1.5f,p);break;
                    case "Speaker":Path sp=shape;sp.moveTo(3,9);sp.lineTo(7,9);sp.lineTo(12,4);sp.lineTo(12,20);sp.lineTo(7,15);sp.lineTo(3,15);sp.close();c.drawPath(sp,p);float wave=getTag() instanceof Float?(float)getTag():1;
                        c.drawArc(7,3,22,21,-46,92*wave,false,p);c.drawArc(9,7,18,17,-46,92*Math.min(1,1.6f*wave),false,p);break;
                    case "Voicemail":Facet.paint(c,detailCut,1,8,9,16,2,p);Facet.paint(c,detailCut,15,8,23,16,2,p);c.drawLine(5,16,19,16,p);break;
                    case "Status":Facet.paint(c,detailCut,2,2,22,22,4,p);c.drawLine(12,6,12,12,p);c.drawLine(12,12,16,14,p);break;
                    case "Cards":Facet.paint(c,detailCut,8,3,16,11,2,p);Facet.paint(c,detailCut,4,14,20,22,4,p);break;
                    case "Keypad":p.setStyle(Paint.Style.FILL);for(int i=0;i<9;i++)Facet.paint(c,detailCut,3+i%3*7,3+i/3*7,7+i%3*7,7+i/3*7,.7f,p);break;
                    case "Add":c.drawLine(3,12,21,12,p);c.drawLine(12,3,12,21,p);break;
                    case "Merge":c.drawLine(5,3,12,11,p);c.drawLine(19,3,12,11,p);c.drawLine(12,11,12,21,p);
                        c.drawLine(8,17,12,21,p);c.drawLine(16,17,12,21,p);break;
                    case "Swap":c.drawLine(8,3,8,20,p);c.drawLine(4,7,8,3,p);c.drawLine(12,7,8,3,p);
                        c.drawLine(16,4,16,21,p);c.drawLine(12,17,16,21,p);c.drawLine(20,17,16,21,p);break;
                    case "Pause":p.setStrokeWidth(4);c.drawLine(8,5,8,19,p);c.drawLine(16,5,16,19,p);break;
                    case "Play":Path a=shape;a.moveTo(6,3);a.lineTo(21,12);a.lineTo(6,21);a.close();p.setStyle(Paint.Style.FILL);c.drawPath(a,p);break;
                    case "More":p.setStrokeCap(Paint.Cap.SQUARE);p.setStrokeWidth(3.6f);for(int i=5;i<22;i+=7)c.drawPoint(i,12,p);break;
                    default:
                        if(type.equals("End"))c.rotate(135,12,12);
                        Path h=shape;h.moveTo(3,2);h.lineTo(8,2);h.lineTo(10,8);h.lineTo(7,10);h.quadTo(9,15,14,17);h.lineTo(16,14);h.lineTo(22,16);h.lineTo(22,21);h.quadTo(22,23,18,22);h.quadTo(4,19,2,6);h.quadTo(1,2,3,2);p.setStyle(Paint.Style.FILL);c.drawPath(h,p);
                }
            }
        };v.setContentDescription(type);return v;
    }
}

