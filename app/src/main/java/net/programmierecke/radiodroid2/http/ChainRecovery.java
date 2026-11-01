package net.programmierecke.radiodroid2.http;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertPath;
import java.security.cert.CertPathValidator;
import java.security.cert.CertificateFactory;
import java.security.cert.PKIXParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.net.ssl.X509TrustManager;

/**
 * Builds the way of a certificate that a server did not send completely.
 *
 * <p>Some stations serve a web site whose server forgets the certificate of
 * the office that signed its own certificate. A browser knows that
 * certificate, because the office is known in the store of the browser, and
 * the browser builds the way anyway. A client that does not know it cannot,
 * and the site is closed to it.</p>
 *
 * <p>The certificate of the leaf names the place where the missing
 * certificate can be fetched, in the extension of the authority information
 * of the certificate. This class reads that place and asks for the
 * certificate, and then builds the way with it. The way still has to end in
 * a certificate of the store of the platform, so that a place that is not
 * known to the platform is never trusted.</p>
 *
 * <p>The class is plain Java without an Android dependency, so that it can be
 * checked in a unit test.</p>
 */
public final class ChainRecovery {

    /** The extension of the certificate that names the offices that signed it. */
    private static final String AUTHORITY_INFORMATION = "1.3.6.1.5.5.7.1.1";

    /** The way of fetching the certificate of the office that signed the leaf. */
    private static final String CERTIFICATE_ISSUER = "1.3.6.1.5.5.7.48.2";

    /** How many certificates may lie between the leaf and the office. */
    private static final int MAX_DEPTH = 8;

    private ChainRecovery() {
    }

    /**
     * The places where the certificate of the office that signed the
     * certificate can be fetched.
     *
     * @param leaf the certificate of the server
     * @return the addresses, empty when the certificate names none.
     */
    @NonNull
    public static List<String> issuerAddresses(@NonNull X509Certificate leaf) {
        List<String> addresses = new ArrayList<>();
        byte[] extension = leaf.getExtensionValue(AUTHORITY_INFORMATION);
        if (extension == null) {
            return addresses;
        }
        Der outer = new Der(extension);
        if (outer.tag() != 0x04) {
            return addresses;
        }
        Der list = outer.enter();
        if (list.tag() != 0x30) {
            return addresses;
        }
        list = list.enter();
        while (list.hasMore()) {
            Der access = list.enter();
            if (!access.hasMore()) {
                continue;
            }
            if (access.tag() != 0x06) {
                continue;
            }
            String method = access.objectIdentifier();
            if (!access.hasMore()) {
                continue;
            }
            if (access.tag() != 0x86) {
                access.enter();
                continue;
            }
            byte[] text = access.content();
            String address = new String(text, StandardCharsets.US_ASCII).trim();
            if (CERTIFICATE_ISSUER.equals(method) && !address.isEmpty()
                    && !addresses.contains(address)) {
                addresses.add(address);
            }
        }
        return addresses;
    }

    /**
     * Reads the certificates of a document that holds them.
     *
     * <p>The document may hold them in the text form of the standard of the
     * network, or in the form of the standard of the certificates.</p>
     *
     * @param bytes the document
     * @return the certificates, empty when the document holds none.
     */
    @NonNull
    public static List<X509Certificate> parseCertificates(@Nullable byte[] bytes) {
        List<X509Certificate> certificates = new ArrayList<>();
        if (bytes == null || bytes.length == 0) {
            return certificates;
        }
        try {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            String text = new String(bytes, StandardCharsets.US_ASCII);
            StringBuilder body = new StringBuilder();
            int index = text.indexOf("-----BEGIN CERTIFICATE-----");
            while (index >= 0) {
                int end = text.indexOf("-----END CERTIFICATE-----", index);
                if (end < 0) {
                    break;
                }
                body.append(text, index + "-----BEGIN CERTIFICATE-----".length(),
                        end).append('\n');
                index = text.indexOf("-----BEGIN CERTIFICATE-----", end);
            }
            if (body.length() > 0) {
                byte[] decoded = decodeBase64(body.toString());
                for (java.security.cert.Certificate certificate
                        : factory.generateCertificates(new ByteArrayInputStream(decoded))) {
                    if (certificate instanceof X509Certificate) {
                        certificates.add((X509Certificate) certificate);
                    }
                }
                return certificates;
            }
            for (java.security.cert.Certificate certificate
                    : factory.generateCertificates(new ByteArrayInputStream(bytes))) {
                if (certificate instanceof X509Certificate) {
                    certificates.add((X509Certificate) certificate);
                }
            }
        } catch (Exception unreadable) {
            return certificates;
        }
        return certificates;
    }

    /**
     * Whether the way of the certificate can be built with the certificates
     * that are at hand.
     *
     * @param chain    the certificates that the server sent, the leaf first
     * @param extra    the certificates that were fetched
     * @param platform the trust of the platform
     * @param date     the moment of the check, null for the moment of now
     * @return true when the way ends in a certificate of the platform.
     */
    public static boolean validates(@NonNull X509Certificate[] chain, @NonNull List<X509Certificate> extra,
                                    @NonNull X509TrustManager platform, @Nullable Date date) {
        if (chain == null || chain.length == 0) {
            return false;
        }
        List<X509Certificate> pool = new ArrayList<>();
        for (int i = 1; i < chain.length; i++) {
            pool.add(chain[i]);
        }
        pool.addAll(extra);
        List<X509Certificate> ordered = order(chain[0], pool);
        if (ordered.size() < 2) {
            return false;
        }
        try {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            CertPath path = factory.generateCertPath(ordered);
            Set<TrustAnchor> anchors = new LinkedHashSet<>();
            for (X509Certificate certificate : platform.getAcceptedIssuers()) {
                try {
                    anchors.add(new TrustAnchor(certificate, null));
                } catch (Exception unusable) {
                    // A certificate that cannot be an anchor is not needed,
                    // because the others build the way.
                }
            }
            if (anchors.isEmpty()) {
                return false;
            }
            PKIXParameters parameters = new PKIXParameters(anchors);
            parameters.setRevocationEnabled(false);
            if (date != null) {
                parameters.setDate(date);
            }
            CertPathValidator.getInstance("PKIX").validate(path, parameters);
            return true;
        } catch (Exception invalid) {
            return false;
        }
    }

