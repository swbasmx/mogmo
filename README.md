# Mogmo — Control de deudas, inversiones y metas de ahorro

App Android para llevar tus cuentas de **deuda**, **inversión** y **meta de ahorro**.
Funciona local-first: guarda primero en SQLite del teléfono y, si activas la
sincronización, respalda snapshots versionados en el servidor.

## Funciones

- **Deudas:** deuda nueva, pagos, saldo pendiente y porcentaje pagado.
- **Inversiones:** inversión, gastos, gastos extra, ingresos opcionales, ROI y gráficas.
- **Metas de ahorro:** objetivo, fecha límite, aportes, retiros y progreso.
- **Movimientos:** fecha, concepto, subcategoría, monto y nota.
- **Imagen o icono por cuenta:** galería, cámara, más de 20 iconos y vista grande.
- **Excel por cuenta:** exportación `.xlsx`.
- **Importación CSV:** deudas e inversiones.
- **Temas:** claro/oscuro, acentos y español/inglés.
- **Sincronización opcional:** registro solo con correo, código OTP y snapshots
  versionados. La app sigue funcionando sin conexión.

## Sincronización local

El servidor de desarrollo está en `server/` y usa Node.js + SQLite:

```bash
bash server/start-local.sh
```

El script genera un certificado HTTPS local y copia su parte pública a los
recursos de la variante debug. Hazlo **antes** de compilar la APK debug. El
certificado de cada máquina es distinto; la APK generada en GitHub Actions
confía en el certificado generado por ese job, no en el de tu PC. Para probar
la sincronización con tu servidor local, compila la APK debug después de
generar el certificado en tu propia máquina.

Para un teléfono físico:

```bash
adb reverse tcp:8787 tcp:8787
```

La app debug apunta a `https://127.0.0.1:8787` y confía en el certificado de
desarrollo. El código OTP se muestra en la consola del servidor y en la app en
modo desarrollo.

### Datos y respaldo

- SQLite local en `finanzas.db` (versión 3).
- Snapshots JSON con revisión e historial en el servidor.
- Las imágenes se incluyen como base64 dentro del snapshot.
- Backup SQLite con `server/backup.mjs`.
- Si el servidor está caído, los cambios quedan en local y se reintentan.
- Si dos dispositivos cambian los datos al mismo tiempo, se detecta el
  conflicto y no se sobrescribe el otro respaldo; todavía no hay mezcla
  automática de cambios.
- `allowBackup=false`: no se suben datos por Auto Backup de Android.

### Vercel

Vercel no conserva un archivo SQLite entre invocaciones. Para producción hay que
usar **Turso/libSQL** o un VPS con disco persistente y Litestream. El servidor
local actual sirve como referencia y para pruebas.

## Requisitos

- Android 9 o superior.
- Para compilar: JDK 17.
- Android SDK 37 y Gradle 9.3.1 (el wrapper descarga Gradle automáticamente).
- Para el servidor: Node.js 22 o superior.

## Compilación en GitHub Actions

El workflow `.github/workflows/android.yml` ejecuta las pruebas unitarias,
compila las pruebas instrumentadas (sin ejecutarlas en un emulador) y publica
`mogmo-debug-apk` en los artefactos de cada ejecución. Se puede iniciar desde
la pestaña **Actions** del repositorio. Es una APK **debug**, no una versión
firmada para distribución. El servidor local de sincronización es opcional y
no forma parte de esta compilación.

Las pantallas de inicio, movimientos, detalle de deudas, ajustes y acerca de usan Jetpack Compose y Material 3 Expressive.
El resto de pantallas sigue en XML mientras se migra de forma gradual para conservar
los datos y las funciones existentes.

## Privacidad

Los datos se guardan en el teléfono. La sincronización es opcional y usa HTTPS.
No hay analytics, publicidad ni permisos de contactos, ubicación o cámara en
segundo plano. La cámara se usa solo para la foto de una cuenta.

## Estado

Versión **1.1.0**. Rediseño Material 3, metas de ahorro y sincronización local.
