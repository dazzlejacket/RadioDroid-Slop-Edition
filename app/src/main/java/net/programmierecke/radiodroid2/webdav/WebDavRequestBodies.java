/*
 * Ported from xueshi86/RadioDroid (GPL-3.0) and adapted to the
 * morckx/RadioDroid modern foundation.
 *
 * Original work: xueshi86 <https://github.com/xueshi86/RadioDroid>
 * RadioDroid is free software, licensed under the GNU General Public License
 * version 3 or later. See the LICENCE file in the repository root.
 */
package net.programmierecke.radiodroid2.webdav;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.BufferedSink;
import okio.Okio;
import okio.Source;

/**
 * The request bodies used by the WebDAV client.
 *
 * <p>They are written as explicit subclasses on purpose: the static
 * {@code RequestBody.create(...)} overloads were reshuffled between OkHttp
 * 4 and OkHttp 5, and this code must keep compiling against both.</p>
 */
final class WebDavRequestBodies {

    private WebDavRequestBodies() {
    }

    /** An empty body, used by PROPFIND, MKCOL and DELETE. */
    static final class Empty extends RequestBody {
        @Nullable
        @Override
        public MediaType contentType() {
            return null;
        }

        @Override
        public long contentLength() {
            return 0L;
        }

        @Override
        public void writeTo(@NonNull BufferedSink sink) {
            // Nothing to write.
        }
    }

    /** Streams a file from disk without loading it into memory. */
    static final class FromFile extends RequestBody {
        private final File file;
        private final MediaType mediaType;

        FromFile(@NonNull File file, @Nullable MediaType mediaType) {
            this.file = file;
            this.mediaType = mediaType;
        }

        @Nullable
        @Override
        public MediaType contentType() {
            return mediaType;
        }

        @Override
        public long contentLength() {
            return file.length();
        }

        @Override
        public void writeTo(@NonNull BufferedSink sink) throws IOException {
            Source source = Okio.source(file);
            try {
                sink.writeAll(source);
            } finally {
                source.close();
            }
        }
    }

    /** Streams the bytes of an in-memory buffer. */
    static final class FromBytes extends RequestBody {
        private final byte[] bytes;
        private final MediaType mediaType;

        FromBytes(@NonNull byte[] bytes, @Nullable MediaType mediaType) {
            this.bytes = bytes;
            this.mediaType = mediaType;
        }

        @Nullable
        @Override
        public MediaType contentType() {
            return mediaType;
        }

        @Override
        public long contentLength() {
            return bytes.length;
        }

        @Override
        public void writeTo(@NonNull BufferedSink sink) throws IOException {
            sink.write(bytes);
        }
    }

    /**
     * Copies an input stream into an output stream with a hard size limit.
     *
     * @return the number of bytes copied.
     * @throws IOException when the limit is exceeded or the copy fails.
     */
    static long copyLimited(@NonNull InputStream in, @NonNull OutputStream out, long limit)
            throws IOException {
        byte[] buffer = new byte[8192];
        long total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > limit) {
                throw new IOException("Payload exceeds the size limit of " + limit + " bytes");
            }
            out.write(buffer, 0, read);
        }
        out.flush();
        return total;
    }
}
