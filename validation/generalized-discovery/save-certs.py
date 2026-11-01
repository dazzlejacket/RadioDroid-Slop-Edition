import ssl, urllib.request, os
root = r'''C:\Users\grego\Documents\Codex Projects\RadioDroid\radiodroid-modern'''
folder = os.path.join(root, 'app', 'src', 'test', 'resources', 'tls')
os.makedirs(folder, exist_ok=True)
leaf = ssl.get_server_certificate(('ibero909.fm', 443))
with open(os.path.join(folder, 'ibero909-leaf.pem'), 'w', encoding='ascii', newline='\n') as f:
    f.write(leaf)
raw = urllib.request.urlopen('http://cacerts.rapidssl.com/RapidSSLTLSRSACAG1.crt', timeout=30).read()
print('intermediate bytes', len(raw), 'pem' if b'-----BEGIN' in raw else 'der')
from cryptography import x509
cert = x509.load_der_x509_certificate(raw) if b'-----BEGIN' not in raw else None
if cert is not None:
    pem = cert.public_bytes(__import__('cryptography.hazmat.primitives.serialization', fromlist=['Encoding']).Encoding.PEM).decode('ascii')
else:
    pem = raw.decode('ascii')
with open(os.path.join(folder, 'rapidssl-intermediate.pem'), 'w', encoding='ascii', newline='\n') as f:
    f.write(pem)
print('written to', folder)