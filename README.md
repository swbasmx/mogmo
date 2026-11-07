# Finanzas — Control de deudas e inversiones

App Android para llevar el registro de **deudas** e **inversiones** en pesos mexicanos (MXN). Funciona sin conexión y guarda todo en el teléfono.

> Borrador v1.0. Próximamente: idioma español/inglés, modo claro/oscuro y color principal personalizable.

## Capturas

| Inicio | Inversión | Duración del alimento |
|---|---|---|
| ![Inicio](docs/screenshots/home.png) | ![Inversión](docs/screenshots/inversion.png) | ![Duración](docs/screenshots/duracion.png) |

## ¿Qué hace?

- **Deudas:** registra cargos y abonos, consulta el saldo y el porcentaje pagado.
- **Inversiones:** separa la inversión total, los gastos y los gastos extra.
- **Ganancias opcionales:** si activas los ingresos, calcula utilidad, ROI y porcentaje recuperado.
- **Historial:** cada movimiento tiene fecha, concepto, monto y nota.
- **Gráficas:** distribución del costo, gastos por mes y duración entre compras.
- **Excel por cuenta:** exporta cada deuda o inversión a un archivo `.xlsx`.
- **Importación CSV:** carga datos desde una plantilla sencilla.
- **100% local:** no necesita internet ni cuenta.

## Cómo se usa

1. Toca **+** y elige **Deuda** o **Inversión**.
2. Ponle nombre e icono.
3. En una deuda usa **+ Cargo** para aumentar el saldo y **− Abono** para reducirlo.
4. En una inversión agrega la inversión total, los gastos y los gastos extra.
5. Si quieres ver rentabilidad, activa **Manejar ingresos** desde el menú de la cuenta.
6. Desde el menú de cada cuenta puedes **exportar a Excel**.

## Importar datos

El formato es un CSV con estas columnas:

```csv
id_externo,cuenta,tipo_cuenta,direccion,icono,categoria,subcategoria,concepto,fecha,monto,cantidad,unidad,nota
```

- `tipo_cuenta`: `INVERSION` o `DEUDA`
- `direccion`: `DEBO` o `ME_DEBEN` (solo deudas)
- `categoria`:
  - Inversión: `INVERSION`, `GASTO`, `GASTO_EXTRA`, `INGRESO`
  - Deuda: `CARGO`, `ABONO`
- `fecha`: `AAAA-MM-DD`
- `monto`: número positivo, sin símbolo de moneda

En la app: **menú ⋮ → Importar datos → Seleccionar CSV**. También puedes descargar una plantilla vacía desde ahí.

Archivo de ejemplo: [`import/demo_import.csv`](import/demo_import.csv).

## Instalación

1. Descarga el APK desde [Releases](https://github.com/swbasmx/finanzas-app/releases/latest).
2. En el teléfono, permite instalar apps de origen desconocido.
3. Abre el APK e instala.

Requiere **Android 9 o superior**.

## Privacidad

Los datos se guardan únicamente en el teléfono. La app no pide cuenta, no envía información y no necesita internet.

## Tecnología

Android nativo con Kotlin, interfaz XML y base de datos local SQLite. Sin servicios en la nube.

## Estado

Versión **1.0** (borrador). Las capturas usan datos de ejemplo/borrador.
