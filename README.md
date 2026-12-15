# Copiloto Temuco 🌙🚗

App Android liviana (~3 MB) diseñada específicamente para conductores de Uber en **Temuco / La Araucanía** con **JAC S3 2016** (estilo nocturno **Midnight Cockpit** negro puro + pasteles suaves).

## Qué hace en tiempo real sobre Uber Driver
- Muestra una **tarjeta flotante** en la parte superior con semáforo **🟢 ACEPTA / 🟡 EVALÚA / 🔴 RECHAZA** y **ganancia limpia real** sin tapar ni bloquear los botones de Uber.
- **Detecta zonas de La Araucanía y sus costos ocultos:**
  - **Freire / Sur Peaje Quepe:** descuenta `$3.600` de peaje vuelta vacía + diferencia de `$200` de ida + km de regreso vacío.
  - **Aeropuerto La Araucanía (Km 692):** sabe que está **antes** del Peaje Quepe (`$0` peaje), pero alerta sobre la vuelta vacía.
  - **Pillanlelbún / Lautaro / Miraflores:** calcula peaje lateral (`$900`), o **`$0`** si activas el botón **"Ticket Troncal Quepe (<12h)"**.
  - **Labranza:** calcula bencina de vuelta vacía nocturna (`$0` peaje).
  - **Temuco / Padre Las Casas:** sin peaje y sin vuelta vacía.
- Incluye **Simulador de ofertas reales**, **Evaluador manual rápido** y **ajustes editables** (rendimiento km/L, precio bencina, peajes y metas).

## Cómo obtener el `.apk` desde GitHub
1. Crea un repositorio privado en GitHub (ej. `copiloto-temuco`) y sube esta carpeta.
2. En **Actions → Compilar Copiloto Temuco APK → Artifacts**, descarga **`Copiloto-Temuco-APK`**.
3. Instala `app-release.apk` en tu **celular de Uber**.
4. Dentro de la app, activa los 2 permisos (**Tarjeta flotante** y **Lector automático en Accesibilidad**) y prueba con los botones del simulador.
