# Gadgetbridge Watch Protocol v0 (draft)

**Status**: draft per implementazione iniziale  
**Transport**: Bluetooth LE GATT  
**Profile**: Nordic UART Service (NUS)  
**Encoding**: UTF-8 JSON (una riga/messaggio o frame chunked), versionato  
**Design goals**: standard, documentato, facile debug (nRF Connect/LightBlue), capability-based, estensibile, riuso logica Gadgetbridge.

## 1. Transport BLE

### NUS (Nordic UART Service)
- **Service UUID**: `6E400001-B5A3-F393-E0A9-E50E24DCCA9E`
- **RX (phone/GB -> watch, write / write-no-response)**: `6E400002-B5A3-F393-E0A9-E50E24DCCA9E`
- **TX (watch -> phone/GB, notify)**: `6E400003-B5A3-F393-E0A9-E50E24DCCA9E`
- **CCCD**: `00002902-0000-1000-8000-00805f9b34fb`

### MTU / framing
- MTU negoziata; payload JSON può superare MTU-3. Usare chunking con envelope:
```json
{"v":0,"type":"chunk","msg_id":"...", "seq":0, "total":3, "data":"...base64-or-raw-fragment..."}
```
- Per v0 è accettabile anche messaggi piccoli non chunked. Il receiver riassembla per `msg_id`.

## 2. Envelope comune

Tutti i messaggi includono:

```json
{
  "v": 0,
  "type": "hello|caps|sample|sample_batch|sync_req|sync_ack|cmd|cmd_ack|error|ping|pong",
  "msg_id": "uuid-or-monotonic",
  "ts": 1717200000000,
  "src": "watch",
  "payload": {}
}
```

- `v`: versione protocollo, intero. v0 durante sviluppo.
- `ts`: epoch ms, orologio watch (best effort). Receiver può annotare `received_ts`.
- `src`: `watch` o `phone`.

## 3. Capability-based device model

Il watch dichiara capability; nessun sensore è obbligatorio.

```json
{
  "v":0,"type":"caps","msg_id":"c1","ts":..., "src":"watch",
  "payload":{
    "device":"Gadgetbridge Watch",
    "model":"H20/M99",
    "fw":"0.1.0-proto",
    "capabilities":{
      "battery": {"supported":true},
      "heart_rate": {"supported":true, "realtime":true, "history":true, "derived":false},
      "steps": {"supported":true, "realtime":true, "history":true},
      "spo2": {"supported":false},
      "blood_pressure": {"supported":false},
      "sleep": {"supported":true, "realtime":false, "history":true, "derived":true, "source":"derived"},
      "sleep_stage": {"supported":true, "realtime":false, "history":true, "derived":true, "source":"derived"},
      "activity": {"supported":true, "realtime":true, "history":true, "derived":true, "source":"derived_accel"},
      "accelerometer": {"supported":true, "realtime":false, "history":false},
      "temperature": {"supported":false}
    }
  }
}
```

Ogni capability: `supported`, opzionali `realtime/history/derived/quality/source`.

## 4. Sample normalizzato

```json
{
  "v":0,"type":"sample","msg_id":"s123","ts":1717200000000,"src":"watch",
  "payload":{
    "sensor":"heart_rate",
    "ts":1717200000000,
    "value":72,
    "unit":"bpm",
    "accuracy":"unknown|low|medium|high",
    "confidence":0.0,
    "source":"sensor_manager|vendor_intent|derived|sysfs|manual",
    "quality":"ok|estimated|invalid",
    "raw":{"type":21,"values":[72.0]}
  }
}
```

Tipi `sensor` iniziali: `battery`, `heart_rate`, `steps`, `spo2`, `blood_pressure_sys`, `blood_pressure_dia`, `sleep_stage`, `sleep`, `accelerometer`, `stress`, `calories`, `temperature`, `activity`. Estendibile.

### 4.1 Sleep (euristico, NOT medical-grade)

Il rilevamento sonno è **opzionale, capability-based, derivato localmente** (es. actigrafia accelerometro). Nessun dato accelerometro raw viene inviato a GB.

- `sensor: "sleep_stage"`: segmento di stadio sonno. `ts` = inizio stage. `value` può essere codice stage (ActivityKind GB: `LIGHT_SLEEP=0x00000002`, `DEEP_SLEEP=0x00000004`, `REM_SLEEP=0x01000000`, `AWAKE_SLEEP=0x02000000`) o nome testuale; `unit: "stage"`. `raw` dovrebbe includere `stage_code`, `stage_name`, `duration_sec`, `end_ts`, `heuristic`, `medical_grade:false`.
- `sensor: "sleep"`: riepilogo sessione. `ts` = inizio, `value` = durata in secondi, `unit:"sec"`. `raw` include `start_ts`, `end_ts`, `duration_sec`, `heuristic`, `medical_grade:false`.
- `quality`: tipicamente `estimated`. `source`: `derived`. `confidence`: bassa/esplicita se disponibile.
- Limitazioni: euristica, non clinica; possibile errata classificazione veglia tranquilla/sonno agitato.

### 4.2 Campi opzionali per sessioni (activity)

