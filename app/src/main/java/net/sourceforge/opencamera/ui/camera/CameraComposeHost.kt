package net.sourceforge.opencamera.ui.camera

import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import net.sourceforge.opencamera.ui.theme.OpenCameraM3Theme

/** Punto de entrada desde MainActivity hacia la capa Jetpack Compose Material 3. */
object CameraComposeHost {
    @JvmStatic
    fun attach(composeView: ComposeView, bridge: CameraUiBridge) {
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        composeView.setContent {
            OpenCameraM3Theme {
                CameraScreen(bridge = bridge)
            }
        }
    }
}
