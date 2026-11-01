package net.programmierecke.radiodroid2.http;

import androidx.annotation.NonNull;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLConnection;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads the certificate of an office at the place that a certificate names.
 *
 * <p>The certificate of a server names the place where the certificate of
 * the office that signed it can be fetched, and the office keeps that
 * certificate in the form of a file. This reader fetches that file, with the
 * same care that the lookup of the songs of a station uses: only a place of
 * the world of the internet, only a small document, and only for a short
 * time.</p>
 */
public final class AiaCertificateSource implements RecoveringTrustManager.CertificateSource {

    /** How large a document with a certificate may be. */
    private static final int MAX_BYTES = 65536;

    /** How long a place may take, in milliseconds. */
    private static final int TIMEOUT_MILLIS = 4000;

    /** How long a fetched certificate may be kept, in milliseconds. */
    private static final long FRESH_MILLIS = 60 * 60 * 1000L;

    /**
     * The rule that says which addresses may be asked.
     */
    public interface AddressGuard {
        /**
         * Whether the address may be asked.
         *
         * @param address the address of the place
         * @return true when the place may be asked.
         */
        boolean allowed(@NonNull InetAddress address);
    }

    /**
     * A certificate that was fetched, and the moment it was fetched.
     */
    private static final class Cached {
        final List<X509Certificate> certificates;
        final long fetchedAt;

        Cached(List<X509Certificate> certificates, long fetchedAt) {
            this.certificates = certificates;
            this.fetchedAt = fetchedAt;
        }
    }

    private final AddressGuard guard;
    private final Map<String, Cached> cache = new LinkedHashMap<>();

    /**
     * A reader of the certificate of an office.
     *
     * @param guard the rule that says which addresses may be asked
     */
    public AiaCertificateSource(@NonNull AddressGuard guard) {
        this.guard = guard;
    }

    /**
     * Reads the certificates at a place.
     *
     * @param address the address of the place
     * @return the certificates, empty when the place holds none.
     */
    @NonNull
    public List<X509Certificate> fetch(@NonNull String address) {        long now = System.currentTimeMillis();
        Cached cached = cache.get(address);
        if (cached != null && now - cached.fetchedAt < FRESH_MILLIS) {
            return cached.certificates;
        }
        List<X509Certificate> certificates = read(address);
        if (cache.size() >= 32) {
            cache.remove(cache.keySet().iterator().next());
        }
        cache.put(address, new Cached(certificates, now));
        return certificates;
    }

    /**
     * Reads a place and the certificates in it.
     */
    @NonNull
    private List<X509Certificate> read(@NonNull String address) {
        List<X509Certificate> empty = new ArrayList<>();
        URL url;
        try {
            url = new URL(address);
        } catch (Exception malformed) {
            return empty;
        }
        String protocol = url.getProtocol() == null ? "" : url.getProtocol().toLowerCase(Locale.ROOT);
        if (!"http".equals(protocol) && !"https".equals(protocol)) {
            return empty;
        }
        if (url.getUserInfo() != null) {
            return empty;
        }
        String host = url.getHost();
        if (host == null || host.isEmpty()) {
            return empty;
        }
        try {
            for (InetAddress addressOfHost : InetAddress.getAllByName(host)) {
                if (!guard.allowed(addressOfHost)) {
                    return empty;
                }
            }
        } catch (Exception unknown) {
            return empty;
        }
        try {
            URLConnection connection = url.openConnection();
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/pkix-cert, application/pkcs7-mime, */*");
            connection.setRequestProperty("User-Agent", "RadioDroid2");
            if (connection instanceof HttpURLConnection) {
                HttpURLConnection http = (HttpURLConnection) connection;
                http.setInstanceFollowRedirects(false);
                int status = http.getResponseCode();
                if (status < 200 || status >= 300) {
                    return empty;
                }
            }
            try (InputStream stream = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int count;
                while ((count = stream.read(buffer)) != -1) {
                    if (bytes.size() + count > MAX_BYTES) {
                        return empty;
                    }
                    bytes.write(buffer, 0, count);
                }
                return ChainRecovery.parseCertificates(bytes.toByteArray());
            }
        } catch (Exception unreachable) {
            return empty;
        }
    }
}
