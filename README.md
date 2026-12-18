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
  La probabilità si cambia con la gamerule `/gamerule limbLossPercentage <0-100>` (predefinita 4).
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
- **Da trasformati** (qualsiasi personaggio) la barra degli oggetti (hotbar) non si vede e non si può usare: niente
  rotella, tasti numerici, scambio con la mano secondaria (F), lancio (Q) o pick block, e non si possono usare gli
  oggetti (tasto destro). L'inventario si apre normalmente con E.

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

## Abilità 2 — Vortice nero (X)

Rifatta come nel video di riferimento, con tutti gli effetti **neri**, che girano nello stesso verso del personaggio
(orario visto dall'alto). Il personaggio **si carica** accovacciato (0,3 s, un piccolo vortice scuro ai piedi e
puntini neri che gli girano attorno), poi **inizia a girare** sempre più veloce con le lame spalancate: prima un
**piccolo cerchio nero** che frusta attorno a lui, poi un **anello nero più grande** che ruota ai suoi piedi con anelli
di vento che si allargano. Dopo tre giri (1,1 s) il **colpo**: un enorme disco nero esplode sul terreno, una colonna
nera sale dritta, inchiostro nero schizza tutto attorno; un anello di perle nere gli gira intorno e svanisce. Sul
terreno restano per qualche secondo **tagli neri a spirale** (mezzelune che si arricciano nel verso del giro) e
schizzi d'inchiostro. Chi è entro **5 blocchi** subisce danno (fino al 15 %) e viene **scagliato via**.
Servono entrambe le braccia. Ricarica 14 s.
Config: `spinRadius`, `spinDamage`, `spinPushAway`, `spinCooldownTicks`. (L'Infilzata nel cielo resta nel codice ma
nessun tasto la avvia più.)

## Abilità 3 — Balzo oscuro (C)

Il personaggio si abbassa e fa un **balzo altissimo in avanti**: avanza di **10 blocchi** arrivando a **10 blocchi di
altezza**. Durante il salto **carica il colpo** con le braccia sopra la testa: l'oscurità viene risucchiata nelle
lame da ogni parte (fumo nero e scintille blu notte che spiraleggiano), con una scia nera dietro di lui. Quando tocca
terra **pianta entrambe le lame nel terreno**: il pavimento si spacca (solo effetti, nessun blocco rotto) e chi è entro
circa 4 blocchi subisce danno (fino al 15 %) e viene **scagliato in aria**. All'impatto esplode l'oscurità: lampo nero,
schegge nere, tre anelli di fumo nero che si allargano uno dopo l'altro, colonne di oscurità che eruttano dalle crepe,
detriti, scintille, fumo che resta e sale per un secondo. Serve essere a terra e avere entrambe le braccia.
Ricarica 15 s. Config: `leapDistance`, `leapHeight`, `leapImpactRadius`, `leapImpactDamage`, `leapCooldownTicks`.
(La Corsa impalante resta nel codice ma nessun tasto la avvia più.)

### Abilità 4 — Ali oscure (G)

Dalla schiena spuntano **due enormi ali da corvo** (circa 3,5 blocchi ciascuna), di un nero notte lucido con riflessi
blu-viola come le piume di un corvo: sedici remiganti primarie più uno strato fitto sotto, remiganti secondarie,
terziarie e due file di copritrici. Sbattono come quelle di un uccello: distese nel colpo verso il basso, mezze
chiuse in risalita con le punte che si aprono come dita, l'onda del battito che corre lungo l'ala, piume che si
piegano e vibrano. Le piume **continuano in fiamme nere**: quasi ogni remigante, verso la punta, si prolunga in una lingua di fuoco
nero nella sua stessa direzione, con un cuore viola scurissimo e un alone viola-nero. Le fiamme ondeggiano, ognuna
con il suo ritmo, si allungano e si accorciano, ogni tanto con una seconda lingua di lato; braci nere volano via. Effetti: piume nere che cadono, un soffio d'aria e piume a ogni battito, nebbia nera, scintille blu
notte, un bordo di fumo nero. Il personaggio piega le ginocchia e allarga un po' le braccia, poi con **un colpo d'ali**
sale di **15 blocchi**. In aria **vola liberamente** (WASD, spazio per salire, shift per scendere) con animazioni
apposite: sospeso, in avanti, all'indietro, virata a sinistra e a destra. Dietro di sé lascia una **scia nera di nubi**.

