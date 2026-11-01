package net.programmierecke.radiodroid2.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import javax.net.ssl.X509TrustManager;

/**
 * The certificates of the site of Ibero 90.9 are the proof of the case that
 * made this class: the server sends the certificate of the site and the
 * root, and not the certificate of the office that signed the certificate of
 * the site. The two files of the test are that certificate of the site and
 * the certificate of the office, which the certificate of the site names.
 */
class ChainRecoveryTest {

    /** A moment in which the certificate of the site is valid: the first of November of 2026. */
    private static final Date INSIDE_THE_VALIDITY = new Date(1793491200000L);

    @Test
    void theAddressOfTheOfficeIsReadFromTheCertificate() throws Exception {
        X509Certificate leaf = leaf();

        List<String> addresses = ChainRecovery.issuerAddresses(leaf);

        assertTrue(addresses.contains("http://cacerts.rapidssl.com/RapidSSLTLSRSACAG1.crt"),
                "the place of the missing certificate is named by the certificate: " + addresses);
    }

    @Test
    void theCertificatesOfADocumentAreRead() throws Exception {
        List<X509Certificate> certificates =
                ChainRecovery.parseCertificates(resource("ibero909-leaf.pem"));

        assertEquals(1, certificates.size());
        assertTrue(certificates.get(0).getSubjectX500Principal().getName().contains("ibero909.fm"),
                "the certificate of the site is read");
    }

    @Test
    void aDocumentThatHoldsNoCertificateIsReadWithoutAnError() {
        assertTrue(ChainRecovery.parseCertificates("not a certificate".getBytes()).isEmpty());
        assertTrue(ChainRecovery.parseCertificates(null).isEmpty());
    }

    @Test
    void theWayOfTheCertificateAloneCannotBeBuilt() throws Exception {
        X509TrustManager platform = RecoveringTrustManager.platformTrustManager();

        assertFalse(ChainRecovery.validates(new X509Certificate[]{leaf()}, Collections.emptyList(),
                platform, INSIDE_THE_VALIDITY),
                "the way of the certificate of the site cannot be built without the office");
    }

    @Test
    void theWayIsBuiltWithTheMissingCertificate() throws Exception {
        X509TrustManager platform = RecoveringTrustManager.platformTrustManager();
        X509Certificate leaf = leaf();

        assertTrue(ChainRecovery.validates(new X509Certificate[]{leaf},
                        Collections.singletonList(intermediate()), platform, INSIDE_THE_VALIDITY),
                "the way of the certificate of the site ends in a certificate of the platform");
    }

    @Test
    void theOrderOfTheWayIsTheLeafAndThenTheOffice() throws Exception {
        List<X509Certificate> ordered = ChainRecovery.order(leaf(),
                Collections.singletonList(intermediate()));

        assertEquals(2, ordered.size());
        assertEquals(leaf(), ordered.get(0));
        assertEquals(intermediate(), ordered.get(1));
    }

    @Test
    void aWrongOfficeDoesNotBuildTheWay() throws Exception {
        X509TrustManager platform = RecoveringTrustManager.platformTrustManager();

        assertFalse(ChainRecovery.validates(new X509Certificate[]{leaf()},
                        Collections.singletonList(leaf()), platform, INSIDE_THE_VALIDITY),
                "the certificate of the site is not the office that signed it");
    }

    @Test
    void theLettersAreReadWithoutTheLibraryOfTheNewerPlatforms() {
        assertEquals("Hello", new String(ChainRecovery.decodeBase64("SGVsbG8=")));
        assertEquals("Hello", new String(ChainRecovery.decodeBase64("SGVsbG8=\n")));
        assertEquals(0, ChainRecovery.decodeBase64("not base64!").length);
    }

    private static X509Certificate leaf() throws Exception {
        List<X509Certificate> certificates =
                ChainRecovery.parseCertificates(resource("ibero909-leaf.pem"));
        assertNotNull(certificates);
        assertFalse(certificates.isEmpty(), "the certificate of the site is in the test");
        return certificates.get(0);
    }

    private static X509Certificate intermediate() throws Exception {
        List<X509Certificate> certificates =
                ChainRecovery.parseCertificates(resource("rapidssl-intermediate.pem"));
        assertNotNull(certificates);
        assertFalse(certificates.isEmpty(), "the certificate of the office is in the test");
        return certificates.get(0);
    }

    private static byte[] resource(String name) throws Exception {
        try (InputStream stream = ChainRecoveryTest.class.getResourceAsStream("/tls/" + name)) {
            assertNotNull(stream, "the file " + name + " is part of the test");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                bytes.write(buffer, 0, count);
            }
            return bytes.toByteArray();
        }
    }
}
