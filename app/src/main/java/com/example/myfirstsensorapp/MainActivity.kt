package com.example.blackbox

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.material3.TopAppBar
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Info
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp


//import pour fonction RecIndicator

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp

//import animation apparition cartes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween

import android.content.ActivityNotFoundException
import android.widget.Toast

//import icones
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp



import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth

//animation voiture
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearOutSlowInEasing







class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BlackBoxScreen() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlackBoxScreen() {
    val ctx = LocalContext.current

    // UI state
    var recording by remember { mutableStateOf(false) }
    var speedKmh by remember { mutableStateOf(0f) }
    var aLong by remember { mutableStateOf(0f) }
    val aLongG = aLong / 9.80665f
    var yaw by remember { mutableStateOf(0f) }
    val events = remember { mutableStateListOf<String>() }
    var csvFile by remember { mutableStateOf<File?>(null) }
    var writer by remember { mutableStateOf<FileWriter?>(null) }

    //animation apparition cartes


    //ajouter vitesse max, 0-100, 100-0
    var maxSpeedKmh by remember { mutableStateOf(0f) }

    var zeroToHundredMs by remember { mutableStateOf<Long?>(null) }
    var hundredToZeroMs by remember { mutableStateOf<Long?>(null) }

    var zeroStartTime by remember { mutableStateOf<Long?>(null) }
    var fromHundredStartTime by remember { mutableStateOf<Long?>(null) }

    //distance
    var distanceMeters by remember { mutableStateOf(0f) }
    var lastLocationForDistance by remember { mutableStateOf<Location?>(null) }

    //animation voiture
    val carOffsetX by animateDpAsState(
        targetValue = if (recording) (-100).dp else 0.dp,
        animationSpec = tween(
            durationMillis = 800,
            easing = LinearOutSlowInEasing
        ),
        label = "carOffset"
    )



    // Permissions
    val askLocation = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* résultat géré par l'état recording */ }

    // location client
    val fusedClient = remember { LocationServices.getFusedLocationProviderClient(ctx) }
    var locCallback by remember { mutableStateOf<LocationCallback?>(null) }

