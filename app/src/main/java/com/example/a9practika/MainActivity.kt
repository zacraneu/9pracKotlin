package com.example.a9practika

import android.app.*
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.work.*
import kotlinx.coroutines.delay
import kotlin.random.Random

const val CHANNEL_ID = "weather_channel"
const val NOTIFICATION_ID = 1001
const val UNIQUE_WORK = "weather_work"
const val KEY_CITY = "city"
const val KEY_TEMP = "temp"
const val KEY_STATUS = "status"
const val KEY_CONDITION = "condition"

data class CityWeather(
    val temp: Int,
    val condition: String
)

val CONDITIONS = listOf("Ясно", "Облачно", "Дождь", "Снег", "Туман")

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createNotificationChannel()
        WorkManager.getInstance(this).cancelUniqueWork(UNIQUE_WORK)

        setContent {
            var coldStart by remember { mutableStateOf(true) }

            var started by remember { mutableStateOf(false) }

            val cities = remember {
                mutableStateMapOf<String, CityWeather?>(
                    "Москва" to null,
                    "Лондон" to null,
                    "Нью-Йорк" to null
                )
            }

            var avgTemp by remember { mutableStateOf<Int?>(null) }

            MaterialTheme {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                    cities.forEach { (city, weather) ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text(city, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(6.dp))

                                when {
                                    weather == null && started -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Загрузка...")
                                        }
                                    }

                                    weather == null && !started -> {
                                        Text("Ожидание")
                                    }

                                    else -> {
                                        Text("Готово")
                                    }
                                }
                            }
                        }
                    }

                    if (avgTemp != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(Modifier.padding(16.dp)) {

                                Text("Итоговый прогноз:", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))

                                cities.forEach { (city, weather) ->
                                    weather?.let {
                                        Text("$city: ${it.temp}°C, ${it.condition}")
                                    }
                                }

                                Spacer(Modifier.height(12.dp))

                                Text("Средняя температура: +$avgTemp°C")
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    if (!started) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                started = true
                                avgTemp = null
                                cities.keys.forEach { cities[it] = null }
                                startWeatherWork(this@MainActivity)
                            }
                        ) {
                            Text("Собрать прогноз")
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {

                            Button(
                                modifier = Modifier.weight(1f),
                                enabled = false,
                                onClick = {}
                            ) {
                                Text("В процессе...")
                            }

                            Button(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    WorkManager.getInstance(this@MainActivity)
                                        .cancelUniqueWork(UNIQUE_WORK)

                                    started = false
                                    avgTemp = null
                                    cities.keys.forEach { cities[it] = null }
                                }
                            ) {
                                Text("Отменить")
                            }
                        }
                    }
                }
            }

            LaunchedEffect(Unit) {
                WorkManager.getInstance(this@MainActivity)
                    .getWorkInfosForUniqueWorkLiveData(UNIQUE_WORK)
                    .observe(this@MainActivity) { list ->

                        if (coldStart) {
                            coldStart = false
                            return@observe
                        }

                        list.forEach { info ->
                            val city = info.outputData.getString(KEY_CITY)
                            val temp = info.outputData.getInt(KEY_TEMP, Int.MIN_VALUE)
                            val cond = info.outputData.getString(KEY_CONDITION)
                            val status = info.outputData.getString(KEY_STATUS)

                            if (city != null && temp != Int.MIN_VALUE && cond != null) {
                                cities[city] = CityWeather(temp, cond)
                            }

                            if (status == "final") {
                                avgTemp = info.outputData.getInt(KEY_TEMP, 0)
                                started = false
                            }
                        }
                    }
            }
        }
    }

    private fun startWeatherWork(context: Context) {

        val cityWorkers = listOf("Москва", "Лондон", "Нью-Йорк").map { city ->
            OneTimeWorkRequestBuilder<CityWorker>()
                .setInputData(workDataOf(KEY_CITY to city))
                .build()
        }

        val finalWorker = OneTimeWorkRequestBuilder<FinalWorker>().build()

        WorkManager.getInstance(context)
            .beginUniqueWork(UNIQUE_WORK, ExistingWorkPolicy.REPLACE, cityWorkers)
            .then(finalWorker)
            .enqueue()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Weather",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}

class CityWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {

        val city = inputData.getString(KEY_CITY) ?: return Result.failure()

        setForegroundAsync(foreground("Загружаем погоду: $city"))

        delay(Random.nextLong(2000, 4000))

        val temp = Random.nextInt(-5, 25)
        val condition = CONDITIONS.random()

        update("Готово: $city")

        return Result.success(
            workDataOf(
                KEY_CITY to city,
                KEY_TEMP to temp,
                KEY_CONDITION to condition
            )
        )
    }

    private fun foreground(text: String): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Прогноз погоды")
            .setContentText(text)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= 34) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun update(text: String) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, foreground(text).notification)
    }
}

class FinalWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {

        setForegroundAsync(foreground("Формируем итоговый отчёт..."))

        delay(1500)

        val avg = Random.nextInt(5, 18)

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle("Отчёт готов")
                .setContentText("Средняя температура: +$avg°C")
                .setOngoing(false)
                .build()
        )

        return Result.success(
            workDataOf(
                KEY_STATUS to "final",
                KEY_TEMP to avg
            )
        )
    }

    private fun foreground(text: String): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Прогноз погоды")
            .setContentText(text)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= 34) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }
}