Premendo **di nuovo G** si lancia **in picchiata** a testa in giù verso il punto in cui guarda (sempre verso il basso),
con le ali chiuse all'indietro e una scia di nubi più fitta; all'impatto il **terreno si spacca** (solo effetti, nessun
blocco viene rotto): chi è nel raggio di 4,5 blocchi subisce danno (fino al 15 %) e viene scagliato in aria e
lontano. Dopo 15 s di volo la picchiata parte da sola. Niente danni da caduta. Ricarica 18 s, dall'atterraggio.
Config: `wingsRise`, `wingsFlySpeed`, `wingsMaxFlyTicks`, `wingsDiveSpeed`, `wingsImpactRadius`, `wingsImpactDamage`,
`wingsCooldownTicks`. (La Raffica di lame resta nel codice ma nessun tasto la avvia più.)

## Kryos (mannaie di ghiaccio) — nuovo personaggio (0.41)
Si sceglie con `/bgblades character kryos` (o col tasto che cambia personaggio).
- **Catene**: una catena di ferro è arrotolata attorno a ciascun avambraccio, dal gomito al polso; dal polso pende
  un tratto di catena libero, simulato con una fisica vera (inerzia, gravità, attrito dell'aria, anelli che non si
  allungano, si appoggia e striscia sul terreno, non attraversa il corpo): oscilla, segue i movimenti e si
  assesta quando ci si ferma.
- **Spade** (0.43): impugnatura lunga fasciata di cuoio scuro con collari d'acciaio, pomolo ad anello d'acciaio
  brinato (con ghiaccioli), guardia d'acciaio lunga con le estremità piegate a punta verso la lama. La **lama ha la
  forma delle spade del Generale Kai** (Kung Fu Panda 3): un dao largo a un filo, stretto alla guardia, che si allarga
  in un ventre profondo verso la fine e risale con una curva fino a una punta affilata sulla linea del dorso, il tutto
  leggermente ricurvo come una sciabola; in ghiaccio azzurro 3D con scanalatura, smusso brinato lungo il filo, crepe
  che brillano di azzurro e ghiaccioli. Attorno alla lama **fiamme fredde blu** intense (tre strati che tremolano e
  scorrono) e lingue di fuoco azzurro fatte con **Photon** che salgono di continuo lungo la lama e si allungano
  quando la si muove. Niente più particelle bianche/azzurre attorno alla spada né cubetti di ghiaccio.
- **Le due mannaie** (una per mano) stanno incrociate sulla schiena finché non si trasforma; le catene libere pendono
  dai polsi.
- **Trasformazione (V)** (1,1 s): porta entrambe le mani dietro le spalle, afferra le impugnature e **sfila le due
  mannaie** sopra le spalle, poi le abbassa di lato e si mette in guardia. Mentre escono, il fuoco freddo blu si accende lungo le
  lame dalla guardia alla punta e, appena fuori, divampa su tutte e due. Le catene si tendono ed entrano negli anelli dei pomoli. Suoni di
  ghiaccio che scricchiola, catene, vetro. Quando le ripone tornano sulla schiena con uno sbuffo di freddo.
- **M1 (0.48, rifatte da capo per peso e realismo, ~1 s a colpo)**: le mannaie volano sempre sulle catene. Ogni lancio
  è costruito come un lancio vero: **caricamento lento** (peso sul piede dietro, busto avvolto, braccio armato), poi il
  corpo si srotola **dal basso verso l'alto** (passo e fianchi per primi, poi petto, spalla, braccio e la mano per
  ultima), la mannaia parte alla fine di questa catena, il corpo **accompagna** oltre il rilascio e il recupero è una
  **trazione con tutta la schiena** (gomito indietro, mannaia ripresa davanti).
  1. **Lancio dall'alto (1,0 s)**: peso indietro, braccio destro armato dietro la testa e sinistro puntato sul bersaglio,
     passo avanti e lancio; la mannaia va dritta con un leggero calo, resta tesa un attimo e torna afflosciandosi.
  2. **Frustata piatta (1,0 s)**: la sinistra caricata sulla spalla destra con il busto girato, poi svolta dei fianchi e
     la mannaia spazza piatta all'altezza del petto fino alla sinistra.
  3. **Doppio lancio dal basso (1,1 s)**: tutte e due arretrate ai fianchi, affondo e lancio insieme da sotto in avanti,
     tenute tese e strappate indietro con la schiena.
  4. **Schianto (finisher, 1,4 s)**: si abbassa, si alza sulle punte facendo salire le mannaie da dietro sopra la testa,
     e tutto il corpo scende con loro schiantandole a terra davanti; le trascina un po' e le recupera.
