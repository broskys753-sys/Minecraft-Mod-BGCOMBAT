# Battlegrounds Blades (bgblades) — Forge 1.20.1 + Epic Fight

Combattimento in stile Roblox Battlegrounds con un nuovo personaggio: il **demone delle lame**.
Animazioni con il motore di Epic Fight (richiesto). Il personaggio esplosivo è sul ramo `forge`
(mod `bgcombat`), messo da parte.

Requisiti: Minecraft 1.20.1, Forge 47.x, Epic Fight 20.14.x, GeckoLib 4.4.x.


**Richiede Photon** (mod di effetti visivi, versione per Forge 1.20.1, 1.1.17 o successiva; include già LDLib). Gli
effetti principali delle mosse sono costruiti con Photon direttamente nel codice: lampi con bloom, onde d'urto ad
anello, impatti con braci, fumo e polvere, scintille dei tagli e sangue che cade e si ferma dove tocca. Si possono
spegnere con `photonFx = false` nella config (tornano le particelle di prima).
## Comandi

| Azione | Tasto |
|---|---|
| Trasformazione (on/off) | V |
| M1 (fendenti con le lame) | tasto attacco (sinistro) |
| Scatto (dash) | Q (+ W/A/S/D per la direzione) |
| Parata | F |
| Abilità 1 (fendente d'ombra, tieni premuto, solo lama) | Z |
| Abilità 2 (infilzata nel cielo, solo lama) | X |
| Abilità 3 (corsa impalante, solo lama) | C |
| Abilità 4 (raffica di lame, solo lama) | G |

## Vita, fame e arti (PvP)

- **Barra della vita**: al posto dei cuori e della fame c'è una barra larga quanto la barra degli oggetti, con la
  percentuale di vita (0-100 %) scritta dentro. Piena è rosso acceso e puro; più cala, più il rosso diventa scuro.
  Una striscia chiara mostra per un attimo la vita appena persa.
- **Niente fame**: la barra della fame non c'è più e non si muore di fame; il cibo si può ancora mangiare per i suoi
  effetti (mele d'oro…).
- **Rigenerazione della vita**: dopo 3 secondi senza essere attaccati né feriti, la vita torna dell'1 % al secondo.
  Ogni attacco subito (anche parato) o danno fa ripartire l'attesa.
- **Perdita degli arti**: ogni colpo che va a segno ha il 4 % di probabilità di tagliare l'arto colpito (prima dal
  gomito / ginocchio, con un altro colpo fortunato il resto); il danno da solo non consuma più gli arti.
- **Arti**: ogni arto perso ricresce da solo 15 secondi dopo averlo perso (2,5 s per ricrescere: muscolo rosso,
  poi l'arto pallido che fuma), anche da trasformati. Si anima solo l'arto che ricresce: il corpo non fa nessuna
  animazione e non si interrompe niente. Senza gambe, appena una ricresce ci si rialza. Non serve più il tasto R.
- **PvP**: i giocatori subiscono le mosse esattamente come i mob: stesse animazioni (stordito, infilzato, tenuto per
  la gola o per la faccia, lanciato via in volo), stessi effetti, e finché sono storditi o tenuti non possono
  muoversi né saltare.
- **Mosse non parabili**: l'Infilzata nel cielo (abilità 2) e la Corsa impalante (abilità 3) non si possono parare.
- **Blades senza arti**: con un braccio solo può fare il Fendente d'ombra (se manca il destro, alla fine stende il
  braccio sinistro) e la Corsa impalante, ma senza la final della Corsa. L'Infilzata nel cielo richiede tutte e due
  le braccia. Senza nessun braccio può fare solo la Corsa impalante, senza final. Anche la Raffica di lame richiede
  tutte e due le braccia. Con una gamba in meno niente final dell'Infilzata nel cielo.

## Trasformazione (V)

Premi V: il personaggio si piega in due, poi spalanca le braccia e **le lame escono dagli avambracci**
(dal gomito fin quasi ai piedi, sporgono di due pixel sopra e sotto il braccio) con sangue e scintille;
poi butta indietro la testa e **una spada esce dalla fronte**, uguale a quelle delle braccia, puntata in avanti e un po' in alto, di taglio (il
filo in alto e in basso, come una pinna). Resta trasformato finché non
premi di nuovo V (lame e spada della fronte rientrano). Il combattimento (M1, scatti, parata) è attivo solo da trasformato.

