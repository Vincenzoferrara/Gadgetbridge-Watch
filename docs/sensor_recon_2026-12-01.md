# Recon sensori watch H20/M99 — output subagent

Fonte: subagent `ses_dcd41b6b5ffe469BawIwhidHcI` (2026-12-01). Read-only SSH + artefatti locali. Nessuna modifica su device/workspace.

## Scope e limiti (read-only)

- Nessuna modifica eseguita su device o workspace. Nessun install/setprop/write/reboot.
- SSH: `u0_a103@192.168.5.163:8022` raggiungibile. Molti comandi limitati dal sandbox Termux/SELinux.
- Etichette: **[OSSERVAZIONE]** = evidenza diretta; **[INFERENZA]** = deduzione; **[UNKNOWN]** = non verificabile.

## Evidenze raccolte (comandi SSH read-only)

| Comando | Esito | Evidenza chiave |
|---|---|---|
| `uname -a` | OK | `Linux localhost 4.4.83 #1 SMP PREEMPT Thu Nov 13 16:01:17 CST 2025 aarch64 Android` |
| `getprop \| grep -iE sensor|health|step|heart|pedometer|accel|gyro|spo2|pressure` | OK | `init.svc.sensors-hal-1-0=running`, `init.svc.health-hal-1-0=running`, `sys.gsensor.info=sc7a22`, `jx.heartrate=false`, `heartraue.model.name=NORMAL`, `persist.sys.heartrate_test_mode=1`, `persist.sys.heartbeat.enable=0`, `persist.sys.sensor.id=0`, `persist.sys.bloodPressure.totaldata=120/76/78` |
| `ls -l /sys/class`, `/sys/devices`, `/dev ...` | Permission denied | Sandbox Termux |
| `dumpsys sensorservice` | not found / Permission Denial | Non leggibile da UID 10103 |
| `ps -A \| grep ...` | nessun match | Limite visibilità Termux |
| `pm list packages \| grep ...` | OK | `com.hsc.heartrate`, `com.hsc.walk`, `com.hsc.sleepdetection`, `com.hsc.bloodpressure` (apk `HscBloodGlucose.apk`), `com.hsc.blesettings`, `com.hsc.bluetooth`, `com.hsc.sedentary`, `com.hsc.drainage`, `com.hsc.drinking`, `com.hsc.mindfulness`, `com.hsc.superpower`, `com.hsc.appstore` |
| `ls /system/lib*/hw/*sensor* /vendor/lib*/hw/*sensor*` | OK | `/vendor/lib/hw/android.hardware.sensors@1.0-impl.so`, `/vendor/lib/hw/sensors.sp9832e.so`, lib64 presenti |
| `pm path ...` | OK | path system/data confermati |

## 1) Sorgenti HW/driver osservate

| Sorgente | Evidenza | Tipo |
|---|---|---|
| Accelerometro ST 3-axis | `artifacts/watch/m99-sensorservice-parcel.txt`: `ST Xr 3-axis Accelerometerm`, `android.sensor.accelerometer`, type 1, handle 0 | **[OSSERVAZIONE]** |
| G-sensor chip prop | `getprop sys.gsensor.info=sc7a22` | **[OSSERVAZIONE]** |
| Light sensor | parcel: `Light Sensor`, type 5, handle 3 | **[OSSERVAZIONE]** |
| Proximity sensor | parcel: `Proximity Sensor`, type 8, handle 4 | **[OSSERVAZIONE]** |
| HR sensor (SensorService) | parcel: `bd1820 HeartrateSensor`, vendor `ZH Sensortec`, type 21, handle 10, perm `android.permission.BODY_SENSORS` | **[OSSERVAZIONE]** |
| Rotary encoder | parcel: `android.sensor.rotary_encoder`, type 36, handle 11 | **[OSSERVAZIONE]** |
| Driver HR/SpO2 sysfs (HRS3300) | `strings` HscHeartRateApk.vdex: `/sys/class/hrdrv/hrs3300/down,enable,heartrate,spo2h,up` | **[OSSERVAZIONE]** forte |
| Driver HR alternativo BD166x | vdex: `/sys/bd166x_heartrate/bd166x_heartrate` | **[OSSERVAZIONE]** |
| Identificativi chip HR | vdex: `1662,1820,3018,3300,3602` | **[INFERENZA]** multi-chip support; attivo runtime [UNKNOWN] |
| HAL sensori vendor | `/vendor/lib*/hw/sensors.sp9832e.so`, `android.hardware.sensors@1.0-impl.so` | **[OSSERVAZIONE]** |
| sensors-hal runtime | `init.svc.sensors-hal-1-0=running` | **[OSSERVAZIONE]** |