- Non ha ancora abilità (Z/X/C/G).

## Malakor (falci)
- **Danni (0.40)**, in percentuale della barra della vita dell'avversario (la vita massima): ogni **M1** toglie il
  **3 %** (anche il calcio volante in aria); la **prima mossa** in tutto il **20 %**, la **seconda** il **12 %**, la
  **terza** il **15 %**, la **quarta** il **15 %** (i colpi di ogni mossa si dividono il totale). Le final scattano
  quando la vita dell'avversario è minore o uguale al danno totale della mossa.
  Config: `mkM1DamagePercent`, `mkS1DamagePercent`, `mkS2DamagePercent`, `mkS3DamagePercent`, `mkS4DamagePercent`.
- **Parata**: la **seconda mossa** (Tempesta di tagli) **si può parare**: chi para rivolto verso Malakor non viene
  preso e ogni taglio consuma la guardia, finché non si rompe. La **prima** e la **terza** mossa **non si possono
  parare**.
- **3ª M1**: taglio obliquo verso l'alto (da in basso a destra a in alto a sinistra) con la punta rivolta in su lungo
  il taglio.
- **Cavata d'occhi**: le braccia salgono molto vicine, quasi parallele sopra la testa dell'avversario, e le falci
  scendono negli occhi senza incrociarsi.
- **Cavata d'occhi**: durante la rotazione sulle spalle, Malakor e l'avversario ruotano perfettamente insieme.
- **Aura delle falci**: meno marcata di prima (più trasparente, più stretta, meno scie che salgono).
- **Effetti rossi**: tutti gli effetti di Malakor (M1, mosse e dash: scie, tagli nell'aria, gocce, nebbia,
  scintille, fumo del teletrasporto) sono nel rosso dell'aura delle falci, luminosi. Solo il liquame della
  trasformazione, che ricopre le falci, resta nero.
- **Abilità 1 — Cavare gli occhi (Z)**, più lenta:
  - fase 1: il primo taglio con la falce sinistra va a velocità costante (lineare) e dura 0,3 s;
  - fase 2: teletrasportato dietro l'avversario, il secondo taglio piatto è un po' più lento;
  - fase 3 (0.39): Malakor si teletrasporta dietro l'avversario e gli dà un **calcio** che lo spinge via di circa
    4 blocchi e lo butta a terra.
  - **Final** (se la mossa lo ucciderebbe): teletrasporto dietro e calcio, che lo manda a terra **rotolando
    lentamente** su sé stesso per circa 2 blocchi (come giù da una collina, ma in piano). Malakor gli si avvicina
    camminando piano e quando lo raggiunge **lo blocca calpestandolo con un piede**: l'avversario resta sdraiato a
    pancia in su, incastrato. Malakor alza il braccio destro all'indietro facendo roteare la falce, si piega in
    avanti e **gli infilza la testa**, la stacca dal corpo (come nella final della terza mossa) e la lancia via, poi
    toglie il piede e torna in idle. Dal collo del cadavere si allarga per qualche secondo una pozza di sangue,
    sempre più lentamente. La telecamera resta bloccata dall'inizio alla fine.
  - **Telecamera bloccata** (in terza persona): per tutta la mossa la telecamera tiene l'angolo (rotazione e
    inclinazione) che aveva quando è partita la mossa, ma continua a seguire la posizione di Malakor.
- **Abilità 2 — Tempesta di tagli (X)**: Malakor si piega in avanti, basso, e taglia all'impazzata con tutte e due
  le falci, con ampi tagli obliqui davanti a sé; la punta di ogni falce segue sempre la direzione del taglio.
  Attorno a lui si forma una cupola fittissima di tagli rossi a mezzaluna (raggio 3 blocchi), con lampi dorati delle
  lame che la attraversano e schegge nere sollevate da terra; dura 3 secondi e alla fine esplode verso l'esterno: chi ci è dentro viene tagliato di continuo (danno ogni quarto di secondo) e stordito, quindi non
  riesce a uscire. Alla fine tutti quelli presi vengono spinti via all'indietro di 4-5 blocchi e restano a terra
  per circa 3 secondi. Ricarica 16 s.
  Chi è preso nella tempesta resta fermo dov'è per tutta la durata (niente spinte a metà mossa) e viene scagliato
  via solo alla fine.
  **Final**: chi ha una vita minore o uguale al danno totale della tempesta (quando viene preso) non viene spinto via: gli vengono tagliati entrambe le braccia, entrambe
  le gambe e la testa, e testa, arti e busto volano in aria al rallentatore.
