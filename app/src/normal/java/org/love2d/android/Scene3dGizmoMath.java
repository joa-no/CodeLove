// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

/** Shared screen geometry, hit testing and axis-constrained transforms; no Android dependencies. */
final class Scene3dGizmoMath {
    static final int MOVE=1, ROTATE=2, SCALE=3;
    private static final double FAR=1000,MAX_DISTANCE=800;
    static final int RING_STEPS=64;
    record Vec(double x,double y,double z) {
        Vec add(Vec v){return new Vec(x+v.x,y+v.y,z+v.z);}
        Vec sub(Vec v){return new Vec(x-v.x,y-v.y,z-v.z);}
        Vec mul(double s){return new Vec(x*s,y*s,z*s);}
        double dot(Vec v){return x*v.x+y*v.y+z*v.z;}
        Vec cross(Vec v){return new Vec(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        Vec unit(){return mul(1/Math.sqrt(dot(this)));}
    }
    record Pt(double x,double y) {
        double distance(Pt p){return Math.hypot(x-p.x,y-p.y);}
    }
    private static final Vec[] AXES={new Vec(1,0,0),new Vec(0,1,0),new Vec(0,0,1)};
    private static Vec vec(float[] a){return new Vec(a[0],a[1],a[2]);}
    private static double clamp(double v,double min,double max){return Math.max(min,Math.min(max,v));}

    /** Matches the Menori perspective camera (48-degree vertical FOV, Y up). */
    static final class Projection {
        final Vec eye,forward,right,up;
        final double width,height,focal;
        Projection(float[] camera,double w,double h){
            width=w;height=h;
            Vec center=new Vec(camera[3],camera[4],camera[5]);
            double yaw=camera[0],pitch=camera[1],d=camera[2];
            eye=center.add(new Vec(Math.cos(pitch)*Math.sin(yaw),Math.sin(pitch),Math.cos(pitch)*Math.cos(yaw)).mul(d));
            forward=center.sub(eye).unit();right=forward.cross(AXES[1]).unit();up=right.cross(forward);
            focal=h*.5/Math.tan(Math.toRadians(24));
        }
        double depth(Vec p){return p.sub(eye).dot(forward);}
        Pt project(Vec p){
            Vec v=p.sub(eye);double z=v.dot(forward);
            if(z<=.1||z>=FAR)return null;
            return new Pt(width*.5+focal*v.dot(right)/z,height*.5-focal*v.dot(up)/z);
        }
        Vec ray(Pt p){return forward.add(right.mul((p.x-width*.5)/focal)).add(up.mul((height*.5-p.y)/focal)).unit();}
    }
    /** Keep the target-plane point at the previous gesture center under the new center. */
    static void navigate(float[] camera,int width,int height,double x0,double y0,double x1,double y1,double zoom){
        if(width<=0||height<=0||!Double.isFinite(zoom)||zoom<=0)return;
        Projection p=new Projection(camera,width,height);
        double old=camera[2],next=clamp(old/zoom,.6,MAX_DISTANCE);
        double horizontal=((x0-width*.5)*old-(x1-width*.5)*next)/p.focal;
        double vertical=((y1-height*.5)*next-(y0-height*.5)*old)/p.focal;
        Vec shift=p.right.mul(horizontal).add(p.up.mul(vertical));
        camera[2]=(float)next;
        camera[3]=(float)clamp(camera[3]+shift.x,-1000,1000);
        camera[4]=(float)clamp(camera[4]+shift.y,-1000,1000);
        camera[5]=(float)clamp(camera[5]+shift.z,-1000,1000);
    }

    private static Vec rotate(Vec axis,float[] q){
        Vec v=new Vec(q[0],q[1],q[2]),t=v.cross(axis).mul(2);
        return axis.add(t.mul(q[3])).add(v.cross(t));
    }

    /** Ignore small spacing changes during a pan. Accumulate slow pinches until intentional. */
    static final class Pinch {
        private double reference;
        private boolean zooming;
        void reset(double distance){reference=distance;zooming=false;}
        double factor(double distance,double density){
            if(reference<=12*density||distance<=12*density){reset(distance);return 1;}
            if(!zooming){
                double threshold=Math.max(5*density,.025*reference);
                if(Math.abs(distance-reference)<=threshold)return 1;
                reference+=Math.copySign(threshold,distance-reference);
                zooming=true;
            }
            double ratio=distance/reference;
            reference=distance;
            return ratio;
        }
    }

    /** Reuse the primitive triangles used for both the viewport and GLB export. */
    private static final class Primitive {
        final Vec[] vertices;
        final int[] indices;
        Primitive(Scene3dDocument.Shape shape){
            Scene3dGltf.Mesh mesh=Scene3dGltf.mesh(shape);
            vertices=new Vec[mesh.vertices.size()];
            for(int i=0;i<vertices.length;i++)vertices[i]=vec(mesh.vertices.get(i));
            indices=new int[mesh.indices.size()];
            for(int i=0;i<indices.length;i++)indices[i]=mesh.indices.get(i);
        }
    }
    private static final java.util.EnumMap<Scene3dDocument.Shape,Primitive> primitives=
            new java.util.EnumMap<>(Scene3dDocument.Shape.class);
    private static Primitive mesh(Scene3dDocument.Item i){
        return primitives.computeIfAbsent(i.shape,Primitive::new);
    }
    private static Vec local(Vec v,float[] inverse,float[] scale){
        Vec r=rotate(v,inverse);
        return new Vec(r.x/scale[0],r.y/scale[1],r.z/scale[2]);
    }
    static String pick(Scene3dDocument doc,Projection p,Pt touch){
        Vec ray=p.ray(touch);
        double forward=ray.dot(p.forward),best=FAR/forward;
        String selected=null;
        for(Scene3dDocument.Item item:doc.items){
            if(!item.visible)continue;
            float[] inverse=Scene3dGltf.quaternion(item.rotation);
            inverse[3]=-inverse[3];
            Vec origin=local(p.eye.sub(vec(item.position)),inverse,item.scale);
            // Keep the direction unnormalized so distances remain comparable across scales.
            Vec dir=local(ray,inverse,item.scale);
            // The unit primitives fit inside a local sphere of squared radius 3/4.
            double closest=Math.max(0,-origin.dot(dir)/dir.dot(dir));
            Vec separation=origin.add(dir.mul(closest));
            if(separation.dot(separation)>.750001)continue;
            Primitive m=mesh(item);
            for(int k=0;k<m.indices.length;k+=3){
                Vec a=m.vertices[m.indices[k]],u=m.vertices[m.indices[k+1]].sub(a),v=m.vertices[m.indices[k+2]].sub(a);
                Vec h=dir.cross(v);
                double det=u.dot(h);
                if(Math.abs(det)<1e-12)continue;
                Vec s=origin.sub(a);
                double x=s.dot(h)/det;
                if(x< -1e-7||x>1.0000001)continue;
                Vec q=s.cross(u);
                double y=dir.dot(q)/det;
                if(y< -1e-7||x+y>1.0000001)continue;
                double distance=v.dot(q)/det;
                if(distance*forward>.1&&distance<best){best=distance;selected=item.id;}
            }
        }
        return selected;
    }

    private static Vec offset(Vec vertex,Scene3dDocument.Item i,float[] rotation){
        return rotate(new Vec(vertex.x*i.scale[0],vertex.y*i.scale[1],vertex.z*i.scale[2]),rotation);
    }
    /** Solve for the distance required by each projected vertex, with a margin for handles. */
    static void frame(float[] camera,int width,int height,Scene3dDocument.Item item){
        System.arraycopy(item.position,0,camera,3,3);
        Projection p=new Projection(camera,Math.max(1,width),Math.max(1,height));
        double distance=.6;
        float[] rotation=Scene3dGltf.quaternion(item.rotation);
        for(Vec vertex:mesh(item).vertices){
            Vec v=offset(vertex,item,rotation);
            double fit=Math.max(Math.abs(v.dot(p.right))/p.width,Math.abs(v.dot(p.up))/p.height);
            distance=Math.max(distance,Math.max(.2,fit*p.focal/.32)-v.dot(p.forward));
        }
        camera[2]=(float)Math.min(MAX_DISTANCE,distance);
    }

    private static double[] extents(Scene3dDocument.Item item){
        float[] rotation=Scene3dGltf.quaternion(item.rotation);
        double[] radius=new double[3];
        for(Vec vertex:mesh(item).vertices){
            Vec v=offset(vertex,item,rotation);
            radius[0]=Math.max(radius[0],Math.abs(v.x));
            radius[1]=Math.max(radius[1],Math.abs(v.y));
            radius[2]=Math.max(radius[2],Math.abs(v.z));
        }
        return radius;
    }
    /** Search outward from the camera target or source, trying both sides of every object. */
    static void place(Scene3dDocument doc,Scene3dDocument.Item item,Scene3dDocument.Item source,
                      float[] camera,int width,int height){
        float[] start=source==null?new float[]{camera[3],camera[4],camera[5]}:source.position;
        int count=doc.items.size();
        double[][] bounds=new double[count][];
        for(int j=0;j<count;j++)bounds[j]=extents(doc.items.get(j));
        double[] radius=extents(item);
        Projection p=new Projection(camera,Math.max(width,1),Math.max(height,1));
        double best=Double.POSITIVE_INFINITY;
        float[] candidate=start.clone();
        for(int step=-1;step<6*count;step++){
            System.arraycopy(start,0,candidate,0,3);
            if(step>=0){
                int j=step/6,a=(step%6)/2;
                candidate[a]=(float)(doc.items.get(j).position[a]+(step%2==0?1:-1)*(bounds[j][a]+radius[a]+.15));
                if(!Scene3dDocument.validValue(0,candidate[a]))continue;
            }
            boolean free=true;
            for(int j=0;j<count&&free;j++){
                float[] center=doc.items.get(j).position;
                free=false;
                for(int a=0;a<3;a++)if(Math.abs(center[a]-candidate[a])>=bounds[j][a]+radius[a]+.01){
                    free=true;break;
                }
            }
            if(!free)continue;
            Vec delta=vec(candidate).sub(vec(start));
            double depth=delta.dot(p.forward);
            double cost=delta.dot(delta)+4*depth*depth;
            if(cost<best){
                best=cost;System.arraycopy(candidate,0,item.position,0,3);
                if(cost==0)break;
            }
        }
        if(!Double.isFinite(best))System.arraycopy(start,0,item.position,0,3);
        float[] rotation=Scene3dGltf.quaternion(item.rotation);
        for(Vec v:mesh(item).vertices){
            Pt point=p.project(vec(item.position).add(offset(v,item,rotation)));
            if(point==null||point.x<p.width*.08||point.x>p.width*.92||point.y<p.height*.08||point.y>p.height*.92){
                frame(camera,width,height,item);break;
            }
        }
    }

    static final class Geometry {
        final Projection projection;
        final int mode;
        final Vec pivot;
        final Pt center;
        final double length,density;
        final Vec[] axes=new Vec[3];
        final Pt[][] paths=new Pt[3][];
        Geometry(Projection p,Scene3dDocument.Item item,int mode,double density){
            this.projection=p;this.mode=mode;this.density=density;pivot=vec(item.position);
            center=p.project(pivot);
            length=Math.max(.001,72*density*p.depth(pivot)/p.focal);
            float[] q=Scene3dGltf.quaternion(item.rotation);
            for(int a=0;a<3;a++){
                axes[a]=mode==SCALE?rotate(AXES[a],q):AXES[a];
                if(center==null){paths[a]=new Pt[0];continue;}
                if(mode==ROTATE){
                    paths[a]=new Pt[RING_STEPS+1];
                    for(int k=0;k<=RING_STEPS;k++){
                        double angle=k*Math.PI*2/RING_STEPS;
                        paths[a][k]=p.project(pivot.add(AXES[(a+1)%3].mul(length*Math.cos(angle))).add(AXES[(a+2)%3].mul(length*Math.sin(angle))));
                    }
                }else{
                    Pt end=p.project(pivot.add(axes[a].mul(length)));
                    paths[a]=end==null||end.distance(center)<18*density?new Pt[0]:new Pt[]{center,end};
                }
            }
        }
        /** Tenths of a viewport pixel relative to the model pivot, with gaps for clipped points. */
        String snapshot(int active){
            if(center==null)return "false";
            StringBuilder out=new StringBuilder(128);
            out.append('[').append((float)projection.height).append(',').append((float)density)
                    .append(',').append(active+1);
            for(Pt[] path:paths){
                out.append(",[");
                for(int k=0;k<path.length;k++){
                    if(k>0)out.append(',');
                    Pt p=path[k];
                    if(p==null)out.append("false,false");
                    else out.append(Math.round((p.x-center.x)*10)).append(',')
                            .append(Math.round((p.y-center.y)*10));
                }
                out.append(']');
            }
            return out.append(']').toString();
        }
        int hit(Pt touch){
            if(center==null||touch.distance(center)<12*density)return -1;
            int best=-1;double distance=16*density;
            for(int a=0;a<3;a++){
                Pt[] path=paths[a];
                for(int k=1;k<path.length;k++){
                    Pt start=path[k-1],end=path[k];
                    if(start==null||end==null)continue;
                    double f=segment(start,end,touch);
                    // The overlapping origin belongs to no axis.
                    if(mode!=ROTATE&&f<.16)continue;
                    double d=touch.distance(new Pt(start.x+(end.x-start.x)*f,start.y+(end.y-start.y)*f));
                    if(d<distance){distance=d;best=a;}
                }
            }
            return best;
        }
        Drag start(int axis,Pt touch,Scene3dDocument.Item item){return new Drag(this,axis,touch,item);}
    }
    private static double segment(Pt a,Pt b,Pt p){
        double dx=b.x-a.x,dy=b.y-a.y,den=dx*dx+dy*dy;
        return den<1e-10?0:clamp(((p.x-a.x)*dx+(p.y-a.y)*dy)/den,0,1);
    }

    static final class Drag {
        final Geometry g;
        final int axis;
        final Pt start;
        final float[] initial;
        final double startParameter;
        final boolean rayDrag;
        double angle,lastAngle;
        boolean planeDrag;
        Pt lastTouch;
        final double ringAngle;
        Drag(Geometry g,int axis,Pt start,Scene3dDocument.Item item){
            this.g=g;this.axis=axis;this.start=start;lastTouch=start;
            initial=(g.mode==MOVE?item.position:g.mode==ROTATE?item.rotation:item.scale).clone();
            startParameter=g.mode==ROTATE?0:axisParameter(start);
            rayDrag=Double.isFinite(startParameter);
            double a=g.mode==ROTATE?planeAngle(start):Double.NaN;
            planeDrag=Double.isFinite(a);lastAngle=a;
            ringAngle=g.mode==ROTATE?nearestRingAngle(start):0;
        }
        private double axisParameter(Pt p){
            Vec direction=g.projection.ray(p),a=g.axes[axis],w=g.pivot.sub(g.projection.eye);
            double b=a.dot(direction),den=1-b*b;
            if(den<.05)return Double.NaN;
            return (b*direction.dot(w)-a.dot(w))/den;
        }
        private double planeAngle(Pt p){
            Vec ray=g.projection.ray(p);
            double den=g.axes[axis].dot(ray);
            if(Math.abs(den)<.12)return Double.NaN;
            double t=g.axes[axis].dot(g.pivot.sub(g.projection.eye))/den;
            if(t<=.1||t>=FAR)return Double.NaN;
            Vec v=g.projection.eye.add(ray.mul(t)).sub(g.pivot);
            if(v.dot(v)<g.length*g.length*.04)return Double.NaN;
            return Math.atan2(v.dot(AXES[(axis+2)%3]),v.dot(AXES[(axis+1)%3]));
        }
        private double nearestRingAngle(Pt p){
            Pt[] path=g.paths[axis];double best=Double.POSITIVE_INFINITY,a=0;
            for(int k=1;k<path.length;k++){
                Pt s=path[k-1],e=path[k];if(s==null||e==null)continue;
                double f=segment(s,e,p),d=p.distance(new Pt(s.x+(e.x-s.x)*f,s.y+(e.y-s.y)*f));
                if(d<best){best=d;a=(k-1+f)*2*Math.PI/RING_STEPS;}
            }
            return a;
        }
        private double screenDelta(Pt p){
            Pt a=g.center,b=g.paths[axis][1];
            double dx=b.x-a.x,dy=b.y-a.y;
            return ((p.x-start.x)*dx+(p.y-start.y)*dy)/(dx*dx+dy*dy)*g.length;
        }
        private double tangentDelta(Pt p,double a){
            Vec u=AXES[(axis+1)%3],v=AXES[(axis+2)%3];
            Pt r=g.projection.project(g.pivot.add(u.mul(g.length*Math.cos(a))).add(v.mul(g.length*Math.sin(a))));
            Pt s=g.projection.project(g.pivot.add(u.mul(g.length*Math.cos(a+.04))).add(v.mul(g.length*Math.sin(a+.04))));
            if(r==null||s==null)return 0;
            double dx=s.x-r.x,dy=s.y-r.y,den=dx*dx+dy*dy;
            return den<.25?0:clamp(((p.x-lastTouch.x)*dx+(p.y-lastTouch.y)*dy)/den*.04,-.3,.3);
        }
        private double previousDelta;
        float[] values(Pt p){
            float[] result=initial.clone();
            if(g.mode==ROTATE){
                double a=planeAngle(p);
                if(planeDrag&&Double.isFinite(a)){
                    angle+=Math.atan2(Math.sin(a-lastAngle),Math.cos(a-lastAngle));lastAngle=a;
                }else{
                    planeDrag=false;angle+=tangentDelta(p,ringAngle+angle);
                }
                lastTouch=p;
                if(Math.abs(angle)>1e-7)result=rotation(initial,axis,angle);
            }else{
                double current=rayDrag?axisParameter(p):Double.NaN;
                // Keep the last valid value if the ray approaches parallelism mid-drag.
                double delta=rayDrag?(Double.isFinite(current)?current-startParameter:previousDelta):screenDelta(p);
                previousDelta=delta;
                if(g.mode==MOVE)result[axis]=(float)clamp(initial[axis]+delta,-1000,1000);
                else result[axis]=(float)clamp(initial[axis]*(1+delta/g.length),.01,100);
            }
            return result;
        }
    }

    /** Compose a world-axis rotation with the start orientation, in the GLB Euler convention. */
    private static float[] rotation(float[] start,int axis,double angle){
        float[] q=Scene3dGltf.quaternion(start);
        Vec a=AXES[axis].mul(Math.sin(angle*.5)),b=new Vec(q[0],q[1],q[2]);
        double aw=Math.cos(angle*.5),w=aw*q[3]-a.dot(b);
        Vec v=b.mul(aw).add(a.mul(q[3])).add(a.cross(b));
        double x=v.x,y=v.y,z=v.z;
        double sinY=clamp(2*(w*y-z*x),-1,1);
        double rx,ry=Math.asin(sinY),rz;
        if(Math.abs(sinY)>.9999999){
            rx=2*Math.atan2(x,w);rz=0;
        }else{
            rx=Math.atan2(2*(w*x+y*z),1-2*(x*x+y*y));
            rz=Math.atan2(2*(w*z+x*y),1-2*(y*y+z*z));
        }
        double[] first={Math.toDegrees(rx),Math.toDegrees(ry),Math.toDegrees(rz)};
        double[] second={first[0]+180,180-first[1],first[2]+180};
        double d1=0,d2=0;
        for(int i=0;i<3;i++){
            first[i]+=360*Math.rint((start[i]-first[i])/360);
            second[i]+=360*Math.rint((start[i]-second[i])/360);
            d1+=Math.pow(first[i]-start[i],2);d2+=Math.pow(second[i]-start[i],2);
        }
        double[] best=d1<=d2?first:second;
        float[] result=new float[3];
        for(int i=0;i<3;i++)result[i]=(float)(Math.abs(best[i])<=36000?best[i]:best[i]%360);
        return result;
    }
}
