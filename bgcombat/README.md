# Battlegrounds Combat (bgcombat) — Fabric 1.20.1

Combat system ispirato ai Roblox Battlegrounds: combo M1 da 4 colpi, 4 dash direzionali, parata con
guardia, combattimento aereo (uppercut, schiacciata), animazioni personalizzate sul modello vanilla del
giocatore (PlayerAnimator) ed effetti GeckoLib.

## Requisiti

| | Versione |
|---|---|
| Minecraft | 1.20.1 |
| Fabric Loader | ≥ 0.15 (progetto: 0.16.9) |
| Fabric API | 0.92.x+1.20.1 |
| GeckoLib (Fabric 1.20.1) | ≥ 4.4 — **da installare** nella cartella mods |
| PlayerAnimator | incluso nel jar della mod (non va installato) |
| JDK per compilare | 17 o 21 |

La mod va installata **sia sul client sia sul server**.

## Compilare

1. Apri la cartella `bgcombat` in IntelliJ IDEA (File → Open → seleziona `build.gradle` → *Open as Project*).
   Imposta il Gradle JVM su JDK 17 o 21 (Settings → Build Tools → Gradle).
2. Attendi l'import (la prima volta scarica Minecraft e le librerie: qualche minuto).
3. Compila: `./gradlew build` (Windows: `gradlew.bat build`).
4. Il file della mod è `build/libs/bgcombat-0.1.0.jar` (ignora `-sources.jar`).

Per provare senza installare: `./gradlew runClient` (o la run configuration "Minecraft Client").
Mettere GeckoLib in `run/mods/` non serve: è già una dipendenza di sviluppo.

## Comandi

| Azione | Tasto | Note |
|---|---|---|
| M1 | Tasto sinistro (= "Attacco" di Minecraft) | tieni premuto per concatenare la combo |
| Dash | Q | WASD sceglie la direzione: A/D laterale, S indietro, W o nessuno avanti |
| Parata | R (tieni premuto) | |
| Salto | Spazio | Spazio tenuto premuto sul 4° M1 = uppercut; 4° M1 in aria = schiacciata |
| Modalità combattimento | G | attiva di default, funziona **a mano vuota** |

Tutti i tasti si cambiano in Opzioni → Comandi → "Battlegrounds Combat".
Il menu segnala Q come duplicato di "Getta oggetto": è previsto, funzionano entrambi (la mod inoltra il
tasto a tutte e due le azioni, e il dash agisce solo a mano vuota).

## Configurazione

`config/bgcombat.json` (creato al primo avvio). Sul server comanda il file del server, che viene inviato
ai client all'ingresso. Tempi in tick (20 = 1 secondo). I principali:
`m1Startup/m1Active/m1Recovery/m1Damage` (per i 4 colpi), `m1Hitstun`, `comboResetTicks`,
`comboEndlagTicks`, `dashSpeed*`, `dashCooldown*`, `dashSharedCooldown`, `dashInvulnerableTicks`,
`blockConeDegrees`, `guardMax`, `guardBreakStunTicks`, `hitbox*`, `lagCompensationMaxTicks`.

Nota: le animazioni sono costruite sui tempi predefiniti (impatto al tick 3/3/4/5). Se cambi molto
`m1Startup`, rigenera le animazioni spostando il fotogramma d'impatto in `tools/animgen.py`.

## Architettura

```
dev.bgcombat
├─ BGCombat / client.BGCombatClient     entrypoint comune / client
├─ config.CombatConfig                  valori, file JSON, sync server→client
├─ combat
│  ├─ CombatSystem      tick server per entità, risoluzione colpi, penalità movimento, danni vanilla
│  ├─ PlayerStateManager regole di transizione (usate uguali da server e client)
│  ├─ M1System / DashSystem / BlockSystem / HitboxSystem / LagCompensation
│  ├─ data.AttackDefinition   tempi di ogni attacco (avvio/attivo/recupero, finestre di chain e cancel)
│  └─ state.CombatState       stato per LivingEntity (mixin)
├─ network.NetworkManager       protocollo (C2S richieste, S2C fatti)
├─ entity.VfxEntity             effetti GeckoLib solo lato client
├─ client
│  ├─ ClientCombatController    input + predizione locale + correzioni dal server
│  ├─ ClientNetworkHandler      ricezione pacchetti
│  ├─ animation.AnimationSystem layer PlayerAnimator (base: postura, azione: attacchi/dash/parata/reazioni)
│  ├─ fx.EffectsManager / CombatParticle, render.Vfx*, hud.CombatHud
│  └─ KeybindManager + mixin (attacco vanilla → M1, tasti condivisi)
└─ mixin                        stato sulle entità, niente salto/attacchi da storditi
```

Il server ha l'ultima parola su tutto: danno, hitbox, stun, cooldown. Il client anticipa le proprie azioni
(animazione immediata) e si corregge con le risposte del server.

## Animazioni e Blockbench

- `assets/bgcombat/player_animation/*.json`: 24 animazioni del giocatore in formato GeckoLib/Bedrock.
  Sono generate da `tools/animgen.py` (pose chiave + easing, campionate a ogni tick).
- Per modificarle: apri in Blockbench un modello giocatore con ossa `head, torso, right_arm, left_arm,
  right_leg, left_leg` (+ `body` = tutto il giocatore), importa l'animazione, modifica, esporta di nuovo.
  **Attenzione**: nei modelli Blockbench del giocatore il busto spesso si chiama `body`; per PlayerAnimator
  deve chiamarsi `torso` (`body` sposta tutto il giocatore).
- Dopo ogni modifica: `python3 tools/validate_animations.py` (nomi delle ossa, niente Molang, durate,
  file mancanti).
- Se un movimento risulta specchiato in gioco (per esempio il busto ruota dal lato sbagliato), cambia la
  costante corrispondente in cima ad `animgen.py` (`TWIST_R`, `R_OUT`, …) e rilancia lo script.
- Effetti GeckoLib (`geo/`, `animations/`, `textures/entity/`): onda d'urto, lampo di parata, scia del
  dash. Generati da `tools/assetgen.py`, modificabili in Blockbench con il plugin GeckoLib.

## Cosa non è stato verificato

Il progetto è stato scritto senza poter compilare (nessun accesso ai repository Maven nell'ambiente di
sviluppo). Sono stati controllati: sintassi Java di tutti i file, validità di tutti i JSON, coerenza delle
animazioni. Da verificare alla prima compilazione/avvio:

1. **Versioni delle dipendenze** in `gradle.properties` (in particolare `player_anim_version=1.0.2-rc1+1.20`
   e `fabric_version`). Se Gradle non trova un artefatto, cambia la versione con una esistente.
2. **API first-person di PlayerAnimator** (`AnimationSystem.configureFirstPerson`). Se non compila,
   svuota il corpo di quel metodo: le animazioni restano visibili in terza persona.
3. **Campi `endTick` / `isInfinite`** di `KeyframeAnimation` (usati in `AnimationSystem.playAction`).
4. **Segni degli assi** nelle animazioni (vedi sopra): la mappatura Blockbench → PlayerAnimator è
   documentata solo in parte.
5. **Firme GeckoLib 4.4** usate in `VfxEntityRenderer` (`getRenderType`) e `VfxEntity`.
