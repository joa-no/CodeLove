// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.content.Context;
import android.content.res.AssetManager;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Only trusted bundled Lua and bounded editor state enter a leased private renderer directory. */
final class Scene3dRuntime implements AutoCloseable {
    private final File cache;
    final File project;
    private final RuntimeSnapshotFiles.Lease lease;
    private final WeakHashMap<byte[],String> textures = new WeakHashMap<>();

    Scene3dRuntime(Context context)throws IOException{
        cache=context.getCacheDir();
        File temp=new File(cache,"scene3d-prepare-"+UUID.randomUUID());
        if(!temp.mkdir())throw new IOException("Cannot reserve renderer");
        File published=null;RuntimeSnapshotFiles.Lease acquired=null;
        try{
            copy(context.getAssets(),"scene3d",temp);
            File meshes=new File(temp,"meshes");
            if(!meshes.mkdir())throw new IOException("Cannot reserve meshes");
            for(Scene3dDocument.Shape shape:Scene3dDocument.Shape.values()){
                Scene3dDocument d=new Scene3dDocument();
                Scene3dDocument.Item item=new Scene3dDocument.Item(shape,shape.name());
                item.color=0xffffffff;d.items.add(item);
                Files.write(new File(meshes,shape.name()+".glb").toPath(),Scene3dGltf.export(d,null));
            }
            if(!new File(temp,"textures").mkdir())throw new IOException("Cannot reserve textures");
            published=RuntimeSnapshotFiles.publish(cache,temp);
            acquired=RuntimeSnapshotFiles.acquire(cache,published);
        }catch(IOException|RuntimeException e){
            if(acquired!=null)acquired.close();
            if(published!=null)RuntimeSnapshotFiles.discard(cache,published);
            FileOps.deleteRecursive(temp);throw e;
        }
        project=published;lease=acquired;
    }
    private static void copy(AssetManager assets,String from,File to)throws IOException{
        String[] names=assets.list(from);
        if(names==null)throw new IOException("Missing renderer assets");
        if(names.length>0){
            if(!to.isDirectory()&&!to.mkdir())throw new IOException("Cannot create renderer directory");
            for(String name:names)copy(assets,from+"/"+name,new File(to,name));
        }else try(InputStream in=assets.open(from);OutputStream out=new FileOutputStream(to)){
            byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
        }
    }
    private String texture(byte[] bytes)throws IOException{
        if(bytes.length==0)return "";
        String known=textures.get(bytes);if(known!=null)return known;
        StringBuilder hash=new StringBuilder();
        try{for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))hash.append(String.format(Locale.ROOT,"%02x",b&255));}
        catch(NoSuchAlgorithmException impossible){throw new IOException(impossible);}
        String name="textures/"+hash+".png";
        File dest=new File(project,name);if(!dest.isFile())Files.write(dest.toPath(),bytes);
        textures.put(bytes,name);return name;
    }
    void state(Scene3dDocument doc,String selected,float[] view,float[] camera,int accent,int background,
               int tool,String handles,long pick,float pickX,float pickY)throws IOException{
        StringJoiner list=new StringJoiner(",","[","]");
        for(Scene3dDocument.Item i:doc.items){
            list.add("{\"id\":"+Scene3dGltf.quote(i.id)+",\"shape\":"+Scene3dGltf.quote(i.shape.name())+
                    ",\"p\":"+Scene3dGltf.array(i.position)+",\"q\":"+Scene3dGltf.array(Scene3dGltf.quaternion(i.rotation))+
                    ",\"s\":"+Scene3dGltf.array(i.scale)+",\"color\":"+Scene3dGltf.array(Scene3dGltf.rgba(i.color))+
                    ",\"texture\":"+Scene3dGltf.quote(texture(i.texture))+",\"visible\":"+i.visible+"}");
        }
        String json="{\"objects\":"+list+",\"selected\":"+Scene3dGltf.quote(selected==null?"":selected)+
                ",\"view\":"+Scene3dGltf.array(view)+",\"camera\":"+Scene3dGltf.array(camera)+
                ",\"accent\":"+Scene3dGltf.array(Scene3dGltf.rgba(accent))+
                ",\"background\":"+Scene3dGltf.array(Scene3dGltf.rgba(background))+
                ",\"handles\":"+handles+",\"tool\":"+tool+",\"pick\":"+pick+",\"pickX\":"+pickX+",\"pickY\":"+pickY+"}";
        Path tmp=new File(project,"state.tmp").toPath(),dest=new File(project,"state.json").toPath();
        Files.write(tmp,json.getBytes(StandardCharsets.UTF_8));
        Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    String result()throws IOException{
        File p=new File(project,"pick.txt");
        return p.isFile()&&p.length()<128?new String(Files.readAllBytes(p.toPath()),StandardCharsets.UTF_8):"";
    }
    @Override public void close(){
        if(lease!=null)lease.close();
        RuntimeSnapshotFiles.discard(cache,project);
    }
}
