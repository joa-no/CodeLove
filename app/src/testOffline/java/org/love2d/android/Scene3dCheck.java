// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.IOException;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.love2d.android.Scene3dGizmoMath.*;

public final class Scene3dCheck {
    private static void check(boolean v){if(!v)throw new AssertionError();}
    private static void fails(RunnableIO action)throws Exception{
        try{action.run();throw new AssertionError("Expected rejection");}catch(IOException expected){}
    }
    private interface RunnableIO{void run()throws IOException;}
    private static String glb(byte[] bytes){
        ByteBuffer b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        check(b.getInt()==0x46546c67&&b.getInt()==2&&b.getInt()==bytes.length);
        int len=b.getInt();check(len%4==0&&b.getInt()==0x4e4f534a);
        byte[] json=new byte[len];b.get(json);
        int bin=b.getInt();check(bin%4==0&&b.getInt()==0x004e4942&&b.remaining()==bin);
        return new String(json,StandardCharsets.UTF_8);
    }
    private static void near(double actual,double expected){if(!Double.isFinite(actual)||Math.abs(actual-expected)>.0005)throw new AssertionError(actual+" != "+expected);}
    private static void checkSceneTools(){
        float[] camera={0,0,6,0,0,0};
        Projection p=new Projection(camera,1000,600);
        Scene3dDocument doc=new Scene3dDocument();
        Scene3dDocument.Item box=new Scene3dDocument.Item(Scene3dDocument.Shape.BOX,"box");
        box.rotation[2]=45;doc.items.add(box);
        check(box.id.equals(pick(doc,p,new Pt(500,300))));
        check(pick(doc,p,new Pt(560,240))==null);
        Scene3dDocument.Item sphere=new Scene3dDocument.Item(Scene3dDocument.Shape.SPHERE,"sphere");
        sphere.position[2]=2;sphere.scale[2]=.25f;doc.items.add(sphere);
        check(sphere.id.equals(pick(doc,p,new Pt(500,300))));
        sphere.visible=false;
        check(box.id.equals(pick(doc,p,new Pt(500,300))));
        sphere.visible=true;box.visible=false;
        check(pick(doc,p,new Pt(570,230))==null);
        for(Scene3dDocument.Shape shape:Scene3dDocument.Shape.values()){
            Scene3dDocument.Item i=new Scene3dDocument.Item(shape,"test");
            i.rotation=new float[]{53,18,43};i.scale=new float[]{100,20,47};
            i.position=new float[]{-999,20,850};
            float[] c={.7f,-.43f,6,0,0,0};
            frame(c,420,600,i);
            Projection framed=new Projection(c,420,600);
            Scene3dDocument alone=new Scene3dDocument();alone.items.add(i);
            check(i.id.equals(pick(alone,framed,new Pt(210,300))));
            for(float[] v:Scene3dGltf.mesh(shape).vertices){
                float[] q=Scene3dGltf.quaternion(i.rotation);
                Vec xyz=new Vec(v[0]*100,v[1]*20,v[2]*47),axis=new Vec(q[0],q[1],q[2]);
                Vec twice=axis.cross(xyz).mul(2);
                Pt pt=framed.project(new Vec(-999,20,850).add(xyz).add(twice.mul(q[3])).add(axis.cross(twice)));
                check(pt!=null&&pt.x()>0&&pt.x()<420&&pt.y()>0&&pt.y()<600);
            }
            Scene3dDocument.Item copy=i.copy();
            place(alone,copy,i,c,1000,600);
            for(float value:copy.position)check(Scene3dDocument.validValue(0,value));
            check(!Arrays.equals(copy.position,i.position));
        }
        box.visible=true;box.position=new float[]{1000,1000,1000};
        box.scale=new float[]{5,5,5};doc.items.clear();doc.items.add(box);
        Scene3dDocument.Item duplicate=box.copy();
        place(doc,duplicate,box,camera,1000,600);
        check(duplicate.position[0]<993||duplicate.position[1]<993||duplicate.position[2]<995);
        float[] shifted={.5f,.4f,6,23,8,-4};
        place(doc,sphere,null,shifted,1000,600);
        check(Arrays.equals(sphere.position,new float[]{23,8,-4}));
        Pinch pinch=new Pinch();pinch.reset(200);
        near(pinch.factor(204,2),1);near(pinch.factor(194,2),1);
        near(pinch.factor(221,2),221.0/210);near(pinch.factor(230,2),230.0/221);
        pinch.reset(200);near(pinch.factor(196,2),1);
    }
    private static void checkNavigation(){
        for(float pitch:new float[]{-.95f,0,.65f}){
            float[] camera={.8f,pitch,6,0,.5f,0};
            Vec center=new Vec(0,.5,0);
            navigate(camera,1000,600,500,300,620,260,1);
            Pt moved=new Projection(camera,1000,600).project(center);
            near(moved.x(),620);near(moved.y(),260);near(camera[2],6);
            navigate(camera,1000,600,620,260,680,330,2);
            moved=new Projection(camera,1000,600).project(center);
            near(moved.x(),680);near(moved.y(),330);near(camera[2],3);
            navigate(camera,1000,600,680,330,500,300,.5);
            near(camera[3],0);near(camera[4],.5);near(camera[5],0);
            navigate(camera,1000,600,500,300,500,300,200);
            near(camera[2],.6);
            navigate(camera,1000,600,500,300,500,300,.0001);
            near(camera[2],800);
        }
    }
    private static void checkGizmos(){
        Scene3dDocument.Item i=new Scene3dDocument.Item(Scene3dDocument.Shape.BOX,"Gizmo");
        i.position[1]=.5f;
        for(float yaw:new float[]{.65f,1.2f,-.9f,2.5f}){
            Projection p=new Projection(new float[]{yaw,.38f,6,0,.5f,0},1000,600);
            Geometry g=new Geometry(p,i,MOVE,1);
            check(g.snapshot(-1).startsWith("[600.0,1.0,0,[0,0,"));
            check(g.snapshot(2).startsWith("[600.0,1.0,3,[0,0,"));
            near(g.center.x(),500);near(g.center.y(),300);
            check(g.hit(g.center)==-1&&g.hit(new Pt(10,10))==-1);
            for(int a=0;a<3;a++){
                if(g.paths[a].length==0)continue;
                Pt tip=g.paths[a][1];
                check(g.hit(tip)==a);
                Drag drag=g.start(a,tip,i);
                Pt target=p.project(g.pivot.add(g.axes[a].mul(g.length+.25)));
                float[] result=drag.values(target);
                for(int k=0;k<3;k++)near(result[k],i.position[k]+(k==a?.25:0));
                float[] reset=drag.values(tip);
                for(int k=0;k<3;k++)near(reset[k],i.position[k]);
            }
        }
        Projection p=new Projection(new float[]{.65f,.38f,6,0,.5f,0},1000,600);
        i.rotation[1]=90;
        Geometry scale=new Geometry(p,i,SCALE,1);
        near(scale.axes[0].z(),-1);
        Pt tip=scale.paths[0][1];
        check(scale.hit(tip)==0);
        float[] scaled=scale.start(0,tip,i).values(p.project(scale.pivot.add(scale.axes[0].mul(scale.length*1.5))));
        near(scaled[0],1.5);near(scaled[1],1);near(scaled[2],1);
        i.rotation=new float[]{0,0,0};
        Geometry ring=new Geometry(p,i,ROTATE,1);
        for(int a=0;a<3;a++){
            Pt start=ring.paths[a][4],end=ring.paths[a][12];
            Drag d=ring.start(a,start,i);
            float[] rotated=d.values(end);
            for(int k=0;k<3;k++)near(rotated[k],k==a?45:0);
        }
        // No selectable fake arrow when X lies along the view direction.
        Geometry aligned=new Geometry(new Projection(new float[]{(float)(Math.PI*.5),0,6,0,.5f,0},1000,600),i,MOVE,1);
        check(aligned.paths[0].length==0);
        check(aligned.snapshot(-1).contains(",[],"));
        i.position[2]=10;
        check(new Geometry(new Projection(new float[]{0,0,6,0,.5f,0},1000,600),i,MOVE,1)
                .snapshot(-1).equals("false"));
        i.position[2]=0;
        // Rotate a pre-rotated node: verify the exported orientation, not Euler representation.
        i.rotation=new float[]{20,30,40};
        ring=new Geometry(p,i,ROTATE,1);
        float[] initial=Scene3dGltf.quaternion(i.rotation);
        float[] after=Scene3dGltf.quaternion(ring.start(2,ring.paths[2][4],i).values(ring.paths[2][12]));
        double c=Math.cos(Math.PI/8),s=Math.sin(Math.PI/8);
        near(after[0],c*initial[0]-s*initial[1]);near(after[1],c*initial[1]+s*initial[0]);
        near(after[2],c*initial[2]+s*initial[3]);near(after[3],c*initial[3]-s*initial[2]);
    }
    public static void main(String[] args)throws Exception{
        checkSceneTools();
        checkNavigation();
        checkGizmos();
        // Touch scrub increments and document bounds match manual numeric entry.
        near(Scene3dDocument.scrubValue(0,.5f,25),.75);
        near(Scene3dDocument.scrubValue(0,.5f,-25),.25);
        near(Scene3dDocument.scrubValue(1,10,45),55);
        near(Scene3dDocument.scrubValue(1,-10,-45),-55);
        near(Scene3dDocument.scrubValue(2,1,75),1.75);
        near(Scene3dDocument.scrubValue(2,1,-120),.01);
        near(Scene3dDocument.scrubValue(2,99,1000),100);
        near(Scene3dDocument.scrubValue(0,-999,-1000),-1000);
        near(Scene3dDocument.scrubValue(1,35999,1000),36000);
        check(Scene3dDocument.scrubValue(0,.123456f,0)==.123456f);
        check(Scene3dDocument.scrubValue(0,.123456f,Double.NaN)==.123456f);
        Scene3dDocument d=new Scene3dDocument();
        for(Scene3dDocument.Shape shape:Scene3dDocument.Shape.values()){
            Scene3dGltf.Mesh m=Scene3dGltf.mesh(shape);
            check(!m.vertices.isEmpty()&&m.indices.size()%3==0);
            for(int a=0;a<m.indices.size();a+=3){
                float[] x=m.vertices.get(m.indices.get(a)),y=m.vertices.get(m.indices.get(a+1)),z=m.vertices.get(m.indices.get(a+2));
                float ax=y[0]-x[0],ay=y[1]-x[1],az=y[2]-x[2],bx=z[0]-x[0],by=z[1]-x[1],bz=z[2]-x[2];
                check((ay*bz-az*by)*x[3]+(az*bx-ax*bz)*x[4]+(ax*by-ay*bx)*x[5]>0.0000001);
            }
            Scene3dDocument.Item i=new Scene3dDocument.Item(shape,shape.name());
            i.position[1]=.5f;i.rotation[1]=45;d.items.add(i);
        }
        // A valid bounded 1x1 PNG; the writer embeds original bytes without external references.
        byte[] png=Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZsAAAAASUVORK5CYII=");
        d.items.get(0).texture=png;d.items.get(0).textureName="sample.png";
        d.items.get(1).visible=false;
        byte[] bytes=d.encode();Scene3dDocument reopened=Scene3dDocument.decode(bytes);
        check(Arrays.equals(bytes,reopened.encode()));
        check(reopened.items.size()==4&&!reopened.items.get(1).visible);
        check(Arrays.equals(png,reopened.items.get(0).texture));
        String whole=glb(Scene3dGltf.export(reopened,null));
        check(whole.contains("\"baseColorTexture\"")&&whole.contains("\"BOX\"")&&!whole.contains("\"SPHERE\""));
        check(whole.equals(glb(Scene3dGltf.preview(bytes))));
        Scene3dDocument moved=reopened.copy();
        moved.items.get(0).position[0]=4.75f;
        byte[] updated=Scene3dGltf.preview(moved.encode());
        check(glb(updated).contains("\"translation\":[4.75,"));
        java.io.File asset=java.io.File.createTempFile("scene-", ".glb");
        try {
            java.nio.file.Files.write(asset.toPath(),updated);
            check(Scene3dGltf.isEditorExport(asset));
            updated[21]='X';
            java.nio.file.Files.write(asset.toPath(),updated);
            check(!Scene3dGltf.isEditorExport(asset));
        } finally { java.nio.file.Files.deleteIfExists(asset.toPath()); }
        for(Scene3dDocument.Item item:moved.items)item.visible=false;
        byte[] empty=Scene3dGltf.preview(moved.encode());
        check(empty.length==20+ByteBuffer.wrap(empty).order(ByteOrder.LITTLE_ENDIAN).getInt(12));
        check(new String(empty,StandardCharsets.UTF_8).contains("\"scenes\":[{}]"));
        fails(()->Scene3dGltf.preview(Arrays.copyOf(bytes,bytes.length-1)));
        String single=glb(Scene3dGltf.export(reopened,reopened.items.get(1).id));
        check(single.contains("\"SPHERE\"")&&!single.contains("\"BOX\""));
        float[] q=Scene3dGltf.quaternion(new float[]{0,90,0});
        check(Math.abs(q[1]-.70710677f)<.00001&&Math.abs(q[3]-.70710677f)<.00001);
        fails(()->Scene3dDocument.decode(Arrays.copyOf(bytes,bytes.length-1)));
        fails(()->Scene3dGltf.export(new Scene3dDocument(),null));
        Scene3dDocument invalid=d.copy();invalid.items.get(0).scale[0]=Float.NaN;
        fails(invalid::encode);
        invalid.items.get(0).scale[0]=1;invalid.items.get(0).texture=new byte[100];fails(invalid::encode);
        check(ExportArtifactPolicy.gameEditorSource("world.CL3D",false,2));
        check(!ExportArtifactPolicy.gameEditorSource("world.glb",false,0));
        check(!ExportArtifactPolicy.gameEditorSource("world.cl3d",true,0));
        check(EditorTextCodec.isNonTextFilename("scene.cl3d")&&EditorTextCodec.isNonTextFilename("scene.glb"));
        System.out.println("3D scene round trip, bounds, primitive winding, GLB, export policy and gizmo checks passed");
    }
}
