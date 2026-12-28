# Fierro & Barro

Juego Android 3D de carreras de camiones industriales con físicas realistas de suspensión, vuelcos, carga dinámica independiente, rivales IA, mejoras de camión/mercancía y guardado en la nube con Google y Firebase Firestore.

## Características

- **Gráficos 3D al atardecer** en OpenGL ES 2.0 con iluminación cálida, niebla atmosférica, partículas de barro y humo diésel.
- **Físicas realistas a 120 Hz**: suspensión por rueda, agarre reducido en barro, centro de masa dinámico, vuelcos y mercancía suelta que se cae si tomas curvas muy rápido.
- **Riesgo-recompensa**: cada tronco, barril, generador o maquinaria caída se descuenta de tu premio en tiempo real.
- **3 camiones desbloqueables**, **4 tipos de carga** y **8 líneas de mejora** (Motor, Suspensión, Neumáticos, Frenos, Chasis Bajo, Amarras, Barandas Altas y Seguro).
- **3 circuitos industriales** (*Cantera del Ocaso*, *Pantano de Hierro*, *Refinería Norte*) compitiendo contra 3 camiones IA.
- **Guardado en la nube** con inicio de sesión de Google (`CredentialManager`) y Firebase Firestore.

## Cómo descargar e instalar el APK desde GitHub

1. Sube este proyecto a tu repositorio de GitHub.
2. Ve a la pestaña **Actions** en tu repositorio.
3. Abre la ejecución más reciente de **Build Android APK** (o pulsa **Run workflow**).
4. Al terminar, descarga el archivo **`Fierro-y-Barro-APK`** en la sección **Artifacts**.
5. Descomprime el `.zip`, pasa `app-debug.apk` a tu móvil Android e instálalo (permite *instalar apps desconocidas* si tu móvil lo pide).

## Compilar en local

Requisitos: Android Studio reciente con JDK 21.

```bash
# Linux / macOS: preparar keystore de depuración si no existe
[ -f debug.keystore ] || base64 -d debug.keystore.base64 > debug.keystore

# Compilar APK instalable
./gradlew :app:assembleDebug
```

El APK generado queda en:
`app/build/outputs/apk/debug/app-debug.apk`

## Notas sobre Firebase

La app ya está configurada con Firebase Auth (Google Sign-In) y Cloud Firestore mediante `app/google-services.json`, `app/src/main/res/values/firebase_applet_config.xml` y `firestore.rules`. Si clonas este repo en otra cuenta o cambias el `applicationId`, genera tu propio `google-services.json` y registra el SHA-1 de tu firma.
