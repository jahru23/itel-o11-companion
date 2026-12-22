package id.o11.companion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import id.o11.companion.ui.O11App
import id.o11.companion.ui.theme.O11
import id.o11.companion.ui.theme.O11Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = O11.Bg.toArgb()
        window.navigationBarColor = O11.Surface.toArgb()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        setContent {
            O11Theme {
                O11App()
            }
        }
    }
}
