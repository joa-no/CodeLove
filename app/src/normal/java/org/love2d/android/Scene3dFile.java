// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.content.Context;
import android.content.Intent;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Direct local-project ownership, with the same identity and optimistic-write checks as PixelFile. */
final class Scene3dFile {
    static final String EXTRA="codelove_scene3d";
    final LocalProjectFileAccess access;
    final ProjectStorage.Entry parent;
    final File path;
    final Scene3dDocument document;
    private ProjectStorage.Entry target;
    private byte[] baseline;

    static boolean isScene(String name){return name.toLowerCase(Locale.ROOT).endsWith(".cl3d");}
    static Intent intent(Context context,ProjectStorage storage,File file,boolean create)throws IOException{
        if(!storage.isLocal()||!storage.contains(file.getParentFile())||!isScene(file.getName()))
            throw new IOException("Invalid scene destination");
        Intent i=new Intent(context,GameActivity.class);
        i.putExtra(EXTRA,true);
        i.putExtra("sceneRoot",storage.getRoot().getAbsolutePath());
        i.putExtra("sceneRootId",storage.rootIdentity());
        i.putExtra("sceneFolderId",storage.explorerDocumentId(file.getParentFile()));
        i.putExtra("scenePath",file.getAbsolutePath());
        if(!create)i.putExtra("sceneSourceId",storage.explorerDocumentId(file));
        return i;
    }
    Scene3dFile(Context context,Intent intent)throws IOException{
        String root=intent.getStringExtra("sceneRoot"),name=intent.getStringExtra("scenePath");
        if(root==null||name==null)throw new IOException("Missing scene");
        path=new File(name);
        if(!isScene(path.getName()))throw new IOException("Invalid scene");
        ProjectStorage.validateName(path.getName());
        access=new LocalProjectFileAccess(context,new File(root));
        if(!access.rootEntry().documentId.equals(intent.getStringExtra("sceneRootId")))throw new IOException("Project changed");
        parent=access.entry(path.getParentFile());
        if(!parent.directory||!parent.documentId.equals(intent.getStringExtra("sceneFolderId")))throw new IOException("Folder changed");
        if(intent.hasExtra("sceneSourceId")){
            target=access.entry(path);
            if(target.directory||!target.documentId.equals(intent.getStringExtra("sceneSourceId")))throw new IOException("Scene changed");
            baseline=read(target,Scene3dDocument.MAX_BYTES);
            document=Scene3dDocument.decode(baseline);
            for(Scene3dDocument.Item item:document.items)if(item.texture.length>0){
                android.graphics.Bitmap decoded=android.graphics.BitmapFactory.decodeByteArray(item.texture,0,item.texture.length);
                if(decoded==null)throw new IOException("Invalid embedded texture");
                decoded.recycle();
            }
        }else{
            if(access.lookupChild(parent,path.getName())!=null)throw new IOException("Scene already exists");
            document=new Scene3dDocument();
        }
    }
    private byte[] read(ProjectStorage.Entry entry,int max)throws IOException{
        long size=access.size(entry);if(size<1||size>max)throw new IOException("Invalid file size");
        byte[] data=new byte[(int)size];
        try(InputStream in=access.openRead(entry)){
            new DataInputStream(in).readFully(data);
            if(in.read()!=-1)throw new IOException("File changed");
        }
        return data;
    }
    boolean exists(){return target!=null;}
    private ProjectStorage.Entry write(File out,ProjectStorage.Entry expected,byte[] old,byte[] bytes,String mime)throws IOException{
        access.verifyListed(parent);
        ProjectStorage.Entry temp=access.create(parent,".scene3d-"+UUID.randomUUID()+".tmp",mime,false);
        boolean moved=false;
        try{
            access.write(temp,bytes);
            if(!Arrays.equals(bytes,read(temp,bytes.length)))throw new IOException("Incomplete write");
            access.verifyListed(parent);access.verifyListed(temp);
            if(expected!=null){
                access.verifyListed(expected);
                if(!Arrays.equals(old,read(expected,Scene3dDocument.MAX_BYTES)))throw new IOException("Scene changed externally");
                Files.move(temp.file.toPath(),out.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }else{
                if(access.lookupChild(parent,out.getName())!=null)throw new IOException("File already exists");
                Files.move(temp.file.toPath(),out.toPath());
            }
            moved=true;
            ProjectStorage.Entry result=access.entry(out);
            if(!Arrays.equals(bytes,read(result,bytes.length)))throw new IOException("File changed after save");
            return result;
        }finally{if(!moved)access.delete(temp);}
    }
    void save(Scene3dDocument d)throws IOException{
        byte[] bytes=d.encode();
        target=write(path,target,baseline,bytes,"application/octet-stream");
        baseline=bytes;
    }
    String export(Scene3dDocument d,String only)throws IOException{
        byte[] bytes=Scene3dGltf.export(d,only);
        String stem=path.getName().substring(0,path.getName().length()-5)+(only==null?"":"-object");
        for(int i=0;i<1000;i++){
            String name=stem+(i==0?"":"-"+i)+".glb";
            if(access.lookupChild(parent,name)==null){
                write(new File(parent.file,name),null,null,bytes,"model/gltf-binary");
                return name;
            }
        }
        throw new IOException("No available export name");
    }
}
