# Battlegrounds Blades (bgblades)

Mod Minecraft **Forge 1.20.1** basata su **Epic Fight**, in stile Roblox Battlegrounds. Si lavora sul branch `blades`.
Dipendenze obbligatorie: Epic Fight, Photon (+ LDLib), GeckoLib (vedi `gradle.properties`).

## Regole del progetto
- Rispondi sempre in **italiano**.
- Mai copiare asset, modelli o animazioni da Epic Fight o da altre mod: tutto deve essere originale. Immagini/video di riferimento sono solo ispirazione (salvo quando l'utente chiede esplicitamente di riprodurre un effetto come nell'immagine).
- Gli effetti si costruiscono **in codice Java** (Photon `client/fx/PhotonFx.java`, particelle in `client/fx/*`). Per il nero usare additive=false (alpha blending).
- **A ogni modifica** consegna la mod compilata: `bgblades-mod-X.Y.Z.zip` contenente `bgblades-X.Y.Z.jar` (copia rinominata di `build/libs/bgblades-0.1.0-test.jar`), `README.md` e `preview.png`. Incrementa la versione (ultima consegnata: 0.37.0).
- Aggiorna `README.md` quando cambia un'abilità.
- Se cambi il **default** di un campo già esistente in `config/CombatConfig.java`, alza `CURRENT_VERSION` e aggiungi una migrazione `if (configVersion < N)`. I campi nuovi non ne hanno bisogno.

## Build
- `./gradlew build` (Windows: `gradlew.bat build`), Java 17. Il jar esce in `build/libs/`.
- `./gradlew runClient` avvia Minecraft di sviluppo per provare la mod.
- La CI GitHub (`.github/workflows/build.yml`) fa build + test automatico in gioco (`AutoTest`, screenshot `bg_*.png`) e pubblica tutto sul branch `ci-output`; può essere ferma per limiti di minuti GitHub.

## Animazioni
- Le animazioni Epic Fight sono generate da Python in `tools/efanim/` (`anims_*.py`, registrate in `anims.py`).
- Rigenera con `python3 build_anims.py <percorso biped.json di Epic Fight>`.
- Rig in coordinate Blender: +Y avanti, +X destra, Z su; Root pitch negativo = piega in avanti.

## Abilità attuali (tasti)
- **M1**: combo con le lame, effetti neri (oscurità), sangue rosso.
- **X – Vortice nero** (`SpinSystem` / `ClientSpin`, clip `blade_spin` in anims_leap): rifatto come il video di riferimento dell'utente (vista dall'alto), tutto nero e tutto che ruota nel verso del corpo (orario, `ClientSpin.turn` = `_spin_turn` del clip): carica 0-6, giro sempre più veloce, mini cerchio nero 12-15, anello grande 15-22, colpo a `spinHitTick` 22 (disco nero, colonna, schizzi, anello di perle), tagli neri a spirale sul terreno che restano ~4 s (`SlashFx.arcStyled` con stili `DARK|FLAT|UNIFORM|HOLD`, `SlashFx.darkFlash`). Fine a `spinTicks` 40 (config v20).
- **C – Balzo oscuro** (`LeapSystem` / `ClientLeap`): salto 10 avanti e 10 in alto, schianto con entrambe le spade, terreno rotto, bersagli lanciati in aria.
- **G – Ali oscure** (`WingsSystem` / `ClientWings` / `WingsRenderer`): ali da corvo nere, sale di 15 blocchi, le piume continuano in fiamme nere (prolungamento delle remiganti, stile concept "Fiamma Nera", animate) disegnate da `WingsRenderer.drawFlames`; texture `textures/entity/wing_flame.png` da `tools/flamegen.py` (`wing_flame_tex`), volo libero, secondo G = picchiata con distruzione del terreno.
- **Malakor**: personaggio con falci (kama), M1 propri, parata a braccia incrociate. Tutti i suoi effetti (M1, mosse, dash) sono nel rosso dell'aura delle falci (particelle `MK_DROP`/`MK_MIST`/`MK_GLINT`/`MK_SMOKE`, scie e segni `poison` rossi in `SlashFx`); solo il liquame della trasformazione resta nero.
  - Prima mossa (eye-gouge, `MkStrikeSystem`/`ClientMkStrike`, clip in `anims_malakor.py`): taglio 1 lineare di 0,3 s (impatto al tick 6), taglio 2 al tick 6, poi sulle spalle. In terza persona la telecamera tiene l'angolo di partenza per tutta la mossa e segue solo la posizione (`MkCamLock`, armor stand invisibile come camera). Se la mossa è letale: **final** (`MK_S1_FINAL`): teletrasporto dietro, posa incrociata 0,3 s, braccia in avanti incrociate (punte verso il lato del braccio), taglio a forbice al tick 8 che stacca solo la testa (`SeveredLimbs.head`, vola ruotando), corpo senza testa che cade lentamente in avanti (`TornHalves.spawnHeadlessFall`, corpo vero nascosto con `ClientImpale.markTorn`) con sangue a ventaglio dal collo (`BloodStains.fan`), giro delle falci e idle entro il tick 18.
