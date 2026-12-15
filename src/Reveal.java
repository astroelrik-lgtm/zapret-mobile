package local.zapret.mobile;

import android.animation.*;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import java.util.Random;

/** The same vector path as res/drawable/logo.xml. All motion is drawn locally. */
final class Reveal extends View {
    private static Path mark() {
        Path p=new Path();
        p.moveTo(27,25);p.lineTo(72,25);p.lineTo(45,60);p.lineTo(70,60);
        p.lineTo(65,71);p.lineTo(22,71);p.lineTo(49,36);p.lineTo(22,36);p.close();
        return p;
    }
    static class Badge extends View {
        private final Path logo=mark();
        private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        Badge(Context c){super(c);ink.setColor(Main.MINT);}
        protected void onDraw(Canvas c) {
            float s=getWidth()/60f;
            c.translate(getWidth()*.5f,getHeight()*.5f);
            c.scale(s,s);c.translate(-47,-48);c.drawPath(logo,ink);
        }
    }

    private final Path logo=mark();
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint type=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] cells=new float[26*26][6];
    private final Shader tint=new LinearGradient(27,25,61,72,
        new int[]{0xff64b4ff,0xff51e4e6,Main.MINT},null,Shader.TileMode.CLAMP);
    private final Shader halo=new RadialGradient(47,48,53,
        new int[]{0x4848edce,0x162286ae,0x002286ae},null,Shader.TileMode.CLAMP);
    private final ValueAnimator clock=ValueAnimator.ofFloat(0,1);
    private final View anchor;
    private float progress;
    private int count;
    private final int[] point=new int[2];
    private float endX,endY;
    Reveal(Context context,View target) {
        super(context);
        anchor=target;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setOnClickListener(v->clock.end());
        type.setTextAlign(Paint.Align.CENTER);
        type.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        type.setLetterSpacing(.19f);
        type.setTextSize(5.2f);
        Random random=new Random(551);
        Region stencil=new Region();
        stencil.setPath(logo,new Region(0,0,96,96));
        for(int y=25;y<=71;y+=2)for(int x=22;x<=72;x+=2){
            if(!stencil.contains(x,y)) continue;
            float[] tile=cells[count++];
            tile[0]=x+.5f;tile[1]=y+.5f;
            tile[2]=.04f+.23f*((x-22)+(y-25)*.46f)/71f+.12f*random.nextFloat();
            tile[3]=(random.nextFloat()-.72f)*66;
            tile[4]=(random.nextFloat()-.45f)*48;
            tile[5]=random.nextFloat();
        }
        clock.setDuration(1600);
        clock.setInterpolator(new LinearInterpolator());
        clock.addUpdateListener(a->{progress=(float)a.getAnimatedValue();invalidate();});
        clock.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator a) {
                anchor.setAlpha(1);
                if(getParent() instanceof ViewGroup)((ViewGroup)getParent()).removeView(Reveal.this);
            }
        });
    }
    static void play(FrameLayout root,View target){
        if(!ValueAnimator.areAnimatorsEnabled() || root.getChildCount()>1)return;
        Reveal view=new Reveal(root.getContext(),target);
        target.setAlpha(0);
        root.addView(view,new FrameLayout.LayoutParams(-1,-1));
        view.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            public void onLayoutChange(View v,int l,int t,int r,int b,int oldL,int oldT,int oldR,int oldB){
                view.removeOnLayoutChangeListener(this);
                target.getLocationInWindow(view.point);
                view.endX=view.point[0]+target.getWidth()*.5f;
                view.endY=view.point[1]+target.getHeight()*.5f;
                view.getLocationInWindow(view.point);
                view.endX-=view.point[0];view.endY-=view.point[1];
                view.clock.start();
            }
        });
    }
    static void finish(FrameLayout root){
        View overlay=root.getChildAt(1);
        if(overlay instanceof Reveal)((Reveal)overlay).clock.end();
    }
    protected void onDetachedFromWindow(){
        if(clock.isRunning())clock.cancel();
        super.onDetachedFromWindow();
    }
    private static float unit(float x){return Math.max(0,Math.min(1,x));}
    private static float smooth(float x){x=unit(x);return x*x*(3-2*x);}
    private static float mix(float a,float b,float x){return a+(b-a)*x;}
    protected void onDraw(Canvas canvas){
        float t=progress;
        float fly=smooth((t-.75f)/.25f);
        float fade=1-smooth((t-.76f)/.22f);
        canvas.drawColor((Main.BG&0xffffff)|((int)(255*fade)<<24));
        float w=getWidth(),h=getHeight();
        float s=Math.min(w,h)*.0063f;
        s*=.92f+.08f*smooth(t/.5f)+.03f*(float)Math.sin(Math.PI*unit((t-.44f)/.22f));
        float scale=mix(s,anchor.getWidth()/60f,fly);
        canvas.save();
        canvas.translate(mix(w*.5f,endX,fly),mix(h*.465f,endY,fly));
        canvas.scale(scale,scale);
        canvas.translate(-47,-48);
        ink.setShader(halo);ink.setAlpha((int)(255*smooth(t/.2f)*(1-fly)));
        canvas.drawCircle(47,48,53,ink);
        ink.setShader(null);
        float fused=smooth((t-.49f)/.12f);
        if(fused<1){
            for(int i=0;i<count;i++){
                float[] a=cells[i];
                float f=unit((t-a[2])/.22f);
                if(f==0)continue;
                float rem=(1-f)*(1-f)*(1-f);
                float x=a[0]+a[3]*rem,y=a[1]+a[4]*rem;
                float r=(.35f+.66f*smooth(f))*(.8f+.2f*a[5]);
                ink.setColor(a[5]<.25f?0xff73aaff:(a[5]<.55f?0xff41dfdf:Main.MINT));
                ink.setAlpha((int)(255*unit(f*4)*(1-fused)));
                canvas.drawRect(x-r,y-r,x+r,y+r,ink);
                if(f>.18f && f<.9f){
                    ink.setColor(0x5bddfffe);
                    canvas.drawRect(x-r*2,y-r*.25f,x+r*2,y+r*.25f,ink);
                }
            }
        }
        if(fused>0){
            ink.setShader(tint);ink.setAlpha((int)(255*fused));canvas.drawPath(logo,ink);
            ink.setShader(null);ink.setColor(Main.MINT);
            ink.setAlpha((int)(255*smooth((t-.59f)/.15f)));canvas.drawPath(logo,ink);
            if(t<.75f){
                canvas.save();canvas.clipPath(logo);
                float x=5+100*unit((t-.49f)/.24f);
                canvas.rotate(18,47,48);
                ink.setColor(0x70ffffff);
                canvas.drawRect(x,8,x+6,87,ink);
                canvas.restore();
            }
        }
        float title=smooth((t-.38f)/.19f)*(1-smooth((t-.70f)/.1f));
        type.setColor(Color.WHITE);
        type.setAlpha((int)(255*title));
        canvas.drawText("ZAPRET",47,83+(1-title)*4,type);
        canvas.restore();
    }
}
