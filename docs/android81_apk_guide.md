# Guida build APK Android 8.1 (H20/M99) — output subagent

Fonte: subagent `ses_dcd41b6b5ffcVbn3nbXj4ZexEn` (2026-12-01). Contenuto read-only/guida; nessuna modifica al device.

## Contesto workspace (osservato, sola lettura)

Nel workspace sono già presenti `watch-apk/`, `gadgetbridge/`, `m99_reverse_engineering/`, e vari report. La guida sotto propone un **nuovo progetto watch app separato**, senza toccare i file esistenti. L’installazione APK sul dispositivo viene trattata come passaggio esterno già risolto.

---

## 1) Struttura progetto minima

### Scelte consigliate

| Voce | Consiglio | Motivazione |
|---|---|---|
| Linguaggio | **Kotlin** (primario) o Java | Kotlin riduce boilerplate; Java va bene se il team lo preferisce. Per API 27 entrambi ok. |
| `minSdk` | **27** | Target dedicato Android 8.1/Oreo MR1. Evita compatibilità inutile. |
| `targetSdk` | **27** (iniziale) / 28 max se testato | Per device dedicato/vendor ROM, `targetSdk 27` riduce sorprese di behavior changes. Se si alza, verificare permessi/background/BLE. |
| `compileSdk` | **34** (o 33) | Consente toolchain moderna; non cambia il runtime del device. Richiede AGP/JDK compatibili. |
| AGP | 8.2+ | Con Gradle 8.2+. Verificare compatibilità con JDK 17. |
| JDK | **17** | Standard per AGP moderno. |
| Build system | Gradle Kotlin DSL (`build.gradle.kts`) o Groovy | Kotlin DSL più tipizzato; Groovy più diffuso negli esempi legacy. |
| Dipendenze | Minime: AndroidX core/appcompat, lifecycle/service se serve | Evitare librerie pesanti sul watch. |

> Nota: per un prototipo interno su ROM nota, si può anche usare `compileSdk 27/28` con toolchain vecchia, ma è scomodo. Meglio toolchain moderna, `targetSdk` prudente.

### Struttura minima

```text
h20-watch-app/
├── .gitignore
├── build.gradle.kts                # root
├── settings.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── gradle/
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/
        └── main/
            ├── AndroidManifest.xml
            ├── java/com/example/h20watch/
            │   ├── MainActivity.kt
            │   ├── sensor/
            │   │   └── SensorCollector.kt
            │   ├── service/
            │   │   └── SensorForegroundService.kt
            │   └── ble/
            │       ├── BleGattServerManager.kt
            │       └── BleConstants.kt
            └── res/
                ├── layout/activity_main.xml
                ├── values/strings.xml
                ├── values/themes.xml
                └── drawable/ic_stat_watch.xml
```

### Comandi di scaffolding (da shell)

```bash
# Dal workspace
cd "/mnt/home/Scaricati/test/smartwhatch rom"
mkdir -p h20-watch-app/app/src/main/{java/com/example/h20watch/{sensor,service,ble},res/{layout,values,drawable}}
cd h20-watch-app

# Se hai Gradle installato: crea wrapper
gradle wrapper --gradle-version 8.7

# Oppure copia gradlew/gradle wrapper da un progetto Android esistente affidabile.
# Poi inizializza i file Gradle/manifest come negli snippet sotto.
```

> Android Studio “New Project (Empty Views Activity/No Activity)” genera la struttura più velocemente. Da CLI puro, crea i file manualmente e usa `./gradlew assembleDebug`.

---

## 2) Gradle e Manifest essenziali

### `settings.gradle.kts` (root)

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "h20-watch-app"
include(":app")
```

### `build.gradle.kts` (root)

```kotlin
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}
```

### `app/build.gradle.kts`

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.h20watch"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.h20watch"
        minSdk = 27          // Android 8.1 watch target
        targetSdk = 27       // prudente per device dedicato; rivalutare dopo test
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.2")
    implementation("androidx.lifecycle:lifecycle-service:2.8.4") // opzionale, utile per LifecycleService

    // Test minimi
    testImplementation("junit:junit:4.13.2")
}
```

