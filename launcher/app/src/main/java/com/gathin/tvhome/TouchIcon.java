package com.gathin.tvhome;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Small local vector set for touch utility actions. */
final class TouchIcon extends Drawable {
    private final String name;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    TouchIcon(String name,int color){this.name=name;paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.8f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);}
    public void draw(Canvas c){c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/24f,getBounds().height()/24f);Path p=new Path();
        switch(name){case "home":p.moveTo(3,11);p.lineTo(12,3);p.lineTo(21,11);p.moveTo(5,10);p.lineTo(5,21);p.lineTo(10,21);p.lineTo(10,14);p.lineTo(14,14);p.lineTo(14,21);p.lineTo(19,21);p.lineTo(19,10);c.drawPath(p,paint);break;
            case "pin":p.moveTo(8,3);p.lineTo(16,3);p.lineTo(15,10);p.lineTo(19,14);p.lineTo(5,14);p.lineTo(9,10);p.close();p.moveTo(12,14);p.lineTo(12,22);c.drawPath(p,paint);break;
            case "cup":c.drawRect(4,5,16,18,paint);c.drawArc(12,7,21,15,-90,180,false,paint);c.drawLine(3,21,19,21,paint);break;
            case "star":for(int i=0;i<10;i++){double a=-Math.PI/2+i*Math.PI/5;float r=i%2==0?10:4,x=12+(float)Math.cos(a)*r,y=12+(float)Math.sin(a)*r;if(i==0)p.moveTo(x,y);else p.lineTo(x,y);}p.close();c.drawPath(p,paint);break;
            case "list":for(int y=6;y<=18;y+=6){c.drawCircle(4,y,1,paint);c.drawLine(9,y,21,y,paint);}break;
            case "apps":for(int x=4;x<=14;x+=10)for(int y=4;y<=14;y+=10)c.drawRect(x,y,x+6,y+6,paint);break;
            case "add":c.drawLine(12,5,12,19,paint);c.drawLine(5,12,19,12,paint);break;
            case "close":c.drawLine(6,6,18,18,paint);c.drawLine(6,18,18,6,paint);break;
            case "back":p.moveTo(15,5);p.lineTo(8,12);p.lineTo(15,19);c.drawPath(p,paint);break;
            case "settings":c.drawCircle(12,12,8,paint);c.drawCircle(12,12,3,paint);for(int i=0;i<8;i++){double a=i*Math.PI/4;c.drawLine(12+(float)Math.cos(a)*8,12+(float)Math.sin(a)*8,12+(float)Math.cos(a)*10,12+(float)Math.sin(a)*10,paint);}break;
            default:for(int y=5;y<=19;y+=7)c.drawCircle(12,y,1,paint);
        }c.restore();}
    public void setAlpha(int a){paint.setAlpha(a);invalidateSelf();}public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
