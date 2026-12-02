package org.love2d.android;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public final class OfflineAabTemplateCheck {
    public static void main(String[] args) throws Exception {
        try (OutputStream out = new FileOutputStream(args[2])) {
            OfflineAabTemplate.reconstruct(new File(args[0]), new File(args[1]), out);
        }
    }
}
