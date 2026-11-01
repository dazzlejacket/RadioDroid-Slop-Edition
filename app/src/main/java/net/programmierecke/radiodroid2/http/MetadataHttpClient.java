package net.programmierecke.radiodroid2.http;

import androidx.annotation.NonNull;

import java.net.InetAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import okhttp3.Dns;
import okhttp3.OkHttpClient;

/**
 * The client that the lookup of the name of a song uses.
 *
 * <p>The client of the stream, the client of the scrobbler and the client of
 * the service of the channels are the client of the app. The lookup of the
 * name of a song is another one, because it reads places that the app did
 * not write and that may name an address of the house of the user:</p>
 *
 * <ul>
 * <li>It asks no address of a private network.</li>
 * <li>It keeps no cookie and sends no credential of the app.</li>
 * <li>It follows no address that it did not ask for.</li>
 * <li>It reads a small document and gives up quickly.</li>
 * <li>It may read a site whose server does not send the whole chain of its
 * certificate, by asking for the missing certificate at the place that the
 * certificate names.</li>
 * </ul>
 */
public final class MetadataHttpClient {

    private MetadataHttpClient() {
    }

    /**
     * Builds the client of the lookup.
     *
     * @param shared the client of the app, whose settings are kept
     * @return the client of the lookup.
     */
    @NonNull
    public static OkHttpClient build(@NonNull OkHttpClient shared) {
        // A separate pool forces the guarded DNS lookup even if playback already connected to a LAN IP.
        // Redirects and proxies cannot bypass address validation. No playback credentials/cookies are copied.
        OkHttpClient.Builder builder = shared.newBuilder()
                .connectionPool(new okhttp3.ConnectionPool())
                .proxy(Proxy.NO_PROXY)
                .cookieJar(okhttp3.CookieJar.NO_COOKIES)
                .authenticator(okhttp3.Authenticator.NONE)
                .proxyAuthenticator(okhttp3.Authenticator.NONE)
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .connectTimeout(6, TimeUnit.SECONDS).readTimeout(6, TimeUnit.SECONDS)
                .callTimeout(12, TimeUnit.SECONDS)
                .dns(host -> {
                    List<InetAddress> addresses = Dns.SYSTEM.lookup(host);
                    for (InetAddress address : addresses) {
                        if (!NetworkGuard.publicAddress(address)) {
                            throw new UnknownHostException("Non-public metadata destination");
                        }
                    }
                    return addresses;
                });
        applyRecoveringTrust(builder);
        return builder.build();
    }

    /**
     * Lets the lookup read a site whose server does not send the whole chain
     * of its certificate.
     *
     * <p>The trust of the platform is asked first. Only when it cannot build
     * the way of the certificate of the server, the missing certificate is
     * asked for at the place that the certificate names, and the way is built
     * again. The way still has to end in a certificate of the platform, so
     * that nothing is trusted that the platform does not know.</p>
     */
    private static void applyRecoveringTrust(OkHttpClient.Builder builder) {
        try {
            X509TrustManager platform = RecoveringTrustManager.platformTrustManager();
            RecoveringTrustManager trust = new RecoveringTrustManager(platform,
                    new AiaCertificateSource(NetworkGuard::publicAddress));
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[]{trust}, null);
            builder.sslSocketFactory(context.getSocketFactory(), trust);
        } catch (Exception unavailable) {
            // The trust of the platform stays in use.
        }
    }
}
