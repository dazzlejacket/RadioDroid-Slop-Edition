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
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;

import okhttp3.Credentials;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * A small WebDAV client that speaks only the verbs the backup needs:
 * PROPFIND (check), MKCOL (create the folder), PUT (upload), GET (download)
 * and DELETE (remove).
 *
 * <p>The remote file name is restricted to the known backup files, so a
 * corrupted preference cannot be used to read or overwrite an arbitrary file
 * on the server.</p>
 */
public final class WebDavClient {

    private static final String TAG = "WebDavClient";

    private static final MediaType OCTET_STREAM = MediaType.parse("application/octet-stream");

    /** Hard limit for a downloaded backup file. */
    public static final long MAX_DOWNLOAD_BYTES = 64L * 1024L * 1024L;

    private final WebDavSettings settings;
    private final OkHttpClient client;

    public WebDavClient(@NonNull WebDavSettings settings) {
        this(settings, defaultClient());
    }

    public WebDavClient(@NonNull WebDavSettings settings, @NonNull OkHttpClient client) {
        if (settings == null) {
            throw new IllegalArgumentException("Missing settings");
        }
        this.settings = settings;
        this.client = client;
    }

    @NonNull
    private static OkHttpClient defaultClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .followRedirects(false)
                .build();
    }

    /**
     * Verifies that the server is reachable, the credentials are accepted and
     * the backup folder exists. A missing folder is created and re-checked.
     */
    public void ensureConnection() throws WebDavException {
        Response response = null;
        try {
            response = propfind();
            int code = response.code();
            if (code == 404 || code == 409) {
                response.close();
                response = null;
                ensureDirectory();
                response = propfind();
            }
            requireSuccess(response);
        } catch (IOException e) {
            throw network(e);
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    /** Uploads a local file under the given backup file name. */
    public void upload(@NonNull WebDavBackupType type, @NonNull File file) throws WebDavException {
        if (!file.isFile()) {
            throw new WebDavException(WebDavException.Kind.INVALID_DATA, "Upload file unavailable");
        }
        Response response = null;
        try {
            response = executePut(type, file);
            if (response.code() == 409) {
                // The folder vanished between the check and the upload.
                response.close();
                response = null;
                ensureDirectory();
                response = executePut(type, file);
            }
            requireSuccess(response);
        } catch (IOException e) {
            throw network(e);
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    /** Uploads raw bytes under the given backup file name. */
    public void upload(@NonNull WebDavBackupType type, @NonNull byte[] payload) throws WebDavException {
        Response response = null;
        try {
            response = executePut(type, payload);
            if (response.code() == 409) {
                response.close();
                response = null;
                ensureDirectory();
                response = executePut(type, payload);
            }
            requireSuccess(response);
        } catch (IOException e) {
            throw network(e);
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    /**
     * Downloads a backup file into {@code directory}.
     *
     * @return the temporary file that holds the payload.
     */
    @NonNull
    public File download(@NonNull WebDavBackupType type, @NonNull File directory) throws WebDavException {
        if (!directory.exists() && !directory.mkdirs()) {
            throw new WebDavException(WebDavException.Kind.INVALID_DATA, "Download directory unavailable");
        }

        File target;
        try {
            target = File.createTempFile("webdav_", ".tmp", directory);
        } catch (IOException e) {
            throw network(e);
        }

        Response response = null;
        try {
            Request request = authenticated(new Request.Builder().url(fileUrl(type)).get()).build();
            response = client.newCall(request).execute();
            requireSuccess(response);
            if (response.body() == null) {
                throw new WebDavException(WebDavException.Kind.INVALID_DATA, "Empty response");
            }
            if (response.body().contentLength() > MAX_DOWNLOAD_BYTES) {
                throw new WebDavException(WebDavException.Kind.TOO_LARGE, "Remote file is too large");
            }
            try (InputStream input = response.body().byteStream();
                 OutputStream output = new FileOutputStream(target)) {
                WebDavRequestBodies.copyLimited(input, output, MAX_DOWNLOAD_BYTES);
            }
            if (target.length() == 0) {
                throw new WebDavException(WebDavException.Kind.INVALID_DATA, "Empty file");
            }
            return target;
        } catch (WebDavException e) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            throw e;
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            throw network(e);
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    /** Removes a backup file from the server. */
    public void delete(@NonNull WebDavBackupType type) throws WebDavException {
        Response response = null;
        try {
            Request request = authenticated(new Request.Builder().url(fileUrl(type)).delete()).build();
            response = client.newCall(request).execute();
            // 404 means it is already gone, which is the desired end state.
            if (response.code() == 404) {
                return;
            }
            requireSuccess(response);
        } catch (IOException e) {
            throw network(e);
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    @Nullable
    private Response propfind() throws IOException {
        Request request = authenticated(new Request.Builder()
                .url(settings.getBaseUrl())
                .method("PROPFIND", new WebDavRequestBodies.Empty())
                .header("Depth", "0")).build();
        return client.newCall(request).execute();
    }

    @NonNull
    private Response executePut(@NonNull WebDavBackupType type, @NonNull File file) throws IOException {
        Request request = authenticated(new Request.Builder()
                .url(fileUrl(type))
                .put(new WebDavRequestBodies.FromFile(file, OCTET_STREAM))).build();
        return client.newCall(request).execute();
    }

    @NonNull
    private Response executePut(@NonNull WebDavBackupType type, @NonNull byte[] payload) throws IOException {
        Request request = authenticated(new Request.Builder()
                .url(fileUrl(type))
                .put(new WebDavRequestBodies.FromBytes(payload, OCTET_STREAM))).build();
        return client.newCall(request).execute();
    }

    /**
     * Creates the configured folder, segment by segment.
     *
     * <p>Most WebDAV servers answer 405 "method not allowed" when the
     * collection already exists, which is not an error for us.</p>
     */
    private void ensureDirectory() throws WebDavException {
        HttpUrl base = HttpUrl.parse(settings.getBaseUrl());
        if (base == null) {
            throw new WebDavException(WebDavException.Kind.INVALID_DATA, "Invalid WebDAV URL");
        }
        StringBuilder path = new StringBuilder("/");
        Response response = null;
        try {
            for (String segment : base.pathSegments()) {
                if (segment == null || segment.isEmpty()) {
                    continue;
                }
                path.append(segment).append('/');
                HttpUrl target = base.newBuilder().encodedPath(path.toString()).build();
                Request request = authenticated(new Request.Builder()
                        .url(target)
                        .method("MKCOL", new WebDavRequestBodies.Empty())).build();
                response = client.newCall(request).execute();
                int code = response.code();
                response.close();
                response = null;

                if (code == 200 || code == 201 || code == 405 || code == 301) {
                    continue;
                }
                if (code == 401) {
                    throw new WebDavException(WebDavException.Kind.AUTHENTICATION, "WebDAV authentication failed");
                }
                if (code == 403) {
                    throw new WebDavException(WebDavException.Kind.PERMISSION, "WebDAV permission denied");
                }
                throw new WebDavException(WebDavException.Kind.PROTOCOL, "WebDAV directory creation is not supported");
            }
        } catch (IOException e) {
            throw network(e);
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    @NonNull
    private Request.Builder authenticated(@NonNull Request.Builder builder) {
        return builder.header("Authorization", Credentials.basic(settings.getUsername(), settings.getPassword()));
    }

    /**
     * The remote URL of a backup file.
     *
     * <p>Only the known backup file names are allowed, which turns this into
     * the allow-list of the whole client.</p>
     */
    @NonNull
    private String fileUrl(@NonNull WebDavBackupType type) {
        return settings.getBaseUrl() + type.getFileName();
    }

    private void requireSuccess(@NonNull Response response) throws WebDavException {
        int code = response.code();
        if (code >= 200 && code < 300) {
            return;
        }
        if (code == 401) {
            throw new WebDavException(WebDavException.Kind.AUTHENTICATION, "WebDAV authentication failed");
        }
        if (code == 403) {
            throw new WebDavException(WebDavException.Kind.PERMISSION, "WebDAV permission denied");
        }
        if (code == 404 || code == 409) {
            throw new WebDavException(WebDavException.Kind.NOT_FOUND, "WebDAV location not found");
        }
        if (code == 405 || code == 501) {
            throw new WebDavException(WebDavException.Kind.PROTOCOL, "WebDAV method is not supported");
        }
        if (code >= 300 && code < 400) {
            throw new WebDavException(WebDavException.Kind.PROTOCOL, "WebDAV redirect is not supported");
        }
        throw new WebDavException(WebDavException.Kind.NETWORK, "WebDAV request failed: " + code);
    }

    @NonNull
    private WebDavException network(@NonNull IOException e) {
        return new WebDavException(WebDavException.Kind.NETWORK,
                e instanceof SocketTimeoutException ? "WebDAV request timed out" : "WebDAV network request failed",
                e);
    }
}
