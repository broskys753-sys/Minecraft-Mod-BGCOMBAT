# HANDOFF – bgblades 0.93.0 (branch `blades`)

Dettagli di ogni mossa: `CLAUDE.md`. Descrizione per chi gioca: `README.md`.

## 1. Obiettivo finale
Completare **Null**, il secondo personaggio, seguendo video e richieste dell'utente. Ha già M1, parata, dash, ultimate, Z, X e G; **manca la C**.
Ultimo task: la **G, contrattacco** (0.92-0.93).
- Guardia di mezzo secondo. Se nessuno attacca: idle, più 0,2 s senza poter agire.
- Se qualcuno attacca: nero 0,3 s → Null sospeso dietro all'avversario → l'avversario gira la testa di 105° → calcio laterale destro alla testa, 0,3 s di hitlag, volo di 7 blocchi → Null scatta giù → la camera torna alla visuale di prima.

**Stato**: 0.93.0 consegnata, codice tutto su GitHub, in attesa del parere dell'utente.

## 2. File modificati e perché
`git status`: albero pulito prima di questo file. Elenco da `git diff --stat 328ba86 d7af9b2` (0.91.0 → 0.93.0): 36 file, +1290 −42.
In `src/main/java/dev/bgblades/`:

| File | Perché |
|---|---|
| `combat/NullCounterSystem.java` (nuovo) | Logica server: guardia, tempi, `Frame` (posizioni comuni a server e client), danno, lancio |
| `client/fx/NullCounterFx.java` (nuovo) | Inquadrature (`shot`), schermo nero, sfera e scia dell'occhio, effetti del calcio |
| `client/fx/NullFlame.java`, `shaders/core/null_flame.fsh` | Nuova forma "sfera" (`ball`) per l'occhio |
| `client/fx/NullFx.java`, `NullPullFx.java` | Disegno del fuoco dell'occhio; hitlag anche per gli effetti (`pace`) |
| `client/fx/SeiranFx.java` | Ricezione messaggi (`onCounter`, fasi 39/40), ricarica, visuale bloccata |
| `client/fx/SrComboFx.java`, `SrM1Fx.java` | Riconoscono la G in corso; niente tinta rossa sul colpito durante il film |
| `client/animation/AnimationSystem.java` | Contorno bianco anche durante la guardia della G |
| `client/ClientCombatController.java`, `client/hud/CombatHud.java` | Tasto G e suo quadrato (Z, X, G; la C è saltata) |
| `combat/CombatAction.java`, `animation/BGAnimations.java` | Azioni `NULL_S4*` e tempi di transizione |
| `combat/CombatSystem.java`, `NullComboSystem.java`, `NullPullSystem.java`, `SrUltimateSystem.java` | Le altre mosse e l'ultimate rispettano la G in corso; carica della barra |
| `combat/SrBarrageSystem.java`, `SrRushSystem.java` | Le prese di Seiran fanno scattare il contrattacco; chi è nel film non si può prendere |
| `config/CombatConfig.java` | `nullS4DamagePercent` 35, `nullS4CooldownTicks` 400, `nullS4MissCooldownTicks` 100 |
| `network/NetworkManager.java` | `CounterMsg`; protocollo 18 → 19 |
| `client/AutoTest.java` | Test `nullg` |
| `tools/efanim/null_ik.py`, `null_poses.py`, `anims_null.py` | Pose `g_*` e clip della G |
| `animations/combat/null_s4*.json` e `data/` (8 nuovi) | Clip generate |
| `README.md`, `CLAUDE.md` | Documentazione |

## 3. Decisioni e vincoli
**Regole generali**
- Rispondere in italiano. Solo asset originali. Effetti in Java.
- A ogni modifica della mod: versione nuova, zip (jar + README + preview), commit e push. Non chiedere se provare la mod: provarla e mandare lo zip.
- Test solo su Null, salvo modifiche che riguardano direttamente Seiran.
- Niente di Seiran su Null, e le M1 di Seiran non si toccano.

**G di Null**
- **L'avversario sta con i piedi a terra** fino al colpo; **Null è sospeso in aria**.
- Fase 2: telecamera da **non spostare**, nessuno sfondo. Gamba destra tesa di lato e un po' verso il basso, sinistra piegata.
- Fase 3: camera sul lato **destro** dell'avversario, poco più avanti di lui. Testa a 105°.
- Fase 4: **tolta** (l'utente ha detto "per ora"). Versione con la gamba in orizzontale: commit `511dc3b`; versione precedente: `251c139`.
- Fase 5: calcio laterale destro, avversario spinto sempre **in avanti**, camera da dietro spostata a sinistra (Null a destra nell'immagine).
- Alla fine Null guarda l'avversario: scelta nostra, altrimenti gli darebbe le spalle.
- Uccide solo a `LAND`. Tempi e posizioni stanno solo in `NullCounterSystem`; `S4_*` in `anims_null.py` va tenuto uguale.
- Se cambia il busto di `g_loom*`, va rifatta `eye` in `NullCounterFx`.

## 4. Tentativi falliti: NON ripetere
**Rifiutati dall'utente**
- G: sfondo nella fase 2; fase 3 ripresa da dietro; calcio rotante o giri; avversario che fluttua; camera di lato nella fase 5; gamba sinistra dritta nella fase 2.
- Z di Null: nuvole grigie e pavimento grigio a lastre.
- Fiamme "realistiche" (fumo morbido).

**Errori tecnici**
- Primo tick di un'inquadratura: leggere `his(t - 1)` prende la quota della fase precedente e la camera salta. Usare `Math.max(t - 1, KICK)`.
- Corpo di fianco: per inclinarlo serve `roll`, non `tilt`/`pitch` (helper `S()` in `null_ik.py`).
- `build_anims.py` riscrive tutte le clip in CRLF: rigenerare solo quelle toccate e togliere i `\r`.
- Non compilare né cambiare i sorgenti con un client aperto; mai due client insieme.

## 5. Prossimo passo
1. **Provare la G tra due giocatori veri** (finora solo contro mob): server + 2 client con la 0.93.0, uno preme G e l'altro lo colpisce entro 0,5 s. Dal lato di chi viene colpito controllare: schermo nero 0,3 s, stesse inquadrature, comandi bloccati fino allo schianto, camera che torna alla visuale di prima. Se qualcosa non va: `SeiranFx.onCounter` e `NullCounterFx`.
2. Applicare le eventuali correzioni dell'utente alla G → 0.94.0.
3. **C di Null: solo quando l'utente la chiede** e dà video o descrizione.

**Verifiche fatte**: `nullg` sulla 0.93.0 in tutti i casi (nessun attacco, prima persona, terza davanti/dietro, muro, soffitto basso, colpo in ritardo); `null`, `nullx`, `nullz` sulla 0.92.0, non ripetuti sulla 0.93.0. **Non provate**: le prese di Seiran (Z, X) contro la guardia di Null.

Test (Git Bash, `JAVA_HOME` come in `CLAUDE.md`, ~2,5 min, immagini `run/screenshots/bg_nullg_*`):

```bash
BGCOMBAT_AUTOTEST=true BGCOMBAT_AUTOTEST_ONLY=nullg ./gradlew runClient
```
