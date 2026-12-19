package com.mrsep.musicrecognizer.core.recognition.shazam;

import android.content.Context;
import androidx.annotation.Keep;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** JNI ABI from Audile and Chocolate Egg Cream, GPL-3.0-or-later. */
@Keep
public final class SongRecSignature {
    private static boolean loaded;

    private SongRecSignature() {}

    public static native String fromPcm16Mono16kHz(short[] samples);
    public static native String fromPcm16Mono(short[] samples, int sampleRate);

    public static synchronized boolean load(Context context) throws IOException {
        if (loaded) return true;
        boolean arm64 = false;
        for (String abi : android.os.Build.SUPPORTED_64_BIT_ABIS) {
            if ("arm64-v8a".equals(abi)) arm64 = true;
        }
        if (android.os.Build.VERSION.SDK_INT < 29 || !android.os.Process.is64Bit() || !arm64) return false;
        // Packaging the optional ABI as an asset keeps the base APK installable
        // on every device the app supported before SRM.
        File library = File.createTempFile("srm-", ".so", context.getCodeCacheDir());
        try {
            try (InputStream source = context.getAssets().open("srm/libsongrecfp.so");
                    FileOutputStream destination = new FileOutputStream(library)) {
                if (!library.setReadOnly()) throw new IOException("Cannot protect SRM library");
                byte[] buffer = new byte[8192];
                int count;
                while ((count = source.read(buffer)) != -1) destination.write(buffer, 0, count);
            }
            System.load(library.getAbsolutePath());
            loaded = true;
            return true;
        } finally {
            library.delete();
        }
    }
}
