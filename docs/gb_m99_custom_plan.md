# Piano Gadgetbridge: M99 Hisport Pro + M99 Custom APK — output subagent

Fonte: subagent `ses_dcd41b6b5ffdPOLNa3iXUuXEpn` (2026-12-01). Analisi read-only, nessuna modifica applicata a `gadgetbridge/`.

## Scope
Analisi read-only di `gadgetbridge/` per supporto HSC/H20/M99 attuale e piano per nuovo device `M99/Custom APK` senza toccare Hisport.

## 1) File chiave HSC/H20 (inventario)

### Device/coordinator/protocol (core Hisport)
- `app/src/main/java/nodomain/freeyourgadget/gadgetbridge/devices/hsc_h20/HscH20Coordinator.java`
  - `HscH20Coordinator extends AbstractBLEDeviceCoordinator` (~43-177).
  - Discovery: `createBLEScanFilters()` filtra `UUID_SERVICE` `0000fff2...` (`:51-57`); `getSupportedDeviceName()` regex `.*(M99|H20|ROGBID|HISPORT).*` case-insensitive (`:44-47,60-62`).
  - Bonding: `BONDING_STYLE_NONE` (`:65-67`). Capabilities: activity/steps/HR/SpO2/app notifications/phone calls/contacts 10 slot; no data fetch/sleep/manual HR/stats/phone silent mode (`:70-128`).
  - Provider: `GloryFitActivitySampleProvider`, `GenericSpo2SampleProvider` (`:132-149`).
  - Support: `createDeviceSupport()` -> `new HscH20DeviceSupport()` (`:153-155`).
  - Naming/UI: `getDeviceNameResource()` -> `R.string.devicetype_hsc_h20` (`:158-160`), icon `ic_device_hplus`, manufacturer `HSC / Hesuncheng`, kind WATCH (`:163-176`).
- `app/src/main/java/nodomain/freeyourgadget/gadgetbridge/devices/hsc_h20/HscH20Constants.java`
  - UUID statici Hisport: service `fff2`, write `ffe4`, notify `ffe3`, CCCD `2902` (`:23-26`).
- `app/src/main/java/nodomain/freeyourgadget/gadgetbridge/devices/hsc_h20/HsportProtocol.java`
  - Codec ASCII frame `[lenHi lenLo key cmd payload]` (`:28-45,127-176`), chunk/reassemble GATT (`:179-201`).
  - Comandi TX/RX verificati: heartbeat, request steps, set time/sync, call start/end, notice app list/switch, notification, contacts, unbind, factory reset; RX info/ack/sync/sync reply/hr/spo2/steps/battery63/hangup/disconnect (`:46-85`).
- `app/src/main/java/nodomain/freeyourgadget/gadgetbridge/devices/hsc_h20/HscH20BatteryParser.java`, `HscH20Battery63Parser.java`
- `app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/hsc_h20/HscH20DeviceSupport.java`
  - `AbstractBTLESingleDeviceSupport`, `addSupportedService(HscH20Constants.UUID_SERVICE)`.
  - Init: notify, heartbeat, request steps, time, notice app list, notice switch "1", start steps timer, INITIALIZED.
  - RX dispatch: buffer/frame parse, handle cmd 112/100/96/97/98/115/105/99/101/113, persistenza HR/SpO2/steps, battery primary/fallback, call-control END, disconnect request.
  - TX: notifications, call state, set time, contacts, factory reset; `onChangePhoneSilentMode` no-op.
  - BLE: `useAutoConnect true`, `getImplicitCallbackModify true`, `getSendWriteRequestResponse false`, MTU-aware chunking.
  - Music hook M99 ext: `onSetMusicInfo/onSetMusicState` -> `M99ExtensionsWiring` (canale separato H20-specific).
- `app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/hsc_h20/HscPersistWindow.java`, `Spo2Batch.java`
- `app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/hsc_h20_ext/*`
  - Critico: `M99ExtensionsAndroidDeviceSnapshot.isH20()` ritorna `device.getType() == DeviceType.HSC_H20` (`:46-56`) — ext agganciate solo a `HSC_H20`.

### Registrazione/factory/discovery
- `app/src/main/java/nodomain/freeyourgadget/gadgetbridge/model/DeviceType.java`
  - `HSC_H20(HscH20Coordinator::new)` (`:844`), import (`:320`).
  - `DeviceType.fromName()` confronta `type.name()`; `UNKNOWN` se assente (`:1408-1415`). DB usa `typeName=name()`.
- Nessun registry centrale trovato oltre `DeviceType`.

### Risorse/naming
- `app/src/main/res/values/strings.xml:2483`: `<string name="devicetype_hsc_h20" translatable="false">M99 H20 / Rogbid S</string>`.
- Icona: `R.drawable.ic_device_hplus`.

