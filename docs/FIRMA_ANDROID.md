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
export ANDROID_KEYSTORE_PATH="$HOME/sonoteca-release.jks" ANDROID_KEY_ALIAS="sonoteca"
read -s "ANDROID_KEYSTORE_PASSWORD?Contraseña del almacén: "; export ANDROID_KEYSTORE_PASSWORD
read -s "ANDROID_KEY_PASSWORD?Contraseña de la clave: "; export ANDROID_KEY_PASSWORD
./gradlew :app:assembleRelease
```
(`read -s "VAR?texto"` es de zsh.) Para comprobar la firma del APK resultante:
```bash
~/Library/Android/sdk/build-tools/<versión>/apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```

## 4. Instalar la APK firmada en el móvil
La firma de la release **no es la de depuración**, así que Android no deja instalarla encima de la app de Android Studio:
**hay que desinstalar la de depuración primero**.
- Se pierden los datos de la app (emparejamiento, catálogo, letras): se vuelve a emparejar y sincronizar.
- Lo descargado en `Music/Sonoteca` queda **sin dueño**. Con el permiso de audio concedido se sigue reproduciendo, y se borra con el diálogo
  del sistema («¿Permitir que Sonoteca borre…?»).
- Desde entonces, las actualizaciones firmadas con la misma clave se instalan encima sin problema. **Pero** las compilaciones de depuración
  de Android Studio ya no se instalarán encima de la release: otra desinstalación. Conviene decidir qué teléfono usa cada una.
