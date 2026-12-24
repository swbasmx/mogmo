#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p certs ../app/src/debug/res/raw
openssl req -x509 -newkey rsa:2048 -nodes \
  -keyout certs/dev-key.pem \
  -out certs/dev-cert.pem \
  -days 825 \
  -subj '/CN=127.0.0.1/O=Mogmo Dev' \
  -addext 'subjectAltName=DNS:localhost,IP:127.0.0.1,IP:10.0.2.2' \
  -addext 'basicConstraints=critical,CA:TRUE'
cp certs/dev-cert.pem ../app/src/debug/res/raw/mogmo_dev_cert.pem
echo 'Certificado de desarrollo generado y copiado a la app debug.'
