---
description: Reglas arquitectónicas y de diseño estricto Material Design 3 para el fork moderno de Open Camera.
---

# Reglas del Proyecto — Open Camera Fork (Material Design 3 + Camera2)

Este proyecto es un fork moderno de **Open Camera** rediseñado al **100% bajo la especificación oficial de Material Design 3 (M3)** en Jetpack Compose, manteniendo intacto su motor nativo de cámara (Camera2 / Manual Controls / RAW).

La referencia local oficial ("Ground Truth") para tokens y estructura de tema M3 está en:
`.ai-refs/compose-samples/Reply/app/src/main/java/com/example/reply/ui/theme/` (`Color.kt`, `Theme.kt`, `Type.kt`, `Shapes.kt`).

---

## Reglas Inquebrantables

### 1. Dependencias y Bloqueo de Material 2
- Usar exclusivamente `androidx.compose.material3:material3` (mediante un Compose BOM reciente) y `androidx.compose.material:material-icons-extended`.
- Excluir explícitamente `androidx.compose.material:material` en Gradle (`configurations.all` o exclusión de dependencias) para impedir cualquier importación accidental de Material 2 (`androidx.compose.material.*`).

### 2. Sistema de Color Oficial M3 (Cero Hardcoding)
- **Prohibido** usar `Color(0xFF...)` dentro de componentes UI. Todos los colores deben provenir de `MaterialTheme.colorScheme`.
- Usar `dynamicDarkColorScheme(context)` en Android 12+ (`Build.VERSION_CODES.S`) con fallback a un `darkColorScheme()` oficial M3 (tema oscuro obligado para apps de cámara).
- Usar la jerarquía oficial de contenedores de superficie M3 para profundidad sin sombras sucias:
  - `surfaceContainerLowest`, `surfaceContainerLow`, `surfaceContainer`, `surfaceContainerHigh`, `surfaceContainerHighest`
  - Junto con `primaryContainer`, `onPrimaryContainer`, `secondaryContainer`, `onSurfaceVariant` y `outlineVariant`.

### 3. Formas y Tipografía M3
- Usar únicamente `MaterialTheme.shapes` (`extraSmall`, `small`, `medium`, `large`, `extraLarge`) o `CircleShape`.
- **Prohibido** inventar radios arbitrarios en componentes (p. ej. `RoundedCornerShape(13.dp)`).
- Usar únicamente `MaterialTheme.typography` (`labelSmall`, `labelMedium`, `labelLarge`, `titleMedium`, `bodyMedium`, etc.).
- Para lecturas en vivo (ISO, velocidad de obturación, distancia de enfoque, zoom), forzar `fontFeatureSettings = "tnum"`.

### 4. Mapeo Estricto de Componentes M3
- **Botones superiores** (Flash, Timer, Ajustes, Cámara frontal/trasera): `FilledTonalIconButton`, `FilledIconButton` o `IconToggleButton`.
- **Selectores de relación de aspecto / resolución / modos rápidos**: `SingleChoiceSegmentedButtonRow` + `SegmentedButton` o `FilterChip`.
- **Selector principal de modos** (Foto, Pro/Manual, Video): `PrimaryScrollableTabRow` o `SecondaryTabRow` sin divisor inferior, o fila de `FilterChip` con animación M3.
- **Controles manuales Pro** (ISO, Obturación, Enfoque, Balance de Blancos): `Slider` nativo de Material 3 con etiqueta de valor tabular (`tnum`) y `AssistChip` para alternar `AUTO / MANUAL`.
- **Menús de configuración**: `ModalBottomSheet` con `ListItem`, `Switch` y `HorizontalDivider` nativos de M3.
- **Respuesta háptica obligatoria** en controles deslizantes y obturador mediante `LocalHapticFeedback`.

### 5. Preservación del Motor Open Camera
- **No reescribir ni romper** la lógica nativa de `CameraController2`, `Preview` ni `ImageSaver` que garantiza compatibilidad con Camera2 API y dispositivos Unisoc.
- La nueva UI en Jetpack Compose debe conectarse como una capa limpia (`ComposeView` / estado desacoplado) sobre el estado y los callbacks existentes de `MainActivity` y `MyApplicationInterface`.

### 6. Compilación Remota Obligatoria
- **Prohibido** ejecutar `./gradlew assembleDebug` o compilaciones completas en la terminal local para no saturar recursos. Para validar y generar instaladores, haz `git add`, `git commit` y `git push origin main` para que GitHub Actions compile y publique el Release automáticamente.
