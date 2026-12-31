# Firma de la APK de release (Android)

Qué hace el proyecto y qué hay que hacer una sola vez. **Nada de lo que sigue pone claves en el repositorio.**

## Cómo está configurado
- `android/app/build.gradle.kts` firma `assembleRelease` **solo si el entorno trae las cuatro variables**:
  `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` y `ANDROID_KEY_PASSWORD`.
  Si falta alguna, `assembleRelease` compila **sin firmar** (builds locales y CI normal). La compilación de depuración no cambia.
- **Versión**: `versionName` y `versionCode` salen de `src/sonoteca/__init__.py`, la misma fuente que el escritorio.
  `versionCode = mayor*10000 + menor*100 + parche` (1.0.30 → 10030; 1.1.0 → 10100). Android **no deja instalar** una versión con
  `versionCode` menor que la instalada.
- **R8** (`optimization { enable = true }`) ya estaba activo en la release. `assembleRelease` **no se había ejecutado nunca** hasta ahora:
  la primera ejecución puede destapar algún problema de R8 (reglas de conservación), y se arregla con una regla en el proyecto.

## 1. Crear la clave (una sola vez, fuera del repositorio)
```bash
keytool -genkeypair -v -keystore ~/sonoteca-release.jks -alias sonoteca -keyalg RSA -keysize 4096 -validity 10000
```
Pide una contraseña del almacén y otra de la clave (pueden ser la misma) y unos datos del certificado.
- **Guarda `sonoteca-release.jks` y las contraseñas en DOS sitios** (un gestor de contraseñas y una copia cifrada). **Si pierdes la clave no
  podrás actualizar las instalaciones firmadas con ella**: habría que desinstalar y perder los datos locales de la app.
- No la subas a ningún repositorio ni la pegues en ningún chat.

## 2. Secretos de GitHub (una sola vez)
Con la CLI `gh`, desde cualquier carpeta del repositorio:
```bash
base64 -i ~/sonoteca-release.jks | gh secret set ANDROID_KEYSTORE_BASE64
gh secret set ANDROID_KEYSTORE_PASSWORD
gh secret set ANDROID_KEY_ALIAS
gh secret set ANDROID_KEY_PASSWORD
```
Los tres últimos piden el valor por teclado (no queda en el historial del terminal). Los secretos no llegan a los PR de forks.

## 3. Probar la firma en local (opcional)
```bash
cd android
export ANDROID_KEYSTORE_PATH="$HOME/sonoteca-release.jks"
export ANDROID_KEY_ALIAS="sonoteca"
read -s "ANDROID_KEYSTORE_PASSWORD?Contraseña del almacén: "; export ANDROID_KEYSTORE_PASSWORD
read -s "ANDROID_KEY_PASSWORD?Contraseña de la clave: "; export ANDROID_KEY_PASSWORD
for v in ANDROID_KEYSTORE_PATH ANDROID_KEYSTORE_PASSWORD ANDROID_KEY_ALIAS ANDROID_KEY_PASSWORD; do printenv $v > /dev/null && echo "$v: exportada" || echo "$v: FALTA"; done
./gradlew :app:assembleRelease
ls -l app/build/outputs/apk/release/
```
- **Cada variable lleva su propio `export`.** Una variable sin `export` no llega a Gradle: la release sale **sin firmar** y el único aviso es que
  en la carpeta solo aparece `app-release-unsigned.apk`, sin `app-release.apk`.
- El bucle comprueba que las cuatro están exportadas (no imprime sus valores).
- `read -s "VAR?texto"` es de zsh.

Para comprobar la firma del APK resultante (`app-release.apk`, **no** el «unsigned»):
```bash
BT=$(ls -d ~/Library/Android/sdk/build-tools/* | sort -V | tail -1)
"$BT/apksigner" verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk | head -12
```
Debe decir `Verifies` y mostrar **tus** datos en `Signer #1 certificate DN` (los que pusiste en `keytool`), no «Android Debug». La carpeta de `build-tools`
se llama como la versión del SDK (p. ej. `36.0.0`), **no** como la versión de la app.

## 4. Instalar la APK firmada en el móvil
La firma de la release **no es la de depuración**, así que Android no deja instalarla encima de la app de Android Studio:
**hay que desinstalar la de depuración primero**.
- Se pierden los datos de la app (emparejamiento, catálogo, letras): se vuelve a emparejar y sincronizar.
- Lo descargado en `Music/Sonoteca` queda **sin dueño**. Con el permiso de audio concedido se sigue reproduciendo, y se borra con el diálogo
  del sistema («¿Permitir que Sonoteca borre…?»).
- Desde entonces, las actualizaciones firmadas con la misma clave se instalan encima sin problema. **Pero** las compilaciones de depuración
  de Android Studio ya no se instalarán encima de la release: otra desinstalación. Conviene decidir qué teléfono usa cada una.

## 5. Publicar la APK firmada desde GitHub (`android-release.yml`)
El workflow `.github/workflows/android-release.yml` compila la release, **la firma con los cuatro secretos**, la **comprueba** y, con un tag, la adjunta al release.
- **Cuándo corre**: al subir un tag `v*` (en paralelo con `build.yml`, el del escritorio) o a mano. **Nunca en pull requests**.
- **Qué comprueba antes de publicar** (`.github/scripts/verify_apk.py`, con pruebas en `tests/test_verify_apk.py`): que la firma verifica, que hay un solo
  firmante, que el certificado **no** es el de depuración («Android Debug»), y que el paquete, `versionName` y `versionCode` coinciden con
  `__version__` de `src/sonoteca/__init__.py`. Si algo no cuadra, el trabajo falla y **no se publica nada**.
- **Seguridad**: solo el trabajo `build` ve los secretos y **no puede escribir** en el release; el que publica (`publish`) puede escribir pero **no ve ningún
  secreto**. La clave se decodifica en la carpeta temporal del runner (permisos 600) y se borra al terminar.
- **Si el release ya existe** (lo creó `build.yml`), la APK se **añade**; si no, se crea y `build.yml` completa después sus notas.
- **Probarlo sin publicar** (solo sube el APK como artefacto `sonoteca-android`, 7 días). `gh workflow run` necesita que el archivo esté ya en `main`:
  ```bash
  gh workflow run android-release.yml --ref main
  gh run watch "$(gh run list --workflow=android-release.yml --limit 1 --json databaseId -q '.[0].databaseId')"
  ```
  Si falla por «Falta el secreto …», crea ese secreto (apartado 2) o corrige su valor (el alias y las contraseñas deben ser **los mismos** con los que creaste la clave).
- **Publicar**: con el tag (`git tag v1.1.0 && git push origin v1.1.0`, con `__version__` igual) o a mano con `-f release_tag=v1.1.0`.
- **Que el trabajo salga en verde NO prueba que la app arranque** (con R8 compilaba bien y se cerraba al abrirla). **Abre la APK en un teléfono antes de anunciarla.**
