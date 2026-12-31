// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import static org.love2d.android.Scene3dGizmoMath.*;

/** The visible handles and touch targets come from exactly the same projection. */
final class Scene3dGizmoView extends View {
    private static final int[] COLORS={0xffff626d,0xff64d97c,0xff6b9bff};
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow=new Path();
    private final float density;
    private Scene3dDocument.Item item;
    private float[] camera;
    private int mode,active=-1;
    private Geometry geometry;

    Scene3dGizmoView(Context context){super(context);density=getResources().getDisplayMetrics().density;}
    void update(Scene3dDocument.Item item,float[] camera,int mode){
        this.item=item;this.camera=camera;this.mode=mode;rebuild();
    }
    private void rebuild(){
        geometry=item!=null&&item.visible&&camera!=null&&getWidth()>0&&getHeight()>0
                &&mode>=MOVE&&mode<=SCALE?new Geometry(new Projection(camera,getWidth(),getHeight()),item,mode,density):null;
        invalidate();
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);rebuild();}
    Drag start(float x,float y){
        if(geometry==null)return null;
        Pt p=new Pt(x,y);int axis=geometry.hit(p);
        if(axis<0)return null;
        active=axis;invalidate();return geometry.start(axis,p,item);
    }
    void release(){active=-1;invalidate();}
    private float px(double n){return (float)n;}
    private void line(Canvas c,Pt a,Pt b){c.drawLine(px(a.x()),px(a.y()),px(b.x()),px(b.y()),paint);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(geometry==null||geometry.center==null)return;
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setTypeface(Typeface.DEFAULT_BOLD);
        for(int pass=0;pass<2;pass++)for(int a=0;a<3;a++){
            if((a==active)!=(pass==1))continue;
            Pt[] path=geometry.paths[a];if(path.length==0)continue;
            paint.setColor(COLORS[a]);paint.setAlpha(active>=0&&active!=a?145:255);
            paint.setStrokeWidth((a==active?3.5f:2.5f)*density);paint.setStyle(Paint.Style.STROKE);
            for(int k=1;k<path.length;k++)if(path[k-1]!=null&&path[k]!=null)line(c,path[k-1],path[k]);
            if(mode==ROTATE)continue;
            Pt tip=path[1],origin=path[0];
            float x=px(tip.x()),y=px(tip.y()),len=px(tip.distance(origin));
            float dx=(x-px(origin.x()))/len,dy=(y-px(origin.y()))/len;
            paint.setStyle(Paint.Style.FILL);
            if(mode==MOVE){
                float l=12*density,w=5*density;
                arrow.reset();arrow.moveTo(x,y);arrow.lineTo(x-l*dx-w*dy,y-l*dy+w*dx);
                arrow.lineTo(x-l*dx+w*dy,y-l*dy-w*dx);arrow.close();c.drawPath(arrow,paint);
            }else{
                float r=4.5f*density;c.drawRect(x-r,y-r,x+r,y+r,paint);
            }
            paint.setTextSize(11*density);c.drawText("XYZ".substring(a,a+1),x+dx*9*density-3*density,y+dy*9*density+4*density,paint);
        }
    }
}