- **Abilità 3 — Mietitura (C)**, con la telecamera bloccata come nella prima mossa (in terza persona l'angolo resta
  fermo e la telecamera segue solo la posizione):
  1. *Preparazione*: un piede in avanti, il braccio destro alzato dietro di sé.
  2. Il braccio destro gira a semicerchio passando dal basso e finisce davanti: taglio obliquo che sale, con la
     punta della falce rivolta in alto lungo il taglio (danno + stordimento a chi è davanti). **Se non colpisce
     nessuno, la mossa finisce qui.**
  3. Braccia unite e un giro completo lento su se stesso; a metà giro le braccia sono già alzate; alla fine un grande
     taglio obliquo verso il basso con entrambe le falci, punte in basso lungo il taglio (danno tutto attorno).
  4. Un salto alto e fluido in avanti (avanza mentre si raccoglie, si stacca da terra e si gira sul fianco salendo),
     poi una breve rotazione a mezz'aria (0,25 s) girata di 90° verso sinistra: sdraiato su un fianco, un blocco e mezzo
     da terra, le falci girano in una ruota verticale davanti a lui (scie rosse) e prende chi ha attorno trascinandolo.
  5. Atterra in modo fluido piantando la falce destra nel terreno: chi è vicino viene ferito e scagliato a circa 6
     blocchi. Dopo 0,3 s sfila la falce e torna in idle.
  
  I colpiti non vengono più sbalzati via tra una fase e l'altra: restano dove sono e la mossa li prende tutta.
  **Final** (se la vita del bersaglio, quando viene colpito la prima volta, è minore o uguale al danno totale della
  mossa): per circa 2 s **tutto va al rallentatore** – l'avversario spinto avanti di circa 6 blocchi, braccia e gambe
  tagliate che volano sparpagliate in ogni direzione, la sua caduta, i tagli e Malakor stesso che sfila lentamente la
  falce. Poi l'avversario resta a terra tremante, con lo sguardo fisso su Malakor, che solo allora gli si avvicina
  camminando lentamente, alza il braccio destro facendo roteare la falce
  in senso antiorario e gli pianta la punta nella testa (hitlag di 2 tick), strappa la testa che resta infilzata
  sulla falce e poi, con uno scatto del braccio all'indietro, la fa volare via. Poi torna in idle.
- **Abilità 4 — Contrattacco (G)**, rifatto seguendo i video di riferimento. Un lampo rosso (anche lo schermo di
  chi è vicino si tinge di rosso un istante) con schegge nere e un vortice scuro ai piedi, e Malakor apre con
  morbidezza **entrambe le braccia di lato**, la falce destra tesa in fuori e l'aura che divampa come una lunga lama
  rossa. Se nessuno lo colpisce, dopo circa un secondo abbassa il braccio destro di traverso, si inchina come per
  riporre la falce e torna in idle (tutto in un unico movimento fluido).
  Se qualcuno lo colpisce mentre è in posa, il colpo non gli fa nulla (lampo, schermo rosso) e parte il
  **contrattacco**; chi l'ha colpito resta immobilizzato, incapace di muoversi, fino alla fine:
  1. Malakor fa una rapida **capriola all'indietro**, arretrando di 4 blocchi (una ruota rossa, polvere).
  2. Si rialza subito, in modo fluido, con la schiena leggermente piegata all'indietro e le **falci incrociate a
     forbice** (la posa della final della prima mossa).
  3. **Scatta** all'istante verso l'avversario, piegato in avanti, e appena lo raggiunge lo colpisce con un **taglio
     orizzontale a forbice** senza fermarsi: prosegue lo scatto fino a **5 blocchi dietro** l'avversario, lasciando
     una lunga scia rossa, mentre nel corpo dell'avversario compare una rapida **sequenza di tagli rossi** (circa
     0,8 s) che lo attraversano, lo stordiscono e lo danneggiano. Nel frattempo Malakor torna in idle, in modo
     veloce ma fluido.
  4. Infine l'avversario viene **spinto 5 blocchi indietro** (più o meno dove si trova Malakor) senza cadere: durante
     la spinta ha testa e gambe piegate all'indietro, alla fine le piega in avanti. Resta stordito per tutta la mossa
     e per **1,5 secondi dopo** (non può attaccare né scappare subito).
  - Finito lo scatto, la telecamera torna libera e Malakor può già muoversi.
  - **Final**: se l'avversario non sopravvivrebbe al contrattacco, il taglio a forbice ha un **hitlag** di 0,2 s
    (tutti e due fermi), poi lo **taglia a metà**: la metà superiore vola in aria ruotando e ricade a terra, la metà
    inferiore resta in piedi un attimo e cade lentamente in avanti fino al terreno; dall'estremità tagliata si
    allarga per qualche secondo una **pozza di sangue**, sempre più lentamente, finché si ferma. Malakor prosegue lo
    scatto e torna in idle.
  Durante il contrattacco Malakor non può essere colpito. Servono entrambe le braccia. Ricarica 15 s.
