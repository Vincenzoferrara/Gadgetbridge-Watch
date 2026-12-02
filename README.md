# Gadgetbridge Watch

Scaffold APK Android per watch H20/M99 (Android 8.1, `minSdk/targetSdk 27`, `compileSdk 34`). Nome progetto: `gadgetbridge-watch`.

## Obiettivo
- Leggere sensori locali del watch in modo capability-based (nessun sensore obbligatorio).
- Esporre dati a Gadgetbridge tramite protocollo custom BLE GATT (NUS) JSON v0.
- Mantenere DB locale come source of truth per storia giornata e sync incrementale con ack.
- Non sostituire il supporto Hisport esistente in Gadgetbridge.

## Stato (scaffold)
Implementato scheletro buildable (Java/Gradle, AndroidX, Room):
- `db/`: `SampleEntity`, `OutboxEntity`, `DeviceStateEntity`, `WatchDao`, `WatchDatabase` (Room).
- `sensors/`: `SensorCapability`, `SensorCollector`, `SensorReading`, `SensorManagerCollector` (skeleton), `BatteryCollector` (skeleton), `SensorRegistry`.
- `protocol/`: `MessageType`, `Envelope`, `ProtocolCodec`, `ProtocolHandler` (hello/caps/sample/batch/sync/ack/cmd/error/ping/pong).
- `ble/`: `NusGattServer` - NUS service, RX write, TX notify, reassembly line-based JSON, hook protocol handler.
- `sync/`: `SyncManager` (sync_req/sync_ack su DB/outbox), `WatchForegroundService` (stub foreground, wiring componenti).
- `MainActivity`: richiede permessi base, mostra capability rilevate, avvia foreground service.

## Protocollo
Spec draft: `docs/protocol_v0.md`.
- Transport: BLE GATT Nordic UART Service (NUS).
- Encoding: JSON UTF-8, envelope `v/type/msg_id/ts/src/payload`.
- Sync: `sync_req` -> `sample_batch` -> `sync_ack`, outbox pulita solo dopo ack.

## Build
Da workspace `gadgetbridge-watch/`:

```bash
./gradlew :app:assembleDebug
```

Note: ambiente di questo task non ha eseguito build completa di rete; verificare dipendenze Gradle/AGP in locale.

## Struttura
```text
app/src/main/java/com/m99/customwatchapp/
  MainActivity.java
  ble/NusGattServer.java
  db/{SampleEntity,OutboxEntity,DeviceStateEntity,WatchDao,WatchDatabase}.java
  protocol/{MessageType,Envelope,ProtocolCodec,ProtocolHandler}.java
  sensors/{SensorCapability,SensorCollector,SensorReading,SensorManagerCollector,BatteryCollector,SensorRegistry}.java
  sync/{SyncManager,WatchForegroundService}.java
docs/protocol_v0.md
```

## Limitazioni/TODO
- Chunking MTU robusto e protocollo `chunk` completo.
- Permessi/runtime BLE per Android 12+ (se target futuro cambia).
- Collector sensori reali H20/M99, calibrazione e qualità dati.
- Persistenza/queue realtime più robusta, retry/backpressure.
- Pairing/bonding/privacy, export debug locale.
- Integrazione Gadgetbridge lato phone (device `M99_CUSTOM_APK`).
- Nessun deploy ADB/device in questo task.