## Abilità 1 — Fendente d'ombra (Z, tieni premuto)

Finché tieni premuto Z il personaggio resta fermo in posizione, basso, con la lama destra caricata indietro lungo
il fianco sinistro, pronto a scagliare il fendente. Quando lasci il tasto parte con uno scatto velocissimo (circa
19 blocchi in 0,4 s) nella direzione in cui guarda, e diventa invisibile: si vede solo una scia di fumo nero.
Il primo bersaglio che incontra viene tagliato al passaggio. Il personaggio ricompare 5 blocchi dietro di lui
(più vicino se c'è un muro), dandogli le spalle, e stende il braccio destro in orizzontale di lato con la lama.
Il bersaglio prende danno e resta stordito per 2 s: barcolla piegato in avanti, con le spalle al personaggio, e
sul suo corpo resta il segno del taglio, con sangue e un lampo. Se lo scatto non incontra nessuno, il personaggio
ricompare dove finisce. Durante lo scatto non può essere colpito. Ricarica 8 s. Config: `slashDashSpeed`,
`slashDashTicks`, `slashDashBehind`, `slashDamage`, `slashStunTicks`, `slashCooldownTicks`.

**Final:** se il taglio ucciderebbe il bersaglio (ha meno vita del danno della mossa) e il personaggio ha entrambe
le braccia, parte una cinematica per chi ha usato la mossa (e per il bersaglio, se è un giocatore). Dopo che il
personaggio lo ha attraversato, la visuale passa di profilo e inquadra solo il bersaglio: lo sfondo diventa rosso e
il bersaglio una figura nera. Una linea bianca di taglio, a pennellata, arriva da sinistra al rallentatore; per un
istante il rallentatore si ferma e il taglio lo trapassa a piena velocità, con un lampo e un sussulto; poi torna il
rallentatore e il bersaglio si separa a metà all'altezza della vita: la metà superiore scivola via lungo il taglio,
mentre gocce nere restano sospese nell'aria. Un lampo bianco riporta al gioco, dove il corpo cade in due metà.
Durante la cinematica il bersaglio resta fermo. Config: `slashFinal`, `slashFinalCutTick`.

## Abilità 2 — Infilzata nel cielo (X)

Il personaggio si abbassa, si torce e tira un calcio verso l'alto, a gamba tesa. Il primo corpo davanti a lui
(entro 3 blocchi) viene scaraventato **10 blocchi in alto**: sale stordito, roteando su se stesso, e resta sospeso
in cima. Subito dopo il calcio il personaggio **si mette in posa** sotto di lui (si abbassa e si carica, la lama
destra tirata indietro, lo sguardo in alto), **aspetta 0,40 secondi** e poi **si lancia contro di lui** e lo
**infilza con la lama destra**, salendo con lui di **altri 5 blocchi**. Appena lo ha infilzato comincia a
**ruotare velocissimo sull'asse X**: capriole in avanti attorno ai fianchi, un giro ogni 0,2 s, e il bersaglio
infilzato gira insieme a lui (davanti, sotto, dietro, sopra). Tutti e due sono avvolti in una **tormenta nera**:
falci di fumo nero e schegge scure che girano sulla stessa ruota e nello stesso verso. Dopo 2 secondi di rotazione **scaglia il bersaglio verso terra**,
sempre dritto sotto di sé, in modo violento e veloce: quando tocca terra il **terreno si spacca** (l'effetto
di Epic Fight), con polvere, sangue e un **piccolo tremolio della telecamera**. Il personaggio ricade senza danni
da caduta. Se il calcio non prende nessuno, la mossa finisce subito e la ricarica è un terzo. Non si può parare;
serve stare a terra e avere tutte e due le braccia. Ricarica 15 s.

**Final dell'Infilzata nel cielo (se lo schianto lo ucciderebbe):** quasi subito dopo averlo scagliato verso terra,
ancora in aria, il personaggio spara **due filamenti** neri dagli avambracci: uno si pianta nel **petto** del
bersaglio e l'altro nelle **gambe**. **Alzando le braccia** lo **tira di nuovo su** fino alle proprie gambe, dove il
bersaglio resta stordito, **sdraiato** a pancia in su sotto i suoi piedi, appeso ai due filamenti, con braccia e
testa a penzoloni. Da qui parte una **cinematica a rallentatore** per chi usa la mossa (e per il bersaglio, se è un giocatore):
inquadratura di lato e dal basso, con le bande nere da film. Il personaggio **piega lentamente le ginocchia** al
petto per caricare il colpo, poi **stende le gambe** e lo colpisce con entrambi i piedi, spingendolo giù piano. Un
lampo bianco, il rallentatore finisce e il bersaglio viene rimandato a terra a tutta velocità, con la visuale che
lo segue fino all'impatto: l'impatto apre un cratere di
terreno rotto molto più grande, con sangue ovunque e un forte tremolio della telecamera. Serve avere entrambe le
gambe. Config: `skyFinal`, `skyFinalPullTicks`, `skyFinalChargeTicks`, `skyFinalStompSpeed`.

## Abilità 3 — Corsa impalante (C)

Il personaggio si abbassa in posizione (0,4 s) con la spada della fronte puntata in avanti, poi scatta a
piena velocità (18 blocchi al secondo) nella direzione in cui guarda per 5 secondi: corre piegato in avanti a testa
bassa, le braccia all'indietro con le lame che seguono, e lascia dietro di sé una scia nera continua. Si sterza
con la visuale e salta da solo i blocchi che trova davanti. Quando la spada della fronte colpisce qualcuno, il
bersaglio resta infilzato: la lama lo attraversa (la punta esce dalla schiena), sollevato da terra, piegato sulla
spada con le mani attorno alla lama, scalcia debolmente e ha degli spasmi, sanguina e subisce danni ogni tanto,
mentre il personaggio continua a correre fino alla fine dei 5 secondi. Allo scadere si ferma con una breve
frenata, scrolla la testa a sinistra e a destra (il corpo infilzato segue la testa) e lo getta via. Ricarica 12 s.

**Final della corsa (se la mossa ucciderebbe il bersaglio):** i colpi prima non lo uccidono mai. Dopo averlo gettato
via, il personaggio rinfodera la lama sinistra nell'avambraccio, con uno scatto velocissimo lo raggiunge dove è
caduto e lo prende per il collo con la mano sinistra, sollevato di mezzo blocco (il bersaglio fa la stessa animazione
della prima abilità, mentre il personaggio lo guarda di sbieco). Dopo un istante la lama destra parte bassa dietro il
fianco e sale con un fendente dal basso verso l'alto che lo taglia in due dall'inguine alla testa: le due metà, destra
e sinistra, volano via ai lati in un'esplosione di sangue e restano a terra qualche secondo. Infine la lama sinistra
riesce dall'avambraccio. Il taglio lascia una lunga linea rossa e nera verticale attraverso il corpo, un lampo
bianco, scintille lanciate in alto lungo il fendente e un anello d'aria a terra; la lama destra lascia la sua scia
per tutto il fendente. Config: `rushFinalEnabled`, `rushFinalDashSpeed`, `rushFinalHoldTicks`.

La scia della corsa e dello scatto della final è un nastro di fumo nero: alto quanto il corpo dove è appena passato,
sale, si allarga e svanisce in meno di un secondo, e il fumo si muove lungo il nastro.

### Abilità 4 — Ali oscure (G)

Dalla schiena spuntano **due enormi ali da corvo** (circa 3,5 blocchi ciascuna), di un nero notte lucido con riflessi
blu-viola come le piume di un corvo: sedici remiganti primarie più uno strato fitto sotto, remiganti secondarie,
terziarie e due file di copritrici. Sbattono come quelle di un uccello: distese nel colpo verso il basso, mezze
chiuse in risalita con le punte che si aprono come dita, l'onda del battito che corre lungo l'ala, piume che si
piegano e vibrano. Effetti: piume nere che cadono, un soffio d'aria e piume a ogni battito, nebbia nera, scintille blu
notte, un bordo di fumo nero. Il personaggio piega le ginocchia e allarga un po' le braccia, poi con **un colpo d'ali**
sale di **15 blocchi**. In aria **vola liberamente** (WASD, spazio per salire, shift per scendere) con animazioni
apposite: sospeso, in avanti, all'indietro, virata a sinistra e a destra. Dietro di sé lascia una **scia nera di nubi**.

Premendo **di nuovo G** si lancia **in picchiata** a testa in giù verso il punto in cui guarda (sempre verso il basso),
con le ali chiuse all'indietro e una scia di nubi più fitta; all'impatto il **terreno si spacca** (solo effetti, nessun
blocco viene rotto): chi è nel raggio di 4,5 blocchi subisce danno (fino al 15 %) e viene scagliato in aria e
lontano. Dopo 15 s di volo la picchiata parte da sola. Niente danni da caduta. Ricarica 18 s, dall'atterraggio.
Config: `wingsRise`, `wingsFlySpeed`, `wingsMaxFlyTicks`, `wingsDiveSpeed`, `wingsImpactRadius`, `wingsImpactDamage`,
`wingsCooldownTicks`. (La Raffica di lame resta nel codice ma nessun tasto la avvia più.)

### Abilità 3 — dettagli
Config: `rushCooldownTicks`, `rushStanceTicks`, `rushRunTicks`, `rushSpeed`, `rushReach`, `rushCatchDamage`,
`rushHoldForward`, `rushHoldLift`, `rushHoldDamage`, `rushHoldEvery`, `rushThrowDamage`.

## Personaggio Malakor (`/bgblades character malakor`)

Due kama demoniache, incrociate sulla schiena finché non si trasforma: lama a mezzaluna di carne cremisi, filo rosso
luminoso con uncini, spuntone dietro la testa, manico corto avvolto da filamenti neri lucidi, e un'aura rossa marcata
che arde intorno (fiammelle che salgono). Trasformazione (V): in 0,4 s prende le kama dalla schiena, poi le fa girare
(la destra in senso orario e la sinistra in senso antiorario, viste da dietro, alla stessa velocità) mentre i filamenti
neri le ricoprono e l'aura divampa. Tutti i suoi effetti (gocce, nebbia, scie, tagli, la X dello scatto) sono neri.

Parata di Malakor: le braccia incrociate a X davanti al viso (la destra davanti alla sinistra), le kama impugnate con
le lame aperte ai lati. Quarta M1: la kama destra tenuta piatta (punta in orizzontale verso destra), il braccio parte
da sinistra e finisce a destra, e ci resta fino alla fine dell'animazione.

### Malakor — Abilità 1: Cavata d'occhi (Z, trasformato)

1. Taglio obliquo quasi verticale dall'alto in basso con la kama sinistra: danno, stun, il bersaglio viene spinto
   via di circa 2,5 blocchi.
2. Teletrasporto alle sue spalle (fumo nero sia dove era sia dove compare, sparisce in circa 0,3 s) e taglio
   orizzontale con la kama destra: danno, stun, spinto di nuovo di circa 2,5 blocchi.
3. Altro teletrasporto (stesso fumo): aggrappato al collo con le gambe, gli pianta entrambe le kama negli occhi,
   lo fa ruotare di 180° in 0,6 s, poi si lancia all'indietro e cadono insieme. All'impatto il bersaglio prende
   altro danno, rimbalza di circa 3 blocchi e cade a terra.

Danno totale 15 % (0,6 + 0,6 + 0,4 + 1,4 punti vita), ricarica 15 s (5 s se il primo taglio va a vuoto). Se la
mossa lo ucciderebbe prima, resta a 1 punto vita finché non tocca terra e muore all'impatto.

## M1 con le lame

Ogni M1 toglie il **3 %** della barra di un giocatore (0,6 punti vita; il terzo M1, a due tagli, 1,5 % + 1,5 %).
Danno totale delle abilità di Blades sulla barra di un giocatore: Fendente d'ombra 10 %, Infilzata nel cielo 20 %,
Corsa impalante fino al 15 %, Raffica di lame 15 %. Se l'Infilzata nel cielo ucciderebbe il bersaglio, nessun colpo
prima dello schianto lo fa morire (resta a 1 punto vita in aria): parte la final e muore solo quando tocca terra.

1. fendente orizzontale con il braccio destro;
2. fendente con il sinistro;
3. doppio fendente a X dall'alto;
4. braccia incrociate che si spalancano con un affondo (finale: sbalza via il bersaglio).

In aria: gli stessi fendenti; salto + 4° colpo = doppio colpo verso il basso che schianta a terra.
Ogni colpo: schizzi di sangue, scintille d'acciaio, lampo rosso.

Valori in `config/bgblades.json`.
