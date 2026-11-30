# Migraciones de la base de datos: reglas

La biblioteca de Pablo es de verdad y las versiones antiguas de la app **no abren** una base más nueva que ellas. Por eso:

1. **Copia antes de migrar.** `migrate()` (en `core/db.py`) crea `library.db.v<N>.bak` ANTES de subir el esquema, donde `<N>` es la versión
   de la que se parte. Usa la API de copia de SQLite (consistente, incluye lo que aún está en el `-wal`; no hace falta copiar `-wal`/`-shm`).
   No sobrescribe una copia que ya exista y, si no puede crearla, **aborta sin tocar la base**. No se crea con bases nuevas ni en memoria.
2. **Toda subida de esquema lleva una prueba** que migre una base de la versión anterior y compruebe que los datos sobreviven y que se
   deja la copia (`tests/test_sync_schema.py`, `tests/test_db_backup.py`).
3. **En desarrollo, nunca la biblioteca real**: usa siempre `SONOTECA_DATA_DIR`.

## Qué ve quien instala una versión nueva con una base antigua
1. Al abrir, la app lee el formato de la base SIN tocarla (`migration_notice.peek_version`). Si es anterior al de esta versión
   (p. ej. v9 y la app usa v10) sale la ventana **«Hay que actualizar tu biblioteca»** (`MigrationConfirm.qml`), que dice de qué formato a
   cuál, dónde queda la copia de seguridad y cómo volver atrás. **Actualizar biblioteca** continúa; **Ahora no** (o cerrar la ventana) sale
   sin cambiar nada. `SONOTECA_AUTO_MIGRATE=1` salta la pregunta (automatización).
2. Al confirmar, `migrate()` guarda `library.db.v<N>.bak` y convierte. Al terminar aparece «Tu biblioteca se actualizó».
3. Volver atrás: **Archivo ▸ Restaurar copia anterior…** (o `sonoteca db-restore`); se aplica al reiniciar y la base actual se aparta en
   `backups/`. Si la base no abre, la ventana de error ofrece el mismo botón y lo aplica en el acto.
La consola (`sonoteca scan`, etc.) NO pregunta: sigue migrando sola, con copia.

## Directorio de desarrollo con datos reales (copia segura)
```bash
mkdir -p "$HOME/sonoteca-dev"
sqlite3 "$HOME/Library/Application Support/sonoteca/library.db" ".backup '$HOME/sonoteca-dev/library.db'"   # solo lee la real
export SONOTECA_DATA_DIR="$HOME/sonoteca-dev"
sonoteca paths          # comprueba que apunta a sonoteca-dev
```
Con la app cerrada y en una terminal nueva para cada sesión. Ojo: la copia conserva las **rutas de tu música real**; el servidor de
sincronización solo la lee, pero editar tags desde la app de escritorio SÍ modificaría esos archivos.

## Volver a la versión anterior desde la copia
Con ninguna app abierta, `sonoteca db-restore` lista las copias (`library.db.v<N>.bak`) y `sonoteca db-restore --esquema 9 --yes`
restaura la v9. **No borra nada**: la base actual (con su `-wal`/`-shm`) se aparta en `backups/antes-de-restaurar-<fecha>/` y la copia se
conserva. Comprueba antes que la copia no está dañada y que no hay otra ventana usando la base. Esta versión de Sonoteca volverá a
actualizar la restaurada al abrirla; para seguir en el formato antiguo hay que abrirla con la versión de esa época.
(Desde la interfaz se prepara con `core/db_restore.stage_restore` y se aplica al arrancar, antes de abrir la base.)

Paso a paso a mano (si no tienes el comando):
```bash
cd "$HOME/Library/Application Support/sonoteca"          # o la carpeta que muestre `sonoteca paths`
# con ninguna app abierta:
mv library.db library.db.descartada
rm -f library.db-wal library.db-shm                        # un -wal viejo sobre otra base la corrompe
cp library.db.v9.bak library.db
```
Lo creado en la base nueva después de la migración (listas, reproducciones) se pierde al volver: la copia es de antes de migrar.
Si falta `sync_devices` u otra pieza de v10 con la versión en 10, se repara sola al abrir (y se deja `library.db.v10.bak`).
**1.0.15** añadió a v10 la tabla `sync_play_events` (reproducciones del móvil, idempotentes) **sin subir el esquema**: una base v10 anterior que no la tiene se repara sola al abrir, con la copia previa
`library.db.v10.bak` (si ya existe una `.v10.bak`, se conserva la más antigua: no se pisa). El resto de la base no cambia.
