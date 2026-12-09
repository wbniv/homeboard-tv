package com.gathin.tvhome;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Vector transport marks drawn at button size; descriptions belong to buttons. */
final class PodcastIcon extends Drawable {
    enum Kind { PLAY, PAUSE, BACK, FORWARD }
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final Kind kind;private final int size;
    PodcastIcon(Kind kind,int color,int size){this.kind=kind;this.size=size;p.setColor(color);}
    @Override public void draw(Canvas canvas){
        Rect b=getBounds();canvas.save();canvas.translate(b.left,b.top);canvas.scale(b.width()/48f,b.height()/48f);
        p.setStyle(Paint.Style.FILL);Path path=new Path();
        if(kind==Kind.PLAY){path.moveTo(16,9);path.lineTo(38,24);path.lineTo(16,39);path.close();canvas.drawPath(path,p);}
        else if(kind==Kind.PAUSE){canvas.drawRoundRect(13,9,20,39,2,2,p);canvas.drawRoundRect(28,9,35,39,2,2,p);}
        else {boolean back=kind==Kind.BACK;canvas.save();if(!back){canvas.translate(48,0);canvas.scale(-1,1);}p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);p.setStrokeCap(Paint.Cap.ROUND);canvas.drawArc(6,6,42,42,-100,285,false,p);p.setStyle(Paint.Style.FILL);path.moveTo(7,6);path.lineTo(7,18);path.lineTo(19,13);path.close();canvas.drawPath(path,p);canvas.restore();p.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));p.setTextAlign(Paint.Align.CENTER);p.setTextSize(14);canvas.drawText(back?"15":"30",24,29,p);}
        canvas.restore();
    }
    @Override public void setAlpha(int alpha){p.setAlpha(alpha);invalidateSelf();}
    @Override public void setColorFilter(android.graphics.ColorFilter filter){p.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
    @Override public int getIntrinsicWidth(){return size;}
    @Override public int getIntrinsicHeight(){return size;}
}