## 2) Framework/servizi Android

| Componente | Evidenza | Note |
|---|---|---|
| Android Sensor HAL 1.0 | prop + so vendor | **[OSSERVAZIONE]** |
| SensorService framework | parcel storico locale; live dumpsys negato | **[OSSERVAZIONE]** parziale |
| Pacchetti HSC sensore/health | `pm list packages -f` | **[OSSERVAZIONE]** |
| `com.hsc.hisport` sul watch | non presente in `pm list packages`; HiSport solo APK phone in `artifacts/vendor/hisport/*` | **[OSSERVAZIONE]** |

### Pacchetti HSC rilevanti (watch)

| Package | APK path | Ruolo probabile | Evidenza |
|---|---|---|---|
| `com.hsc.heartrate` | `/system/app/HscHeartRateApk/HscHeartRateApk.apk` | HR/SpO2/BP/finger gesture | manifest: receiver `HeartRateTestReceiver` (`com.hsciot.healthy.action.start/stop`), `HeartReceiver` (`com.action.hsc.heart_auto`), servizi `HeartRateService`, `BloodService`, `BloodPressureService`, `FingerGestureSensorListenerService`; sharedUserId system |
| `com.hsc.walk` | `/system/app/Walk/Walk.apk` | passi/pedometer | manifest: `WalkBroadcastReceiver` action `com.hsc.walk.STEP_COUNT_ALL`; sharedUserId system |
| `com.hsc.sleepdetection` | `/system/app/SleepDetection/SleepDetection.apk` | sleep detection | vdex: riferimenti a `com.hsc.heartrate`, `com.hsciot.healthy.action.start`, heart/sleep state, receiver/broadcast |
| `com.hsc.bloodpressure` | `/system/app/HscBloodGlucose/HscBloodGlucose.apk` | blood glucose/pressure (naming ambiguo) | presenza package; interno non decompilato |
| `com.hsc.bluetooth` (HscBleServer) | `/system/priv-app/HscBleServer/HscBleServer.apk` | BLE server/bridge | manifest: service `com.hsc.bluetooth.ble.BleServer` exported, action `android.hsc.action.BleServer`; coreApp, sharedUserId system. App packed/native — logica interna **[UNKNOWN]** |
| `com.hsc.blesettings` | `/data/app/com.hsc.blesettings-.../base.apk` | impostazioni BLE | presenza; collegamenti diretti sensore non trovati |

## 3) Flusso dati Hisport osservato

**Catena corretta (aggiornata):** Sensore HW/driver -> app sensore vendor sul watch -> (bridge BLE watch) -> telefono/HiSport o Gadgetbridge.

1. **HW/driver -> app sensore vendor (watch)**
   - HR/SpO2: `HscHeartRateApk` legge sysfs `hrs3300` (`heartrate`,`spo2h`,`enable`,`up`,`down`) e `bd166x_heartrate` (**[OSSERVAZIONE]**). Coesiste anche HR type 21 `bd1820` in SensorService (**[OSSERVAZIONE]**). Quale usato a runtime: **[UNKNOWN]**.
   - Passi: `Walk.apk` espone `com.hsc.walk.STEP_COUNT_ALL`; vdex contiene `stepcount`, `TargetStepCount`, `persist.sys.maxstep`. Implementazione HAL/sysfs/software: **[UNKNOWN]**.
   - Sonno: `SleepDetection` referenzia heart e step, `com.hsciot.healthy.action.start`, receiver/broadcast (**[OSSERVAZIONE]**). Aggregatore, non sensore HW primario (**[INFERENZA]**).

2. **App sensore vendor -> bridge/comunicazione on-watch**
   - Intent/servizi esportati HR: `com.hsciot.healthy.action.start/stop`, `com.action.hsc.heart_auto`, servizi `com.hsciot.*.action.start` (**[OSSERVAZIONE]**).
   - `HscBleServer` probabile ponte BLE <-> sistema/app (**[INFERENZA]**), ma interno packed: **[UNKNOWN]**.

3. **Watch BLE <-> telefono**
   - Protocollo HSC: service `0000fff2`, notify `0000ffe3`, write `0000ffe4`, framing `[lenHi lenLo key cmd payload]` (**[OSSERVAZIONE]** da Hisport/GB).
   - RX sensore: `0x60` HR, `0x61` SpO2, `0x62` passi; `0x73` sync/backfill.

### Canali di comunicazione on-watch