    // Sensors
    val sensorManager = remember { ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    var sensorListener by remember { mutableStateOf<SensorEventListener?>(null) }
    val gravity = remember { floatArrayOf(0f, 0f, 0f) } // fallback pour retirer la gravité

    // détection (seuils + persistance)
    val BRAKE_THR = -3.0f
    val ACCEL_THR =  2.0f
    val TURN_THR  =  0.5f
    val DWELL_MS  = 300L

    var brakeStart by remember { mutableStateOf<Long?>(null) }
    var accelStart by remember { mutableStateOf<Long?>(null) }
    var turnStart  by remember { mutableStateOf<Long?>(null) }


    val scope = rememberCoroutineScope()
    var logJob by remember { mutableStateOf<Job?>(null) }

    // start recording
    fun startRecording() {
        // Réinitialise stats
        maxSpeedKmh = 0f
        zeroToHundredMs = null
        hundredToZeroMs = null
        zeroStartTime = null
        fromHundredStartTime = null
        distanceMeters = 0f
        lastLocationForDistance = null


        // permission
        if (!hasLocationPermission(ctx)) {
            askLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            return
        }
        // prépare CSV
        val name = "blackbox_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.csv"
        val file = File(ctx.getExternalFilesDir(null), name)
        val w = FileWriter(file, false).apply {
            appendLine("timestamp,lat,lon,speed_kmh,g_long,yaw,distance_m,event")
            flush()
        }


        csvFile = file; writer = w
        events.clear()

        // location updates
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 500L)
            .setMinUpdateIntervalMillis(250L).build()
        val cb  = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { loc ->
                    val now = System.currentTimeMillis()

                    // vitesse instantanée
                    speedKmh = loc.speed * 3.6f


                    // distance parcourue
                    lastLocationForDistance?.let { prev ->
                        val d = prev.distanceTo(loc)  // en mètres
                        if (!d.isNaN() && d > 0f) {
                            distanceMeters += d
                        }
                    }
                    lastLocationForDistance = loc


                    // 1) VITESSE MAX
                    if (speedKmh > maxSpeedKmh) {
                        maxSpeedKmh = speedKmh
                    }

                    // 2) 0-100 km/h
                    val isNearZero = speedKmh < 5f        // on considère 0 km/h  moins de 5 km/h
                    val isNearHundred = speedKmh >= 95f   // on considère 100 km/h au-dessus de 95

                    if (zeroToHundredMs == null) {
                        // on démarre le chrono quand on est proche de 0
                        if (zeroStartTime == null && isNearZero) {
                            zeroStartTime = now
                        }
                        // quand on atteint environ 100, on arrête le chrono
                        if (zeroStartTime != null && isNearHundred) {
                            zeroToHundredMs = now - zeroStartTime!!
                        }
                    }

                    // 3) 100-0 km/h (freinage)
                    if (hundredToZeroMs == null) {
                        // on démarre à partir de environ 100
                        if (fromHundredStartTime == null && isNearHundred) {
                            fromHundredStartTime = now
                        }
                        // on s'arrête quand on revient proche de 0
                        if (fromHundredStartTime != null && isNearZero) {
                            hundredToZeroMs = now - fromHundredStartTime!!
                        }
                    }

                    // log comme avant
                    logSample(
                        writer = writer,
                        loc = loc,
                        speedKmh = speedKmh,
                        gLong = aLongG,
                        yaw = yaw,
                        distanceMeters = distanceMeters,
                        event = null
                    )
                }

            }
        }
        if (
            ActivityCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            // On n'a pas la permission: on la redemande et on sort.
            askLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            return
        }

        fusedClient.requestLocationUpdates(req, cb, ctx.mainLooper)
        locCallback = cb

        val linear = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        val accel  = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyro   = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val now = System.currentTimeMillis()
                when (e.sensor.type) {
                    Sensor.TYPE_LINEAR_ACCELERATION -> {
                        aLong = e.values[0] // axe X = avant/arrière
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        // retire la gravité
                        val alpha = 0.9f
                        gravity[0] = alpha * gravity[0] + (1 - alpha) * e.values[0]
                        gravity[1] = alpha * gravity[1] + (1 - alpha) * e.values[1]
                        gravity[2] = alpha * gravity[2] + (1 - alpha) * e.values[2]
                        aLong = e.values[0] - gravity[0]
                    }
                    Sensor.TYPE_GYROSCOPE -> {
                        yaw = e.values[2] // rotation autour de Z virages
                    }
                }

                //detection freinage
                if (aLong <= BRAKE_THR) {
                    if (brakeStart == null) brakeStart = now
                    if (now - (brakeStart ?: now) >= DWELL_MS) {
                        events.add("Freinage fort (${aLong.format1()} m/s²) @ ${fmt(now)}")
                        logSample(
                            writer = writer,
                            loc = null,
                            speedKmh = speedKmh,
                            gLong = aLongG,
                            yaw = yaw,
                            distanceMeters = distanceMeters,
                            event = "BRAKE"
                        )

                        brakeStart = null
                    }
                } else brakeStart = null

                if (aLong >= ACCEL_THR) {
                    if (accelStart == null) accelStart = now
                    if (now - (accelStart ?: now) >= DWELL_MS) {
                        events.add("Accélération forte (${aLong.format1()} m/s²) @ ${fmt(now)}")

                        logSample(
                            writer = writer,
                            loc = null,
                            speedKmh = speedKmh,
                            gLong = aLongG,
                            yaw = yaw,
                            distanceMeters = distanceMeters,
                            event = "ACCEL"
                        )

                        accelStart = null
                    }
                } else accelStart = null


                if (abs(yaw) >= TURN_THR) {
                    if (turnStart == null) turnStart = now
                    if (now - (turnStart ?: now) >= DWELL_MS) {
                        val dir = if (yaw > 0) "Gauche" else "Droite"
                        events.add("Virage $dir (${yaw.format2()} rad/s)")
                        logSample(
                            writer = writer,
                            loc = null,
                            speedKmh = speedKmh,
                            gLong = aLongG,
                            yaw = yaw,
                            distanceMeters = distanceMeters,
                            event = "TURN_$dir"
                        )

                        turnStart = null
                    }
                } else turnStart = null
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        val rate = SensorManager.SENSOR_DELAY_GAME
        if (linear != null) sensorManager.registerListener(listener, linear, rate)
        else if (accel != null) sensorManager.registerListener(listener, accel, rate)
        if (gyro != null) sensorManager.registerListener(listener, gyro, rate)
        sensorListener = listener

        // au cas où pas de GPS
        logJob = scope.launch {
            while (true) {
                logSample(
                    writer = writer,
                    loc = null,
                    speedKmh = speedKmh,        // dernière vitesse connue
                    gLong = aLongG,             // accélération en G
                    yaw = yaw,                  // dernier yaw connu
                    distanceMeters = distanceMeters, // distance cumulée
                    event = null                // pas d’événement particulier
                )
                delay(200)
            }
        }


        recording = true
    }

    // Stop recording
    fun stopRecording() {
        recording = false
        sensorListener?.let { sensorManager.unregisterListener(it) }
        locCallback?.let { fusedClient.removeLocationUpdates(it) }
        logJob?.cancel()
        writer?.flush(); writer?.close(); writer = null
    }

    // UI
    Scaffold(topBar = { TopAppBar(title = { Text("BlackBox – Trace. Analyse. Improve.") }) }) { pad ->
    Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Image(
            painter = painterResource(R.drawable.ic_car_blackbox),
            contentDescription = "Voiture BlackBox",
            modifier = Modifier
                .offset(x = carOffsetX)
                .fillMaxWidth()
                .height(140.dp),
            contentScale = ContentScale.Fit,
            alignment = Alignment.Center
        )

        RecIndicator(isRecording = recording)



        AnimatedVisibility(
            visible = recording,
            enter = fadeIn(animationSpec = tween(700)) + expandVertically(animationSpec = tween(700)),
            exit  = fadeOut(animationSpec = tween(400)) + shrinkVertically(animationSpec = tween(400))
        ) {
            StatRow(
                speedKmh = speedKmh.roundToInt(),
                aLong = aLongG.format2(), //G force
                yaw = yaw.format2()
            )
        }


// performance
        Text("Performance", style = MaterialTheme.typography.titleMedium)

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SummaryChip(
                label = "Vitesse max",
                value = "${maxSpeedKmh.toInt()} km/h"
            )
            SummaryChip(
                label = "Distance",
                value = formatDistance(distanceMeters)
            )
            SummaryChip(
                label = "0-100",
                value = formatTimeSeconds(zeroToHundredMs)
            )
            SummaryChip(
                label = "100-0",
                value = formatTimeSeconds(hundredToZeroMs)
            )
        }


        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { if (!recording) startRecording() },
                enabled = !recording,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1E88E5)
                )
            ) {
                Text("Start")
            }
                Button(
                    onClick = { if (recording) stopRecording() },
                    enabled = recording,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Stop") }
            }

            Text("Événements", style = MaterialTheme.typography.titleMedium)
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(events) { e -> Text("• $e") }
            }

            if (!recording && csvFile != null) {
                Text("Fichier enregistré : ${csvFile!!.name}")
            }
        // bouton Partager (après Stop)
        if (!recording) {
            if (csvFile == null) {
                Text("Aucun fichier pour l’instant. Appuie sur Start puis Stop.")
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Fichier enregistré : ${csvFile!!.name}",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = { shareCsv(ctx, csvFile!!) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF25D366)
                        )
                    ) {
                        Text("Partager")
                    }

                }
            }
        }

    }
    }
}

