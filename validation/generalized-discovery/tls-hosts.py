"""Does the site of a station serve a chain that a client can build?

A station that serves the leaf certificate and the root, but not the
intermediate that signed the leaf, cannot be read by a client that does not
know that intermediate. This script reads several hosts of the same station
and says which of them send a chain that can be built.
"""

import socket
import ssl
import sys

from cryptography import x509


def subjects(certificates):
    names = []
    for certificate in certificates:
        raw = certificate.public_bytes() if hasattr(certificate, "public_bytes") else certificate
        parsed = x509.load_der_x509_certificate(raw)
        names.append(parsed.subject.rfc4514_string())
    return names


def check(host):
    print("== " + host)
    try:
        addresses = sorted({info[4][0] for info in socket.getaddrinfo(host, 443, proto=socket.IPPROTO_TCP)})
        print("   addresses: " + ", ".join(addresses))
    except Exception as failure:  # noqa: BLE001 - the point is to see it
        print("   addresses: none (" + str(failure) + ")")
        return
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_CLIENT)
    context.check_hostname = False
    context.verify_mode = ssl.CERT_NONE
    try:
        with socket.create_connection((host, 443), timeout=20) as raw:
            with context.wrap_socket(raw, server_hostname=host) as tls:
                chain = subjects(tls.get_unverified_chain())
        print("   chain sent: " + " | ".join(chain))
    except Exception as failure:  # noqa: BLE001 - the point is to see it
        print("   handshake failed: " + str(failure))
        return
    try:
        context = ssl.create_default_context()
        with socket.create_connection((host, 443), timeout=20) as raw:
            with context.wrap_socket(raw, server_hostname=host) as tls:
                print("   store of the system built the path: yes")
    except Exception as failure:  # noqa: BLE001 - the point is to see it
        print("   store of the system built the path: no (" + type(failure).__name__ + ")")


def main():
    for host in sys.argv[1:] or ["ibero909.fm"]:
        check(host)


if __name__ == "__main__":
    main()
