package com.kkai.mobile;

import android.graphics.*;
import android.view.*;
import java.util.function.Supplier;

/**
 * The rail has no fill. Only the curved rim bends the captured background.
 * Its moving selection is a second, frosted lens. Never sample the labels themselves.
 */
final class NavFrost extends View {
    private final MainActivity host;
    private final Supplier<View> preview;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final RectF outer=new RectF(),lens=new RectF(),inner=new RectF();
    private final Path edge=new Path(),clip=new Path();
    private final int[] rail=new int[2],pos=new int[2];
    private final ViewTreeObserver.OnScrollChangedListener scroll=this::refresh;
    private Bitmap clear,fog;
    private Canvas sample,reduce;
    private int[] pixels,scratch;
    private int cols,rows;
    private float[] mesh;
    private float center,stretch,press;
    private Shader rim,glow,coat;
    private boolean dirty=true;

    NavFrost(MainActivity a,Supplier<View> next){
        super(a);host=a;preview=next;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void refresh(){dirty=true;postInvalidateOnAnimation();}
    void move(float position,float lift){
        center=position;stretch=lift;invalidate();
    }
    void pressure(float value){press=value;invalidate();}
    protected void onAttachedToWindow(){
        super.onAttachedToWindow();getViewTreeObserver().addOnScrollChangedListener(scroll);refresh();
    }
    protected void onDetachedFromWindow(){
        if(getViewTreeObserver().isAlive())getViewTreeObserver().removeOnScrollChangedListener(scroll);
        super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        if(w<4||h<4)return;
        GlassUi u=host.u;
        int step=Math.max(1,u.dp(1)),grid=Math.max(2,u.dp(3));
        clear=Bitmap.createBitmap(Math.max(1,w/step),Math.max(1,h/step),Bitmap.Config.ARGB_8888);
        fog=Bitmap.createBitmap(Math.max(1,w/grid),Math.max(1,h/grid),Bitmap.Config.ARGB_8888);
        pixels=new int[fog.getWidth()*fog.getHeight()];scratch=new int[pixels.length];
        sample=new Canvas(clear);reduce=new Canvas(fog);
        outer.set(0,0,w,h);outer.inset(u.dp(2),u.dp(2));
        float r=outer.height()/2f,band=u.dp(8);
        inner.set(outer);inner.inset(band,band);
        edge.reset();edge.setFillType(Path.FillType.EVEN_ODD);
        edge.addRoundRect(outer,r,r,Path.Direction.CW);
        edge.addRoundRect(inner,r-band,r-band,Path.Direction.CW);
        // Move sample vertices along the normal of a capsule near its boundary.
        cols=Math.max(4,w/Math.max(1,u.dp(2)));rows=Math.max(4,h/Math.max(1,u.dp(2)));
        mesh=new float[(cols+1)*(rows+1)*2];
        int k=0;
        for(int j=0;j<=rows;j++)for(int i=0;i<=cols;i++){
            float x=w*i/(float)cols,y=h*j/(float)rows;
            float dx=x-Math.max(h*.5f,Math.min(w-h*.5f,x)),dy=y-h*.5f;
            float length=(float)Math.hypot(dx,dy),depth=r-length;
            float f=Math.max(0,Math.min(1,depth/band));
            float offset=band*.42f*(1-f)*(1-f)/Math.max(1,length);
            mesh[k++]=x+dx*offset;mesh[k++]=y+dy*offset;
        }
        rim=new LinearGradient(0,0,w,h,new int[]{0xf7ffffff,0x49ffffff,0xb2ffffff,0x338ba1bb,0xfaffffff},
            new float[]{0,.22f,.47f,.79f,1},Shader.TileMode.CLAMP);
        glow=new LinearGradient(0,0,0,h,new int[]{0x91ffffff,0x00ffffff,0x00215168,0x45385d78},
            new float[]{0,.13f,.86f,1},Shader.TileMode.CLAMP);
        coat=new LinearGradient(0,0,0,h,u.dark?new int[]{0xc73e665f,0xc02c494c}:new int[]{0xe4ffffff,0x9ce7fff9},null,Shader.TileMode.CLAMP);
        dirty=true;
    }
    private void capture(View v){
        if(v==null||v.getVisibility()!=VISIBLE||v.getWidth()==0||v.getAlpha()==0)return;
        v.getLocationInWindow(pos);
        int saved=sample.save();sample.translate(pos[0]-rail[0],pos[1]-rail[1]);
        if(sample.clipRect(0,0,v.getWidth(),v.getHeight()))v.draw(sample);
        sample.restoreToCount(saved);
    }
    static void soften(int[] in,int[] scratch,int w,int h){
        for(int pass=0;pass<2;pass++){
            int[] src=pass==0?in:scratch,dst=pass==0?scratch:in;
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                int i=y*w+x,l=src[pass==0?(x==0?i:i-1):(y==0?i:i-w)];
                int m=src[i],r=src[pass==0?(x==w-1?i:i+1):(y==h-1?i:i+w)];
                dst[i]=Color.rgb((Color.red(l)+2*Color.red(m)+Color.red(r))/4,
                    (Color.green(l)+2*Color.green(m)+Color.green(r))/4,
                    (Color.blue(l)+2*Color.blue(m)+Color.blue(r))/4);
            }
        }
    }
    private void sampleStrip(){
        dirty=false;
        getLocationInWindow(rail);host.stage.getLocationInWindow(pos);
        int saved=sample.save();sample.scale(clear.getWidth()/(float)getWidth(),clear.getHeight()/(float)getHeight());
        int base=sample.save();sample.translate(pos[0]-rail[0],pos[1]-rail[1]);
        host.stage.getBackground().draw(sample);sample.restoreToCount(base);
        capture(host.wallpaperView);capture(host.wallpaperWash);capture(host.page);
        View other=preview.get();if(other!=host.page)capture(other);
        sample.restoreToCount(saved);
        int w=fog.getWidth(),h=fog.getHeight();
        p.setShader(null);p.setColor(Color.WHITE);
        inner.set(0,0,w,h);reduce.drawBitmap(clear,null,inner,p);
        fog.getPixels(pixels,0,w,0,0,w,h);
        for(int i=0;i<4;i++)soften(pixels,scratch,w,h);
        fog.setPixels(pixels,0,w,0,0,w,h);
    }
    @Override protected void onDraw(Canvas c){
        if(clear==null||getVisibility()!=VISIBLE)return;
        if(dirty)sampleStrip();
        int w=getWidth(),h=getHeight();GlassUi u=host.u;
        float radius=outer.height()/2f;
        int save=c.save();c.clipPath(edge);
        p.setStyle(Paint.Style.FILL);p.setShader(null);p.setColor(0xbaffffff);
        c.drawBitmapMesh(clear,cols,rows,mesh,0,null,0,p);
        p.setAlpha(255);p.setShader(glow);c.drawRect(outer,p);
        c.restoreToCount(save);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(u.dp(1));p.setShader(rim);
        c.drawRoundRect(outer,radius,radius,p);
        float padding=u.dp(7),step=(w-2*padding)/3f,mid=padding+step*(.5f+center);
        float half=(step/2-u.dp(1))*(1+.18f*stretch+.028f*press);
        float y=padding+u.dp(2)*stretch-u.dp(1)*press;
        lens.set(Math.max(u.dp(4),mid-half),y,Math.min(w-u.dp(4),mid+half),h-y);
        float r=lens.height()/2;
        clip.reset();clip.addRoundRect(lens,r,r,Path.Direction.CW);
        save=c.save();c.clipPath(clip);
        p.setStyle(Paint.Style.FILL);p.setShader(null);p.setColor(Color.WHITE);
        inner.set(0,0,w,h);c.drawBitmap(fog,null,inner,p);
        p.setShader(coat);c.drawRect(lens,p);p.setShader(null);
        if(press>0){p.setColor(Color.argb((int)(35*press),65,220,179));c.drawRect(lens,p);}
        c.restoreToCount(save);
        p.setStyle(Paint.Style.STROKE);p.setColor(u.dark?0x76c3ffef:0xf8ffffff);
        p.setStrokeWidth(u.dp(1));c.drawRoundRect(lens,r,r,p);
    }
}
