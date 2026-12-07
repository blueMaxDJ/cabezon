package io.arraylabs.caltrainwidget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import io.arraylabs.caltrainwidget.ui.CaltrainTheme
import io.arraylabs.caltrainwidget.ui.HomeScreen
import io.arraylabs.caltrainwidget.widget.WidgetRefresh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CaltrainTheme {
                HomeScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val appContext = applicationContext
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { WidgetRefresh.refresh(appContext) }
            runCatching { WidgetRefresh.ensureFeedRefresh(appContext) }
        }
    }
}
