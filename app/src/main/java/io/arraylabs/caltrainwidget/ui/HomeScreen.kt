package io.arraylabs.caltrainwidget.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.arraylabs.caltrainwidget.data.BoardLoader
import io.arraylabs.caltrainwidget.data.Here
import io.arraylabs.caltrainwidget.schedule.Board
import io.arraylabs.caltrainwidget.schedule.Train
import io.arraylabs.caltrainwidget.schedule.arriveLabel
import io.arraylabs.caltrainwidget.schedule.clockLabel
import io.arraylabs.caltrainwidget.schedule.departLabel
import io.arraylabs.caltrainwidget.schedule.relativeLabel
import io.arraylabs.caltrainwidget.schedule.sourceLabel
import io.arraylabs.caltrainwidget.schedule.trainMeta
import io.arraylabs.caltrainwidget.widget.CaltrainWidgetReceiver
import io.arraylabs.caltrainwidget.widget.WidgetRefresh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var board by remember { mutableStateOf<Board?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var located by remember { mutableStateOf(Here.canLocate(context)) }
    var background by remember { mutableStateOf(Here.allowsBackground(context)) }
    val scope = rememberCoroutineScope()
    val backgroundPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        background = Here.allowsBackground(context)
        tick++
    }
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        located = granted || Here.canLocate(context)
        tick++
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val locatedNow = rememberUpdatedState(located)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            val can = Here.canLocate(context)
            background = Here.allowsBackground(context)
            if (can && !locatedNow.value) {
                located = true
                tick++
            } else {
                located = can
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (!located) locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    LaunchedEffect(tick) {
        try {
            board = withContext(Dispatchers.Default) { BoardLoader.load(context, freshLocation = true) }
            error = null
            withContext(Dispatchers.IO) {
                runCatching { WidgetRefresh.refresh(context.applicationContext) }
            }
        } catch (thrown: Throwable) {
            error = thrown.message ?: "Couldn't read the schedule"
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Caltrain",
                color = CaltrainRed,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = board?.place?.let { "From ${it.title}" } ?: "San Francisco or Redwood City",
                style = MaterialTheme.typography.titleMedium,
            )
            when {
                error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                board == null -> CircularProgressIndicator()
                !located -> {
                    Text("Allow location so the next two trains are from the station you're near.")
                    Button(
                        onClick = { locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Allow location")
                    }
                    TextButton(
                        onClick = { openLocationSettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Open settings")
                    }
                }
                else -> {
                    val shown = board!!
                    val place = shown.place
                    Text(
                        text = "${sourceLabel(shown)} · as of ${clockLabel(shown.now, shown.zone)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (place == null) {
                        Text("Waiting for a location fix.")
                    } else {
                        Text(
                            text = "Next two trains to ${place.toward}",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        TrainCard("Next", shown.trains.getOrNull(0), shown, place.toward)
                        TrainCard("Following", shown.trains.getOrNull(1), shown, place.toward)
                    }
                }
            }
            Button(
                onClick = { requestPin(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Add widget to home screen")
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            runCatching { WidgetRefresh.refresh(context.applicationContext) }
                        }
                        tick++
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Refresh")
            }
            if (located && !background) {
                TextButton(
                    onClick = { backgroundPermission.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Allow location all the time")
                }
                Text(
                    text = "The widget can then switch between San Francisco and Redwood City while the app is closed. Choose Allow all the time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Times are live predictions from Caltrain. A train marked Scheduled is from the timetable because it was not in the live feed. Long-press the home screen and choose Widgets if the button doesn't place it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TrainCard(title: String, train: Train?, board: Board, station: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (train == null) {
                Text("No train scheduled", style = MaterialTheme.typography.headlineSmall)
                return@Column
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = departLabel(board.now, train.depart, board.zone),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = relativeLabel(board.now, train.depart, board.zone),
                    color = CaltrainRed,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
            Text(
                text = trainMeta(train),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = arriveLabel(train, board.zone, station),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun openLocationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    context.startActivity(intent)
}

private fun requestPin(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val provider = ComponentName(context, CaltrainWidgetReceiver::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported) {
        manager.requestPinAppWidget(provider, null, null)
    }
}

@Composable
fun CaltrainTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 && dark -> androidx.compose.material3.dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> androidx.compose.material3.dynamicLightColorScheme(context)
        dark -> androidx.compose.material3.darkColorScheme(primary = CaltrainRed)
        else -> androidx.compose.material3.lightColorScheme(primary = CaltrainRed)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

private val CaltrainRed = androidx.compose.ui.graphics.Color(0xFFCE202F)
