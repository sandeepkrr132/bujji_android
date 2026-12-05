package org.bujji.voice;
import android.graphics.*;
import android.graphics.drawable.Drawable;
public final class BujjiMascot extends Drawable {
 private final Paint p=new Paint(3);private String state="idle";private float phase;
 public void state(String s){state=s;invalidateSelf();}
 public void phase(float v){phase=v;invalidateSelf();}
 private void color(int c){p.setShader(null);p.setColor(c);p.setStyle(Paint.Style.FILL);}
 private void oval(Canvas c,float a,float b,float d,float e,int k){color(k);c.drawOval(a,b,d,e,p);}
 private void stroke(Canvas c,int k,float w){color(k);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);p.setStrokeCap(Paint.Cap.ROUND);}
 @Override public void draw(Canvas c){c.save();Rect r=getBounds();float z=Math.min(r.width(),r.height())/240f;c.translate(r.centerX()-120*z,r.centerY()-120*z);c.scale(z,z);
 boolean listen=state.equals("listening"),speak=state.equals("speaking");
 oval(c,8,8,232,232,0xffe0eddd);oval(c,54,209,186,222,0xffc9ddcd);
 int green=0xff8ebca5,deep=0xff578e77,peach=0xffffcabb;
 oval(c,70,141,170,210,green);oval(c,89,155,151,201,0xffb9d6bf);
 oval(c,61,186,112,216,deep);oval(c,128,186,179,216,deep);
 oval(c,68,190,109,210,green);oval(c,131,190,172,210,green);
 c.save();c.rotate(listen?-9*phase:0,81,96);oval(c,15,49,103,150,deep);oval(c,20,52,98,145,green);oval(c,32,65,89,132,peach);c.restore();
 c.save();c.rotate(listen?9*phase:0,159,96);oval(c,137,49,225,150,deep);oval(c,142,52,220,145,green);oval(c,151,65,208,132,peach);c.restore();
 color(green);p.setShader(new LinearGradient(70,38,170,165,0xffb5d6be,0xff82b49b,Shader.TileMode.CLAMP));c.drawOval(54,31,186,163,p);p.setShader(null);
 stroke(c,0xff567d69,3);c.drawArc(76,66,104,82,195,150,false,p);c.drawArc(136,66,164,82,195,150,false,p);
 oval(c,74,83,105,119,0xfffffff7);oval(c,135,83,166,119,0xfffffff7);
 oval(c,81,89,103,118,0xff243f36);oval(c,137,89,159,118,0xff243f36);
 oval(c,84,91,92,100,0xffffffff);oval(c,140,91,148,100,0xffffffff);
 oval(c,65,119,89,132,0xffefa99c);oval(c,151,119,175,132,0xffefa99c);
 if(speak){oval(c,108,139,132,149+7*phase,0xff4c695b);}else{stroke(c,0xff4c695b,3);c.drawArc(106,129,134,152,15,150,false,p);}
 c.save();c.rotate(speak?8*phase:0,120,119);Path trunk=new Path();trunk.moveTo(107,113);trunk.cubicTo(95,143,104,174,130,177);trunk.cubicTo(155,177,166,151,154,144);trunk.cubicTo(146,139,140,146,143,152);trunk.cubicTo(141,165,125,161,126,146);trunk.lineTo(133,113);trunk.close();color(deep);c.drawPath(trunk,p);stroke(c,0xffa4c9af,2);c.drawArc(107,126,130,137,35,110,false,p);c.restore();
 if(listen){stroke(c,0xff287450,3+phase*2);c.drawArc(5,62,38,133,115,100,false,p);c.drawArc(202,62,235,133,-35,100,false,p);}
 if(speak){for(int i=0;i<3;i++){float ht=6+((i==1)?18:10)*phase;stroke(c,0xff287450,4);c.drawLine(111+9*i,23-ht/2,111+9*i,23+ht/2,p);}}
 if(state.equals("preparing")){for(int i=0;i<3;i++)oval(c,104+i*13,13,110+i*13,19,(i==(int)(phase*2.99))?deep:0xffc3d9c7);}
 c.restore();}
 @Override public void setAlpha(int a){p.setAlpha(a);}@Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 @Override public int getIntrinsicWidth(){return 240;}@Override public int getIntrinsicHeight(){return 240;}
}