# Política de Privacidad – ProBaby – Monitor Inteligente

**Responsable:** NegociosPyme (Chile) · Contacto: minicentrolospellines@gmail.com
**Última actualización:** 12 de diciembre de 2026

ProBaby convierte dos teléfonos en un monitor para bebés. Esta política explica qué datos trata la aplicación y cómo los protege.

## 1. Qué datos NO recopilamos

- **No recibimos ni almacenamos imágenes, video o audio** de tu bebé ni de tu hogar. El video y el audio viajan **directamente** entre los teléfonos que tú vinculaste, cifrados de extremo a extremo (WebRTC con DTLS-SRTP), por tu WiFi o por internet.
- No usamos publicidad ni herramientas de rastreo de terceros en esta versión.
- No vendemos ni compartimos datos personales.

## 2. Datos que se guardan solo en tus teléfonos

| Dato | Dónde | Para qué |
|---|---|---|
| Nombre y foto del bebé (opcional) | Teléfono del padre/madre | Personalizar la app |
| Lista de teléfonos vinculados y claves de acceso | Ambos teléfonos (cifradas con Android Keystore) | Permitir solo conexiones autorizadas |
| Historial de eventos (llanto, movimiento, desconexión, sueño) | Teléfono del padre/madre y de la cámara, máximo 30 días | Mostrar la actividad |
| Fotos que tomes desde el monitor | Galería del teléfono del padre/madre | Recuerdo personal |
| Preferencias (tema, sensibilidad, alertas) | Cada teléfono | Configuración |

Estos datos no salen de tus dispositivos. Se excluyen de las copias de seguridad en la nube de Android.

## 2.1 Datos que pasan por servidores (conexión por internet)

Para conectar los teléfonos cuando no están en la misma WiFi usamos Google Firebase (Google LLC):

- Se crea un **identificador anónimo** por teléfono (Firebase Authentication anónima). No pedimos nombre, correo ni teléfono.
- Los mensajes de conexión entre tus teléfonos pasan por Firebase Realtime Database **cifrados de extremo a extremo** con claves que solo tienen tus teléfonos, y se borran apenas se leen. Ni Google ni NegociosPyme pueden leer su contenido.
- Para establecer la conexión se usan servidores STUN públicos de Google, que ven la dirección IP de los teléfonos de forma temporal.

## 2.2 Suscripciones

Los pagos los procesa Google Play. NegociosPyme no recibe ni almacena datos de tu tarjeta ni de tu medio de pago.

## 3. Permisos que solicita la app

- **Cámara y micrófono** (teléfono del bebé): para transmitir video y audio a los padres autorizados y detectar llanto y movimiento en el propio teléfono.
- **Micrófono** (teléfono del padre/madre): solo mientras presionas “Hablar”.
- **Notificaciones**: para alertas de llanto, movimiento, batería baja y desconexión.
- **Red / WiFi**: para conectar los teléfonos entre sí en tu red local.
- **Almacenamiento** (solo Android 9 o anterior): para guardar fotos en tu galería.

## 4. Seguridad

- Vinculación con código QR o código temporal de 6 dígitos, que caduca a los 5 minutos y cambia tras 5 intentos fallidos.
- Intercambio de claves ECDH P-256 y cifrado AES-256-GCM en el canal de control; video y audio cifrados con DTLS-SRTP.
- Cada teléfono autorizado recibe una clave propia, revocable en cualquier momento desde la cámara o desde la sección Familia.
- Un máximo de 4 padres puede mirar a la vez.

## 5. Menores de edad

ProBaby está dirigida a madres, padres y cuidadores adultos. Las imágenes del bebé solo se muestran a los dispositivos que el adulto responsable autorizó y no se almacenan en servidores.

## 6. Tus derechos y eliminación de datos

Puedes borrar todos los datos de la app en **Ajustes › Borrar todos los datos de ProBaby**, o desinstalando la aplicación. No existe una cuenta de usuario. Si quieres que eliminemos el identificador anónimo y la sala de conexión asociada a tu cámara, escríbenos y lo haremos en un plazo máximo de 30 días. Para consultas escribe a minicentrolospellines@gmail.com.

## 7. Cambios

Si agregamos servidores de retransmisión (TURN) para mejorar la conexión por internet, solo enrutarán tráfico cifrado sin acceso a su contenido. Publicaremos cualquier cambio de esta política en esta página y en la app.

## 8. Aviso importante

ProBaby es una herramienta complementaria de vigilancia. No es un dispositivo médico, no monitorea la respiración ni signos vitales y no reemplaza la supervisión de un adulto.