- **Debug**: chi ha l'effetto Resistenza 255 non perde mai arti (0 %), qualunque sia la gamerule
  `limbLossPercentage`.
- **Senza un braccio**: le abilità 1, 2, 3 e 4 non partono. Le M1 si fanno con la falce che resta: con solo la destra la
  2ª diventa un rovescio dal basso verso l'alto; con solo la sinistra la falce sinistra fa le sue versioni di tutti
  e quattro i colpi.
- **Parata**: mentre para e si muove, Malakor cammina con le gambe come Blades (le braccia restano incrociate).
- **Final**: se la mossa uccide l'avversario, dopo il secondo taglio Malakor non gli salta sul collo ma si
  teletrasporta di nuovo dietro di lui, già in posa: le braccia in avanti e incrociate (la destra sopra), le falci
  impugnate in fondo al manico con le punte verso il lato del proprio braccio (destra a destra, sinistra a
  sinistra). Resta così 0,3 s, poi apre di colpo le braccia: un unico taglio orizzontale a forbice che stacca solo la
  testa. La testa vola in alto ruotando piano per tutto il tempo in aria; il corpo senza testa cade lentamente in
  avanti fino a terra, e dal collo il sangue si allarga a ventaglio davanti al cadavere.
  Infine Malakor fa fare un giro completo alle due falci mentre torna in guardia (0,5 s).

## Malakor — M1 in aria
- Come Blades, il **4° M1 in aria** (o saltando) è il **calcio volante**: l'avversario va a terra dove si trova.

## M1 con le lame

Gli effetti dei colpi sono neri (oscurità): scie e segni dei tagli neri, un lampo nero, schegge e fumo neri al posto
del rosso. Il sangue resta rosso.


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

### Seiran (0.50) – `/bgblades character seiran` (o tasto K)
Personaggio **a mani nude**, M1 dal video di riferimento dell'utente, effetti **blu**. Trasformazione (V): pugni ai
fianchi, testa bassa, poi il petto si apre in un'esplosione blu con un anello a terra, e va in guardia.
- **Pugni in fiamme**: da trasformato i pugni bruciano sempre del **fuoco freddo blu** (lo stesso delle lame di Kryos,
  Photon), più forte sul braccio che colpisce.
- **Avambraccio illuminato**: a ogni M1 l'avambraccio che colpisce (lo stinco nel calcio) si accende di **blu
  acceso**: alone blu profondo, corpo azzurro e nucleo bianco che pulsano, **anelli di luce** che scorrono girando
  fino al pugno, **scintille a spirale** attorno, una sfera di luce sulle nocche, fiamme e scintille che si staccano.
1. **Diretto destro (0,65 s)**: si avvolge a destra col pugno alle costole e parte dritto con un affondo: esplosione
   bianca e azzurra, **anelli dentro anelli** che volano in avanti e ruotano, bordo bianco a punte, **linee di
   velocità** sparate in avanti, fiammate fredde, foschia blu che resta, increspatura a terra, scintille.
2. **Diretto sinistro (0,65 s)**: **lo stesso pugno con il braccio opposto** (specchiato), stessi effetti.
3. **Capriola con calcio d'ascia (0,8 s)**: salto, capriola in avanti, il tallone destro cala davanti; scia azzurra con
   bordo nero, stinco illuminato, impatto a terra (anelli, terra, polvere, gocce blu).