> Dipendenze intenzionalmente minime. Nessuna libreria BLE obbligatoria: per GATT server si può usare API Android `BluetoothGattServer`. Nordic BLE library è utile soprattutto lato client/central; per peripheral/server semplice non è necessaria.

### `AndroidManifest.xml`

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <!-- BLE: API 27. ACCESS_FINE_LOCATION spesso necessario per scan; 
         per advertising/GATT server su alcune ROM può non essere richiesto,
         ma dichiararlo evita sorprese e semplifica debug. -->
    <uses-permission android:name="android.permission.BLUETOOTH" />
    <uses-permission android:name="android.permission.BLUETOOTH_ADMIN" />
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />

    <!-- Foreground service / boot / wake -->
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />

    <!-- Sensori -->
    <uses-permission android:name="android.permission.BODY_SENSORS" />
    <!-- ACTIVITY_RECOGNITION esiste da API 29; su API 27 lo step counter
         normalmente non richiede questo runtime permission. Verificare su vendor ROM. -->

    <!-- Dichiarazioni feature: required=false per non bloccare install,
         poi controllare a runtime. -->
    <uses-feature android:name="android.hardware.bluetooth_le" android:required="false" />
    <uses-feature android:name="android.hardware.sensor.heartrate" android:required="false" />
    <uses-feature android:name="android.hardware.sensor.accelerometer" android:required="false" />
    <uses-feature android:name="android.hardware.sensor.stepcounter" android:required="false" />

    <application
        android:allowBackup="false"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.AppCompat.DayNight.NoActionBar">

        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <service
            android:name=".service.SensorForegroundService"
            android:enabled="true"
            android:exported="false" />

        <!-- Opzionale: riavvio dopo boot -->
        <receiver
            android:name=".service.BootReceiver"
            android:enabled="true"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
            </intent-filter>
        </receiver>

    </application>
