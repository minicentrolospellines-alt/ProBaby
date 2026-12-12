# ProBaby – Documentación técnica (etapa 1)

## 1. Visión general

```
 Teléfono del bebé (cámara)                    Teléfono de mamá/papá (monitor)
 ┌──────────────────────────┐   WiFi local    ┌──────────────────────────┐
 │ CameraService (FGS)      │◄──────────────► │ MonitorService (FGS)     │
 │  CameraSession           │  canal seguro   │  MonitorSession          │
 │   ├ servidor TCP :47800  │  (control)      │   ├ cliente + reconexión │
 │   ├ anuncio mDNS         │                 │   ├ búsqueda mDNS        │
 │   ├ CameraStreamer ──────┼── WebRTC ──────►│   ├ MonitorReceiver      │
 │   ├ SoundAnalyzer (llanto)  (DTLS-SRTP)    │   ├ alertas/notificación │
 │   ├ FrameProcessor (mov.,│◄── voz padre ───┤   └ historial (SQLite)   │
 │   │  visión nocturna)    │                 └──────────────────────────┘
 │   └ SoundSynth (cuna)    │      … hasta 4 monitores a la vez
 └──────────────────────────┘
```

Sin servidores: la etapa 1 tiene **costo operacional cero**.

## 2. Módulos

| Módulo | Contenido | Reutilizable por ProPet/ProHome/ProShop/ProCare |
|---|---|---|
| `core` | Canal seguro, descubrimiento LAN, WebRTC, detección, sonidos, batería | Sí, sin cambios |
| `app` | UI Compose, temas, sesiones, servicios, datos de ProBaby | No (cada modalidad tendrá su app/flavor con su identidad visual) |

Para una nueva modalidad: crear un módulo `app-propet` (o un *product flavor*) que dependa de `core`, con su propio tema, mascota y textos; `CameraSession`/`MonitorSession` se pueden mover a `core` cuando haya una segunda modalidad.

## 3. Protocolo

### 3.1 Vinculación
1. La cámara abre una ventana de vinculación de 5 minutos y muestra:
   - QR `probaby://pair?v=1&id=<cámara>&n=<nombre>&h=<ip>&p=<puerto>&s=<secreto 256 bits>`
   - Código de 6 dígitos (cambia tras 5 intentos fallidos).
2. El monitor conecta (IP del QR o mDNS `_probaby._tcp`) con modo `pairqr`/`paircode`.
3. Handshake (abajo) con clave = SHA-256("probaby-pair-v1|" + idCámara + "|" + secreto).
4. La cámara genera un **token propio de 256 bits** para ese teléfono, lo envía cifrado y cierra la ventana.
5. Ambos guardan el token cifrado con una clave AES del **Android Keystore**.

### 3.2 Handshake del canal seguro (`SecureChannel`)
- HELLO de cada lado: id, nombre, clave efímera ECDH P-256, nonce.
- `sesión = HMAC-SHA256(claveAuth, "probaby-session-v1" ‖ ECDH ‖ SHA-256(HELLOc ‖ HELLOs))`
- Pruebas `FIN` (HMAC) en ambos sentidos → autenticación mutua.
- Mensajes posteriores: AES-256-GCM con IV aleatorio; latido cada 4 s, timeout 12 s.
- Limitación conocida: con el **código numérico** un atacante activo en la misma WiFi (ARP spoofing) podría forzar el código durante la ventana de 5 minutos. El **QR** no tiene esta limitación (secreto de 256 bits). Mejora prevista: PAKE (SPAKE2) en la etapa 2.

### 3.3 Mensajes (JSON cifrado)
| Dirección | Tipo | Uso |
|---|---|---|
| M→C | `start` | Pide la transmisión; la cámara envía oferta WebRTC |
| ambos | `sdp`, `ice` | Señalización WebRTC |
| M→C | `cmd` (`switch`, `quality`, `night`, `play`, `stop`, `vol`, `cfg`, `family`, `revoke`) | Controles |
| C→M | `state`, `bat`, `lvl`, `ev` (`cry`/`motion`), `family`, `revoked`, `busy` | Estado y eventos |

### 3.4 Medios
- Video: solo envío desde la cámara; H.264/VP8 por hardware cuando existe. Calidad: 360p/15 fps (450 kbps), 540p/20 (900 kbps), 720p/25 (1,8 Mbps).
- Audio: bidireccional; el monitor tiene el transceptor en `recvonly` y solo pasa a `sendrecv` (renegociación) mientras el padre presiona **Hablar**, para no dejar abierto su micrófono.

## 4. Detección
- **Llanto** (`SoundAnalyzer`): audio a 16 kHz en ventanas de 50 ms; nivel sobre el ruido de fondo adaptativo + tono fundamental 250–800 Hz por autocorrelación; aviso si ≥ 40–65 % de 2 s cumplen (según sensibilidad). Pausa de 30 s entre avisos. Es heurística, sin aprendizaje automático.
- **Movimiento** (`FrameProcessor`): miniatura de luminancia 32×24 dos veces por segundo; ignora cambios globales de luz; dos muestras seguidas sobre el umbral; pausa de 20 s.
- **Visión nocturna**: curva gamma sobre la luminancia antes de codificar; modo automático con histéresis según el brillo medio.

## 5. Android
- Servicios en primer plano: cámara `camera|microphone`; monitor `mediaPlayback`. WiFi lock de baja latencia y wake lock parcial mientras están activos.
- La cámara no se reinicia sola si Android mata el proceso (Android 14+ prohíbe abrir la cámara desde segundo plano); el monitor sí reintenta y alerta.
- Notificaciones: canal "Conexión y batería" con sonido de alarma; canal "Llanto y movimiento" de alta prioridad.
- minSdk 24 (Android 7.0), targetSdk 36 (Android 16).
- Copias de seguridad deshabilitadas (tokens y datos del bebé no salen del teléfono).

## 6. Compilación y publicación
- CI: `.github/workflows/build.yml` → APK debug, APK release, AAB release, lint. Resultado y archivos en la rama `builds`.
- Firma de publicación por secretos de GitHub (ver README).

## 7. Pruebas manuales recomendadas (por cada versión)
1. Vincular por QR y por código; código erróneo 5 veces → el código cambia.
2. Video y audio en vivo; Hablar ida y vuelta; silenciar.
3. Bloquear ambas pantallas 30 min → sigue el audio y llegan alertas.
4. Apagar el WiFi de la cámara → alerta de desconexión en ≤ 7 s; encenderlo → reconexión automática.
5. Llanto grabado a 1 m → aviso; ruido de TV moderado → idealmente sin aviso.
6. Dos y tres monitores simultáneos; quitar acceso a uno → se desconecta al instante.
7. Sonidos con temporizador de 15 min → se apagan con fundido.
8. Batería bajo el umbral → alerta.

## 8. Próximas etapas
- **Etapa 2:** conexión remota (señalización en la nube + STUN/TURN), grabación de video, PAKE para el código numérico.
- **Etapa 3:** cuentas, Google Play Billing (Gratis/Premium), panel administrativo sin acceso a video/audio, publicación en Google Play.
