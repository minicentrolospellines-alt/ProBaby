# ProBaby – Monitor Inteligente

Aplicación Android de NegociosPyme que convierte dos celulares en un monitor para bebés.

**Aviso:** ProBaby es una herramienta complementaria de vigilancia. No es un dispositivo médico, no detecta problemas respiratorios, no previene la muerte súbita del lactante y no reemplaza la supervisión de un adulto.

## Estado (etapa 1: WiFi local, sin internet)

| Función | Estado |
|---|---|
| Video y audio en vivo (WebRTC, cifrado DTLS-SRTP) | ✅ |
| Hablarle al bebé (bidireccional, el micrófono del padre solo se abre al presionar) | ✅ |
| Vinculación por QR o código de 6 dígitos (ECDH + AES-GCM) | ✅ |
| Hasta 4 padres mirando a la vez, revocación de acceso | ✅ |
| Detección de posible llanto y de movimiento | ✅ |
| Visión nocturna (aclarado automático con poca luz) | ✅ |
| Cambio de cámara frontal/trasera y calidad de video | ✅ |
| Fotos (se guardan solo en la galería del padre) | ✅ |
| Canciones de cuna y sonidos relajantes con temporizador | ✅ |
| Batería de la cámara, alerta de batería baja | ✅ |
| Alerta inmediata de desconexión + reconexión automática | ✅ |
| Funciona con pantalla bloqueada (servicios en primer plano) | ✅ |
| Historial de eventos y registro de sueño (30 días, local) | ✅ |
| Modo de ahorro de energía | ✅ |
| 6 temas infantiles, modo nocturno, foto y nombre del bebé | ✅ |
| Grabación de video | ⏳ etapa 2 |
| Conexión remota por datos móviles (STUN/TURN + señalización) | ⏳ etapa 2 |
| Planes y Google Play Billing | ⏳ etapa 3 |
| Panel administrativo | ⏳ etapa 3 |

## Arquitectura

- `core/` – sistema de transmisión reutilizable (ProPet, ProHome, ProShop, ProCare podrán usarlo):
  - `transport/SecureChannel` – canal cifrado y autenticado entre teléfonos.
  - `transport/LanDiscovery` – descubrimiento en la red local (mDNS/NSD).
  - `rtc/` – WebRTC: `CameraStreamer` (emisor), `MonitorReceiver` (receptor), `PeerLink`.
  - `detect/` – detección de llanto (`SoundAnalyzer`) y movimiento/visión nocturna (`FrameProcessor`).
  - `sound/SoundSynth` – sonidos generados en el teléfono (sin archivos ni derechos de autor).
- `app/` – la app ProBaby (Jetpack Compose): pantallas, temas, sesiones y servicios.

## Compilar

Cada `push` a `main` compila automáticamente en GitHub Actions (APK de prueba + AAB).
Los archivos quedan en la pestaña **Actions** (artefactos) y en la rama `builds`.

Localmente: abrir la carpeta en Android Studio (JDK 17) y ejecutar `./gradlew assembleDebug`.

### Firma para Google Play

Agregar en *Settings › Secrets and variables › Actions* del repositorio:
`PROBABY_KEYSTORE_B64` (keystore en base64), `PROBABY_KEYSTORE_PASSWORD`, `PROBABY_KEY_ALIAS`, `PROBABY_KEY_PASSWORD`.
Sin esos secretos, el build de release se firma con la clave de depuración (solo sirve para pruebas).

## Licencias de terceros

- WebRTC (BSD) vía `io.getstream:stream-webrtc-android`.
- ZXing (Apache 2.0).
- Fuente Nunito (SIL OFL 1.1) – ver `docs/licencias/`.
- Canciones de cuna de dominio público (Brahms, 1868; melodía tradicional francesa) generadas en el teléfono.