    /**
     * Puts the certificates in the order of the way: the leaf first, then the
     * office that signed it, and so on.
     *
     * @param leaf the certificate of the server
     * @param pool the certificates that may lie between the leaf and the office
     * @return the way without the certificate that signs itself.
     */
    @NonNull
    static List<X509Certificate> order(@NonNull X509Certificate leaf,
                                       @NonNull Collection<X509Certificate> pool) {
        List<X509Certificate> ordered = new ArrayList<>();
        ordered.add(leaf);
        Set<X509Certificate> remaining = new LinkedHashSet<>(pool);
        X509Certificate current = leaf;
        for (int step = 0; step < MAX_DEPTH && !remaining.isEmpty(); step++) {
            X509Certificate issuer = issuerOf(current, remaining);
            if (issuer == null) {
                break;
            }
            if (issuer.getSubjectX500Principal().equals(issuer.getIssuerX500Principal())) {
                // A certificate that signs itself is the end of the way, and
                // the store of the platform has to know it.
                break;
            }
            ordered.add(issuer);
            remaining.remove(issuer);
            current = issuer;
        }
        return ordered;
    }

    /**
     * The certificate of the pool that signed the given certificate.
     */
    @Nullable
    private static X509Certificate issuerOf(@NonNull X509Certificate certificate,
                                            @NonNull Collection<X509Certificate> pool) {
        for (X509Certificate candidate : pool) {
            if (!candidate.getSubjectX500Principal().equals(certificate.getIssuerX500Principal())) {
                continue;
            }
            try {
                certificate.verify(candidate.getPublicKey());
                return candidate;
            } catch (Exception notTheOffice) {
                // Another certificate of the pool may be the office.
            }
        }
        return null;
    }

    /**
     * Reads the letters of the text form of the standard of the certificates.
     *
     * <p>The app runs on platforms that do not know {@code java.util.Base64},
     * and the class must stay plain Java for the test, so the letters are
     * read here.</p>
     *
     * @param text the letters
     * @return the bytes, empty when the letters are not in the standard.
     */
    @NonNull
    static byte[] decodeBase64(@NonNull String text) {
        int[] table = new int[128];
        for (int i = 0; i < table.length; i++) {
            table[i] = -1;
        }
        String letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        for (int i = 0; i < letters.length(); i++) {
            table[letters.charAt(i)] = i;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int value = 0;
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            char letter = text.charAt(i);
            if (letter == '=' || letter == '\n' || letter == '\r' || letter == ' '
                    || letter == '\t') {
                continue;
            }
            if (letter > 127 || table[letter] < 0) {
                return new byte[0];
            }
            value = (value << 6) | table[letter];
            count++;
            if (count == 4) {
                bytes.write((value >> 16) & 0xff);
                bytes.write((value >> 8) & 0xff);
                bytes.write(value & 0xff);
                value = 0;
                count = 0;
            }
        }
        if (count == 2) {
            bytes.write((value >> 4) & 0xff);
        } else if (count == 3) {
            bytes.write((value >> 10) & 0xff);
            bytes.write((value >> 2) & 0xff);
        }
        return bytes.toByteArray();
    }

    /**
     * A small reader of the encoding of the certificates.
     */
    private static final class Der {
        private final byte[] data;
        private int position;

        Der(byte[] data) {
            this.data = data;
        }

        boolean hasMore() {
            return position < data.length;
        }

        int tag() {
            return data[position] & 0xff;
        }

        byte[] content() {
            int length = length();
            byte[] value = new byte[length];
            System.arraycopy(data, position, value, 0, length);
            position += length;
            return value;
        }

        /**
         * Reads one part and returns a reader over its content.
         */
        Der enter() {
            int length = length();
            byte[] value = new byte[length];
            System.arraycopy(data, position, value, 0, length);
            position += length;
            return new Der(value);
        }

        private int length() {
            position++;
            int first = data[position++] & 0xff;
            if (first < 0x80) {
                return first;
            }
            int count = first & 0x7f;
            int length = 0;
            for (int i = 0; i < count && position < data.length; i++) {
                length = (length << 8) | (data[position++] & 0xff);
            }
            return length;
        }

        String objectIdentifier() {
            byte[] value = content();
            if (value.length == 0) {
                return "";
            }
            StringBuilder text = new StringBuilder();
            int first = value[0] & 0xff;
            text.append(first / 40).append('.').append(first % 40);
            long part = 0;
            for (int i = 1; i < value.length; i++) {
                int current = value[i] & 0xff;
                part = (part << 7) | (current & 0x7f);
                if ((current & 0x80) == 0) {
                    text.append('.').append(part);
                    part = 0;
                }
            }
            return text.toString();
        }
    }
}