| Canale | Evidenza | Stato |
|---|---|---|
| Intent/Broadcast espliciti | `com.hsciot.healthy.action.start/stop`, `com.action.hsc.heart_auto`, `com.hsc.walk.STEP_COUNT_ALL`, `android.hsc.action.BleServer` | **[OSSERVAZIONE]** |
| Servizi esportati | HeartRateService/BloodService/BloodPressureService/FingerGestureSensorListenerService/BleServer | **[OSSERVAZIONE]** |
| Sysfs/driver | hrdrv/hrs3300, bd166x in HscHeartRateApk vdex | **[OSSERVAZIONE]** |
| SharedPreferences | `HeartSharedPreferences` stringhe in HR vdex | **[OSSERVAZIONE]** nome; contenuto **[UNKNOWN]** |
| DB/ContentProvider/file/socket/AIDL | non confermati | **[UNKNOWN]** |
| BLE GATT | fff2/ffe3/ffe4 confermato | **[OSSERVAZIONE]** |

## 4) Cosa è accessibile da un normale APK Android (API 27)

| Dato/sensore | Canale | Fattibilità normale APK | Note / permessi |
|---|---|---|---|
| Accelerometro | SensorManager type 1 | **Probabile** | registrato in parcel |
| Light | SensorManager type 5 | **Probabile** | registrato |
| Proximity | SensorManager type 8 | **Probabile** | registrato |
| Heart rate (bd1820, type 21) | SensorManager TYPE_HEART_RATE | **Possibile ma condizionato** | richiede `BODY_SENSORS`; comportamento runtime da testare |
| Rotary encoder | SensorManager type 36 | **Incerto** | accessibilità app terza [UNKNOWN] |
| Step counter/detector | TYPE_STEP_COUNTER/DETECTOR | **[UNKNOWN]** | non visibile in parcel; Walk app esiste |
| SpO2 | SensorManager standard | **Improbabile** | nessun sensore standard in parcel; HR app usa sysfs |
| BP/pressione | standard | **Improbabile/non standard** | prop/vendor service; origine [UNKNOWN] |
| Dati HR/step via intent vendor | broadcast/service HSC | **Possibile in-device, fragile** | contratto privato instabile |
| Dati via BLE HSC (fff2) | GATT client da telefono | **Possibile** | protocollo confermato |
| Sysfs `/sys/class/hrdrv/...` | lettura file diretta | **No per normale APK** | richiede privilegi system/root/SELinux |

## 5) Lacune / UNKNOWN

- `dumpsys sensorservice` live, `/sys`, `/dev` bloccati da sandbox.
- `HscBleServer` packed/native: meccanismo interno bridge sconosciuto.
- Contratti payload intent vendor sconosciuti.
- Step counter HAL reale sconosciuto.
- Origine `persist.sys.bloodPressure.totaldata` sconosciuta.
- Sleep esposto fuori app? sconosciuto; protocollo BLE sleep assente.
- Chip HR attivo a runtime sconosciuto.

## 6) Raccomandazione per APK custom (M99, Android 8.1 / API 27)

1. **SensorManager per sensori standard confermati**: accelerometro, luce, prossimità.
2. **HR type 21 via SensorManager come tentativo** con `BODY_SENSORS` e feature detection; non assumere sia unica sorgente HR.
3. **Non basare APK normale su sysfs hrdrv/bd166x**: richiede privilegi.
4. **Passi**: provare `TYPE_STEP_COUNTER/DETECTOR` a runtime; fallback a `com.hsc.walk.STEP_COUNT_ALL` solo se on-watch e trattato come contratto privato instabile.
5. **SpO2/BP/sleep**: non aspettarsi API standard; opzioni: (a) protocollo BLE HSC lato telefono/GB, (b) reverse più profondo HscBleServer/app sensore (unpack/deobfuscation).
6. **Architettura**: separare collector per sorgente (SensorManager, intent vendor, BLE protocol) con capability flag e provenienza; loggare source+timestamp+raw.

## File/evidenze principali citate

- SSH read-only 2026-12-01.
- `artifacts/watch/m99-sensorservice-parcel.txt`
- `backup_2026-11-27/metadata/getprop.txt`, `backup_2026-11-27/metadata/packages_all.txt`
- `M99_H20_MASTER_ANALYSIS.md`, `M99_H20_PROTOCOL_AND_INVENTORY.md`
- `/tmp/opencode/watch_apks/HscHeartRateApk.vdex`, `Walk.vdex`, `SleepDetection.vdex` (copie read-only estratte via SSH)
- Manifest decompilati `/tmp/opencode/watch_apks/dec_HscHeartRateApk/AndroidManifest.xml`, `dec_Walk/AndroidManifest.xml`, `dec_HscBleServer/AndroidManifest.xml`
- `m99_reverse_engineering/m99_music_capture_aligned_2026-11-29.log`
