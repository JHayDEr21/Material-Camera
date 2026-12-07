---
trigger: always_on
description: Reglas estrictas de Material Design 3, bloqueo de Material 2, tokens oficiales y preservación del motor Camera2 de Open Camera.
---

# Material Design 3 Strict Rules (Open Camera Fork)

Consulta `.ai-refs/compose-samples/Reply/app/src/main/java/com/example/reply/ui/theme/` (`Color.kt`, `Theme.kt`, `Type.kt`, `Shapes.kt`) como fuente canónica de tokens M3.

## 1. Dependencias y Bloqueo M2
- Usar exclusivamente `androidx.compose.material3:material3` (vía Compose BOM reciente) y `androidx.compose.material:material-icons-extended`.
- Excluir explícitamente `androidx.compose.material:material` en Gradle para impedir cualquier importación accidental de Material 2.

## 2. Sistema de Color Oficial M3 (Cero Hardcoding)
- Prohibido usar `Color(0xFF...)` dentro de componentes UI.
- Usar `dynamicDarkColorScheme(context)` en Android 12+ con fallback a un `darkColorScheme()` oficial M3 (tema oscuro obligado para apps de cámara).
- Usar la jerarquía oficial de contenedores de superficie M3 para profundidad sin sombras sucias: `surfaceContainerLowest`, `surfaceContainerLow`, `surfaceContainer`, `surfaceContainerHigh`, `surfaceContainerHighest`, junto con `primaryContainer`, `onPrimaryContainer`, `secondaryContainer`, `onSurfaceVariant` y `outlineVariant`.

## 3. Formas y Tipografía M3
- Usar únicamente `MaterialTheme.shapes` (`extraSmall`, `small`, `medium`, `large`, `extraLarge`) o `CircleShape`. Prohibido inventar radios arbitrarios como `RoundedCornerShape(13.dp)`.
- Usar únicamente `MaterialTheme.typography` (`labelSmall`, `labelMedium`, `labelLarge`, `titleMedium`, `bodyMedium`).
- Para lecturas en vivo (ISO, velocidad de obturación, distancia de enfoque, zoom), forzar `fontFeatureSettings = "tnum"`.

## 4. Mapeo Estricto de Componentes M3
- **Botones superiores** (Flash, Timer, Ajustes, Cámara frontal/trasera): `FilledTonalIconButton`, `FilledIconButton` o `IconToggleButton`.
- **Selectores de relación de aspecto / resolución / modos rápidos**: `SingleChoiceSegmentedButtonRow` + `SegmentedButton` o `FilterChip`.
- **Selector principal de modos** (Foto, Pro/Manual, Video): `PrimaryScrollableTabRow` o `SecondaryTabRow` sin divisor inferior, o fila de `FilterChip` con animación M3.
- **Controles manuales Pro** (ISO, Obturación, Enfoque, Balance de Blancos): `Slider` nativo de Material 3 con etiqueta de valor tabular (`tnum`) y `AssistChip` para alternar `AUTO / MANUAL`.
- **Menús de configuración**: `ModalBottomSheet` con `ListItem`, `Switch` y `HorizontalDivider` nativos de M3.
- **Respuesta háptica obligatoria** en controles deslizantes y obturador mediante `LocalHapticFeedback`.

## 5. Preservación del Motor Open Camera
- No reescribir ni romper la lógica nativa de `CameraController2`, `Preview` ni `ImageSaver` que garantiza compatibilidad con Camera2 API y dispositivos Unisoc.
- La nueva UI en Compose debe conectarse como una capa limpia sobre el estado y los callbacks existentes de `MainActivity` / `MyApplicationInterface`.

## 6. Compilación Remota Obligatoria
- **Compilación remota obligatoria:** Prohibido ejecutar `./gradlew assembleDebug` o compilaciones completas en la terminal local para no saturar recursos. Para validar y generar instaladores, haz `git add`, `git commit` y `git push origin main` para que GitHub Actions compile y publique el Release automáticamente.
