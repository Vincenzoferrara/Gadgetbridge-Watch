# OpenWatch vs Gadgetbridge vs companion custom — output subagent

Fonte: subagent `ses_dcd2914a6ffeyFj0OjjLFiMehD` (2026-12-01). Ricerca web; da validare su device.

## Executive summary

- **Hale-MTU/OpenWatch non è adatto come base** per H20/M99 Android 8.1 full-Android: target Garmin/Wear OS/Xiaomi S400; watch app richiede Wear OS 3+; scrive in Health Connect, ma non per questo tipo di watch custom.
- **OpenVitals** legge principalmente da **Health Connect** sul telefono (Android, local-first). Se i dati arrivano in Health Connect, OpenVitals li può leggere.
- **Health Connect sul watch Android 8.1**: non percorso pratico (HC app richiede Android 9+; Android 14+ integrato). Il watch deve essere sorgente; il **telefono Android 16** è il posto giusto per Health Connect.
- **Raccomandazione**:
  - **Opzione A (MVP per obiettivo OpenVitals)**: `Watch APK (Android 8.1) -> DB locale -> sync -> Phone companion -> Health Connect -> OpenVitals`.
  - **Opzione B (se vuoi ecosistema GB)**: `Watch APK -> protocollo custom -> Gadgetbridge (nuovo DeviceSupport) -> DB GB -> Health Connect export -> OpenVitals`. Più lavoro integrazione GB, ma riusi UI/sync/export GB.

## Disambiguazione OpenWatch

| Progetto | Cos’è | Fit H20/M99 |
|---|---|---|
| **Hale-MTU/OpenWatch** | Bridge device->Health Connect per Garmin/Wear OS/S400 | **Basso** |
| **SMotlaq/open-watch** | Hardware/firmware smartwatch DIY STM32 | **Non rilevante** |

## Confronto

| Criterio | Gadgetbridge | Hale-MTU/OpenWatch | Companion custom + HC | Fork/adattamento GB |
|---|---|---|---|---|
| Fit H20/M99 custom | Medio (serve device support interno) | Basso | Alto | Medio-alto |
| Estendibilità | Nuovo DeviceType/Coordinator/Support | Non target | Massima | Architettura GB |
| Health Connect | Sì, export integrato (da 0.89.0) | Sì, output principale | Sì, se implementato | Sì, ereditato |
| Maturità | Alta | Media | Dipende | Dipende |
| Licenza | AGPLv3 | AGPLv3+ | tua scelta | AGPLv3 se fork GB |

## Implicazioni per gadgetbridge-watch

- Watch Android 8.1: raccogli sensori + calcola metriche + DB locale + sync outbox.
- Telefono: riceve sync e scrive Health Connect (direttamente o via GB export). OpenVitals legge da HC.
- BP cuffless/SpO2/sleep da raw: alto rischio accuratezza; salvare raw+aggregati+provenance, marcare stime non mediche.

## Fonti principali
- Gadgetbridge: https://gadgetbridge.org/ , https://gadgetbridge.org/basics/integrations/health-connect , https://gadgetbridge.org/internals/development/new-gadget
- OpenWatch: https://github.com/Hale-MTU/OpenWatch , https://f-droid.org/en/packages/tech.mmarca.openwatch
- OpenVitals: https://www.openvitals.health/en , https://docs.openvitals.health/ , https://docs.openvitals.health/app/install
- Android Health Connect: https://developer.android.com/health-and-fitness/health-connect/get-started