4. **Finisher (1,4 s)**: gancio rotante, **raffica di sei pugni** (sfera di luce blu con anello a ogni colpo, tutti e
   due gli avambracci accesi), ultimo diretto destro: enorme esplosione, mezzelune bianche, anello scuro, polvere,
   scintille blu che salgono. Solo l'ultimo colpo lancia via il bersaglio.
Gli effetti ora sono più vivi: anelli che girano, luce che pulsa e sfarfalla, linee di velocità, fiamme Photon.
**0.57 – onda di energia** (dall'immagine dell'utente): a ogni pugno delle M1 grandi anelli di luce blu, uno dentro
l'altro, con vortici d'acqua luminosa, bordo bianco, raffiche di vento bianche che si arricciano ai lati, polvere e
sassi dal terreno; **quello che sta dietro l'onda si vede distorto** (rifrazione: shader `sr_distort`).
Le **fiamme blu sui pugni** ora compaiono solo mentre colpisce (M1, pugno del dash, braccia accese delle mosse).
**Dash in avanti contro un bersaglio (0.57)**: finisce con un diretto destro e l'onda blu (stordisce come il taglio
del dash degli altri personaggi).
**Z – Combo di comete (abilità 1, rifatta nella 0.62)** – bersaglio davanti entro ~3,5 blocchi (cooldown 12 s; a vuoto 3 s).
A ogni colpo Seiran **avanza di un passo** e il bersaglio **arretra dello stesso passo**; ogni colpo ha la sua
**cometa d'energia** (nasce sottile dietro Seiran, gli gira attorno lontano dal corpo e arriva sul bersaglio come una
palla d'energia con un pugno di luce, un po' di lato/sopra il punto del colpo, non sul pugno):
(0.63: le sfere d'energia sono più piccole; 0.64: tutta la mossa è **più lenta** (~1,5 volte) e ogni sfera parte con la carica
e **tocca il bersaglio nello stesso istante del pugno/piede**, sul punto colpito.)
1. **Gancio destro** (tick 14): il braccio parte da fuori, col gomito alto, e arriva verso l'interno con tutta la
   rotazione del busto; cometa che passa sopra. Il bersaglio gira la testa e si piega.
2. **Gancio sinistro** (tick 29): identico al primo (stessi effetti, esplosione, aria spostata, suoni; il bersaglio
   reagisce specchiato) ma con il braccio sinistro e la cometa specchiata.
3. **Calcio rotante in aria** (salto al 38, colpo al 47, atterraggio al 56): un giro e un quarto su sé stesso con la
   gamba destra tesa di lato che arriva alla testa; cometa ad anello orizzontale attorno a lui.
4. **Destro finale** (tick 70, breve rallentatore): il pugno raccolto vicino al petto si apre verso l'esterno con un
   ampio arco; la cometa più grande; il bersaglio viene **scaraventato lontano davanti**.
Effetti Photon: fiamme blu ai piedi di entrambi per tutta la mossa, scintille e fuoco freddo lungo le comete, lampo
e scintille a ogni impatto. Danno totale 25 % della vita massima (`srS1DamagePercent`): 2/2/3/4 parti.
**X – Raffica (abilità 2, 0.63)**: la mossa della versione 0.59, rimessa come seconda mossa (0.64: senza il pugno iniziale,
parte subito con la raffica): raffica di pugni con il **muro di braccia d'energia** blu (pugni d'energia a cubo che escono a ventaglio
da busto e spalle), poi calcio destro caricato al rallentatore (corpo piegato a sinistra) che scaraventa il bersaglio
a sinistra. Cooldown 15 s (`srS2*` nel config). Nella HUD il quadrato **X** è accanto alla **Z**.
Durante tutta la mossa (0.54) né Seiran né il bersaglio possono muovere la visuale, e il bersaglio stordito è
sempre girato verso di lui.
Durante i due rallentatori lo schermo (di chi è vicino) ha le **linee di velocità stile anime** e una leggera tinta blu.
Danno totale: 25 % della vita massima del bersaglio (`srS1DamagePercent`).
Abilità X/C/G non ancora presenti. Nella HUD il quadrato **Z** mostra la ricarica della Raffica (0.57).
