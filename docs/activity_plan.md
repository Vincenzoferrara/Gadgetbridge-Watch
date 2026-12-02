# Activity Recognition - Piano e scheletro v0

## Obiettivo
Riconoscere attività base (`still`, `walking`, `running`, `unknown`) con **inizio e fine sessione** sul watch H20/M99 (Android 8.1, API 27), persisterle localmente e integrarle nel protocollo v0 Gadgetbridge custom, senza inviare accelerometro grezzo a GB.

## Ricerca rapida (fonti)

- Android Developers - Detect when users start or end an activity (Activity Recognition Transition API): https://developer.android.com/develop/sensors-and-location/location/transitions  
  - Transition API richiede dipendenza Google Location/Activity Recognition (`com.google.android.gms:play-services-location`) e permission `com.google.android.gms.permission.ACTIVITY_RECOGNITION`.
- Android Developers - ActivityRecognitionClient API reference: https://developers.google.com/android/reference/com/google/android/gms/location/ActivityRecognitionClient  
  - Conferma `requestActivityTransitionUpdates(...)` / `removeActivityTransitionUpdates(...)` su Play Services.
- Android Developers - Sensors Overview: https://developer.android.com/develop/sensors-and-location/sensors/sensors_overview  
  - Accelerometro disponibile via SensorManager; approccio on-device possibile senza Play Services.
- Stack Overflow - ACTIVITY_RECOGNITION permission on API 28 and lower: https://stackoverflow.com/questions/62360296/android-activity-recognition-permission-missing  
  - Sotto API 29 il permesso è gestito come `com.google.android.gms.permission.ACTIVITY_RECOGNITION` (legacy Play Services). [Verifica pratica su device target: UNKNOWN]

## Scelte

### 1) Approccio primario: euristico on-device (default)
**Scelto**: `ActivityCollector` (`derived_accel`) basato su `Sensor.TYPE_ACCELEROMETER` + state machine a finestre.

Motivi:
- Funziona su API 27 senza dipendenza hard da Google Play Services.
- Compatibile con vincolo "accelerometro non inviato a GB": solo sessioni start/end vengono emesse.
- Capability-based: se accelerometro non disponibile, capability `activity` risulta unsupported.

Algoritmo v1 (euristico, best-effort, non medical-grade):
- finestra 5s, calcolo varianza magnitudine accelerazione;
- classificazione: `still` (varianza bassa), `walking` (media), `running` (alta), altrimenti `unknown`;
- transizione solo dopo N finestre consecutive (debounce);
- durata minima sessione per ridurre flapping;
- emissione `SensorReading` con `sensor="activity"`, `state=start|end`, `start_ts/end_ts/duration_ms`, confidence.

### 2) Approccio opzionale/futuro: Google Activity Recognition Transition API
**Non implementato ora** come dipendenza. Può essere aggiunto come collector opzionale capability-based se Play Services è presente.

Limiti/UNKNOWN:
- [UNKNOWN] Disponibilità reale di Play Services sul target M99/H20.
- [UNKNOWN] Accuratezza/latenza su questo specifico hardware/wrist placement.
- Aggiunge dipendenza e comportamento diverso per device senza GMS.

### 3) Modello dati
Aggiunta `ActivitySessionEntity` (Room, tabella `activity_sessions`):
- `id`, `type`, `startTs`, `endTs`, `confidence`, `source`, `state(open/closed)`, `notes`, `synced`.

`SampleEntity` estesa con campi opzionali sessione:
- `startTs`, `endTs`, `durationMs`, `state`.

Room DB bumped `version 1 -> 2` con `fallbackToDestructiveMigration()` (accettabile in fase dev; distrugge DB locale su upgrade).

### 4) Protocollo v0
Aggiornato `docs/protocol_v0.md`:
- aggiunto `activity` tra i tipi `sensor`;
- aggiunta sezione 4.1 per campi sessione (`start_ts`, `end_ts`, `duration_ms`, `state`);
- capability esempio include `activity` derived;
- DB schema aggiornato con `activity_sessions` e nuovi campi sample.

