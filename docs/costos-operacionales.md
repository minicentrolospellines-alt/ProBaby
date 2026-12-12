# ProBaby – Estimación de costos operacionales

Valores aproximados en USD, a revisar con los precios vigentes de cada proveedor.

## Etapa 1 (actual): solo WiFi local
| Ítem | Costo |
|---|---|
| Servidores | **$0** – el video va directo entre teléfonos |
| Cuenta de desarrollador Google Play | $25 pago único |
| Dominio/hosting para política de privacidad | $0 (puede ir en negociospyme.cl, que ya tienes) |
| **Total mensual** | **$0** |

## Etapa 2: conexión remota por datos móviles
La mayoría de las conexiones remotas logra enlace directo con STUN (gratis). Solo una parte (~10–20 %) necesita retransmisión TURN, que es lo que cuesta.

Supuestos por usuario Premium activo: 2 h/día de vista remota a 600 kbps ≈ 16 GB/mes de video; 15 % por TURN ≈ 2,4 GB/mes por usuario.

| Usuarios Premium | Señalización (Firebase u otro) | TURN propio (VPS) | TURN gestionado (≈ $0,40/GB) |
|---|---|---|---|
| 100 | $0 (plan gratis) | 1 VPS ~$6–12/mes | ~$100/mes |
| 1.000 | ~$0–25/mes | 2–3 VPS ~$40–80/mes | ~$1.000/mes |
| 10.000 | ~$50–150/mes | ~$400–800/mes | no recomendado |

Recomendación: servidor TURN propio (coturn) en un VPS con tráfico incluido (Hetzner, DigitalOcean, Vultr), credenciales temporales y calidad automática más baja en datos móviles.

## Etapa 3: cuentas, pagos y panel
| Ítem | Costo |
|---|---|
| Comisión Google Play en suscripciones | 15 % |
| Panel administrativo (hosting) | $0–10/mes |
| Base de datos (usuarios, dispositivos, suscripciones; sin video) | $0–25/mes hasta varios miles de usuarios |
