"""What chain does the site of a station send, and can it be built?

The site of Ibero 90.9 sends the leaf certificate and the root, but not the
intermediate that signed the leaf. A browser that knows the intermediate from
its own store builds the path anyway, a JVM that does not know it cannot.

The script prints the certificates that the server sends and tries to build
the path with the certificates of the store of the operating system, so that
the two ways of reading the site can be compared.
"""

import socket
import ssl
import sys

from cryptography import x509


def chain_of(host, port=443):
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_CLIENT)
    context.check_hostname = False
    context.verify_mode = ssl.CERT_NONE
    with socket.create_connection((host, port), timeout=20) as raw:
        with context.wrap_socket(raw, server_hostname=host) as tls:
            return tls.get_unverified_chain()


def main():
    hosts = sys.argv[1:] or ["ibero909.fm"]
    for host in hosts:
        print("== " + host)
        try:
            certificates = chain_of(host)
        except Exception as failure:  # noqa: BLE001 - the point is to see it
            print("  handshake failed: " + str(failure))
            continue
        print("  certificates sent by the server: " + str(len(certificates)))
        for index, certificate in enumerate(certificates):
            raw = certificate.public_bytes() if hasattr(certificate, "public_bytes") else certificate
            parsed = x509.load_der_x509_certificate(raw)
            print("   ", index, "subject:", parsed.subject.rfc4514_string())
            print("      issuer: ", parsed.issuer.rfc4514_string())
            print("      valid:  ", parsed.not_valid_before_utc, "->", parsed.not_valid_after_utc)
            try:
                for entry in parsed.extensions:
                    if entry.oid.dotted_string == "1.3.6.1.5.5.7.1.1":
                        print("      aia:    ", entry.value)
            except Exception:  # noqa: BLE001 - the extension is optional
                pass
        # The chain that the store of the operating system knows.
        try:
            context = ssl.create_default_context()
            with socket.create_connection((host, 443), timeout=20) as raw:
                with context.wrap_socket(raw, server_hostname=host) as tls:
                    print("  store of the system built the path: yes")
        except Exception as failure:  # noqa: BLE001 - the point is to see it
            print("  store of the system built the path: no (" + str(failure) + ")")


if __name__ == "__main__":
    main()