- Malakor abilità 2 (X) – **Tempesta di tagli** (`MkStormSystem`/`ClientMkStorm`, clip `mk_s2_storm`, config `mkStorm*`): piegato in avanti (`S2_BENT`), tagli ampi obliqui con la punta della falce che guida il taglio (tabella `S2_CUTS` risolta offline, angoli del Tool), cupola di mezzelune rosse (`SlashFx.arc`) + lampi dorati (`SlashFx.flash`) come nel video di riferimento, raggio 3 (danno ogni 5 tick + stordimento), alla fine spinta 4-5 blocchi e a terra ~3 s. Abilità 1 e 2 bloccate senza un braccio.
- Tempesta: chi è preso resta fermo (`anchor` + `hold`, niente knockback) fino alla fine. Final della tempesta: chi ha vita ≤ danno totale della tempesta quando viene preso (`doomed`, morte annullata fino alla fine) a fine tempesta perde braccia, gambe e testa che volano (`SeveredLimbs.fling`/`head`, `TornHalves.spawnLimbless`), id inviati in `MkStormMsg.doomed`.
- Malakor abilità 3 (C) – **Mietitura** (`MkReaperSystem`/`ClientMkReaper`, clip `mk_s3_reaper`, `mk_s3_miss`, `mk_s3_final`, config `mkReaper*`): tempi condivisi (`S3_*`/`F_*` in anims_malakor = costanti in MkReaperSystem: HIT1 9, HIT2 27, salto: accovacciato da 30, stacco JUMP 33(.5), apice ~38.5, SPIN0 41, SPIN1 46 (rotazione solo 0,25 s, `SPIN_RATE` 48°/tick), STAB 52, PULL 58, LEN 67; avanza da JUMP a SPIN1; final F_SLOW/F_SLIDE 40 (rallentatore di tutto: clip del giocatore rallentata, `DOWNED_FALL_SLOW` della vittima, arti `SeveredLimbs.slowFor` 0.33 sparpagliati, `SlashFx.slowMo`), F_PULL 18, F_WALK0 40, F_WALK1 86, F_HEAD 93, F_RIP 96, F_FLING 106, F_LEN 119 dallo STAB, spinta F_THROW 6). Se HIT1 non colpisce nessuno: `MK_S3_MISS` e fine. Spin in aria: canali Root `tilt` (rotazione attorno all'asse avanti fuori da yaw/pitch/roll, -90 = sdraiato sul fianco sinistro) e `lift` (altezza dopo il grounding) aggiunti in author.py; hover `S3_HOVER` 1.5 (salto a 2.5). Nessuna spinta tra le fasi (`cut` azzera la velocità e `hurtMarked`, `hold` agli `anchor`). Final se la vita al primo colpo (`firstHp`) ≤ danno totale della mossa (`totalDamage`); chi è colpito non può morire prima dello STAB. Final: spinta ~6 blocchi lenta, 4 arti tagliati (`SeveredLimbs.slowFor` → rallentatore), vittima protetta (`FINAL_VICTIMS`, morte annullata) fino a F_LEN; il client lo fa camminare verso la testa (`ClientFxJoints.joint(v,"Head")`), torsione della falce (`ClientMkReaper.twirl` → `KamaRenderer`), testa infilzata (`SeveredLimbs.impaledHead`, segue `KamaRenderer.tip`), `ClientLimbs.decapitate`. Angoli dei Tool in `S3_TOOLS` (prev/gen_s3.py da `S3_TIPS`); telecamera `MkCamLock`; il client invia la posizione al server quando la camera non è il giocatore.
- Malakor abilità 4 (G) – **Contrattacco** (`MkCounterSystem`/`ClientMkCounter`, clip `mk_s4_stance`/`mk_s4_counter`, config `mkCounter*`), copiato dai due video dell'utente: posa a T (`tpose`, finestra WIN0 3 – WIN1 22, poi `swing` + inchino `bow`, LEN 38); colpo nella finestra (`LivingAttackEvent` annullato) → contrattacco (0.37, descritto dall'utente): bersaglio fermo fino alla fine; capriola all'indietro di `BACK` 4 (C_FLIP0 1 – C_FLIP1 8, Root pitch 0→360 + lift, teleport server), posa incrociata `F_CROSSED` piegato indietro (C_SET 10), scatto (C_DASH0 12) e taglio a forbice `F_CUT` a C_HIT 14, hitlag fino a C_GO 18, avanti fino a `PAST` 5 oltre il bersaglio (C_PAST 21), sequenza di tagli C_SEQ0 18 – C_SEQ1 23 (`mkCounterSeqDamage`, ultimo `mkCounterBlastDamage`), idle C_IDLE 28 (fine clip), spinta indietro di `PUSH` 5 in piedi C_PUSH0 24 – C_PUSH1 32 con clip vittima `mk_s4_pushed` (testa e gambe indietro, poi avanti), fine C_LEN 34; stance più fluida (niente snap, `_unwrap` degli angoli dei Tool); Malakor invulnerabile durante. Tinta rossa (`ClientMkCounter.tinted` → hurtTime solo durante il rendering, `Render`), schermo rosso per chi è vicino (`RenderGuiEvent`), aura potenziata (`auraBoost`). Pose `tpose`/`swing`/`bow`/`cstance` in S3_ARMS/S3_TIPS.
- Malakor con un braccio: M1 con la falce rimasta (`CombatAction.oneArm`: MK_OA_M1_2, *_L specchiati).
- Parata di Malakor: layer `BLOCK` anche per `mk_block_*` (le gambe camminano).
- Le falci si impugnano sempre in fondo al manico (la presa corta vicino alla lama della 0.25.4 è stata tolta su richiesta).
- Cavata d'occhi: braccia molto vicine, quasi parallele sopra la testa del bersaglio (opzione "C" scelta dall'utente), punte negli occhi senza incrociarsi.
- Rotazione sulle spalle sincronizzata: `ClientMkStrike.syncFrame` (chiamato ogni frame da `MkCamLock.onRenderTick`) applica la stessa rotazione a entrambi.
- Malakor in aria: il 4° M1 è il calcio volante di Blades (`forCharacter`: `M1_4_AIR_KICK` resta tale).
- Da trasformati: hotbar nascosta e bloccata, niente uso di oggetti (client `TransformedHud`, server `TransformedRules`); l'inventario (E) si apre.
- Aura delle falci: `KamaRenderer.AURA_ALPHA/AURA_SIZE/AURA_WISPS` = 0.55/0.7/0.5; l'aura originale (fino alla 0.25.1, commit a265241) era 1.0/1.0/1.5.
- Resistenza 255 (amplifier ≥ 254) = 0 % di taglio arti (debug). I mob a terra (downed, NoAI) cadono da soli (`LimbSystem.onLivingTick`).
- Gamerule `limbLossPercentage` (`registry/ModGameRules`, default 4): probabilità in % di taglio di un arto per colpo (sostituisce `limbCutChance` del config).

## Note tecniche
- Prima di usare la fracture di Epic Fight leggi il blocco a terra (altrimenti particelle a quadrati magenta).
- Le particelle Photon in modalità `Horizontal` ignorano la rotazione dell'emitter: orientale con `startRotation`.
- Commit: termina i messaggi con
  `Co-Authored-By: Claude <noreply@anthropic.com>`
