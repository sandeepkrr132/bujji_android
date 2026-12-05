package org.bujji.voice;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
public final class BujjiMascot extends Drawable {
 private final Paint p=new Paint(3);private String state="idle";
 public void state(String s){state=s;invalidateSelf();}
 private void color(int c){p.setColor(c);p.setStyle(Paint.Style.FILL);}
 private void oval(Canvas c,float a,float b,float d,float e,int k){color(k);c.drawOval(a,b,d,e,p);}
 private void path(Canvas c,Path x,int k){color(k);c.drawPath(x,p);}
 @Override public void draw(Canvas c){c.save();Rect r=getBounds();float scale=Math.min(r.width(),r.height())/240f;c.translate(r.centerX()-120*scale,r.centerY()-120*scale);c.scale(scale,scale);
 int green=0xff8ebca5,deep=0xff568c75,ear=0xfff4c9b5;
 oval(c,12,12,228,228,0xffe4efe0);oval(c,65,202,175,218,0xffccdccc);
 oval(c,76,145,164,207,green);oval(c,69,187,112,213,deep);oval(c,128,187,171,213,deep);
 oval(c,24,57,100,145,green);oval(c,140,57,216,145,green);oval(c,35,69,90,131,ear);oval(c,150,69,205,131,ear);
 oval(c,62,40,178,157,green);
 oval(c,82,91,102,113,0xfffffff7);oval(c,138,91,158,113,0xfffffff7);
 oval(c,89,97,99,110,0xff253e35);oval(c,141,97,151,110,0xff253e35);
 oval(c,77,116,96,127,0xffedb4a6);oval(c,144,116,163,127,0xffedb4a6);
 Path trunk=new Path();trunk.moveTo(107,112);trunk.cubicTo(98,145,105,174,130,174);trunk.cubicTo(151,174,158,154,148,145);trunk.cubicTo(142,140,137,145,139,151);trunk.cubicTo(139,160,125,159,126,145);trunk.lineTo(133,112);trunk.close();path(c,trunk,deep);
 if(!state.equals("idle")){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xff568c75);c.drawArc(7,72,33,133,110,100,false,p);c.drawArc(207,72,233,133,-50,100,false,p);p.setStyle(Paint.Style.FILL);}
 c.restore();}
 @Override public void setAlpha(int a){p.setAlpha(a);}
 @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
 @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 @Override public int getIntrinsicWidth(){return 240;}@Override public int getIntrinsicHeight(){return 240;}
}