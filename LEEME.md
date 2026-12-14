# Bambu TV: monitor de la Bambu Lab A1 para Android TV / TV box

Muestra en pantalla completa: cámara, estado, % de avance, tiempo restante y hora de término, capa, temperaturas de boquilla y cama, velocidad, ventilador y los 4 rollos del AMS lite (color, tipo, % restante y cuál está en uso). Todo por la red local, sin pasar por la nube.

## Descargar el APK listo

El instalador firmado está en la carpeta [`apk/`](apk/) (`BambuTV-1.1.apk`). Descárgalo y pásalo al TV box.

## Compilar el APK

**Opción A: GitHub (sin instalar nada)**
1. Crea un repositorio en github.com y sube todo el contenido de esta carpeta, incluida `.github/`.
2. Entra a la pestaña **Actions**. El flujo "Compilar APK" se ejecuta solo (también lo puedes lanzar con *Run workflow*).
3. Cuando termine (unos 3 a 5 minutos), descarga el artefacto **BambuTV-apk**. Es un .zip que trae `app-debug.apk`.

**Opción B: Android Studio**
Abre la carpeta y usa *Build → Build APK(s)*.

## Instalar en el TV box
Copia `app-debug.apk` a un pendrive, o súbelo a Google Drive y usa la app "Downloader". Ábrelo con un explorador de archivos en el TV box y acepta "orígenes desconocidos".

## Configurar
Al abrir la app por primera vez se te pedirá:
- **IP**: en la pantalla de la A1, Ajustes → WLAN. Te conviene fijarle una IP en tu router.
- **Código de acceso**: en la misma pantalla de WLAN.
- **Número de serie**: en Ajustes → Dispositivo, o en Bambu Handy / Bambu Studio.

Puedes volver a la configuración con el botón "Configurar" o con la tecla MENÚ del control.

## Si no conecta
- El TV box y la impresora deben estar en la misma red.
- Si no aparecen datos, activa el **Modo solo LAN** y luego el **Modo desarrollador** en la A1. Con eso, Bambu Handy deja de funcionar por la nube.
- Si no aparece la cámara, activa la opción de **liveview / vista en vivo en LAN** en los ajustes de la impresora.
- La A1 admite pocas conexiones de cámara a la vez. Si tienes Bambu Studio o Home Assistant mirando la cámara al mismo tiempo, es posible que no se vea aquí.
