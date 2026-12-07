# Material Camera


Fork moderno de **Open Camera** rediseñado bajo la especificación oficial de **Material Design 3 (Material You)** en **Jetpack Compose**, manteniendo intacto el motor nativo de cámara (**Camera2 API**, controles manuales y captura **RAW/DNG**).

## Características principales

- **Material Design 3 nativo:** tema oscuro obligatorio con soporte de color dinámico (`dynamicDarkColorScheme`) en Android 12+ y jerarquía oficial de superficies tonales.
- **Modos Foto, Pro y Video:** selector principal de modos, barra superior de acciones rápidas (flash, temporizador, RAW y ajustes) y telemetría en vivo con cifras tabulares (`tnum`).
- **Controles manuales Pro:** ajuste en tiempo real de **ISO**, **velocidad de obturación**, **enfoque manual**, **balance de blancos (K)** y **compensación de exposición (EV)** con alternancia `AUTO / MANUAL` y respuesta háptica.
- **Hoja de ajustes rápidos (`ModalBottomSheet`):** temporizador (`Off / 3s / 5s / 10s`), formato RAW/JPG, cuadrícula 3×3, *focus peaking* y nivel automático.
- **Encuadre y color:** seis relaciones de aspecto con recorte central JPEG (sin alterar RAW/DNG) y cinco perfiles de color.
- **IA opcional:** Gemini para sugerencias de exposición y Replicate para copias mejoradas. Las API Keys se cifran con Android Keystore; las imágenes se envían al proveedor seleccionado solo al solicitar análisis/mejora o al activar explícitamente la mejora automática por Wi-Fi.
- **Motor Open Camera preservado:** compatibilidad intacta con `CameraController2`, `Preview` e `ImageSaver` (incluyendo soporte de dispositivos Unisoc).

## Compilación y Releases

La compilación se ejecuta de forma remota mediante **GitHub Actions** ([`.github/workflows/release.yml`](.github/workflows/release.yml)), que genera y publica automáticamente el APK instalable en **GitHub Releases** en cada `push` a `main`.

## Licencia

Basado en **Open Camera**, distribuido bajo la licencia [GPL-3.0](gpl-3.0.txt).
