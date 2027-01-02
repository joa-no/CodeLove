// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Shared primitive geometry and self-contained GLB 2.0 writer. No runtime dependency. */
final class Scene3dGltf {
    private Scene3dGltf() {}
    private static final String ASSET = "{\"asset\":{\"version\":\"2.0\",\"generator\":\"CodeLove\"},";

    /** Recognize the exact GLB header and JSON prefix emitted by this writer. */
    static boolean isEditorExport(File file) throws IOException {
        if (!file.isFile()) return false;
        byte[] prefix = ASSET.getBytes(StandardCharsets.UTF_8);
        byte[] header = new byte[20 + prefix.length];
        if (file.length() < header.length) return false;
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            in.readFully(header);
        }
        ByteBuffer b = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        if (b.getInt() != 0x46546c67 || b.getInt() != 2 || b.getInt() != file.length()) return false;
        int jsonSize = b.getInt();
        if (jsonSize < prefix.length || jsonSize > file.length() - 20 || b.getInt() != 0x4e4f534a)
            return false;
        for (byte value : prefix) if (b.get() != value) return false;
        return true;
    }

    static final class Mesh {
        final ArrayList<float[]> vertices=new ArrayList<>();
        final ArrayList<Integer> indices=new ArrayList<>();
        void vertex(float x,float y,float z,float nx,float ny,float nz,float u,float v) {
            vertices.add(new float[]{x,y,z,nx,ny,nz,u,v});
        }
        void tri(int a,int b,int c) { indices.add(a);indices.add(b);indices.add(c); }
        void face(float[] c,float[] u,float[] v,float[] n) {
            int base=vertices.size();
            for (int j=0;j<4;j++) {
                int a=(j==0||j==3)?-1:1, b=j<2?-1:1;
                vertex(c[0]+a*u[0]+b*v[0],c[1]+a*u[1]+b*v[1],c[2]+a*u[2]+b*v[2],
                        n[0],n[1],n[2],(a+1)*.5f,(1-b)*.5f);
            }
            tri(base,base+1,base+2);tri(base,base+2,base+3);
        }
    }
    private static float[] v(float x,float y,float z){return new float[]{x,y,z};}
    static Mesh mesh(Scene3dDocument.Shape shape) {
        Mesh m=new Mesh();float r=.5f;
        switch (shape) {
            case BOX:
                m.face(v(0,0,r),v(r,0,0),v(0,r,0),v(0,0,1));
                m.face(v(0,0,-r),v(-r,0,0),v(0,r,0),v(0,0,-1));
                m.face(v(r,0,0),v(0,0,-r),v(0,r,0),v(1,0,0));
                m.face(v(-r,0,0),v(0,0,r),v(0,r,0),v(-1,0,0));
                m.face(v(0,r,0),v(r,0,0),v(0,0,-r),v(0,1,0));
                m.face(v(0,-r,0),v(r,0,0),v(0,0,r),v(0,-1,0));break;
            case PLANE:
                m.face(v(0,0,0),v(r,0,0),v(0,0,-r),v(0,1,0));break;
            case SPHERE:{
                int rings=12,segs=24;
                for(int y=0;y<=rings;y++)for(int x=0;x<=segs;x++){
                    double p=Math.PI*y/rings,a=2*Math.PI*x/segs;
                    float nx=(float)(Math.sin(p)*Math.cos(a)),ny=(float)Math.cos(p),nz=(float)(Math.sin(p)*Math.sin(a));
                    m.vertex(r*nx,r*ny,r*nz,nx,ny,nz,(float)x/segs,(float)y/rings);
                }
                for(int y=0;y<rings;y++)for(int x=0;x<segs;x++){
                    int a=y*(segs+1)+x,b=a+segs+1;
                    if(y>0)m.tri(a,a+1,b);
                    if(y<rings-1)m.tri(a+1,b+1,b);
                }break;}
            case CYLINDER:{
                int n=16;
                for(int x=0;x<=n;x++){
                    double a=2*Math.PI*x/n;float nx=(float)Math.cos(a),nz=(float)Math.sin(a);
                    m.vertex(r*nx,-r,r*nz,nx,0,nz,(float)x/n,1);
                    m.vertex(r*nx,r,r*nz,nx,0,nz,(float)x/n,0);
                }
                for(int x=0;x<n;x++){int k=2*x;m.tri(k,k+1,k+3);m.tri(k,k+3,k+2);}
                for(int sign:new int[]{1,-1}){
                    int c=m.vertices.size();m.vertex(0,sign*r,0,0,sign,0,.5f,.5f);
                    for(int x=0;x<n;x++){double a=2*Math.PI*x/n;float nx=(float)Math.cos(a),nz=(float)Math.sin(a);
                        m.vertex(r*nx,sign*r,r*nz,0,sign,0,(nx+1)*.5f,(nz+1)*.5f);}
                    for(int x=0;x<n;x++){int a=c+1+x,b=c+1+(x+1)%n;if(sign==1)m.tri(c,b,a);else m.tri(c,a,b);}
                }break;}
        }
        return m;
    }

    static String quote(String s) {
        StringBuilder b=new StringBuilder("\"");
        for(int i=0;i<s.length();i++){char c=s.charAt(i);
            if(c=='"'||c=='\\')b.append('\\').append(c);
            else if(c<32)b.append(String.format(Locale.ROOT,"\\u%04x",(int)c));
            else b.append(c);
        }return b.append('"').toString();
    }
    static String array(float[] values){StringJoiner j=new StringJoiner(",","[","]");for(float f:values)j.add(Float.toString(f));return j.toString();}
    /** Euler XYZ in degrees, composed Rz*Ry*Rx. The viewport uses this same quaternion. */
    static float[] quaternion(float[] degrees){
        double x=Math.toRadians(degrees[0])*.5,y=Math.toRadians(degrees[1])*.5,z=Math.toRadians(degrees[2])*.5;
        double sx=Math.sin(x),cx=Math.cos(x),sy=Math.sin(y),cy=Math.cos(y),sz=Math.sin(z),cz=Math.cos(z);
        return new float[]{(float)(sx*cy*cz-cx*sy*sz),(float)(cx*sy*cz+sx*cy*sz),
                (float)(cx*cy*sz-sx*sy*cz),(float)(cx*cy*cz+sx*sy*sz)};
    }
    static float[] rgba(int c){return new float[]{((c>>16)&255)/255f,((c>>8)&255)/255f,(c&255)/255f,((c>>>24)&255)/255f};}

    private static final class Writer {
        final ByteArrayOutputStream bin=new ByteArrayOutputStream();
        final ArrayList<String> views=new ArrayList<>(),accessors=new ArrayList<>(),meshes=new ArrayList<>(),
                materials=new ArrayList<>(),nodes=new ArrayList<>(),images=new ArrayList<>(),textures=new ArrayList<>();
        void pad(){while((bin.size()&3)!=0)bin.write(0);}
        int view(byte[] data,int target){pad();int offset=bin.size();bin.write(data,0,data.length);
            views.add("{\"buffer\":0,\"byteOffset\":"+offset+",\"byteLength\":"+data.length+(target==0?"":",\"target\":"+target)+"}");return views.size()-1;}
        int attr(Mesh m,int start,int count,String type,boolean bounds) {
            ByteBuffer b=ByteBuffer.allocate(m.vertices.size()*count*4).order(ByteOrder.LITTLE_ENDIAN);
            float[] min=new float[count],max=new float[count];Arrays.fill(min,Float.POSITIVE_INFINITY);Arrays.fill(max,Float.NEGATIVE_INFINITY);
            for(float[] vertex:m.vertices)for(int j=0;j<count;j++){float v=vertex[start+j];b.putFloat(v);min[j]=Math.min(min[j],v);max[j]=Math.max(max[j],v);}
            int v=view(b.array(),34962);
            accessors.add("{\"bufferView\":"+v+",\"componentType\":5126,\"count\":"+m.vertices.size()+",\"type\":"+quote(type)+(bounds?",\"min\":"+array(min)+",\"max\":"+array(max):"")+"}");
            return accessors.size()-1;
        }
        int index(Mesh m){ByteBuffer b=ByteBuffer.allocate(m.indices.size()*2).order(ByteOrder.LITTLE_ENDIAN);for(int i:m.indices)b.putShort((short)i);
            int v=view(b.array(),34963);accessors.add("{\"bufferView\":"+v+",\"componentType\":5123,\"count\":"+m.indices.size()+",\"type\":\"SCALAR\"}");return accessors.size()-1;}
        void add(Scene3dDocument.Item item){
            Mesh m=mesh(item.shape);
            int p=attr(m,0,3,"VEC3",true),n=attr(m,3,3,"VEC3",false),u=attr(m,6,2,"VEC2",false),i=index(m),mat=materials.size();
            String tex="";
            if(item.texture.length>0){int image=images.size();images.add("{\"bufferView\":"+view(item.texture,0)+",\"mimeType\":\"image/png\"}");
                tex=",\"baseColorTexture\":{\"index\":"+textures.size()+"}";textures.add("{\"sampler\":0,\"source\":"+image+"}");}
            float[] base=rgba(item.color);
            materials.add("{\"pbrMetallicRoughness\":{\"baseColorFactor\":"+array(base)+",\"metallicFactor\":0,\"roughnessFactor\":1"+tex+"}"+
                    (item.shape==Scene3dDocument.Shape.PLANE?",\"doubleSided\":true":"")+"}");
            meshes.add("{\"primitives\":[{\"attributes\":{\"POSITION\":"+p+",\"NORMAL\":"+n+",\"TEXCOORD_0\":"+u+"},\"indices\":"+i+",\"material\":"+mat+",\"mode\":4}]}");
            nodes.add("{\"name\":"+quote(item.name)+",\"mesh\":"+(meshes.size()-1)+",\"translation\":"+array(item.position)+",\"rotation\":"+array(quaternion(item.rotation))+",\"scale\":"+array(item.scale)+"}");
        }
        String arr(List<String> l){return "["+String.join(",",l)+"]";}
        byte[] finish(){
            pad();StringJoiner roots=new StringJoiner(",","[","]");for(int i=0;i<nodes.size();i++)roots.add(""+i);
            String json=ASSET+"\"scene\":0,\"scenes\":[{\"nodes\":"+roots+"}],\"nodes\":"+arr(nodes)+
                    ",\"meshes\":"+arr(meshes)+",\"materials\":"+arr(materials)+",\"accessors\":"+arr(accessors)+",\"bufferViews\":"+arr(views)+",\"buffers\":[{\"byteLength\":"+bin.size()+"}]"+
                    (images.isEmpty()?"":",\"images\":"+arr(images)+",\"textures\":"+arr(textures)+",\"samplers\":[{\"magFilter\":9729,\"minFilter\":9729,\"wrapS\":10497,\"wrapT\":10497}]")+"}";
            if (nodes.isEmpty()) json=ASSET+"\"scene\":0,\"scenes\":[{}]}";
            byte[] j=json.getBytes(StandardCharsets.UTF_8),data=bin.toByteArray();int jp=(j.length+3)&~3;
            ByteBuffer out=ByteBuffer.allocate(12+8+jp+(data.length==0?0:8+data.length)).order(ByteOrder.LITTLE_ENDIAN);
            out.putInt(0x46546c67).putInt(2).putInt(out.capacity()).putInt(jp).putInt(0x4e4f534a).put(j);while(out.position()<20+jp)out.put((byte)32);
            if(data.length>0)out.putInt(data.length).putInt(0x004e4942).put(data);
            return out.array();
        }
    }
    static byte[] export(Scene3dDocument document,String onlyId) throws IOException {
        document.encode();
        Writer w=collect(document,onlyId);
        if(w.nodes.isEmpty())throw new IOException("No objects to export");
        return w.finish();
    }
    static byte[] preview(byte[] saved) throws IOException {
        return collect(Scene3dDocument.decode(saved),null).finish();
    }
    private static Writer collect(Scene3dDocument document,String onlyId) {
        Writer w=new Writer();
        for(Scene3dDocument.Item i:document.items)
            if((onlyId!=null&&onlyId.equals(i.id))||(onlyId==null&&i.visible))w.add(i);
        return w;
    }
}
