# Bambu TV

**Monitor de tus impresoras Bambu Lab en el televisor.** Instálala en un TV box o Android TV y sigue tus impresiones en pantalla completa, una o varias a la vez, sin abrir el celular ni el computador. Funciona dentro de tu red WiFi, sin pasar por la nube de Bambu.

![Todas las impresoras](docs/todas.png)

![Una impresora en grande](docs/pantalla.png)

## Qué muestra

- **Varias impresoras** (hasta 6): vista de **todas a la vez** en cuadros, o **una en grande** cambiando con las flechas ◀ ▶. Con **↻ Rotar** pasan solas cada 10, 15, 30 o 60 segundos.

- **Cámara en vivo** de la impresora.
- **Estado**: imprimiendo, preparando, en pausa, terminada o falló (con el código de error).
- **Avance**: porcentaje, barra de progreso y capa actual / total.
- **Tiempo restante** y **hora de término**.
- **Temperaturas** de boquilla y cama, con su objetivo.
- **Velocidad** (Silencioso, Estándar, Sport, Ludicrous) y **ventilador**.
- **AMS / AMS lite**: los 4 rollos con su color, tipo, % restante y cuál está en uso.
- Hora actual y estado de la conexión WiFi.

Se maneja con el control remoto:
- **Vista de todas:** flechas para moverte y **OK** para abrir una en grande.
- **Una en grande:** ◀ ▶ cambian de impresora, **Atrás** vuelve a todas, flecha **arriba** llega a los botones.
- **MENÚ**: abre la configuración.

**Modelos:** la cámara funciona en **A1, A1 mini, P1S y P1P**. En **X1C/X1E, P2S y H2D/H2S** se ven todos los datos, pero sin cámara (usan otro formato de video).

## Descargar

El instalador firmado está en la carpeta [`apk/`](apk/): **BambuTV-1.2.apk**. Funciona en Android 5.0 o superior.

## Enviarla al TV box con "Send Files to TV"

1. **Instala la app *Send Files to TV*** (de Yablio) en tu **celular** desde Google Play, y en el **TV box** desde la Play Store del TV (o con Downloader si no aparece).
2. Conecta **el celular y el TV box a la misma red WiFi**.
3. Descarga **BambuTV-1.2.apk** en el celular, desde esta página (carpeta `apk/` → *Download*) o desde tu Google Drive.
4. En el **TV box**, abre *Send Files to TV* y elige **RECEIVE** (Recibir). Déjala abierta.
5. En el **celular**, abre *Send Files to TV*, toca **SEND** (Enviar), busca **BambuTV-1.2.apk** (normalmente en *Descargas*) y elige tu TV box en la lista.
6. Cuando el TV termine de recibir, toca el archivo para abrirlo. Si no se abre, ve en el TV a la carpeta **Download** con un explorador de archivos y ábrelo desde ahí.
7. La primera vez Android pide permiso: activa **"Permitir de esta fuente"** / **"Orígenes desconocidos"** para *Send Files to TV* (o para el explorador de archivos), vuelve atrás y toca **Instalar**.
8. Bambu TV aparece en el menú de apps del TV con su banner.

Para **actualizar**, repite los pasos con el APK nuevo: se instala encima y conserva la configuración.

## Configurar

![Configuración](docs/configuracion.png)

La primera vez se abre sola. Después entras con el botón **Configurar** o con la tecla **MENÚ** del control. Ahí está la lista de impresoras: elige una para **editarla o borrarla**, o toca **＋ Agregar impresora**.

Por cada impresora:

| Campo | Dónde lo encuentras en la impresora |
|---|---|
| **Nombre** | El que tú quieras, por ejemplo "Taller 1". |
| **Modelo** | A1, A1 mini, P1S, P1P, X1C / X1E, P2S o H2D / H2S. |
| **IP** | Ajustes → Red (WLAN). Te conviene dejarle una IP fija en tu router. |
| **Número de serie** | Ajustes → Dispositivo, o en Bambu Handy / Bambu Studio. |
| **Código de acceso** (8 caracteres) | Ajustes → **Modo solo LAN** (en la A1, página 3). Escríbelo tal cual. |
| **Mostrar cámara** | Déjala marcada para ver la cámara. |

Toca **Guardar**. Al actualizar desde la versión 1.0 o 1.1, tu impresora ya configurada se conserva como "Impresora 1".

## Si no conecta

- El TV box y la impresora deben estar en la **misma red**.
- Si no aparecen datos, activa en la A1 el **Modo solo LAN** y luego el **Modo desarrollador**. Con eso, Bambu Handy deja de funcionar por la nube.
- Si el código de acceso sale en ceros o cambió, apaga y vuelve a prender el Modo solo LAN y copia el código nuevo.
- Si no aparece la cámara, activa la **vista en vivo en LAN (liveview)** en los ajustes de la impresora.
- La A1 admite pocas conexiones de cámara a la vez. Si Bambu Studio o Home Assistant están mirando la cámara, puede que aquí no se vea.

## Compilar el APK

- **GitHub Actions:** cada vez que cambia el código, la pestaña **Actions** compila el APK solo. Descarga el artefacto **BambuTV-apk** (trae un APK de prueba sin firmar con tu llave).
- **Android Studio:** abre la carpeta y usa *Build → Build APK(s)*.
- **Sin Gradle (Linux):** `herramientas/compilar_sin_gradle.sh` arma el APK firmado. La llave de firma no está en este repositorio.
