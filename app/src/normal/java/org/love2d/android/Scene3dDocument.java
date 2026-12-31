// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.*;
import java.util.*;

/** Portable, bounded editable scene; assets are embedded so moving the file is safe. */
final class Scene3dDocument {
    static final int MAX_OBJECTS = 32, MAX_TEXTURE = 2 * 1024 * 1024, MAX_BYTES = 16 * 1024 * 1024;
    private static final int MAGIC = 0x434c3344, VERSION = 1;
    enum Shape { BOX, SPHERE, CYLINDER, PLANE }
    static final class Item {
        final String id;
        final Shape shape;
        String name, textureName = "";
        float[] position = {0, 0, 0}, rotation = {0, 0, 0}, scale = {1, 1, 1};
        int color = 0xffadafbd;
        boolean visible = true;
        byte[] texture = new byte[0];

        Item(Shape shape, String name) { this(UUID.randomUUID().toString(), shape, name); }
        private Item(String id, Shape shape, String name) {
            this.id = id; this.shape = shape; this.name = name;
        }
        Item copy() {
            Item n = new Item(id, shape, name);
            n.position = position.clone(); n.rotation = rotation.clone(); n.scale = scale.clone();
            n.color = color; n.visible = visible; n.textureName = textureName; n.texture = texture;
            return n;
        }
    }

    final ArrayList<Item> items = new ArrayList<>();
    Scene3dDocument copy() {
        Scene3dDocument d = new Scene3dDocument();
        for (Item i : items) d.items.add(i.copy());
        return d;
    }
    Item find(String id) {
        if (id != null) for (Item i : items) if (id.equals(i.id)) return i;
        return null;
    }
    private static float maxValue(int group){return group==0?1000f:group==1?36000f:100f;}
    private static float minValue(int group){return group==2?.01f:-maxValue(group);}
    static boolean validValue(int group, float value) {
        return group>=0&&group<=2&&Float.isFinite(value)&&value>=minValue(group)&&value<=maxValue(group);
    }
    /** One degree per dp for rotation, one hundredth per dp for position and scale. */
    static float scrubValue(int group,float initial,double travelDp){
        if(!validValue(group,initial)||!Double.isFinite(travelDp))return initial;
        double steps=Math.round(travelDp),step=group==1?1:.01;
        return (float)Math.max(minValue(group),Math.min(maxValue(group),initial+steps*step));
    }
    static boolean png(byte[] data) {
        if (!(data.length >= 33 && (data[0] & 255) == 137 && data[1] == 80
                && data[2] == 78 && data[3] == 71 && data[4] == 13 && data[5] == 10
                && data[6] == 26 && data[7] == 10
                && data[12]=='I' && data[13]=='H' && data[14]=='D' && data[15]=='R')) return false;
        java.nio.ByteBuffer header=java.nio.ByteBuffer.wrap(data);
        if(header.getInt(8)!=13)return false;
        int w=header.getInt(16),h=header.getInt(20);
        return w>0&&h>0&&w<=1024&&h<=1024;
    }
    private static void validate(Item i, Set<String> ids) throws IOException {
        if (i.id == null || !i.id.matches("[0-9a-f-]{36}") || !ids.add(i.id)
                || i.shape == null || i.name == null || i.name.trim().isEmpty() || i.name.length() > 80
                || i.textureName == null || i.textureName.length() > 200 || i.texture == null
                || i.texture.length > MAX_TEXTURE || (i.texture.length > 0 && !png(i.texture)))
            throw new IOException("Invalid scene item");
        float[][] fields = {i.position, i.rotation, i.scale};
        for (int group=0;group<3;group++) {
            if (fields[group] == null || fields[group].length != 3) throw new IOException("Invalid transform");
            for (float v : fields[group]) if (!validValue(group, v)) throw new IOException("Invalid transform");
        }
    }
    byte[] encode() throws IOException {
        if (items.size() > MAX_OBJECTS) throw new IOException("Too many objects");
        long textureBytes=0;
        HashSet<String> ids = new HashSet<>();
        for (Item i : items) {
            validate(i, ids);
            textureBytes += i.texture.length;
            if (textureBytes > MAX_BYTES - 32768) throw new IOException("Scene too large");
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC); out.writeInt(VERSION); out.writeInt(items.size());
            for (Item i : items) {
                out.writeUTF(i.id); out.writeByte(i.shape.ordinal()); out.writeUTF(i.name);
                out.writeBoolean(i.visible); out.writeInt(i.color);
                for (float[] a : new float[][]{i.position,i.rotation,i.scale}) for (float v:a) out.writeFloat(v);
                out.writeUTF(i.textureName); out.writeInt(i.texture.length); out.write(i.texture);
            }
        }
        if (bytes.size() > MAX_BYTES) throw new IOException("Scene too large");
        return bytes.toByteArray();
    }
    static Scene3dDocument decode(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length < 12 || bytes.length > MAX_BYTES) throw new IOException("Invalid scene size");
        Scene3dDocument d = new Scene3dDocument();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt()!=MAGIC || in.readInt()!=VERSION) throw new IOException("Unsupported scene");
            int count=in.readInt();
            if (count<0 || count>MAX_OBJECTS) throw new IOException("Invalid scene count");
            HashSet<String> ids = new HashSet<>();
            for (int n=0;n<count;n++) {
                String id=in.readUTF(); int shape=in.readUnsignedByte();
                if (shape>=Shape.values().length) throw new IOException("Unknown primitive");
                Item i=new Item(id,Shape.values()[shape],in.readUTF());
                i.visible=in.readBoolean(); i.color=in.readInt();
                for (float[] a:new float[][]{i.position,i.rotation,i.scale}) for (int j=0;j<3;j++) a[j]=in.readFloat();
                i.textureName=in.readUTF(); int length=in.readInt();
                if (length<0 || length>MAX_TEXTURE || length>in.available()) throw new IOException("Invalid texture");
                i.texture=new byte[length]; in.readFully(i.texture);
                validate(i,ids); d.items.add(i);
            }
            if (in.read()!=-1) throw new IOException("Trailing scene data");
        }
        return d;
    }
}
