# Mogmo sync server (local)

Servidor local con **SQLite**, autenticación por correo y snapshots versionados.
No usa dependencias externas: requiere Node.js 22+.

## Arrancar

```bash
cd server
cp .env.example .env
node --env-file=.env server.mjs
```

En `DEV_MODE=1`, el código de acceso se imprime en la consola y también vuelve
en la respuesta `devCode` para poder probar sin proveedor de correo.

HTTPS local usa `certs/dev-cert.pem` y `certs/dev-key.pem`. El certificado de
desarrollo se copia a la app debug en `app/src/debug/res/raw/mogmo_dev_cert.pem`.

## Android físico

```bash
adb reverse tcp:8787 tcp:8787
```

La app debug apunta a `https://127.0.0.1:8787`.

## API

- `POST /api/auth/request-code` `{ email }`
- `POST /api/auth/verify` `{ email, code }` -> `{ token }`
- `GET /api/sync` (Bearer)
- `PUT /api/sync` `{ baseRevision, deviceId, payload }` (Bearer)
- `GET /api/sync/revisions` (Bearer)
- `GET /api/sync/revisions/:revision` (Bearer)
- `POST /api/auth/logout` (Bearer)
- `GET /api/health`

Cada guardado crea una revisión nueva; las anteriores no se sobrescriben.
Los códigos y tokens se guardan hasheados. Todo el tráfico local usa HTTPS.

## Backup

```bash
cd server
node backup.mjs
```

Esto escribe una copia consistente en `backups/`.

## Vercel

Vercel no conserva un archivo SQLite entre invocaciones. Para producción hay
que usar **Turso/libSQL** o un servidor con disco persistente (Fly.io, Railway,
VPS) y Litestream. El esquema y la API son compatibles; falta el adaptador de
producción.
