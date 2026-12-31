// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.content.Context;
import android.view.View;
import static org.love2d.android.Scene3dGizmoMath.*;

/** The visible handles and touch targets come from exactly the same projection. */
final class Scene3dGizmoView extends View {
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
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);rebuild();}
    Drag start(float x,float y){
        if(geometry==null)return null;
        Pt p=new Pt(x,y);int axis=geometry.hit(p);
        if(axis<0)return null;
        active=axis;return geometry.start(axis,p,item);
    }
    void release(){active=-1;}
    // Publish the exact hit paths with the model. Menori draws both in one frame.
    String snapshot(){
        return geometry==null?"false":geometry.snapshot(active);
    }
}
