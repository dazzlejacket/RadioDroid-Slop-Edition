import javax.net.ssl.*;
import java.io.*;
import java.security.cert.X509Certificate;

/** What does the JVM see when it asks the site of the station for its page? */
public class Tls {
    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "ibero909.fm";
        try {
            SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
            SSLSocket socket = (SSLSocket) factory.createSocket(host, 443);
            socket.startHandshake();
            System.out.println("handshake ok: " + socket.getSession().getPeerCertificates().length
                    + " certificates sent");
            for (java.security.cert.Certificate certificate : socket.getSession().getPeerCertificates()) {
                X509Certificate x509 = (X509Certificate) certificate;
                System.out.println("  subject: " + x509.getSubjectDN());
                System.out.println("    from " + x509.getNotBefore() + " until " + x509.getNotAfter());
            }
            socket.close();
        } catch (Exception failure) {
            System.out.println("handshake failed: " + failure);
            Throwable cause = failure.getCause();
            while (cause != null) {
                System.out.println("  cause: " + cause);
                cause = cause.getCause();
            }
        }
    }
}