Le sessioni activity viaggiano come normali `sample` nel pipeline esistente (`sample_batch`/sync), quindi riusano DB+outbox+sync_ack senza nuovo meccanismo di trasporto.

### 5) Gadgetbridge (mapping minimo)
Lato GB `M99_CUSTOM_APK`:
- `M99CustomApkProtocol.Sample` esteso per leggere `start_ts/end_ts/duration_ms/state`;
- `M99CustomApkDeviceSupport.dispatchSample` gestisce `sensor=="activity"` con log esplicito.

Non è stato fatto mapping alla DB attività nativa GB (GloryFit/BaseActivitySummary) perché il modello semantico è diverso e richiede decisione esplicita. Questo è intenzionalmente minimo e graceful.

## File toccati/aggiunti

Watch app:
- `gadgetbridge-watch/app/src/main/java/com/m99/customwatchapp/db/ActivitySessionEntity.java` (nuovo)
- `gadgetbridge-watch/app/src/main/java/com/m99/customwatchapp/sensors/ActivityCollector.java` (nuovo)
- `gadgetbridge-watch/app/src/main/java/com/m99/customwatchapp/db/WatchDatabase.java` (entity + version bump)
- `gadgetbridge-watch/app/src/main/java/com/m99/customwatchapp/db/WatchDao.java` (query sessioni)
- `gadgetbridge-watch/app/src/main/java/com/m99/customwatchapp/db/SampleEntity.java` (campi sessione opzionali)
- `gadgetbridge-watch/app/src/main/java/com/m99/customwatchapp/sensors/SensorReading.java` (campi sessione opzionali)
- `gadgetbridge-watch/app/src/main/java/com/m99/customwatchapp/sync/SyncManager.java` (serializza campi sessione)
- `gadgetbridge-watch/app/src/main/java/com/m99/customwatchapp/sync/WatchForegroundService.java` (registra ActivityCollector, copia campi sessione)
- `gadgetbridge-watch/docs/protocol_v0.md` (aggiornato)

Gadgetbridge (minimo, appropriato):
- `gadgetbridge/app/src/main/java/nodomain/freeyourgadget/gadgetbridge/devices/m99_custom_apk/M99CustomApkProtocol.java`
- `gadgetbridge/app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/m99_custom_apk/M99CustomApkDeviceSupport.java`

## Limiti e [UNKNOWN]

- [UNKNOWN] **Nessuna build/esecuzione eseguita** (richiesto: no build/deploy). Possibili errori di compilazione o integrazione runtime non rilevati.
- [UNKNOWN] **Accuratezza classificazione** su H20/M99 reale: soglie euristiche non tarate sul device.
- [UNKNOWN] **Disponibilità/qualità accelerometro** e frequenza eventi sul firmware stock.
- [UNKNOWN] **Consumo batteria** dell'ascolto accelerometro continuo nel foreground service.
- [UNKNOWN] **Gestione sessioni aperte al riavvio/crash**: non c'è ancora una recovery esplicita delle sessioni `open` al boot (può lasciare sessioni aperte).
- [UNKNOWN] **Play Services Transition API** sul watch: se assente, l'opzione Google non è utilizzabile.
- Mapping GB per `activity` è solo log; non crea ancora `BaseActivitySummary`/workout/GloryFit activity samples.
- Nessuna deduplica semantica lato GB per start/end della stessa sessione (solo log).
- Nessun controllo permessi runtime specifico per activity recognition aggiunto (accelerometro normale non richiede runtime permission pericolosa; `BODY_SENSORS` già presente nel manifest per sensori HR).

## Prossimi passi consigliati

1. Build `:app:assembleDebug` watch + test unitari minimi per serializzazione/protocollo.
2. Aggiungere recovery sessioni `open` al boot/service start (chiusura con reason `service_restart`).
3. Tarare soglie con log reali (varianza/media/step count se disponibile).
4. Valutare collector opzionale Play Services Transition API se GMS presente (capability-based).
5. Definire mapping GB `activity` -> modello GB (probabile `BaseActivitySummary` o evento custom) dopo decisione semantica.
6. Aggiungere test GB per parsing campi sessione e dispatch `activity`.
