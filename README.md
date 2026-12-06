# Battlegrounds Combat (bgcombat) — Forge 1.20.1 + Epic Fight

Combat system ispirato ai Roblox Battlegrounds, con le esplosioni come potere: combo M1 da 4 colpi (diretto,
gancio in affondo, gancio + ginocchiata, pugno caricato con esplosione; saltando il 4° diventa una capriola con
calcio di tallone che atterra l'avversario), 4 dash
direzionali, parata con guardia, combattimento aereo. Il giocatore è animato da **Epic Fight** con
animazioni nuove create per questa mod. Gli effetti visivi usano **GeckoLib**.

## Requisiti

| | Versione |
|---|---|
| Minecraft | 1.20.1 |
| Forge | 47.4.x |
| Epic Fight (Forge 1.20.1) | ≥ 20.14 — **obbligatoria** |
| GeckoLib (Forge 1.20.1) | ≥ 4.4 — **obbligatoria** |
| JDK per compilare | 17 |

Va installata sia sul client sia sul server, insieme a Epic Fight e GeckoLib.

## Ottenere il jar

**Con GitHub (consigliato, non serve installare nulla):** carica la cartella su un repository GitHub
(GitHub Desktop: *Add local repository* → *Publish*). Ogni push lancia la compilazione: nella scheda
**Actions**, aprila e scarica **bgcombat-jar**.

**In locale:** apri `build.gradle` in IntelliJ IDEA (JDK 17) oppure esegui `./gradlew build`.
Il jar è `build/libs/bgcombat-0.10.1-test.jar`. Per provare: `./gradlew runClient`.

## Comandi

| Azione | Tasto | Note |
|---|---|---|
| M1 | Tasto sinistro (= "Attacco") | tieni premuto per concatenare la combo |
| Abilità 1 | Z | Pugno Esplosivo |
| Abilità 2 | X (due volte) | Inseguimento e Presa Esplosiva |
| Abilità 3 | C | Discesa Esplosiva (cinematica) |
| Dash | Q | A/D schivata laterale bassa, S capriola indietro, W o nessuno: sprint in avanti di 12 blocchi che segue la visuale (cooldown avanti/indietro 5 s); cooldown in basso al centro |
| Parata | F (tieni premuto) | avambracci incrociati a X; in modalità combattimento F non scambia più le mani |
| Salto | Spazio | salto + 4° M1 (in aria) = calcio aereo con atterramento sul posto |
| Modalità Battlegrounds | H | attiva di default, funziona **a mano vuota** |

**Convivenza con Epic Fight.** Con la modalità Battlegrounds attiva (H) la mod tiene Epic Fight nella sua
modalità vanilla (la sua modalità battaglia, tasto R, resta sospesa) e mostra sempre il modello animato
di Epic Fight. Idle, camminata, corsa, salto, l'atterramento e le reazioni ai colpi sono le animazioni di Epic Fight
(usate dal suo jar, non copiate); i 4 M1, il calcio aereo, dash, attacchi aerei e parata sono animazioni
Epic Fight create per questa mod. In `bgcombat.json`: `useEpicFightLocomotion` e `useEpicFightReactions`
per tornare alle animazioni Battlegrounds. Disattivando la modalità Battlegrounds con H torna il combattimento di Epic Fight.

## Configurazione

`config/bgcombat.json`: comanda il file del server, inviato ai client all'ingresso. Tempi in tick
(20 = 1 secondo). Le animazioni hanno l'impatto sui tempi predefiniti: se cambi molto i tempi, sposta
l'impatto in `tools/efanim/anims_m1.py` e rigenera.

### Abilità 1 – Pugno Esplosivo (tasto Z)

Mega pugno destro con animazione dedicata: preparazione, carica (il pugno trema e si carica di fuoco), colpo con
tutto il corpo, braccio teso, recupero. Danno 10, cooldown 10 s (`explosivePunchCooldownTicks`), quadrato arancione a
sinistra delle barre dei dash.

- All'impatto: esplosione enorme che avanza per 6 blocchi, anello di fuoco a terra, onde d'urto, e il terreno davanti al giocatore si
  spacca in una striscia larga 3 e lunga 5 (effetto di Epic Fight, solo visivo).
- Ai due lati della striscia saltano fuori due file di sassi (pezzi del blocco del terreno), più grandi man mano
  che si allontanano dal giocatore, e qualche sasso piccolo intorno ai piedi; restano qualche secondo e poi
  rientrano nel terreno. Solo visivo: nessun blocco viene toccato.
- L'esplosione colpisce anche chi sta intorno al pugno (raggio 3,5 blocchi davanti al giocatore): 4 danni,
  spinto via e stordito (`explosivePunchSplash*`).
- Il bersaglio colpito viene scaraventato per ~14 blocchi nella direzione del pugno (spinta fisica, non
  teletrasporto), stordito per tutto il volo (niente attacchi, abilità, dash o parata), cade a terra
  all'atterraggio, resta giù e si rialza (`explosivePunch*`).
- Muri: se durante il volo il corpo incontra blocchi, quelli toccati dal corpo si rompono (detriti, polvere,
  boato) e il bersaglio prosegue nel buco, un po' rallentato. Non si rompono: blocchi più duri di
  `wallBreakMaxHardness` (ossidiana, bedrock...), blocchi con dati (casse, macchine di altre mod), zone protette
  (spawn, claim/protezioni che annullano la rottura). Contro un muro che non si rompe il bersaglio si schianta,
  subisce `wallSlamDamage` e cade. `explosivePunchBreaksWalls: false` disattiva la rottura.
- L'esplosione rompe anche i blocchi davanti al giocatore: un corridoio largo 3, alto 3 (dai piedi in su) e
  profondo 4 blocchi. Mai i blocchi sotto i piedi né il terreno davanti. Ogni fila si ferma al primo blocco che
  non si può rompere; stesse regole dei muri (durezza, casse/macchine, protezioni).
  `explosivePunchBlastBreaksBlocks: false` lo disattiva, `explosivePunchBlastDepth` cambia la profondità.
- Chi si trova sulla traiettoria del corpo in volo viene travolto: 4 danni, spinto e stordito.

### Abilità 2 – Inseguimento e Presa Esplosiva (tasto X, due attivazioni)

Cooldown 20 s (8 s se la grande esplosione non prende nessuno).

**Prima pressione**
1. **Posa**: ti fermi, allarghi le braccia e le porti indietro dietro al busto (non a croce), petto aperto, busto
   in avanti, gambe salde; calore e scintille alle mani.
2. **Propulsione**: un'esplosione DIETRO di te (lampo, onda d'urto, fuoco soffiato all'indietro, fumo, polvere) ti
   spinge in avanti di ~8 blocchi con una scia; la visuale guida la direzione.
3. **Seconda posa e grande esplosione**: freni, incroci le mani davanti al petto e spingi avanti entrambe le
   braccia: un'esplosione molto più potente davanti a te (fino a 5,5 blocchi): lampi, onde d'urto in avanti,
   getto di fuoco, energia bianco-azzurra.
4. Il nemico colpito subisce danno, viene scaraventato via e **resta sospeso in aria a ~1 blocco da terra**,
   stordito con l'animazione dello stun (barcolla, testa che ciondola, scintille che girano sopra la testa).
   Il riquadro X lampeggia e sotto c'è una barra con il tempo che resta per la seconda pressione.

**Seconda pressione** (finché il nemico è sospeso, 2,5 s)
5. **Inseguimento**: ti abbassi e un'altra esplosione dietro ti catapulta verso la posizione ATTUALE del nemico.
6. **Presa**: la mano destra afferra il suo piede; da lì il piede resta attaccato alla mano animata (letta da
   Epic Fight a ogni fotogramma), per tutta la rotazione.
7. **Rotazione 3 s**: giri su te stesso molto veloce (9 giri, testa dritta, corpo inclinato indietro) e intanto ti
   muovi veloce dove vuoi con i tasti di movimento (avanti, indietro, destra, sinistra; `pgSpinMoveSpeed`); il nemico gira con te, aperto verso l'esterno, braccia e gamba che si agitano; scie
   circolari, scintille, anelli d'aria e scia lungo il percorso.
8. **Lancio**: frenata, carica, braccio teso: il piede viene lasciato e il nemico parte nella direzione in cui
   guardi in quel momento; sfonda i muri (regole del Pugno Esplosivo), atterra, resta a terra, si rialza.

Se non premi di nuovo in tempo, il nemico cade a terra e si rialza. Valori in config: `pg*`.

### Abilità 3 – Discesa Esplosiva (tasto C, mossa cinematica)

Ricreata dal video di riferimento, con esplosioni e fuoco al posto dell'energia viola. Serve un nemico **davanti**
(entro ~30°) a **14 blocchi** al massimo, e devi essere a terra. Una pressione, circa 12 secondi:

1. ti carichi (aura di braci e piccole esplosioni), poi un **ruggito**: onda d'urto, il nemico viene strappato da
   terra e tirato in cielo sopra di te;
2. una **sfera di roccia** si alza attorno a te; ci salti sopra, il nemico ti cade in mano e lo **afferri per il collo**;
3. **esplosione a bruciapelo**: la sfera salta in aria e il nemico viene sparato via; ricade, si rialza stordito;
4. **scatti** verso di lui, carichi il pugno (fuoco che gira attorno alla mano) e lo colpisci **in faccia**;
5. **scena animata** a schermo intero (sagoma bianca e una bestia infuocata alle spalle i cui occhi si accendono);
6. **spinta finale**: flash bianco, grande esplosione, il nemico viene scagliato lontano lungo il terreno (rompe i muri);
   chi è vicino al pugno viene colpito.

Telecamera cinematica (solo per chi fa la mossa): bande nere, inquadrature che cambiano, HUD nascosto. Si disattiva
con `slamCinematicCamera: false`. Valori in config: `slam*`.

### Stun delle M1

Ogni M1 che va a segno stordisce il bersaglio per 0,8 s (`m1Hitstun`) con un'animazione propria del colpo:
gancio destro → testa che gira di scatto a destra; gancio sinistro → a sinistra; calcio circolare → il corpo si
piega sul fianco; colpi in aria → si piega in avanti. Valgono per i giocatori e per i mob umanoidi (zombie, husk,
scheletri...).

### Dash in avanti + pugno

Se durante il dash in avanti arrivi addosso a un bersaglio, il dash si ferma lì e diventa un pugno esplosivo
veloce (3 danni) che lo stordisce per 1,5 s (`dashPunchStunTicks`), barcollando con le scintille che girano
sopra la testa: c'è tutto il tempo per partire con la combo di M1. Solo per il dash in avanti;
`dashPunchEnabled: false` lo disattiva.

### Combo M1 (potere: esplosioni)

| Colpo | Animazione | Colpi a segno (tick) | Effetto |
|---|---|---|---|
| 1° | gancio destro con il corpo inclinato di lato | 4 | piccola esplosione sul pugno |
| 2° | braccia aperte, poi gancio sinistro | 4 | piccola esplosione sul pugno |
| 3° | braccia incrociate, poi si aprono e parte un calcio circolare sinistro | 5 | piccola esplosione sul piede |
| 4° | il pugno si carica, affondo con diretto lungo | 9 | **esplosione grande** che scaglia via il bersaglio, che cade a terra dove atterra, resta disteso e si rialza (`blast*`); scossa della telecamera |
| salto + 4° | capriola in avanti e calcio di tallone | 8 | esplosione a terra e **terreno che si spacca** attorno al bersaglio (effetto di Epic Fight, nessun blocco rotto davvero); il bersaglio cade **nel punto in cui è colpito** e si rialza (`airKick*`) |

Le esplosioni sono solo effetti visivi e sonori (lampo, onde d'urto, fiammate, fumo, scintille): non rompono
blocchi. La spinta sul bersaglio la fa il server. Le texture degli effetti si rigenerano con
`python3 tools/fxgen.py`.

La combo riparte dal 1° colpo se passi più di `comboResetTicks` senza attaccare; dopo il 4° c'è un breve
recupero (`comboEndlagTicks`). Un bersaglio a terra non può essere colpito dagli M1 finché non si rialza.
I file di config delle versioni precedenti ricevono automaticamente i nuovi tempi degli M1 (`configVersion`).

## Animazioni

Sono in `assets/bgcombat/animmodels/animations/combat/` (formato Epic Fight: matrici per giunto dello
scheletro *biped*) con le impostazioni di layer in `combat/data/`:

| Layer | Animazioni | Comportamento |
|---|---|---|
| Locomozione | idle, walk, run, jump, fall, landing | di Epic Fight, con le sue transizioni |
| Postura | `combat_stance` | strato composito sul busto: guardia alta mentre Epic Fight muove le gambe |
| Combattimento | M1, calcio aereo, dash, parata | da fermi tutto il corpo; camminando i pugni e la parata usano solo il busto |
| Reazioni | colpito, knockback, rottura guardia, atterramento (Epic Fight) | tutto il corpo |

Sono generate da `tools/efanim/` (pose chiave in spazio personaggio, curve morbide, movimento a catena
anche → busto → spalla → braccio → pugno, appoggio automatico dei piedi a terra):

```
python3 tools/efanim/build_anims.py <biped.json di Epic Fight> --previews anteprime/
```

`biped.json` è dentro il jar di Epic Fight (`assets/epicfight/animmodels/entity/biped.json`): lo script lo
legge soltanto, non viene copiato nel progetto. `--previews` crea una GIF per animazione. Per ritoccare a
mano: modifica le pose in `anims_m1.py` (combo M1) o `anims.py` (il resto) e rilancia. In Blender le animazioni si possono aprire con l'add-on di
esportazione di Epic Fight.

Poi: `python3 tools/validate_animations.py`.

## Architettura

```
dev.bgcombat
├─ BGCombat                      @Mod: registri, rete, eventi
├─ animation.BGAnimations        registrazione animazioni in Epic Fight (AnimationRegistryEvent)
├─ config.CombatConfig
├─ combat (server, autorevole)   CombatSystem (eventi Forge), M1/Dash/Block/HitboxSystem, LagCompensation,
│                                PlayerStateManager, state.CombatStates (stato per entità)
├─ network.NetworkManager        SimpleChannel: richieste C2S, fatti S2C
├─ entity.VfxEntity              effetti GeckoLib solo lato client
└─ client                        ClientCombatController (predizione), AnimationSystem (animator di Epic Fight),
                                 EffectsManager, particelle, HUD, tasti
```

## Procedura di test

1. **Avvio** (`./gradlew runClient`): nel log nessun errore con `bgcombat`; cerca righe di Epic Fight
   tipo "Failed to load animation bgcombat:combat/...".
2. **Postura**: entra nel mondo a mano vuota, terza persona (F5): pugni alti, gambe animate da Epic Fight;
   cammina e corri: la guardia resta sul busto.
3. **Combo**: clic ripetuti su uno zombie: 4 colpi diversi e fluidi, il 4° lo spinge via; Spazio tenuto sul
   4° = uppercut; in aria = schiacciata. Prova anche camminando (le gambe devono continuare a camminare).
4. **Dash**: Q con W/A/S/D e senza tasti; contro un muro non lo attraversa.
5. **Parata**: tieni F contro uno zombie, di fronte e di spalle; con un secondo giocatore spezza la guardia.
6. **Modalità Epic Fight**: premi R: il combat system Battlegrounds si disattiva e torna quello di Epic Fight.
7. **Multiplayer**: `./gradlew runServer` (con `eula=true` in `run/eula.txt`) e due client: ognuno vede
   animazioni, dash, parate ed effetti dell'altro.
8. **Compatibilità**: armature, oggetti in mano, mantello, skin Steve/Alex durante attacchi e dash.

## Cosa non è stato verificato

Scritto senza poter compilare (nessun accesso a Maven nell'ambiente di sviluppo). Controllati: sintassi
Java, JSON, coerenza delle animazioni con lo scheletro di Epic Fight; le API di Epic Fight usate sono
state lette dal suo codice sorgente (ramo 1.20.1, versione 20.15.2).

1. La versione di Epic Fight in `gradle.properties` (20.14.16) è un po' più vecchia del sorgente letto:
   se qualche API differisce, la compilazione lo segnalerà.
2. L'aspetto finale delle animazioni in gioco (le anteprime sono un'approssimazione fedele dello scheletro,
   non il renderer del gioco).
3. Le reazioni di Epic Fight ai danni: Epic Fight potrebbe aggiungere la sua animazione di "colpito" ai
   giocatori, sovrapposta alla nostra.