Per sample che rappresentano sessioni con inizio/fine (es. `sensor:"activity"`), il payload può includere:

```json
{
  "sensor":"activity",
  "ts":1717200300000,
  "value":"walking",
  "unit":"activity",
  "confidence":0.6,
  "source":"derived_accel",
  "quality":"estimated",
  "state":"start|end|ongoing",
  "start_ts":1717200000000,
  "end_ts":1717200300000,
  "duration_ms":300000,
  "raw":{"session_id":42,"algorithm":"accel_variance_v1"}
}
```

- `state`: `start` quando la sessione viene rilevata, `end` quando viene chiusa. Emittente può inviare solo `end` se non serve realtime start.
- `start_ts`/`end_ts`/`duration_ms`: opzionali; per `end` dovrebbero essere presenti.
- `value` per `activity`: tipo attività (`still`, `walking`, `running`, `unknown`; estensibile).
- Riconoscimento on-device è **euristico/best-effort**, non medical-grade. L'accelerometro grezzo NON va inviato a GB.

## 5. Batch / sync storico (DB locale -> phone)

Il watch è source of truth per la storia giornata. Sync incrementale con ack.

### Phone -> watch: richiesta sync
```json
{
  "v":0,"type":"sync_req","msg_id":"r1","ts":..., "src":"phone",
  "payload":{
    "since_id": 1024,
    "since_ts": 1717190000000,
    "limit": 200,
    "sensors": ["heart_rate","steps","spo2","sleep_stage"]
  }
}
```

### Watch -> phone: batch
```json
{
  "v":0,"type":"sample_batch","msg_id":"b1","ts":..., "src":"watch",
  "payload":{
    "from_id":1025, "to_id":1225, "count":200, "has_more":true,
    "samples":[ { "id":1025, "sensor":"steps", "ts":..., "value":1234, "unit":"count", "source":"sensor_manager", "quality":"ok" } ]
  }
}
```

### Phone -> watch: ack
```json
{
  "v":0,"type":"sync_ack","msg_id":"a1","ts":..., "src":"phone",
  "payload":{"acked_to_id":1225, "ok":true}
}
```

Watch può cancellare/compattare outbox solo dopo ack.

## 6. Comandi

Phone -> watch:
```json
{"v":0,"type":"cmd","msg_id":"cmd1","ts":..., "src":"phone","payload":{"cmd":"get_caps"}}
{"v":0,"type":"cmd","msg_id":"cmd2","ts":..., "src":"phone","payload":{"cmd":"set_realtime","sensor":"heart_rate","enabled":true,"interval_sec":5}}
{"v":0,"type":"cmd","msg_id":"cmd3","ts":..., "src":"phone","payload":{"cmd":"ping"}}
```

Watch -> phone:
```json
{"v":0,"type":"cmd_ack","msg_id":"ca1","ts":..., "src":"watch","payload":{"for":"cmd1","ok":true}}
{"v":0,"type":"error","msg_id":"e1","ts":..., "src":"watch","payload":{"for":"cmd2","code":"unsupported_sensor","message":"spo2 not supported"}}
```

## 7. DB locale (watch)

Minimo Room/SQLite:
- `samples(id PK autoinc, sensor, ts, value_num, value_text, unit, accuracy, confidence, source, quality, raw_json, start_ts, end_ts, duration_ms, state, synced)`
- `outbox(id PK, sample_id, created_ts, acked)`
- `device_state(key, value)` (last_sync_id, caps, clock_offset)
- `activity_sessions(id PK autoinc, type, startTs, endTs, confidence, source, state, notes, synced)` (sessioni rilevate on-device; emesse come `sample` sensor=`activity` per sync)

Regole: mai perdere dati; append-only samples; outbox cancellata solo dopo `sync_ack`. Sessioni activity: `open` finché in corso, `closed` con `endTs`.

## 8. Gadgetbridge mapping (da implementare)

- Nuovo device GB: `M99_CUSTOM_APK` (provvisorio).
- GB parser JSON v0 -> sample/provider GB esistenti dove possibile (HR, steps, SpO2, battery, sleep). Campi non supportati: loggare e ignorare con graceful degradation.
- `activity` (sessioni start/end): mapping minimo lato GB = riconosciuto e loggato; persistenza/mapping in DB attività GB da definire (richiede modello semantico stabile).
- Capability-based: GB non deve crashare se sensori mancanti.

## 9. Sicurezza/privacy (minimo)

- Nessun cloud nel protocollo v0.
- Solo Bluetooth locale. No Internet permission richiesta dal protocollo.
- Dati salute: minimizzare, documentare, consentire clear DB/debug export locale.
- Futuro: pairing/bonding/payload encryption opzionale (v1+), ma mantenere debug facile in dev.

## 10. TODO v0 implementation
- [ ] NUS GATT server watch + client GB
- [ ] Chunking/MTU/reassembly
- [ ] Caps + hello
- [ ] Realtime sample HR/steps/battery
- [ ] Room DB + outbox + sync_req/batch/ack
- [ ] GB device skeleton M99_CUSTOM_APK
- [ ] Activity recognition (still/walking/running) con start/end, capability-based, euristico on-device
- [ ] Test: nRF Connect mock, unit parser, integration sync
