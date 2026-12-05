package org.bujji.voice;
import android.graphics.*;import android.graphics.drawable.Drawable;
public final class MicIcon extends Drawable{
 private final Paint p=new Paint(3);
 @Override public void draw(Canvas c){c.save();Rect b=getBounds();float z=Math.min(b.width(),b.height())/48f;c.translate(b.centerX()-24*z,b.centerY()-24*z);c.scale(z,z);p.setColor(0xff4b816b);p.setStyle(Paint.Style.FILL);c.drawCircle(24,24,23,p);p.setColor(0xffffffff);c.drawRoundRect(19,8,29,28,5,5,p);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(2.5f);c.drawArc(14,13,34,34,0,180,false,p);c.drawLine(24,34,24,40,p);c.drawLine(19,40,29,40,p);c.restore();}
 @Override public void setAlpha(int a){p.setAlpha(a);}@Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}