</manifest>
```

---

## 3) Lettura sensori con `SensorManager`

### Sensori tipici da verificare sul device

| Obiettivo | Tipo `Sensor` | Note |
|---|---|---|
| Frequenza cardiaca | `Sensor.TYPE_HEART_RATE` | Richiede `BODY_SENSORS` runtime su API 23+. Vendor può usare HAL custom o non esporlo in modo standard. |
| Accelerometro | `Sensor.TYPE_ACCELEROMETER` | Quasi sempre presente. |
| Passi cumulativi | `Sensor.TYPE_STEP_COUNTER` | Contatore cumulativo da boot; non tutti i watch lo espongono. |
| Passi/evento | `Sensor.TYPE_STEP_DETECTOR` | Eventi singoli. |
| Battito raw/PPG | Spesso **non** standard | Molti watch usano driver/vendor service proprietari. |

### Pattern minimo

```kotlin
class SensorCollector(
    context: Context,
    private val onReading: (type: Int, values: FloatArray, tsNanos: Long) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    fun availableSensors(): Map<String, Boolean> = mapOf(
        "heart_rate" to (sensorManager.getDefaultSensor(Sensor.TYPE_HEART_RATE) != null),
        "accelerometer" to (sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null),
        "step_counter" to (sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null),
    )

    fun start() {
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.also {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.also {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        sensorManager.getDefaultSensor(Sensor.TYPE_HEART_RATE)?.also {
            // HR può richiedere delay specifico; alcuni vendor ignorano il rate richiesto.
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        onReading(event.sensor.type, event.values.clone(), event.timestamp)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
```

### Permessi runtime (API 27)

```kotlin
private val runtimePerms = arrayOf(
    Manifest.permission.BODY_SENSORS,
    Manifest.permission.ACCESS_FINE_LOCATION, // utile per BLE scan/compatibilità
)

fun hasAllPerms(ctx: Context) = runtimePerms.all {
    ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
}

// In Activity:
ActivityCompat.requestPermissions(this, runtimePerms, 1001)
```

> Su Android 8.1, controllare il permesso prima di registrare HR. Se negato, degradare con grazia (accel/steps only).

---

## 4) Foreground Service per raccolta continua

Android 8.1 limita l’esecuzione in background: per raccolta continua usare un **foreground service** con notifica persistente.

### Regole chiave API 27

- Avviare con `ContextCompat.startForegroundService(...)` quando l’app non è in foreground.
- Chiamare `startForeground(NOTIF_ID, notification)` entro ~5 secondi dal `onCreate/onStartCommand`.
- Creare **Notification Channel** prima di `startForeground` (obbligatorio da API 26).
- Il servizio può essere killato in condizioni di memoria/Doze/vendor aggressivo; progettare per ripartenza.

### Scheletro

```kotlin
class SensorForegroundService : Service() {
    private lateinit var collector: SensorCollector

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification("Collecting sensors"))
        collector = SensorCollector(this) { type, values, ts ->
            // TODO: bufferizzare e inviare via BLE notify / log locale
        }
        collector.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        collector.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(
            CHANNEL_ID, "Sensor collection",
            NotificationManager.IMPORTANCE_LOW
        )
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("H20 Watch")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_stat_watch) // icona monocromatica
            .setOngoing(true)
            .build()

    companion object {
        const val CHANNEL_ID = "sensor_fg"
        const val NOTIF_ID = 100
    }
}
```

> Per riavvio dopo boot: `BOOT_COMPLETED` receiver + avvio foreground service. Alcune ROM richiedono whitelist/autostart manuale; documentare come limitazione operativa.

---

## 5) BLE GATT Server (peripheral) / Nordic UART / profilo custom

### Scelta profilo

| Opzione | Quando usarla | Pro |
|---|---|---|
| **Nordic UART Service (NUS)** | Prototipo rapido, stream byte/JSON/CBOR | Semplice, molti tool/esp/client lo conoscono |
| **Profilo GATT custom** | Integrazione stabile con Gadgetbridge/protocollo definito | Contratto chiaro, caratteristiche tipizzate, estensibile |

**Raccomandazione pratica**: iniziare con **NUS-like** per validare trasporto, poi migrare a profilo custom con UUID propri e caratteristiche separate (HR, steps, accel batch, control, status).

### Nordic UART UUID (noti)

```kotlin
object NusUuids {
    val SERVICE: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    val RX: UUID      = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E") // phone -> watch (write)
    val TX: UUID      = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E") // watch -> phone (notify)
    val CCCD: UUID    = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}
```

### Checklist runtime BLE peripheral

1. `BluetoothManager`/`BluetoothAdapter` presenti.
2. `adapter.isMultipleAdvertisementSupported()` e/o `bluetoothLeAdvertiser != null`.
3. Bluetooth abilitato.
4. Permessi concessi.
5. Aprire GATT server: `bluetoothManager.openGattServer(context, callback)`.
6. Aggiungere service con caratteristiche.
7. Avviare advertising con `AdvertiseSettings` + `AdvertiseData` (includere service UUID).
8. Gestire `onDescriptorWriteRequest` per CCCD (notify abilitate).

### Scheletro GATT server

```kotlin
class BleGattServerManager(private val ctx: Context) {
    private val btMgr = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? = btMgr.adapter
    private var gattServer: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private val subscribed = mutableSetOf<BluetoothDevice>()

    private val callback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_DISCONNECTED) subscribed.remove(device)
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray
        ) {
            if (descriptor.uuid == NusUuids.CCCD) {
                if (value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)) {
                    subscribed.add(device)
                } else {
                    subscribed.remove(device)
                }
            }
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            }
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray
        ) {
            // RX: comando in ingresso dal telefono/Gadgetbridge
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            }
        }
    }

    fun start(): Boolean {
        val adv = adapter?.bluetoothLeAdvertiser ?: return false
        advertiser = adv
        gattServer = btMgr.openGattServer(ctx, callback) ?: return false

        val service = BluetoothGattService(NusUuids.SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val tx = BluetoothGattCharacteristic(
            NusUuids.TX,
            BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        tx.addDescriptor(BluetoothGattDescriptor(NusUuids.CCCD,
            BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE))
        val rx = BluetoothGattCharacteristic(
            NusUuids.RX,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        service.addCharacteristic(tx)
        service.addCharacteristic(rx)
        gattServer?.addService(service)

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setConnectable(true)
            .setTimeout(0)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .build()
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .addServiceUuid(ParcelUuid(NusUuids.SERVICE))
            .build()
        adv.startAdvertising(settings, data, advertiseCallback)
        return true
    }

    fun notify(payload: ByteArray) {
        val server = gattServer ?: return
        val svc = server.getService(NusUuids.SERVICE) ?: return
        val tx = svc.getCharacteristic(NusUuids.TX) ?: return
        tx.value = payload
        for (dev in subscribed) {
            server.notifyCharacteristicChanged(dev, tx, false)
        }
    }

    fun stop() {
        advertiser?.stopAdvertising(advertiseCallback)
        gattServer?.close()
        gattServer = null
        subscribed.clear()
    }

    private val advertiseCallback = object : AdvertiseCallback() {}
}
```

> Questo è uno scheletro didattico: in produzione aggiungere code, MTU, frammentazione, stato connessione, retry `addService`, gestione `onMtuChanged`, e logging.

---

## 6) Limitazioni Android 8.1 / watch vendor

| Area | Limitazione | Mitigazione |
|---|---|---|
| Background execution | API 26+ limita servizi background | Foreground service + notifica; testare Doze/app standby. |
| Boot/startup | Alcune ROM bloccano autostart | `BOOT_COMPLETED`, whitelist batteria/autostart vendor-specific. |
| BLE peripheral | Non tutti i chipset/ROM supportano advertising/peripheral bene | Controllare `bluetoothLeAdvertiser`, `isMultipleAdvertisementSupported`; fallback a central-only o protocollo alternativo. |
| BLE stability | Stack BLE vendor può essere fragile | Timeout, reconnect, piccole MTU, chunking, log estesi. |
| Sensori HR/steps | Possono non essere esposti via `SensorManager` standard | Enumerare sensori reali; se assenti, serve integrazione vendor/HAL (fuori scope, dipende dal device). |
| Permessi | `BODY_SENSORS` runtime; location per BLE in molti casi | Richiedere on-demand, spiegare all’utente, degradare. |
| Battery | FG service + BLE + HR = consumo alto | Campionamento configurabile, batch, disable HR quando non serve. |
| API 27 | No `FOREGROUND_SERVICE` typed come API 29+, no `BLUETOOTH_CONNECT/SCAN` API 31+ | Usare permessi legacy corretti; tenere targetSdk prudente. |
| Multi-process/vendor services | ROM watch spesso ha servizi proprietari | Non assumere stessi comportamenti di un Pixel/AOSP. |

**Punto critico da validare presto**: supporto reale *peripheral/GATT server + advertising* sul H20/M99. Fare un POC minimo prima di costruire il protocollo completo.

---

## 7) Layout repo/cartelle consigliato nel workspace

Dato che il workspace contiene già reverse engineering e Gadgetbridge, separare nettamente:

```text
/mnt/home/Scaricati/test/smartwhatch rom/
├── gadgetbridge/                      # esistente: client Android/companion side
├── m99_reverse_engineering/           # esistente: RE, log, esperimenti
├── research/                          # esistente
├── docs/                              # esistente
├── watch-app/                         # NUOVO: app watch da installare sul H20/M99
│   ├── README.md
│   ├── build.gradle.kts
│   ├── settings.gradle.kts
│   ├── gradle.properties
│   ├── gradle/wrapper/...
│   └── app/
│       └── src/main/...
├── protocol/                          # NUOVO opzionale: spec condivisa watch<->phone
│   ├── README.md
│   ├── gatt-profile.md
│   └── examples/
└── tools/                             # NUOVO opzionale: script test BLE/logcat
    ├── ble_smoke_test.md
    └── adb_logcat.sh
```

### Regole di separazione

- **`watch-app/`**: solo codice APK watch (sensori, FG service, GATT server). Nessuna dipendenza da codice Gadgetbridge.
- **`gadgetbridge/`**: modifiche lato companion in branch/fork separati; consuma la spec in `protocol/`.
- **`protocol/`**: contratto neutrale (UUID, caratteristiche, payload, versioning). Questo evita accoppiamento “a caso”.
- **`m99_reverse_engineering/`**: artefatti RE e prove; non diventa il codice di produzione.

---

## 8) Checklist implementazione

### Setup
- [ ] Creare `watch-app/` con struttura Gradle/Android.
- [ ] Configurare `minSdk 27`, `targetSdk 27`, `compileSdk 34`, JDK 17.
- [ ] Aggiungere icona notifica monocromatica (`ic_stat_watch`).

### Permessi e UX minima
- [ ] Richiedere `BODY_SENSORS` e `ACCESS_FINE_LOCATION` a runtime.
- [ ] Mostrare stato: permessi, sensori disponibili, BLE advertising, client connesso.
- [ ] Gestire graceful degradation se un sensore manca.

### Sensori
- [ ] Enumerare sensori reali con `SensorManager.getSensorList(Sensor.TYPE_ALL)` al primo avvio.
- [ ] Verificare presenza HR / accelerometro / step counter.
- [ ] Loggare `onAccuracyChanged` per HR (spesso indica qualità/contatto).

### Foreground service
- [ ] Creare Notification Channel prima di `startForeground`.
- [ ] Avviare servizio da Activity con `startForegroundService`.
- [ ] Restituire `START_STICKY`; valutare riavvio boot.
- [ ] Verificare comportamento con schermo spento/Doze.

### BLE GATT server
- [ ] Verificare supporto peripheral/advertiser a runtime.
- [ ] GATT service + TX notify + RX write + CCCD.
- [ ] Tracciare MTU e frammentare payload > MTU-3.
- [ ] Definire payload versionato (es. `[ver][type][len][data]` o JSON solo in POC).
- [ ] Test con nRF Connect / LightBlue prima di Gadgetbridge.

### Qualità/diagnostica
- [ ] Logging con tag coerente (`H20Watch`).
- [ ] Export logcat: `adb logcat -s H20Watch`.
- [ ] Test install manuale/ADB separatamente dal build.
- [ ] POC: 1 sensore -> 1 notifica BLE -> verificato end-to-end.

### Comandi utili

```bash
# Build debug
cd "/mnt/home/Scaricati/test/smartwhatch rom/h20-watch-app"
./gradlew :app:assembleDebug

# APK output
ls app/build/outputs/apk/debug/

# Install (quando il canale di installazione è disponibile)
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Log
adb logcat -c
adb logcat -s H20Watch AndroidRuntime
```

## Rischi principali (da validare subito)

1. **BLE peripheral non supportato/instabile** sul chipset/ROM: blocca l’architettura GATT server.
2. **HR/step non esposti via API standard**: potrebbe servire percorso vendor-specifico.
3. **Kill aggressivo in background**: FG service potrebbe non bastare senza whitelist vendor.
4. **Accoppiamento protocollo prematuro**: fissare prima una spec `protocol/` minima versionata prima di integrare Gadgetbridge.
