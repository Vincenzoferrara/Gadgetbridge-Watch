# XDA SL8541E — launcher & install claims (read-only)

Fonte: subagent `ses_dcd2914a8ffeW3IzJg5bx1jt20` (2026-12-01). Thread: https://xdaforums.com/t/generic-sl8541e-sc8541e-information-about-generic-chinese-smartwatches-with-the-spreadtrum-unisoc-soc.4654255/

## Copertura
- Pagine fetchate direttamente: 1,7,36. Cache locali tool-output ispezionate. **Non esaustivo (36 pagine dichiarate; 403/timeout possibili).**

## Launcher menzionati

| Launcher | Evidenza | Versione | Pro/contro | Compatibilità SL8541E/8.1/rotondo | Etichetta |
|---|---|---|---|---|---|
| **Universal Launcher (New Gen)** | #125 fallback dopo fail DwNewLauncher3; #139 allegati + cartella clockskin | 3.2.2 (nome allegato) | Pro: workaround clockskin/fallback. Contro: stabilità/sensori non dettagliati | Usato nel thread su watch SL8541E; non confermato esplicitamente 8.1/rotondo | [OSSERVAZIONE thread] |
| **ClockSkinCoco / Clockskin Transfer** | #139 insieme a Universal Launcher | 3.6.1 / 1.4 | Watchface clockskin; dipende da launcher | Non specificata | [OSSERVAZIONE thread] |
| **DwNewLauncher3** (stock) | #21/#22/#23/#24/#26/#40/#125; priv-app/system | non esplicita | Pro: UI stock fluida (#125). Contro: install fallisce spesso, priv-app, possibile root | Provenienza SL8541E/8.1 ma cross-device non confermata; fallimenti | [OSSERVAZIONE thread] |
| **cronolauncher** (X8 Ultra) | #20 | non esplicita | Sicurezza non verificata, priv-app | Android 10 source; compatibilità 8.1/SL8541E non dichiarata | [OSSERVAZIONE thread] |
| **Lawnchair** | cache frammentaria | non esplicita | Pro: “surprisingly well”. Contro: “body sensors dont work for me” | contesto thread; dettagli non chiari | [OSSERVAZIONE parziale cache] |
| **Smart Launcher** | cache frammentaria H18/Vwar Core 3 | non esplicita | Pro: customizing/widget | non generalizzabile | [OSSERVAZIONE parziale cache] |

## Metodi installazione citati (claim, non istruzioni)

| Metodo citato | Esito riportato | Etichetta |
|---|---|---|
| Estrarre/copiare APK sul watch e aprire con package installer | Suggerimento; non confermato successo | [OSSERVAZIONE thread] |
| Rinominare 7z->apk / estrarre | Fallito per utente | [OSSERVAZIONE thread] |
| Install APK condiviso | “invalid package” / “app not installed” | [OSSERVAZIONE thread] |
| ADB install (#40) | Errore (screenshot non leggibile in cache) | [OSSERVAZIONE thread, dettaglio bloccato] |
| Install launcher estratto priv-app (#125) | Fallito; fallback a Universal Launcher | [OSSERVAZIONE thread] |
| Universal Launcher + cartella clockskin | Suggerimento | [OSSERVAZIONE thread] |

## Applicabilità H20/M99

| Vincolo H20/M99 | Impatto |
|---|---|
| ADB disabilitato | Metodi ADB bloccati [INFERENZA] |
| Porta 5555 chiusa | ADB rete chiuso [INFERENZA] |
| Cavo 2-pin solo carica | Nessun ADB USB/data [INFERENZA] |
| SSH `u0_a103` permessi limitati | Applicabilità non determinabile; permessi system/priv-app probabilmente insufficienti [UNKNOWN/INFERENZA prudente] |
| Build user / ro.secure=1 / SELinux enforcing | Sostituire launcher priv-app/system ostacolato [INFERENZA] |

## Raccomandazione prudente
- Segnale migliore dal thread: **Universal Launcher New Gen 3.2.2** + ClockSkin (claim). Non confermato su H20/M99.
- **Nessuna via di installazione confermata applicabile** allo stato attuale H20/M99. Serve verificare canale installabile disponibile (senza ADB/root/cavo dati) e permessi Home/default sotto SELinux enforcing.