// Helpers
@Composable
private fun StatRow(speedKmh: Int, aLong: String, yaw: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatCard(
            title = "Vitesse",
            value = "$speedKmh km/h",
            color = Color(0xFFE0E0E0),
            modifier = Modifier.weight(1f)
        )
        StatCard(
            title = "Accélération (G)",
            value = "$aLong g",
            color = Color(0xFFE0E0E0),
            modifier = Modifier.weight(1f)
        )
        StatCard(
            title = "Rotation",
            value = "$yaw rad/s",
            color = Color(0xFFE0E0E0),
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatTimeSeconds(ms: Long?): String {
    return if (ms == null) "-" else {
        val seconds = ms / 1000.0
        "${((seconds * 100).toInt() / 100.0)} s"
    }
}

private fun formatDistance(meters: Float): String {
    return if (meters < 1000f) {
        "${meters.toInt()} m"
    } else {
        val km = meters / 1000f
        "${((km * 100).toInt() / 100f)} km"
    }
}


@Composable
private fun SummaryChip(label: String, value: String) {
    ElevatedCard {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}


@Composable
private fun StatCard(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.height(140.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = color
        ),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}





private fun hasLocationPermission(ctx: Context): Boolean {
    val f = ActivityCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
    val c = ActivityCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION)
    return (f == PackageManager.PERMISSION_GRANTED) || (c == PackageManager.PERMISSION_GRANTED)
}

private fun fmt(ts: Long) =
    SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(ts))

private fun Float.format1() = ((this * 10f).toInt() / 10f).toString()
private fun Float.format2() = ((this * 100f).toInt() / 100f).toString()


private fun logSample(
    writer: FileWriter?,
    loc: Location?,
    speedKmh: Float,
    gLong: Float,
    yaw: Float,
    distanceMeters: Float,
    event: String?
) {
    val ts = System.currentTimeMillis()
    val lat = loc?.latitude?.toString() ?: ""
    val lon = loc?.longitude?.toString() ?: ""

    writer?.apply {
        appendLine(
            "$ts,$lat,$lon,$speedKmh,$gLong,$yaw,$distanceMeters,${event ?: ""}"
        )
        flush()
    }
}


private fun shareCsv(context: Context, file: File) {
    try {

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file
        )


        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }


        val chooser = Intent.createChooser(sendIntent, "Partager le fichier CSV")
        if (sendIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(chooser)
        } else {
            Toast.makeText(
                context,
                "Aucune application trouvée pour partager le fichier.",
                Toast.LENGTH_LONG
            ).show()
        }
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(
            context,
            "Impossible d’ouvrir le partage.",
            Toast.LENGTH_LONG
        ).show()
    } catch (e: IllegalArgumentException) {
        // arrive si le fichier n'est pas dans le chemin déclaré dans file_paths.xml
        Toast.makeText(
            context,
            "Erreur accès fichier CSV.",
            Toast.LENGTH_LONG
        ).show()
    } catch (e: Exception) {
        Toast.makeText(
            context,
            "Erreur lors du partage.",
            Toast.LENGTH_LONG
        ).show()
    }
}


@Composable
fun RecIndicator(isRecording: Boolean) {
    if (!isRecording) return

    val scale = remember { Animatable(1f) }

    // Animation qui “pulse”
    LaunchedEffect(Unit) {
        while (true) {
            scale.animateTo(1.3f, animationSpec = tween(500))
            scale.animateTo(1f, animationSpec = tween(500))
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(14.dp * scale.value)
                .background(MaterialTheme.colorScheme.error, CircleShape)
        )
        Text("REC", color = MaterialTheme.colorScheme.error)
    }
}