// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.IOException;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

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
    public static void main(String[] args)throws Exception{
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
        System.out.println("3D scene round trip, bounds, primitive winding, GLB and export policy passed");
    }
}
