package net.programmierecke.radiodroid2.http;

import androidx.annotation.NonNull;

import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * The trust of the platform, and a trust that can close a gap in a chain.
 *
 * <p>Some stations serve a site whose server does not send the certificate
 * of the office that signed its own certificate. The trust of the platform
 * cannot build the way of such a server and says so. This trust asks first
 * the trust of the platform, and when that one fails, it asks for the
 * missing certificate at the place that the certificate of the server names,
 * and builds the way with it. The way still has to end in a certificate of
 * the platform, so that nothing is trusted that the platform does not know.
 * </p>
 *
 * <p>Only the lookup of the songs of a station uses this trust. The client
 * that plays the stream, the client of the scrobbler and the client of the
 * service of the channels keep the trust of the platform alone.</p>
 */
public final class RecoveringTrustManager implements X509TrustManager {

    /** How many places may be asked for a missing certificate in one handshake. */
    private static final int MAX_PLACES = 2;

    /** How many certificates may be fetched in one handshake. */
    private static final int MAX_CERTIFICATES = 8;

    /**
     * The place where a missing certificate is fetched.
     */
    public interface CertificateSource {
        /**
         * Reads the certificates at a place.
         *
         * @param address the address of the place
         * @return the certificates, empty when the place holds none.
         */
        @NonNull
        List<X509Certificate> fetch(@NonNull String address);
    }

    private final X509TrustManager platform;
    private final CertificateSource source;

    /**
     * A trust that can close a gap in a chain.
     *
     * @param platform the trust of the platform
     * @param source   the place where a missing certificate is fetched
     */
    public RecoveringTrustManager(@NonNull X509TrustManager platform, @NonNull CertificateSource source) {
        this.platform = platform;
        this.source = source;
    }

    @Override
    public void checkServerTrusted(@NonNull X509Certificate[] chain, @NonNull String authType)
            throws java.security.cert.CertificateException {
        try {
            platform.checkServerTrusted(chain, authType);
            return;
        } catch (java.security.cert.CertificateException incomplete) {
            if (chain == null || chain.length == 0) {
                throw incomplete;
            }
            List<X509Certificate> fetched = new ArrayList<>();
            int places = 0;
            for (String address : ChainRecovery.issuerAddresses(chain[0])) {
                if (places >= MAX_PLACES || fetched.size() >= MAX_CERTIFICATES) {
                    break;
                }
                places++;
                try {
                    fetched.addAll(source.fetch(address));
                } catch (Exception unreachable) {
                    // The place of the certificate could not be read. The
                    // chain stays incomplete, and the handshake fails as it
                    // would without this trust.
                }
            }
            if (!fetched.isEmpty() && ChainRecovery.validates(chain, fetched, platform, null)) {
                return;
            }
            throw incomplete;
        }
    }

    @Override
    public void checkClientTrusted(@NonNull X509Certificate[] chain, @NonNull String authType)
            throws java.security.cert.CertificateException {
        platform.checkClientTrusted(chain, authType);
    }

    @Override
    public X509Certificate[] getAcceptedIssuers() {
        return platform.getAcceptedIssuers();
    }

    /**
     * The trust of the platform.
     *
     * @return the trust that the system uses.
     * @throws GeneralSecurityException when the platform has no trust.
     */
    @NonNull
    public static X509TrustManager platformTrustManager() throws GeneralSecurityException {
        TrustManagerFactory factory =
                TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init((KeyStore) null);
        for (TrustManager manager : factory.getTrustManagers()) {
            if (manager instanceof X509TrustManager) {
                return (X509TrustManager) manager;
            }
        }
        throw new GeneralSecurityException("The platform has no trust for the certificates of the web.");
    }
}