### Test HSC/H20
- Device/protocol: `devices/hsc_h20/{HscH20BatteryParserTest,HscH20Battery63ParserTest,HsportProtocolTest,HsportProtocolStepsRequestTest}.java`
- Service: `service/devices/hsc_h20/{HscH20RxDispatchTest,HscH20SyncReplyBatteryTest,HscH20StepsPersistenceTest,HscH20StepsRequestTest,HscH20StepsTimerLifecycleTest,HscH20ContactsFactoryResetSilentModeTest,GloryFitStepsDeleteQueryTest,HscPersistWindowTest,Spo2BatchTest}.java`
- Ext M99: `service/devices/hsc_h20_ext/*Test.java`
- 2 test usano `DeviceType.HSC_H20` (`HscH20StepsPersistenceTest:48`, `GloryFitStepsDeleteQueryTest:59`).

## 2) Nomi visualizzati vs ID interni (compatibilità)

| Elemento | Tipo | Dove | Rischio rinomina |
|---|---|---|---|
| `DeviceType.HSC_H20` | **ID interno stabile** | `DeviceType.java:844`, `fromName()` usa `name()` | **Alto**: rinominare rompe DB/prefs/migrazioni/device restore |
| `devicetype_hsc_h20` | ID risorsa stringa | `strings.xml`, coordinator | Medio; meglio tenere chiave e cambiare solo valore testo |
| `"M99 H20 / Rogbid S"` | **Nome visualizzato** | `values/strings.xml:2483` | Basso se cambia solo valore |
| Regex discovery `M99|H20|ROGBID|HISPORT` | Matching runtime | `HscH20Coordinator.java:44-47` | Medio |
| UUID fff2/ffe4/ffe3 | Identità protocollo BLE | `HscH20Constants.java`, scan filter, supported service | **Alto**: identifica Hisport; non condividere col nuovo protocollo custom |
| `M99ExtensionsAndroidDeviceSnapshot.isH20()` | binding ext | `hsc_h20_ext/M99ExtensionsAndroidDeviceSnapshot.java:52` | Medio: allowlist esplicita solo se necessario |

**Conclusione:** per "M99/Hisport Pro" rinominare **solo display** (valore stringa). Non enum name, non resource key, non typeName DB, non UUID, non class/package.

## 3) Piano file-by-file per aggiungere `M99/Custom APK`

### Strategia
- Nuovo device separato: nuovo `DeviceType`, coordinator, support/protocol/constants package. Non estendere `HscH20DeviceSupport` se protocollo diverso.
- Riusare solo pattern GB; **non** codec/UUID Hisport.
- Hisport intatto: nessuna modifica a `devices/hsc_h20/*` e `service/devices/hsc_h20/*` salvo eventuale rename display stringa.

### Nuovi file proposti
1. `model/DeviceType.java` — aggiungere `M99_CUSTOM_APK(M99CustomApkCoordinator::new)` (nome enum stabile).
2. `devices/m99_custom_apk/M99CustomApkConstants.java` — nuovi UUID service/char/CCCD (da verificare RE/capture).
3. `devices/m99_custom_apk/M99CustomApkCoordinator.java` — struttura da HscH20Coordinator, adattare discovery/capabilities/nome.
4. `devices/m99_custom_apk/M99CustomApkProtocol.java` — nuovo codec/frame.
5. `service/devices/m99_custom_apk/M99CustomApkDeviceSupport.java` — BLE support/protocollo custom.
6. `res/values/strings.xml` — aggiungere `devicetype_m99_custom_apk` (provvisorio `"M99 (Custom APK)"`).
7. Test: `devices/m99_custom_apk/*Test.java`, `service/devices/m99_custom_apk/*Test.java`.

### Cosa NON toccare
- `devices/hsc_h20/*`, `service/devices/hsc_h20/*`, `service/devices/hsc_h20_ext/*`
- UUID/costanti Hisport, regex discovery Hisport, comportamento `HscH20DeviceSupport`.
- `DeviceType.HSC_H20` enum name.
- DB schema/migrazioni.
- Test HSC esistenti.

## 4) Strategia naming proposta

- **Hisport esistente**: mantenere ID interni; cambiare solo display string a `M99/Hisport Pro` o `M99 H20 / Rogbid S (Hisport Pro)`.
- **Nuovo custom**: display provvisorio `M99 (Custom APK)`; enum interno stabile `M99_CUSTOM_APK`; resource `devicetype_m99_custom_apk`; package `m99_custom_apk`. Cambiare solo display quando si decide nome finale.

## 5) Rischi compatibilità

- **DB/prefs identity**: `DeviceType.name()` persistito; rinominare `HSC_H20` rompe device esistenti. **Da non fare.**
- **Discovery overlap**: se custom usa nomi/UUID simili, coordinator sbagliato può catturarlo. Mitigazione: scan filter specifici.
- **M99 extensions coupling**: `isH20()` accetta solo `DeviceType.HSC_H20`. Nuovo custom non riceverà ext; estendere solo con allowlist esplicita.
- **Provider DB**: riuso possibile se semantica sample compatibile.
- **Test non regressione**: eseguire test `*hsc_h20*` + `*HscH20*` + `*M99Extensions*` dopo modifiche.

## Check rapido proposto (quando si implementerà)
```bash
./gradlew :app:testMainlineDebugUnitTest --tests '*hsc_h20*' --tests '*HscH20*' --tests '*M99Extensions*'
``` (verificare nome variant prima).
