# Battlegrounds Blades (bgblades) — Forge 1.20.1 + Epic Fight

Combattimento in stile Roblox Battlegrounds con **Akaza**, un lottatore a mani nude dagli effetti blu: M1 concatenate, quattro
abilità con la loro cinematica e un'ultimate. Animazioni con il motore di Epic Fight (richiesto).

Requisiti: Minecraft 1.20.1, Forge 47.x, Epic Fight 20.14.x, GeckoLib 4.4.x, Photon.

**Dalla 0.73 Malakor e il demone delle lame non ci sono più**: Akaza è l'unico personaggio (il tasto K non serve più).

**Ruota dei personaggi (0.85)**: tieni premuto **V**, porta il mouse sullo spicchio e rilascia (al centro, o con Esc, non cambia
niente). Si sceglie tra **Akaza**, **Gojo**, **Igris**, **Muichiro**, **Genos** e **Default**. (Akaza e Gojo fino alla 0.156 si chiamavano Seiran e Null: i vecchi nomi nel comando valgono ancora.) Vale anche il comando `/bgblades character akaza|gojo|igris|muichiro|genos|default`.
Mentre l'ultimate o una mossa è in corso non si può cambiare.

- **Non c'è più la trasformazione**: chi scegli dalla ruota lo sei subito, e la sua vecchia animazione di trasformazione è ora
  l'animazione d'ingresso, fatta appena lo selezioni.
- **Default** (icona con Steve) è il normale giocatore di Minecraft: barra degli oggetti, inventario, oggetti
  e blocchi si usano come sempre, e niente mosse. È anche come si comincia.
- **Quando non puoi cambiare personaggio (0.91)**: per **10 secondi** dall'ultima volta che hai colpito qualcuno o che qualcuno
  ti ha colpito (anche se il colpo è stato parato), con l'**ultimate attiva** e per 10 secondi dopo che è finita. Vale per tutti i
  personaggi, **anche per Default (0.95)**. Un messaggio dice quanti secondi mancano
  (`characterLockTicks` nella config).
- **Barra dell'ultimate (0.91)**: se passi a un altro personaggio scende velocemente a 0 %. Passando a Default resta com'è: la
  ritrovi se torni allo stesso personaggio, si svuota se ne scegli un altro.
- **Con ogni altro personaggio** la barra degli oggetti non si vede e non si può usare, e **non si raccoglie niente da terra**
  (oggetti, frecce, tridenti).


**Richiede Photon** (mod di effetti visivi, versione per Forge 1.20.1, 1.1.17 o successiva; include già LDLib). Gli
effetti principali delle mosse sono costruiti con Photon direttamente nel codice: lampi con bloom, onde d'urto ad
anello, impatti con braci, fumo e polvere, scintille dei tagli e sangue che cade e si ferma dove tocca. Si possono
spegnere con `photonFx = false` nella config (tornano le particelle di prima).

## Comandi

| Azione | Tasto |
|---|---|
| Ruota dei personaggi | V tenuto premuto, mouse sullo spicchio, rilascia |
| M1 (pugni; Igris e Muichiro: la spada) | tasto attacco (sinistro) |
| Scatto (dash) | Q (+ W/A/S/D per la direzione) |
| Parata | F |
| Abilità 1 – combo (nell'ultimate: Due Pugni); Gojo: la sua prima mossa (nell'ultimate: il dominio, Infinite Void) | Z |
| Abilità 2 – raffica (nell'ultimate: Raffica di calci); Gojo: l'attrazione (nell'ultimate: la Sfera blu, X di nuovo per farla esplodere) | X |
| Abilità 3 – il cristallo; Gojo: la sfera rossa, parte da sola dopo un secondo (nell'ultimate: tieni premuto, rilascia per lanciarla) | C |
| Abilità 4 – le sfere (nell'ultimate: Sfere Rosse); Gojo: il contrattacco (nell'ultimate: la Sfera viola, G di nuovo per spararla) | G |
| Abilità 4 dall'alto | salto + G |
| Ultimate (quando la barra è piena) | B |

Con Akaza e Gojo la barra degli oggetti non si vede e non si può usare; l'inventario si apre normalmente con E.

## Gamerule (0.198)

| Comando | Effetto |
|---|---|
| `/gamerule shortCooldowns true` (predefinita `false`) | Ogni mossa di ogni personaggio, normale o dell'ultimate, e lo scatto si ricaricano in **un secondo**, contato dalla fine della mossa. Vale subito anche per le ricariche già in corso. |
| `/gamerule noUltimateAnimation true` (predefinita `false`) | L'ultimate si attiva subito, senza la sua animazione. |
| `/gamerule ultimateType none` | Niente ultimate: la barra non si carica ed è chiusa da un lucchetto con quattro catene, senza nome né percentuale. |
| `/gamerule ultimateType onlyHeal` | La barra si carica; premendo il tasto (B) ci si cura del tutto e basta: niente animazione, niente mosse dell'ultimate. |
| `/gamerule ultimateType normal` (predefinita) | L'ultimate di sempre, 75 secondi (`ultDurationTicks`). |
| `/gamerule ultimateType normal 80` | Lo stesso, ma dura i secondi scritti, da **60 a 100**. |
| `/gamerule ultimateType normal infinite` | Dura finché non si preme di nuovo il tasto dell'ultimate (non durante una mossa); nella barra c'è ∞. |

Passando a `none` o `onlyHeal` un'ultimate già attiva finisce (dentro il dominio di Gojo, quando la barriera si rompe).

## Igris (0.149: aspetto, spada e M1)
Il cavaliere cremisi: armatura a piastre rosse con riflessi netti e pieghe nere, elmo a punta con la fessura a Y, occhi bianchi accesi, un
corno alto a destra e uno spezzato a sinistra, spalla destra tonda e sinistra squadrata con la punta, stelle scure sul petto, stoffa
strappata alla cintura. Si sceglie dalla ruota (**V**, spicchio a destra) o con `/bgblades character igris`.

- **Mantello** rosso con la fodera blu scura e l'orlo bruciato e strappato: è una stoffa vera simulata, con peso, pieghe, vento (più forte con
  pioggia e temporale), aria che lo gonfia quando corri, acqua. Scivola sul corpo e sulle gambe, si schiaccia contro muri e terreno.
- **Cimiero**: quaranta ciocche che si muovono ognuna per conto suo ma restano un fascio; si inarca dietro l'elmo, cade fino alla vita e si
  appoggia sul mantello. Da fermo sta quieto; quando ti muovi accompagna il corpo, e ondeggia di più solo nelle svolte brusche e nello scatto.
- **Spadone** (nuovo disegno 0.148), lungo 1,7 volte lui e tenuto con la sola mano destra: lama larga e nera, al centro una cornice d'acciaio
  cesellata attorno a un incavo scuro, guardia con tre barre, manico fasciato, pomo a rombo. Si vede anche in prima persona.
- **Pose sue** (0.145): fermo, con la spada bassa di lato e la punta a un dito da terra; camminata e corsa con la lama che lo segue dietro a destra.
- **M1 con lo spadone (0.147)**, quattro colpi concatenati; colpisce da circa due blocchi, più lontano dei pugni degli altri:
  1. **Fendente** dall'alto a destra verso il basso a sinistra: un passo avanti, il busto che gira, il peso sulla gamba davanti.
  2. **Taglio orizzontale** da sinistra a destra, direttamente da dove è finito il primo, senza tornare in guardia.
  3. **Secondo fendente** (0.149, al posto del montante): alza la spada sopra la spalla destra e la cala da in alto a destra a in basso a sinistra,
     più a fondo del primo; il nemico arretra di circa un blocco.
  4. **Finisher a due mani**: la abbatte davanti a sé e il nemico viene schiacciato a terra per circa due secondi e mezzo, con un breve arco di energia rosso
     scuro, il terreno che si crepa e particelle nere e rosse che salgono.
- **Scie della spada (0.147)**: nere nei primi tre colpi, dove si accende di rosso solo la punta; nel quarto tutta la lama diventa rossa e la scia è
  rossa e nera. Anche in prima persona braccia e spada fanno i quattro colpi.
- **Fumo della spada (0.148)**: nella quarta M1, mentre la lama è rossa, nuvole strappate rosse e fumo nero la avvolgono e restano indietro quando la cala.

## Genos (aspetto 0.222, M1 0.223, abilità Z 0.246, abilità X 0.227 e volo 0.246, abilità C 0.228 e in aria 0.246, parata e pugno dello scatto 0.228, abilità G 0.231, attivazione dell'ultimate 0.234, C dell'ultimate 0.241, G dell'ultimate 0.242, X dell'ultimate 0.245)
Un cyborg biondo dalle braccia di metallo. Si sceglie dalla ruota (**V**, spicchio in basso a destra) o con `/bgblades character genos`.

- **Braccia** meccaniche a piastre grigio scuro, con spalle squadrate e pugni chiusi.
- **Linee e giunture** tra le piastre sono nere: si accendono color fuoco con la prima M1.
- **Viso**: iride gialla con la pupilla arancione nel nero, sopracciglia inclinate, placche di metallo lungo la mascella. Capelli biondi a listelli quadrati, con la frangia a gradini.
- **Schiena**: spina dorsale di metallo e due prese d'aria.
- Maglietta bianca senza maniche strappata sui fianchi, fascia gialla in vita, pantaloni neri strappati sulla gamba destra, stivali scuri.
- **M1** (clic sinistro), quattro colpi spinti dai propulsori; prima di ognuno le piastre del braccio si aprono:
  1. diretto destro rapido, con una piccola fiammata dal gomito, scintille e una piccola onda;
  2. sinistro velocissimo con una breve scia arancione, che sbilancia l'avversario;
  3. destro caricato: i propulsori si accendono, scatto in avanti ed esplosione sul punto colpito, che spinge indietro;
  4. calcio rotante con i propulsori della gamba: fiammata all'impatto, l'avversario vola via e finisce a terra.
- **Braccia calde**: le linee restano accese per 5 secondi dopo l'ultima M1, con piccoli sbuffi di fumo bianco, poi si spengono piano mentre le braccia si raffreddano.
- In prima persona si vedono le sue braccia che colpiscono e la gamba nel calcio.
- **Abilità 1 (Z), raffica di pugni e fiammata (0.225, più lenta e con il film 0.230, finale 0.232)**: abbassa il baricentro con le braccia un po' indietro, i propulsori dei gomiti si accendono e scatta verso il nemico che ha davanti
  (fino a 7,5 blocchi). Parte una raffica di poco più di un secondo (rifatta nella 0.246): Genos resta dritto davanti al nemico e tira nove pugni alternati, sinistro e destro, a viso e busto, ruotando solo le spalle; attorno partono braccia
  accese, ognuna dal lato della sua spalla e con una scia arancione (alcune anche bianca) e una palla di fuoco che si apre in un anello. Poi tutta la
  propulsione va sul braccio destro: un pugno dritto, con un'esplosione molto più grande, che scaglia il nemico a 7 blocchi. Da qui la mossa continua da sola:
  - Genos porta le braccia dietro la schiena, i propulsori lo lanciano in avanti e si ferma proprio davanti al nemico (0.232: subito dopo il pugno, senza più girargli attorno);
  - unisce le mani a palmi aperti: **un solo colpo di fuoco enorme, a cono**, che esplode di colpo con anelli e onde d'aria e si spegne subito; scaraventa il nemico a 12 blocchi e lascia a terra una **scia bruciata** per 30 secondi (solo disegnata: i blocchi non cambiano).
- **Seguito con X (0.232)**: dopo la fiammata il quadrato X si accende di arancione per quasi due secondi. Premendo **X**, Genos lancia il braccio destro, che afferra il nemico a terra per il collo e lo tira su;
  con uno scatto lo raggiunge e il braccio si riattacca; poi gira su se stesso sempre più veloce tenendolo per il collo e lo lancia via, a 14 blocchi. Se X è premuta più tardi, è la normale abilità 2.
  Per chi la esegue è un piccolo film: la telecamera cambia inquadratura a ogni fase e alla fine torna com'era (si spegne con `cinematicCamera`). I muri fermano il nemico. La fiammata colpisce solo il nemico preso.
  Danno 17 % della vita massima (`genosS1DamagePercent`; `genosS1MorePercent`, ora 0, si aggiunge), diviso tra tutti i colpi, più 12 % con il seguito (`genosS1ArmPercent`); può uccidere solo quando il nemico ricade a terra. Ricarica 15 s (`genosS1CooldownTicks`),
  4 s a vuoto o se viene interrotto (`genosS1MissCooldownTicks`). Il seguito non consuma la ricarica della X. A vuoto la mossa finisce con il pugno. Si usa da terra. Mentre si carica (0,5 s) può essere colpito e fermato; dallo scatto in poi, se ha preso qualcuno, no.
- **Salto + X, volo con fiammata (0.233)**: premendo **X mentre è in aria**, Genos accende i propulsori di schiena, gambe e gomiti e vola a 6 blocchi dal terreno per **7 secondi**, nella direzione in cui guarda il giocatore.
  - **Fermo (0.246)**: senza tasti di movimento resta sospeso sul posto, in piedi, con le ginocchia che si alternano piano. Con indietro e i tasti laterali si sposta lentamente, inclinandosi.
  - **Avanti**: vola a circa 19 blocchi al secondo. **Sprint (0.246)**: con il tasto dello sprint (o avanti due volte) si stende con le braccia lungo i fianchi e vola a circa 29 blocchi al secondo, con uno scoppio dei propulsori alla partenza.
  Segue i dislivelli, sotto un soffitto vola più basso, un muro lo ferma. Guardando molto in basso rallenta fino a restare fermo sul posto, così si può prendere la mira. Il quadrato X resta arancione e si svuota col passare del tempo.
  - **X di nuovo**, oppure lo scadere dei 7 secondi: unisce le mani e spara la fiammata della prima mossa, un colpo solo, **dove guarda il giocatore** (anche in alto o verso il basso). Il rinculo lo spinge indietro: fa una capriola all'indietro in aria e atterra in piedi, senza danni da caduta.
  - Colpisce tutti quelli nel cono, fino a 14,5 blocchi: danno 12 % della vita massima (`genosS2FlyPercent`) e li scaraventa via; si può parare e un muro ripara. Lascia i blocchi anneriti (solo disegnati).
  - In volo può essere colpito: se viene stordito cade e la mossa finisce. Dal momento in cui unisce le mani a poco dopo il colpo è intoccabile. Ricarica 18 s, in comune con il braccio volante.
- **Abilità 2 (X), braccio volante (0.227)**: tre colpi al nemico che ha davanti (entro 4,5 blocchi): destro dal basso verso l'alto, sinistro da sinistra verso destra, poi un destro caricato.
  Sull'ultimo il braccio destro si stacca, afferra il nemico per il collo e lo porta via in orizzontale per 15 blocchi. Genos accende i propulsori di schiena e gambe e parte in obliquo, salendo di
  5 blocchi, mentre il braccio torna indietro trascinando il nemico: si incontrano in aria, il braccio si riattacca e Genos sbatte il nemico a terra. Finché è tenuto, il nemico si aggrappa al
  braccio con le mani e muove le gambe avanti e indietro. Con muri o soffitti bassi il percorso si accorcia.
  La visuale si sposta di fianco e si allontana quanto serve per far vedere tutti e due, poi torna com'era (si spegne con `cinematicCamera`; in un corridoio stretto resta dietro di lui).
  Danno totale 12 % della vita massima (`genosS2DamagePercent`), metà con i colpi e metà con lo schianto, l'unico che può uccidere. Ricarica 18 s (`genosS2CooldownTicks`), 4 s a vuoto (`genosS2MissCooldownTicks`).
- **Abilità 3 (C), sfera di fuoco (0.228)**: Genos stende il braccio destro e apre la mano, con le dita separate. Nel palmo c'è un cerchio arancione: correnti di fuoco vi entrano da ogni lato e formano una sfera piccola quanto il cerchio.
  Resta lì finché si tiene premuto C; Genos sta fermo ma si gira per mirare. Al rilascio la sfera parte dritta e diventa grande (serve poco più di un secondo per caricarla: lasciando prima, parte appena è pronta).
  Arriva a 72 blocchi ed esplode su quello che incontra. Se colpisce il terreno o un muro lascia una **bruciatura nera**, con braci che si spengono, per 30 secondi: è solo disegnata, i blocchi non cambiano.
  **Salto + C (0.246)**: premendo **C mentre è in aria**, i propulsori di schiena e gambe lo portano a 2 blocchi dal terreno e lo tengono fermo lì: non può muoversi, ma la visuale è libera. La sfera è la stessa; dopo il lancio Genos scende piano, senza danni da caduta. Sotto un tetto basso sale quanto può.
  Danno 15 % della vita massima (`genosS3DamagePercent`), metà a chi è entro 3 blocchi dall'esplosione. Ricarica 12 s (`genosS3CooldownTicks`). Se viene stordito mentre la tiene, la perde e aspetta 3 s (`genosS3MissCooldownTicks`).
- **Pugno dello scatto (0.228)**: se lo scatto in avanti tocca qualcuno, Genos lo colpisce con un destro spinto dai propulsori. **Parata (0.228)**: la stessa di Akaza.
- **Volo della X più veloce (0.228)**: Genos raggiunge il nemico in circa metà del tempo.
- **Abilità 4 (G), calcio dal cielo (0.230, giro in salita e mira 0.231)**: Genos si accovaccia e carica i propulsori, poi un'esplosione lo spara **13 blocchi in alto**: mentre sale fa **un giro completo su
  se stesso** e **arretra di 3 blocchi**. In cima resta sospeso circa un secondo, il piede destro prende fuoco e scende in picchiata con un calcio: colonna di luce, esplosione, fulmini e crepe incandescenti a terra.
  **Cade dove guarda il giocatore**: in cima la visuale si muove liberamente con il mouse e un cerchio arancione a terra, che vede solo lui, segna il punto (fino a 16 blocchi di distanza). Mentre sale lo sguardo resta da solo
  sul nemico o sul punto che guardava da terra; dopo non segue nessuno. Con un muro alle spalle arretra meno. Sotto un tetto sale quanto può; con meno di 3 blocchi liberi non parte.
  Danno 20 % della vita massima (`genosS4DamagePercent`) a chi prende in pieno, 6 decimi a chi è entro 3,6 blocchi; tutti volano via. Si può parare. Ricarica 20 s (`genosS4CooldownTicks`).
  Può essere colpito e fermato solo mentre si carica (0,4 s): in quel caso aspetta 4 s (`genosS4MissCooldownTicks`). I blocchi non cambiano.
- **Ultimate (B, 0.234)**: la barra, arancione, si riempie con le M1 e le abilità; quando è piena si attiva da terra con **B**. Parte un film di circa 8 secondi e mezzo: Genos si piega tra i fulmini mentre il terreno si brucia,
  alza le braccia e pianta i pugni a terra, che si crepa e si fonde; poi si solleva di mezzo blocco con i propulsori delle spalle accesi e i fulmini che scendono dalle mani, mentre una nebbia rossastra si allarga sul pavimento fino a 10 blocchi.
  Infine sbatte i piedi a terra con una piccola onda d'urto. Durante il film è intoccabile e chi gli sta vicino viene spinto via senza danni.
  Finché dura (75 secondi) è avvolto da un'aura di fuoco e piccoli fulmini, con le fiamme sulle braccia. I blocchi non cambiano: bruciature e lava sono solo disegnate.
- **Ultimate, C, cannone del braccio (0.241)**: Genos punta il braccio sinistro, la mano si chiude in un blocco da cui si aprono sei lame di metallo incandescenti, raccoglie l'energia e spara un raggio laser di plasma lungo **50 blocchi** che segue lo sguardo (dritto, ai lati e in alto, mai verso terra): un tubo tridimensionale con il cuore bianco, scariche che corrono sulla superficie e punte di energia lungo i bordi.
  Ha due vampate: dalla seconda il raggio diventa molto più grande e resta così fino alla fine. Attorno gli girano spire di fuoco e anelli di luce. La mossa dura circa 6 secondi e ha un suo audio.
  Contro un muro o il terreno esplode: una palla di fuoco si apre in un anello che si allarga sulla superficie, dal giallo al rosso scuro. A terra resta una scia bruciata larga quanto il raggio (solo disegnata, i blocchi non cambiano).
  Danno fino al 50 % della vita massima a chi resta nel raggio per tutto il tempo (`genosU3DamagePercent`); un muro ripara. Uno stordimento interrompe la mossa. Ricarica 25 s (`genosU3CooldownTicks`), 4 s a vuoto (`genosU3MissCooldownTicks`).
- **Ultimate, G, la fornace (0.242)**: Genos unisce le braccia davanti a sé: si montano blocchi, lame e ugelli finché diventano un'unica fornace, i dischi si accendono e il terreno si spacca. Poi libera una fiammata enorme a forma di cono: **70 blocchi** di lunghezza, larga 14 blocchi davanti a lui e 84 in fondo.
  Attorno alla fiammata piovono palle di fuoco che esplodono a terra, il bordo erutta e dietro di lui si aprono un ventaglio di fiamme e crepe infuocate. La mossa dura circa 11 secondi e ha un suo audio.
  Finché si prepara segue lo sguardo; da quando il terreno si spacca la direzione è decisa e il fuoco parte in orizzontale. Un muro alto ripara. I blocchi non cambiano: bruciature, lava e zolle sono solo disegnate.
  Danno fino al 70 % della vita massima a chi resta dentro per tutto il tempo (`genosU4DamagePercent`), e viene spinto via. Uno stordimento la interrompe in qualsiasi momento. Ricarica 35 s (`genosU4CooldownTicks`), 5 s a vuoto (`genosU4MissCooldownTicks`).
- **Ultimate, X, calcio e presa con le gambe (0.243)**: Genos si accuccia, un'esplosione alle sue spalle lo lancia dritto addosso all'avversario (fino a 16 blocchi) e il suo calcio gli arriva in testa: il colpo si vede al rallentatore, con fulmini, fuoco e schegge ferme in aria.
  Poi gli stringe le gambe attorno al collo, un'altra esplosione li porta in alto lungo un arco che torna all'indietro e Genos si lascia cadere in verticale schiantandolo a terra, alle proprie spalle. Lo schianto alza una colonna di luce, un grande arco luminoso, lastre e blocchi (solo disegnati, il terreno non cambia). La mossa dura circa 5 secondi e ha un suo audio.
  Danno 60 % della vita massima (`genosU2DamagePercent`): un terzo circa con il calcio, il resto con lo schianto, l'unico che può uccidere. I due sono intoccabili durante la mossa. Uno stordimento la interrompe solo prima del lancio. Ricarica 30 s (`genosU2CooldownTicks`), 5 s a vuoto (`genosU2MissCooldownTicks`). La scena al rallentatore la vede anche il giocatore colpito (0.245), che poi torna alla sua visuale. **A vuoto (0.244)**: se davanti non c'è nessuno, Genos vola rasoterra per circa 45 blocchi, prima steso a testa avanti con il fuoco davanti, poi si gira con il calcio in avanti dentro una grande stella di fiamme, e alla fine si ferma scivolando in piedi. Segue il terreno, sale i gradini di un blocco e si ferma davanti ai muri. Se durante il volo incontra qualcuno lo colpisce, e la mossa continua come sempre. L'audio del volo parte con il tasto; quello del calcio parte quando colpisce. Si fa solo da terra.
- **Manca ancora una mossa dell'ultimate**: durante l'ultimate la Z è quella normale.

## Muichiro (aspetto 0.187, M1 0.173, parata 0.174, spadata del dash 0.175)
Uno spadaccino dai capelli lunghi, con la katana al fianco. Si sceglie dalla ruota (**V**, spicchio a sinistra) o con `/bgblades character muichiro`.

- **Cappello** (0.187): grande cono di paglia nera, inclinato in avanti fin quasi alle sopracciglia, con il cordino sotto il mento.
- **Testa** a cubo, con solo occhi verdi nello stile di quelli di Gojo (0.187) e cicatrici (0.180), senza naso né bocca. Cicatrici: una sottile di traverso in mezzo al viso,
  una a stella sulla guancia sinistra, tagli sopra il sopracciglio destro; quelle sul petto si vedono dalla giacca nera aperta.
- **Capelli** neri (0.178), tirati indietro in una lunga coda alta legata da un cordone, con grandi ciuffi curvi sulla fronte, altri ciuffi alzati tra fronte e coda (0.179) e due ciocche davanti alle orecchie.
  Le punte lunghe sono verdi. La coda si muove poco: segue corsa e salti con un'oscillazione breve e torna subito a posto.
- **Haori bianco**: anche lui è stoffa simulata, che si muove poco e quasi non sente il vento (0.170).
- **Braccia** squadrate come quelle di Gojo e Akaza, con i polsi neri e i pugni che escono dalle maniche.
- **Katana** molto lunga (0.172), chiusa nel fodero al fianco sinistro: guardia a stella verde e argento, impugnatura bianca con una parte verde
  intrecciata, fodero nero a macchie bianche. La lama nera con le fiamme verdi si vede quando la sfodera.
- **M1 con la katana (0.173)**, quattro colpi concatenati; al primo la sfodera e, se si ferma, la rimette nel fodero:
  1. **Fendente** dall'alto fino a terra: taglio sul terreno.
  2. **Taglio orizzontale** da sinistra a destra: è l'unico che non tocca terra.
  3. **Tre tagli di fila**; quelli che arrivano a terra lasciano il segno.
  4. **Gran fendente diagonale** (0.177), dall'alto a sinistra al basso a destra: il nemico viene lanciato via e finisce a terra.
- **Effetti della katana**: scie verdi e bianche a pennellate, una piccola scintilla gialla quando colpisce (0.174: niente più arancione né rosso), polvere e luce verde a terra. I **tagli sul terreno**
  sono lunghi e sottili, scuri a un capo e verdi accesi all'altro, con puntini verdi che salgono; spariscono dopo circa cinque secondi.
- **Spadata del dash (0.175)**: se lo scatto in avanti arriva su un nemico, si tuffa verso di lui lasciandosi dietro un anello azzurro e pennellate bianche,
  e lo colpisce con un taglio che gira tutto attorno ai due, prima bianco e poi verde. Il nemico è sbalzato subito indietro e barcolla.
  Se non tocca nessuno, scatta e basta.
- **Colpi a tempo (0.176)**: nelle M1 e nella spadata del dash il nemico reagisce, con scintilla e suono, nell'istante in cui la lama lo tocca.
- **Parata (0.174)**: dritto, gambe larghe, le due mani sull'impugnatura davanti alla pancia e la lama in alto di traverso, oltre la spalla sinistra.
- Può camminare, correre, saltare e fare lo scatto. **Non ha ancora abilità né ultimate.**

## Il fiocco di neve (0.113)

Lo stesso in tutte le mosse di Akaza che lo aprono (**C** e **G**, normali e dell'ultimate), con la forma dell'immagine dell'utente: dodici
bracci, sei lunghi e sei corti, ognuno con un esagono e un anellino in punta; negli esagoni i dodici segni, come le ore di un orologio.
Nasce come nel "Video Project 28": lampo viola, fumo rosso che si apre a stella, linee cremisi che escono dal centro, esagoni che si
accendono (prima quelli interni, poi quelli esterni), segni, luce rossa, linee bianche strappate; infine diventa blu, con schegge di
luce sospese in aria. Dura circa un secondo e non cambia la telecamera delle mosse.

## Pennellate di energia (0.112)
Tutte le mosse di Akaza, tranne le due G (normale e dell'ultimate), hanno lo **stesso stile della Z**: a ogni colpo una scia larga e bianca in testa, sottile come un ago in coda, dai bordi
strappati, e dove arriva un'esplosione a punte con schegge: M1, pugno del dash, Z, X, C e le Z, X e C dell'ultimate.

## Fiamme blu (0.75)
Nelle due G scie, impatti, getti e anelli restano **vere fiamme blu animate**: mezzelune di fuoco con il cuore
ciano e i bordi blu-viola che si strappano e bruciano via, fiammelle che si staccano e salgono, colpi a stella con schegge di
luce e raggi viola, corone di fuoco attorno ai colpi forti.

## Regia
- La visuale si stringe mentre il colpo si carica e si apre quando parte; nelle abilità due sottili **barre nere** e, nei colpi più
  forti, **linee di velocità** azzurre ai bordi dello schermo.
- **Z, X, C e G in terza persona**: la telecamera gira attorno ai due e poi torna dietro di lui; l'ultimate e le sue mosse hanno
  una vera cinematica con cambi di inquadratura.
- Config: `cinematicCamera` (false = tutto spento), `cinematicStrength` (0–2, normale 1), `cinematicBars` (barre nere).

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
  poi l'arto pallido che fuma), con qualsiasi personaggio. Si anima solo l'arto che ricresce: il corpo non fa nessuna
  animazione e non si interrompe niente. Senza gambe, appena una ricresce ci si rialza. Non serve più il tasto R.
- **PvP**: i giocatori subiscono le mosse esattamente come i mob: stesse animazioni (stordito, colpito, lanciato via in volo), stessi effetti, e finché sono storditi o tenuti non possono
  muoversi né saltare.

## Gojo (0.197)

**Testa (0.185)**: durante le mosse e l'attivazione dell'ultimate la testa resta come nell'animazione, anche se prima si guardava in alto o in basso. Segue lo sguardo solo nella parata (0.186) e nella C, dove si mira.

**Aspetto (0.127)**: chi sceglie Gojo ne prende l'aspetto, per tutti quelli che lo vedono: capelli bianchi appuntiti tirati all'indietro
con una frangia fino alle sopracciglia, occhi azzurri, viso pulito (niente cicatrici), spalle e braccia snelle, maglietta nera aderente e liscia sulla schiena, pantaloni grigi larghi stretti alla caviglia con un nastro nero in vita, scarpe
nere. I dettagli sono in rilievo e seguono i movimenti. Con un altro personaggio torna la skin di prima.

Secondo personaggio, a mani nude, con animazioni ed effetti tutti suoi (ha tutte e quattro le abilità: Z, X, C e G).

- **Quando lo selezioni**: (più aggressiva, 0.90) alza di scatto la gamba destra fino all'anca e la **pesta a terra** dietro di sé,
  sollevando polvere e detriti; frusta in alto il braccio destro piegato di 90° davanti a sé e lo strappa indietro fin poco sotto la spalla. Resta in posa mezzo
  secondo e torna in idle. Intanto **fiamme azzurre gli coprono le mani**.
- **Z – prima mossa (0.85)**, da terra, con un bersaglio entro circa 4 blocchi. Due fasi:
  1. **pugno destro nello stomaco**: danno e stordimento; l'avversario resta piegato con la mano destra sullo stomaco e Gojo fa un
     saltello indietro. La telecamera è di lato (90° verso sinistra), a metà tra i due e un po' più lontana;
  2. **Gojo avanza e lo riempie di pugni**: 19 colpi al viso e al corpo in 3,7 secondi (0.200: raffica 1,1 volte più veloce) più quello finale, con le inquadrature del video: di
     lato, dall'alto, da dietro la spalla dell'avversario, e l'ultimo pugno in bianco e nero che lo
     scaraventa via.

  Alla fine la telecamera **torna piano e in modo lineare** alla visuale di prima (prima persona, terza da dietro o da davanti).
  Danno totale 30 % della vita massima (`gojoS1DamagePercent`); se basta a ucciderlo, muore quando ricade. Ricarica 15 s
  (`gojoS1CooldownTicks`), 3 s a vuoto (`gojoS1MissCooldownTicks`: solo il primo pugno). Con `cinematicCamera = false` la
  visuale resta quella normale.
- **X – seconda mossa (0.88)**, da terra, con un bersaglio entro circa 4 blocchi (circa 9 secondi in tutto):
  1. **gancio destro** e poi **gancio sinistro** alla testa: danno e stordimento;
  2. si gira di 90° a destra, poi solo la testa verso l'avversario, e colpisce con il **gomito sinistro**: l'avversario scivola
     via di circa 7 blocchi e mezzo restando in piedi, con i detriti ai lati dei piedi, e si inginocchia sul ginocchio destro;
  3. gamba e braccio destro indietro: una piccola esplosione azzurra accende la **mano destra**, che resta
     avvolta dalle fiamme (dalla 0.215 senza più filamenti attorno, anche nella X + C). Telecamera bassa dietro la spalla destra;
  4. l'avversario prende un **contorno azzurro** e viene **attirato** verso Gojo sempre più veloce (1,2 volte più che nella 0.200; dalla 0.213 scende piano a 1,1 poco prima del rallentatore), a un soffio da terra, finché
     esce dall'inquadratura. La telecamera è ferma sul **lato sinistro dell'avversario** (0.89), con lui al centro e intero.
     Fuori dall'inquadratura non si ferma mai: continua ad avvicinarsi molto piano (0.97);
  5. Gojo è già nella posa del pugno caricato quando l'avversario rientra nell'inquadratura; mezzo secondo dopo **tutto va al
     rallentatore** e lo sfondo, pavimento compreso, diventa **nero** gradualmente;
  6. lo sfondo torna di colpo e parte il **pugno azzurro**: mezzo secondo di hitlag, poi un'esplosione azzurra spinge via
     l'avversario di circa 7 blocchi, sempre in piedi; cade in ginocchio e resta stordito circa 1 secondo.
     - Dalla 0.218 l'avversario resta sempre girato verso Gojo e al centro dell'inquadratura, anche se la mossa parte in corsa, di lato o su un terreno a gradini.
     - **Esplosione di lampi (0.216)**: ogni tanto, al posto dell'esplosione azzurra, dal pugno partono **lampi neri con i contorni rossi** in ogni
       direzione, con un suono loro. Dalla 0.217 hanno forme e spessori irregolari, a volte curvi, con rami che rientrano nel lampo oppure no. È solo un effetto: durata, danno e spinta sono gli stessi. Probabilità: 5 % la prima volta, +5 % a ogni X andata a segno
       senza lampi, fino al 20 %. Quando i lampi escono, la volta dopo è al 20 %: se escono di nuovo resta al 20 %, altrimenti torna al 5 %. Se
       l'avversario ha meno vita del danno della mossa è del **35 %** per quella volta; se non escono, la probabilità resta quella di prima.
       Le X a vuoto non contano. Vale anche nella X + C.

  Alla fine la telecamera torna alla visuale di prima come nella Z. Danno totale 35 % della vita massima
  (`gojoS2DamagePercent`); se basta a ucciderlo, muore quando si inginocchia alla fine. Ricarica 18 s (`gojoS2CooldownTicks`),
  3 s a vuoto (`gojoS2MissCooldownTicks`: solo il primo gancio). Un muro alle sue spalle lo ferma prima.
- **X + C – variante rossa (0.136)**, solo con l'ultimate **non** attiva e la C pronta: durante la X premi **C** tra il pugno e
  l'esplosione azzurra. Quando l'avversario esce dall'inquadratura:
  1. di fianco: Gojo **si teletrasporta** nell'inquadratura, **a testa in giù a mezzo blocco da terra**, con la mano destra davanti alla parte bassa del viso, mentre l'avversario
     gli arriva addosso di schiena; a 3 blocchi tutto rallenta, a 2 compare sulla mano una **sfera rossa piccolissima** e tutto si fa rosso;
  2. **primo piano del viso** capovolto: cerchi rossi che si chiudono, raggi che girano, la sfera rossa che si riduce a un punto e
     diventa bianca, con il bordo sfrangiato, un anello rosso, schizzi e lame di luce, mentre la mano destra si scosta;
  3. di nuovo di fianco: sulla mano c'è la **stessa sfera, tridimensionale**; Gojo **spara il rosso** e l'avversario scivola via lontano quanto alla fine della X, sempre in piedi, e finisce
     in ginocchio. Gojo si rigira e scende piano un blocco più indietro, poi la telecamera torna alla visuale di prima.
- **Tempi della X per gli altri (0.136)**: dall'attrazione in poi l'avversario colpito e chi guarda da fuori vedono la mossa, normale o rossa,
  molto più veloce. Dalla 0.213 per loro l'attrazione è a **velocità costante**, senza rallentatore: il pugno arriva poco più di un secondo
  dopo l'inizio dell'attrazione (3,5 secondi nella cinematica di chi la esegue).
- **X + C, 0.137**: alla fine l'avversario resta immobilizzato in ginocchio un secondo oltre la fine della cinematica. Per lui e per chi guarda, Gojo
  si teletrasporta appena si preme C, senza la lunga attesa dopo l'esplosione azzurra.

  Al danno della X si aggiunge quello della C (`gojoS3DamagePercent`); alla fine **X e C vanno tutte e due in ricarica**.
- **C – la sfera rossa (due versioni dalla 0.162)**, da terra. Dalla 0.195 la sfera ha il disegno di quella viola, in rosso e senza nucleo bianco. Si preme C e **dopo un secondo parte da sola**:
  1. **carica**: Gojo si mette di lato e stende il braccio destro; in poco più di mezzo secondo sul palmo si forma una sfera di
     energia tridimensionale rosso corallo con chiazze bordeaux addensate verso il bordo, un lato in luce e uno in ombra, una linea
     scura sottile attorno e un alone rosso acceso; gira su sé stessa veloce e la sua grandezza non cambia. È più piccola del 30 % di quella dell'ultimate (0.167). Dalla 0.219 non ha più
     filamenti attorno (dalla 0.220 nemmeno quella dell'ultimate). Restano: scintille ambra sulle dita, fumo ai piedi, luce rossa sui contorni dei vestiti e sfondo rosso scuro. Gojo
     non può camminare, ma **si gira liberamente per mirare**, anche in alto e in basso. Se viene colpito, la perde;
  2. **un secondo dopo aver premuto il tasto** (tenerlo o lasciarlo non cambia niente) la sfera parte verso il punto mirato a 140
     blocchi al secondo, fino a 77 blocchi, e dietro a Gojo esplode uno sfondo di raggi rossi. In volo **corregge un po' la
     traiettoria** verso l'avversario più vicino alla linea di tiro (fino a 6° di errore di mira), ma non insegue: curva poco e, se
     lo manca, tira dritto;
  3. esplode sul primo avversario o blocco che incontra: chi è colpito in pieno viene scaraventato via, chi è vicino all'esplosione
     (circa 2 blocchi) prende metà danno.

  Si può parare. Danno 35 % della vita massima (`gojoS3DamagePercent`). Ricarica 18 s dal lancio (`gojoS3CooldownTicks`), 3 s se viene
  interrotto (`gojoS3MissCooldownTicks`). Gli sfondi rossi li vede solo chi lancia e si spengono con `cinematicCamera`.
- **G – contrattacco (rifatto nella 0.94, ritoccato nella 0.96)**, da terra. Gojo porta indietro la gamba destra e alza il braccio
  destro, tutti e due come nella parata, ma senza contorno bianco. Resta in guardia mezzo secondo:
  - **nessuno lo attacca**: torna in idle e per altri 0,2 secondi non può fare niente, scoperto;
  - **qualcuno lo attacca** (il colpo non gli fa niente). Il film lo vedono **tutti e due**, Gojo e il giocatore che subisce:
    1. schermo **tutto nero** per 0,3 secondi, per lui e per l'avversario;
    2. il nero sparisce in 0,2 secondi: gli occhi dell'avversario vicinissimi, poi la telecamera si allontana di colpo e si vede
       Gojo **sospeso in aria dietro di lui**, con una **sfera azzurra** aderente all'occhio destro e una **scia di fuoco azzurro** che gli gira attorno alla tempia;
    3. inquadrato da dietro, l'avversario gira piano testa e busto di 110° a destra per guardarsi alle spalle, e resta così;
    4. di fianco: Gojo si stacca dalla scia, **calcia con la destra girando verso sinistra**, si porta dietro l'avversario sulla gamba
       tra grandi colpi bianchi e lo scaglia via per 7 blocchi, fino a schiantarsi a terra;
    5. Gojo **scatta giù in verticale** e atterra a ginocchia piegate, con le mani ai lati rivolte verso l'alto; mezzo secondo
       dopo torna in idle e la telecamera torna piano alla visuale di prima, a ciascuno la sua.

  Danno totale 35 % della vita massima (`gojoS4DamagePercent`); se basta a ucciderlo, muore quando si schianta. Ricarica 20 s
  (`gojoS4CooldownTicks`), 5 s se nessuno attacca (`gojoS4MissCooldownTicks`). Un muro sulla traiettoria lo ferma prima.
- **M1**, rapide e concatenabili in una combo completa:
  1. **gancio destro** – danno e stordimento;
  2. **gancio sinistro** – danno e stordimento;
  3. **montante destro** – danno e stordimento;
  4. **calcio rotante** – scie bianche, esplosione a stella e onde d'urto: è l'unica che butta via l'avversario, di circa 4
     blocchi, veloce e quasi rasoterra, finché si schianta al suolo.
- **Quarta M1 in aria (0.87)**: se dopo la terza M1 sei in aria (basta saltare durante la terza), la quarta diventa un'altra
  mossa: Gojo fa **un giro completo di 360° in verticale** e finisce con un calcio dall'alto che **butta a terra** l'avversario
  sul posto; resta giù circa 2 secondi e poi si rialza. Stesso danno della quarta M1 normale.
- **Dopo la terza M1 (0.86)**: finito il colpo, dash, Z, X e parata partono subito (al tick 5 invece di aspettare la fine
  dell'animazione, al 12), e un dash o una Z premuti un attimo prima non vanno persi. La quarta M1 parte quando partiva prima.
- **Parata (F)**: il braccio destro al centro, **staccato dalla testa** (0.86), l'avambraccio dritto e la mano destra rivolta
  verso l'alto; il braccio sinistro lungo il fianco. Finché para ha tutto intorno un **contorno bianco** luminoso, che
  segue la sua sagoma vera, capelli e vestiti compresi (0.125), e s'accende di più quando prende un colpo: è solo un effetto, la parata protegge esattamente come prima (davanti, non dietro).
- **Dash in avanti (Q)**: scatta in avanti con la schiena leggermente piegata in avanti, la gamba destra leggermente
  all'indietro, il braccio sinistro teso in avanti e un po' verso il basso e il braccio destro verso destra, un po' piegato in avanti. **Alla fine
  dello scatto, o appena raggiunge un bersaglio, tira un pugno dritto con il destro**, poi torna in idle (danno, stordimento
  e portata del pugno sono quelli del pugno del dash: `dashSlash*` nella config). **Una grande onda d'urto alla partenza e una
  piccola sulla punta del pugno** (0.90), senza scia di fumo. I dash **laterali e all'indietro** hanno solo quella grande iniziale.
- **X dell'ultimate – Sfera blu (0.188, 0.189, 0.194, 0.196, 0.197)**. La telecamera non cambia mai. Dalla 0.194 la sfera ha il disegno di quella viola, ma azzurra: piena, non trasparente, con un grande nucleo bianco e un bordo di luce; grandezza ed effetti attorno sono quelli di prima.
  1. Gojo muove le mani in fretta davanti a sé, tra scie chiare e stelle bianche: tra le mani nasce una **piccola sfera blu con il nucleo bianco**;
  2. senza fermarsi passa con il braccio destro teso in avanti e la mano aperta, e la sfera si stacca come se la lanciasse, diventando enorme.
  La sfera, tridimensionale, sta **sempre 10 blocchi davanti a lui**, esattamente dove guarda: **attraversa i blocchi e il terreno senza romperli**, ma non la parete di un dominio, contro cui si ferma (da dentro e da fuori); lui può girarsi dappertutto ma non camminare.
  Correnti di luce azzurra e filamenti neri le arrivano addosso a vortice da ogni direzione, a caso, e i blocchi vicini si staccano e ci spariscono dentro (solo effetto: il mondo non cambia).
  **Attira al nucleo tutti quelli entro 10 blocchi** (**15** dentro il dominio, dove non volano blocchi), piano da lontano e sempre più forte man mano che si avvicinano; chi è preso non può fare altro: 1 % della vita massima al secondo mentre vengono attirati (`gojoU2PullPercent`),
  **5 % al secondo nel nucleo** (`gojoU2CorePercent`). Dura **8 secondi**, o finché non premi di nuovo **X**: allora si restringe ed esplode in una grande
  **onda d'urto azzurra** fino a 15 blocchi, che fa tremare forte lo schermo a tutti quelli che raggiunge e toglie il **10 %** a chi era nella sfera (`gojoU2BurstPercent`), scagliandolo via.
  A chi sta entro 2 blocchi dalla sfera, o dentro, lo **schermo diventa sempre più azzurro**; mai a chi ha fatto la mossa.
  Gojo è intoccabile finché la sfera non è uscita (2,5 secondi); dopo, uno stordimento la fa sparire senza onda. Ricarica 15 s dalla fine (`gojoU2CooldownTicks`).
- **G dell'ultimate – Sfera viola (0.190-0.197)**. La telecamera resta sempre libera.
  1. Gojo unisce di colpo le mani, con le braccia orizzontali; davanti a lui compaiono una **sfera blu** a sinistra e una **sfera rossa** a destra;
  2. dopo 0,15 secondi le due sfere si avvicinano, prima molto piano e poi sempre più veloci, fino a scontrarsi di colpo, mentre lui alza il braccio sinistro con la mano verso l'alto, poi lo abbassa disteso in avanti e ci appoggia sopra la mano destra, circa a metà: si toccano nell'istante in cui la posa è completa;
  3. si fondono in una gigantesca **sfera viola**, che appare subito al suo posto davanti a lui, cresce in un secondo fino alla grandezza finale e lì fa tremare per un istante lo schermo.
  La sfera segue lo sguardo, anche dentro i blocchi e il terreno. Parte in avanti **dopo 1 secondo**, o appena premi di nuovo **G** (se lo premi mentre cresce, parte quando è completa).
  Toglie l'**80 %** della vita massima (`gojoU4DamagePercent`) e spinge via chiunque incontra, una volta sola a testa. **Se il colpo è mortale restano solo le gambe**: ferme in piedi finché la sfera non è passata,
  poi cadono piano all'indietro con un grosso schizzo di sangue.
  Dopo **65 blocchi** si rimpicciolisce fino a sparire a 81, con una piccolissima onda d'urto viola, e il danno cala del 5 % a ogni blocco.
  **Attraversa i blocchi e il terreno senza romperli**, sempre dritta; la ferma solo la parete di un dominio, da dentro e da fuori. La parata non la blocca.
  Gojo è intoccabile finché la sfera non è completa (2 secondi); dopo, uno stordimento annulla la mossa. Da quando nasce, tenuta o in volo, la sfera viola fa **tremare leggermente lo schermo** a chi le sta entro 10 blocchi, di più quanto più è vicino; a Gojo molto meno. Ricarica 35 s dallo sparo (`gojoU4CooldownTicks`).
- **Ultimate – THE HONORED ONE (B)** (rifatta nella 0.131, colonna 0.235): la barra, azzurra come le fiamme della sua X (0.155), si carica con i colpi come quella di Akaza, con la scritta
  **THE HONORED ONE**. Si attiva da terra. Appena si preme il tasto Gojo **si cura del tutto** (0.136, senza suoni). Parte una cinematica di circa 22 secondi, durante la quale Gojo è
  intoccabile, poi l'ultimate resta attiva **75 secondi** (`ultDurationTicks`), contati nella barra.
  Appena si preme il tasto (0.135), **chi è entro 3 blocchi viene spinto via** di circa 8 blocchi, senza subire danni (nemmeno da caduta).
  1. Gojo alza la testa verso il cielo, illuminato dall'alto da raggi di **sole** (di giorno) o di **luna** (di notte);
  2. ripresa intera da sinistra; 3. si stacca da terra e si sdraia nell'aria (inquadrate solo le gambe);
  4. sale fermo nella posa, con un vento leggero nei capelli; 5. ripreso dall'alto a braccia aperte, fino a 15 blocchi
     (meno sotto un soffitto): questa posa la vede solo lui; 6. primo piano degli occhi, che si spalancano con una scintilla azzurra;
  7. gli cade addosso una **colonna di energia** di 8 blocchi di raggio, rifatta nella 0.235: un cilindro pieno, con il cuore bianco e l'azzurro che si fa blu
     verso un contorno di luce sottile; dentro girano nuvole di luce e salgono piccole stelle, ogni 1,7 secondi un impulso bianco la percorre dalla base alla cima,
     che si assottiglia e sfuma nel cielo. Attorno ha un vortice di archi azzurri e blu, fulmini, puntini luminosi, luce sul terreno e un anello che si allarga a ogni impulso;
     strappa dal terreno pezzi che le girano attorno lentamente come in un tornado. Gojo è una sagoma nera, tutto il resto si scurisce come in una tempesta (non di notte), lo schermo trema sempre di più e diventa bianco. La telecamera
     esce dalla colonna veloce e poi rallenta in modo fluido fino a fermarsi davanti, da dove la si vede fino alla base; finché è dentro lo sfondo è tutto bianco, come nel nucleo, con la sola sagoma nera di Gojo. 0,65 secondi dopo che si è fermata, al culmine del tremolio, lo schermo diventa bianco (0.238);
     lui non vede la colonna restringersi, gli altri giocatori sì;
  8. "Throughout Heaven and Earth, I alone am The Honored One", con la voce; alla fine gli si accende l'occhio destro;
  9. la telecamera torna alla visuale di prima e Gojo scatta giù a terra.
  Gli **altri giocatori** lo vedono salire (0.132): mentre lui apre gli occhi, in cielo si carica una **sfera azzurra** con fulmini e aculei
  che cresce fino a diventare la colonna; quando li spalanca, chi lo guarda vede su di lui un'**enorme scintilla** per un istante. Poi Gojo
  sparisce nella colonna; quando questa finisce, l'esplosione azzurra **scaglia via tutti i detriti** (0.133), che volano fino a terra e si
  sgretolano all'impatto. Anche per loro tutto si scurisce come in una tempesta (non di notte, e sempre meno oltre i 70 blocchi); lo
  schermo trema, più forte quanto più sono vicini. Con `cinematicCamera = false` la telecamera resta quella normale.
- **Sfera rossa dell'ultimate (C durante l'ultimate, 0.162, animazione nella 0.163)**: la stessa mossa, con la sfera più grande e **tenuta carica finché il tasto C
  resta premuto**; parte al rilascio (con un tocco breve, appena è formata). Il quadrato della C è viola come quello della Z.
  - Comincia con un'**animazione di 2,5 secondi**, resa più fluida nella 0.168 (ogni movimento parte e si ferma in modo morbido e si lega al successivo): la telecamera gira veloce davanti a Gojo (mezzo busto) e tutto dietro di lui diventa nero
    mentre porta la mano destra davanti al mento; vicino alla mano compare, con una piccola esplosione di energia rossa (0.165), una piccola sfera rossa; poi il braccio si stende, il nero
    svanisce e la telecamera torna alla visuale di prima (prima persona, da dietro o da davanti). Quando il braccio è steso la sfera
    si gonfia oltre la sua misura emettendo una sottile **onda d'urto**, poi torna alla grandezza normale (0.166). Gli altri giocatori vedono solo i gesti.
  - Durante l'animazione e per **un secondo dopo** Gojo è **intoccabile**: niente danni, niente spinte. Da lì in poi, se viene ferito prima
    di aver lanciato la sfera, la mossa **si annulla e va in ricarica** (intera).
  - Dalla 0.220 attorno alla sfera non ci sono più scie né filamenti rossi: restano alone, scintille ambra, fumo e onda d'urto.
  - Mentre la sfera carica viene tenuta, **lo schermo trema** a Gojo e a chi è entro 3 blocchi da lui.
  - In volo corregge la traiettoria **molto di più** della C normale (fino a 18° di errore di mira), sempre senza inseguire.
  - **Più danno** (50 % della vita massima, `gojoU3DamagePercent`), avversario **scagliato più lontano**, **esplosione più grande** (metà
    danno a chi è entro circa 4 blocchi). La ricarica è la stessa della C normale, in comune.
- **Dominio – Infinite Void (Z durante l'ultimate, 0.146, immagini rifatte nella 0.150, 0.151, 0.152 e 0.153, luce nella 0.159)**: si può usare **una volta sola** per ogni ultimate, da terra.
  1. Gojo alza la mano destra e sullo schermo suo e di chi è entro 20 blocchi passa la striscia **DOMAIN EXPANSION**, dove Gojo è di profilo a testa bassa, poi si gira verso di te e alza il braccio. Resta fermo, ma può girare la
     visuale. **Se viene colpito adesso la mossa si annulla e per quell'ultimate è persa.**
  2. Una semisfera bianca larga 40 blocchi, con il pavimento bianco, cresce in 3 secondi e fa sparire tutto quello che incontra. Da qui alla fine della cinematica Gojo è intoccabile.
     Chi è a un blocco scappa solo se fa un dash nell'istante in cui la barriera nasce, oppure se comincia a correre già durante la striscia; chi corre soltanto, o aspetta un quarto di secondo, resta dentro.
  3. Schermo nero, poi primo piano di Gojo con la scintilla azzurra nell'occhio: "Infinite Void" (dietro di lui si vede ancora il mondo com'era). 4. Il viaggio nel vuoto fino al buco nero: Gojo vede un avversario a
     caso, ogni avversario vede se stesso, girato di 45° e a testa china, come resterà dopo; il buco nero gira fino alla fine (se dentro non c'è nessuno il viaggio è lo stesso, senza avversario); il passaggio da Gojo all'avversario è continuo, senza stacchi (0.239). 5. Di nuovo Gojo, con dietro il suo dominio, che china la testa mentre la telecamera si avvicina piano e si sente il ronzio di un beacon (0.181); lampo bianco.
  - **Dentro**: buio, cascate di luce che girano piano in senso antiorario attorno al buco nero fermo, e un pavimento d'acqua con anelli sotto i passi e i salti; Gojo e tutti gli altri là dentro sono scuriti dalla luce del vuoto. Tutti tranne Gojo sono **immobilizzati** a testa china (sempre allo stesso modo, ovunque guardassero prima): non si muovono e non attaccano,
    ma possono girare la telecamera, e il loro personaggio resta fermo. Hanno un
    cono di equazioni bianche che gli entra nella testa, finché dura la musica (circa 24 secondi). Poi la barriera va in pezzi e i blocchi ricompaiono poco alla volta;
    gli avversari tornano in piedi normalmente in 2 secondi e solo allora possono di nuovo muoversi e agire.
  - **Da fuori** la barriera non si attraversa; se la colpisci si apre in crepe, ogni volta diverse, che poi si richiudono.
  - Durante le cinque fasi il tempo dell'ultimate scorre più lento.
  - **Se il tempo dell'ultimate finisce mentre Gojo è ancora dentro la sua barriera (0.164)**, le mosse dell'ultimate restano utilizzabili finché la barriera non si rompe (la barra segna 0).
  - Lo sfondo nero della C dell'ultimate e quello della X si vedono anche dentro il dominio (0.164).

## Akaza
**Aspetto (0.114, capelli e fisico 0.121, pantaloni 0.119)**: chi sceglie Akaza ne indossa la skin, con i dettagli in rilievo: capelli rosa-rossi corti a ciocche di blocchi irregolari, tatuaggi blu su viso, busto, schiena e
braccia, gilet rosa aperto, pantaloni bianchi larghi, cordone turchese con le nappe rosse e perle rosse alle caviglie. La vedono anche gli
altri giocatori con la mod; con un altro personaggio torna la propria skin.

Personaggio **a mani nude**, effetti **blu**, di una tinta un po' più chiara dalla 0.122. Quando lo selezioni: pugni ai fianchi, testa bassa, poi il petto si apre in
un'esplosione blu con un anello a terra, e va in guardia.
**M1 (0.67, dal secondo video dell'utente, stessi tempi e distanze)** – tenendo premuto la catena scorre senza pause:
1. **Diretto in posizione a cavallo (0,7 s)**: si rannicchia contro il bersaglio e gli stende il destro nello stomaco,
   di fianco, gambe larghe. Una pennellata gli gira attorno da dietro e scoppia sul bersaglio.
2. **Tuffo con due pugni bassi (0,6 s)**: si butta quasi a terra, sinistro alle gambe e poi destro, avanzando: una
   pennellata dritta e una che risale da sotto, terra e sassi che volano.
3. **Salto con calcio ad ascia (0,75 s)**: ginocchio su, capriola in aria, la gamba passa sopra la testa con una grande
   pennellata azzurra e cala sul bersaglio, che si piega in due.
4. **Finisher (1,55 s)**: destro allo stomaco che lo solleva da terra, braccia incrociate, **tre colpi lunghi** che passano
   da parte a parte, poi il diretto finale: due grandi pennellate incrociate, l'esplosione più forte e l'avversario **vola via**.
- **Distanze del video**: ~1 blocco nei colpi a contatto, 1,5-2 nei colpi lunghi (mai sotto 0,95, perché i
  corpi a cubi non si compenetrino). Akaza raggiunge da solo chi ha davanti entro ~3,2 blocchi e la visuale si gira
  piano verso il bersaglio; questo resta alla distanza giusta, con una reazione fatta apposta per ogni M1.
- Il finisher **butta a terra** (0.140): come con la quarta M1 di Gojo, l'avversario vola all'indietro, si schianta, resta giù circa
  2 secondi e si rialza.
- Effetti rifatti nella 0.112 con le **pennellate della Z**; in prima persona sono più piccoli. Danno totale di ogni M1 invariato.
**Dash in avanti contro un bersaglio (0.57)**: finisce con un diretto destro, una pennellata che passa da parte a parte (0.112) e l'aria che si piega (stordisce come il taglio
del dash degli altri personaggi).
**Z – Combo di undici colpi (abilità 1, rifatta nella 0.66 sul video dell'utente)** – bersaglio davanti entro ~3,5
blocchi (cooldown 12 s; a vuoto i primi due colpi e 3 s). Dura 3,9 s, con gli stessi tempi del video:
1. pugno sinistro basso allo stomaco; 2. destro che passa sopra la spalla; 3. **raffica di sei pugni**; 4. affondo
profondo con tutto il corpo; 5. braccio destro sparato sotto il mento dalla posizione a cavallo; 6. calcio girato
sinistro; 7. secondo calcio in aria; 8. gamba sinistra tesa in alto; 9. **capriola all'indietro con calcio**;
10. si abbassa e scatta; 11. **destro finale**, poi resta in posa col braccio teso all'indietro.
- **Distanze misurate sul video**, colpo per colpo: da ~1 blocco nei colpi a contatto a 1,6-1,7 nei calci, fino a **4,5
  alla fine** (0.67: prima 2,7; nei punti più stretti il video scende a 0,5-0,8: lì si resta a 0,95 perché i corpi a cubi non si
  compenetrino). I due avanzano insieme di ~3,7 blocchi.
- Il bersaglio ha un'unica animazione di reazione sincronizzata; alla fine scivola indietro **restando in piedi**, stordito.
- **Effetti rifatti da capo nella 0.103 come nell'immagine dell'utente**: a ogni colpo una grande **pennellata di energia**, sottile
  come un ago in coda e larga e bianca in testa, a tinte nette (indaco, blu, azzurro, ciano, bianco) con i **bordi strappati**; dove arriva,
  un'**esplosione a punte** con raggi sottili blu e viola e schegge. Il movimento è continuo, senza più scatti.
- Posizione a cavallo più bassa e larga (colpo dal basso e posa finale) e salto del secondo calcio più basso, come nel video.
- Telecamera di lato come nel video (terza persona). Danno totale 17 % della vita massima (0.140, `srS1DamagePercent`); solo
  l'ultimo colpo può uccidere.
- **Z di nuovo alla fine della mossa (0.142, dal video dell'utente)**: premendo ancora **Z** verso la fine della combo (dall'ultimo
  destro in poi, fino a un attimo dopo) Akaza continua: primo piano mentre il **pugno destro si carica di energia blu** (0.143: cuore
  bianco, fiamme azzurre, fili di luce), scatto, **pugno allo stomaco** con lampo bianco e una **linea di luce dritta dietro la schiena**
  dell'avversario con raggi sottili, veli azzurri strappati e una cortina di luce che sale; il pugno affonda nel busto e si vede toccarlo; l'avversario resta piegato sul pugno per mezzo secondo;
  poi lo **lancia a circa 10 blocchi**, con una cupola chiara dove cade, e salta indietro con una **capriola**. L'avversario resta a terra
  circa un secondo e si rialza. Dura 3 secondi. Se non si preme niente la Z finisce come sempre. Danno in più: 8 % della vita massima
  (`srS1MorePercent`), quindi 25 % in tutto; il cooldown della Z non cambia. Con `cinematicCamera = false` niente cambi di visuale né lampo.

**X – Raffica (abilità 2, rifatta nella 0.68 dal terzo video dell'utente)**, 3,6 secondi:
- **Primo piano**: la telecamera gli si mette davanti al viso mentre si abbassa e carica il pugno destro dietro la testa,
  acceso di fuoco blu; poi il pugno parte verso lo schermo tra raggi d'inchiostro, e una scia blu copre lo scatto.
- **Raffica**: 15 pugni in 1,1 secondi (nel video dura 0,5), con una pennellata e un'esplosione per ogni pugno (0.112),
  a 1,25 → 1,6 blocchi di distanza come nel video.
- **Colpo finale**: si gira tutto indietro, affonda fino a 1,1 blocchi e colpisce di sinistro: una **grande pennellata**
  passa attraverso il bersaglio e lo fa volare via, atterrando a **8 blocchi** e restando a terra. Poi Akaza lascia andare l'aura.
- Danno totale 10 % della vita massima (0.140, `srS2DamagePercent`); chi ne muore cade solo quando tocca terra. Ricarica 15 s
  (`srS2CooldownTicks`), 3 s a vuoto (`srS2MissCooldownTicks`). I primi piani si spengono con `cinematicCamera`.

**C – Calcio nel cristallo (abilità 3, dal quarto video dell'utente; cerchio e colpo rifatti nella 0.70)**, 3,7 secondi, solo da
terra, portata 5:
- **Il cerchio**: si alza su una gamba accendendo l'aura e pesta il suolo mentre il **fiocco di neve largo 16 blocchi** nasce sotto di
  lui (0.113, vedi sopra): bianco e poi blu proprio nel primo piano di fronte. Attorno cala il buio, con cortine di luce blu (solo con `cinematicCamera`). Lo scoppio colpisce il bersaglio e lo tiene a 3 blocchi.
- **Primi piani**: lui di fronte in guardia bassa al centro del cerchio, lo scatto verso lo schermo, il viso, l'occhio da cui
  salgono fili dorati.
- **Il calcio a terra**: salta sopra il bersaglio con la gamba tesa in alto e gli pianta il **tallone nella schiena**, restandogli
  in piedi sopra: scia a mezzaluna, pilastro di luce, stella, piume blu e viola, raggi a tutto schermo, terreno spaccato con
  lastre che volano. Il bersaglio **resta schiacciato a terra nel punto del calcio** e si rialza dopo circa 3 secondi. Akaza
  torna indietro con una capriola e si rimette in guardia.
- Danno totale 12 % della vita massima (0.140, `srS3DamagePercent`), un quarto con lo scoppio e il resto con il calcio, l'unico che può
  uccidere. Ricarica 18 s (`srS3CooldownTicks`), 4 s a vuoto (`srS3MissCooldownTicks`: si vede solo il cerchio).

**G – Le sfere (abilità 4, dai due video dell'utente, 0.76)**, circa 3 secondi:

- Sotto di lui si apre il **fiocco di neve**, largo 15 blocchi, che resta fino alla fine (0.113); con salto + G si apre sul terreno sotto.
- Un vortice di fuoco blu attorno ad Akaza, poi **cinque pugni e cinque grandi sfere di energia blu**, una per pugno, alternando
  le braccia. Ogni sfera parte **nella direzione in cui guarda il giocatore in quel momento**: i piedi sono fermi, la visuale è
  libera, quindi si può cambiare mira tra una sfera e l'altra.
- Le sfere volano per **25 blocchi al massimo** e **inseguono un po'** i nemici vicini alla linea di tiro (curvano piano: si
  possono schivare). Esplodono sul primo nemico, sui muri e a terra; chi è vicino allo scoppio prende metà danno. L'ultima
  lancia via il bersaglio.
- **Salto + G**: Akaza si **teletrasporta a 6 blocchi di altezza** (meno se c'è un soffitto) e da lì tira una raffica di **dieci
  sfere** dove guarda, avvolto dalle fiamme; poi scende senza danno da caduta. Dove le sfere toccano terra restano le fiamme.
- In terza persona la visuale va sopra la spalla destra, così Akaza non copre il bersaglio (spenta con `cinematicCamera = false`).
- Danno (0.140): **2 % della vita massima per ogni sfera** (`srS5OrbPercent`), da terra e dall'alto: 10 % con tutte e cinque, 20 % con tutte e dieci.
  Si possono parare. Ricarica 20 s (`srS5CooldownTicks`).

**I draghi (la vecchia G, 0.71): messa da parte, non cancellata.** Con `srDragonsOnG = true` nella config il tasto G torna a fare
questa mossa. 7 secondi, solo da terra, bersaglio entro 4 blocchi:

- **Dodici colpi veloci** avanzando di circa nove blocchi, il bersaglio sempre a portata di braccio: montanti (mezzaluna che sale
  davanti a lui), martellate dall'alto, ganci girati con un saltello (due lame orizzontali e un anello di vento a terra).
- **Il pugno che resta piantato** nel ventre: scoppio blu, anelli bianchi di vento che girano attorno ai due, la luce che si
  raccoglie sul pugno.
- **L'avvitamento in aria**: Akaza gira su sé stesso come una trivella, il bersaglio gira con lui, e attorno volano cinque
  **draghi d'energia** (disegnati per la mod) che si allargano fino a quattro blocchi.
- **Il montante da terra**: il suolo si spacca, il bersaglio sale di nove blocchi; sotto, la cupola bianca, l'anello blu, la
  colonna di luce e i pezzi di terreno. Ricade di schiena accanto a lui, resta steso circa 1,7 secondi e si rialza.
- Danno totale 45 % della vita massima (`srS4DamagePercent`); se basta a ucciderlo, muore quando ricade. Ricarica 30 s
  (`srS4CooldownTicks`), 4 s a vuoto (`srS4MissCooldownTicks`: solo i primi due colpi).

**B – L'ultimate (dal video dell'utente, 0.72)**. Sotto la barra degli HP di Akaza c'è la **barra dell'ultimate**:

- **Si carica con i colpi a segno**: le prime tre M1 1 % ciascuna, la quarta 2 %, Z e X 4 %, C e G 5 % in tutto. Il pugno in
  scatto vale 1 %. I colpi parati non caricano. **Dalla 0.73 sale poco alla volta**: la percentuale di ogni mossa è divisa tra i
  suoi colpi e scorre nella barra mentre la mossa è in corso, non tutta in una volta.
- **Piena**, al centro compare il tasto **B** (si cambia nelle opzioni dei comandi). Si attiva da terra.
- **La cinematica**, circa 20 secondi: la mano, il piede che batte a terra, il fuoco viola, il lampo visto dall'alto, il cristallo di
  neve che brucia di rosso e si accende linea per linea, la discesa davanti a lui mentre tutto diventa blu, i primi piani sulle
  linee, il ritratto con il palmo alzato. Chi sta attorno vede Akaza e il cristallo sul terreno, senza il cambio di camera.
- **All'attivazione** chi è entro 14 blocchi viene **respinto lontano** e non può riavvicinarsi; Akaza è **intoccabile** fino alla fine.
- **Poi** nella barra parte il conto alla rovescia di **75 secondi** e la barra si svuota con lui. Mentre è attiva non si ricarica.
  Mentre è attiva il tasto **Z** (quadrato viola nella HUD) fa la prima mossa dell'ultimate, qui sotto, e il tasto **X** (viola anche
  lui) la seconda; **C** (viola) fa la **Supernova**; **G** (viola) lancia le **Sfere Rosse**.
- **Stesse pennellate anche nell'ultimate (0.103)**: Z, X e C dell'ultimate usano lo stile della Z, con il contorno rosso. La G non cambia.
- **Contorno rosso (0.77)**: finché l'ultimate è attiva il fuoco blu di **tutte** le mosse di Akaza (M1, scatto, abilità) ha il
  bordo rosso. Lo vedono anche gli altri giocatori. È solo un segnale visivo: i danni di M1 e C non cambiano.

Config: `ultM1Percent`, `ultM1FinisherPercent`, `ultAbilityPercent`, `ultDurationTicks`, `ultRepelRadius`, `ultRepelPush`. Per provarla
subito: `/bgblades ultimate 100` (operatori). Con `cinematicCamera = false` la cinematica non prende la camera.

**Z durante l'ultimate – Due Pugni (dal Video Project 17 dell'utente, 0.77; al posto degli Artigli)**, circa 10 secondi, solo da
terra, bersaglio entro 4 blocchi:

- **La serie**: i dodici colpi della vecchia quarta mossa (i draghi), con le fiamme blu a contorno rosso.
- **La sfera**: tra le mani cresce una sfera di energia che scoppia in filamenti; allarga le braccia e l'energia si raccoglie sui due
  pugni; il volto, poi l'occhio. Sfondo viola come nel video.
- **Il colpo**: pennellata rosa e inchiostro bianco e nero, poi **entrambi i pugni insieme** nel ventre del bersaglio, che resta
  **sospeso sui pugni con la schiena ad arco**, testa e braccia in avanti sopra quelle di Akaza e gambe distese in avanti (0.108), **immobile** fino all'esplosione (0.109). Dietro di loro la tempesta viola e il bianco che avanza.
- **L'esplosione**: la spirale, la stella, il nero, la cupola e la colonna di luce con i massi. Il bersaglio viene lanciato a circa **16
  blocchi** (0.109), resta a terra circa 2 secondi e si rialza. Akaza finisce in piedi sul terreno spezzato, con la mano alzata.
- Durante la mossa i due sono intoccabili e (0.82) **nessun altro si può avvicinare**: come nell'attivazione dell'ultimate, il pestone scaglia via tutti tranne il bersaglio (`ultRepelRadius`) e chi torna vicino viene respinto fino alla fine. Danno totale 35 % della vita massima (0.140, `srU1DamagePercent`); se basta a uccidere, il
  bersaglio muore solo alla fine. Ricarica 30 s (`srU1CooldownTicks`), 2 s a vuoto (`srU1MissCooldownTicks`).
- La parte finale, quella con la cinematica, ha un **audio tutto suo** (0.124, scelto dall'utente), dalla sfera fino al ritorno della camera; la serie di colpi prima tiene i suoi suoni. Come per la Supernova, lo sentono anche gli altri, più piano da lontano.
- La mossa avanza di circa 10 blocchi: serve spazio davanti.
- Chi guarda (e chi gioca con `cinematicCamera = false`) vede gli stessi momenti nel mondo, senza sfondi e cambi di camera.

Gli **Artigli** (0.74) sono messi da parte: con `srClawsInUlt = true` nella config la Z dell'ultimate torna a essere quella.

**X durante l'ultimate – Raffica di calci (dal Video Project 18 dell'utente, 0.78)**, circa 3 secondi, solo da terra, bersaglio
entro 4,5 blocchi:

- **L'aura** gli scoppia attorno, sale su una gamba sola e con l'altra dà **nove calci** in fila: testa, petto, ventre, gambe.
- **Il calcio esplosivo**: gira le spalle, si raccoglie a terra e con le mani al suolo spinge il tallone all'indietro e verso l'alto.
  Il bersaglio si piega sulla gamba, c'è un secondo scoppio alle sue spalle, poi vola in alto e ricade di schiena a circa 3,5 blocchi.
- Effetti blu con il contorno rosso: fiammate, fascio di luce, inchiostro, anelli, vortice attorno alla gamba, terreno spezzato.
- Durante la mossa i due sono intoccabili. Danno totale 25 % della vita massima (0.140, `srU2DamagePercent`), metà dei quali col calcio finale;
  se basta a uccidere, il bersaglio muore solo quando ricade. Ricarica 20 s (`srU2CooldownTicks`), 2 s a vuoto
  (`srU2MissCooldownTicks`), separata da quella della X normale.
- La telecamera guarda i due di fianco come nel video; con `cinematicCamera = false` resta quella normale.

**C durante l'ultimate – Supernova (rifatta nella 0.104 dal "Video Project 19" dell'utente, inquadratura per inquadratura)**,
circa 11,5 secondi, solo da terra, bersaglio entro 15 blocchi.
- Il piede che pesta su fondo rosso, il viso, il busto tra le colonne di luce bianche e azzurre.
- Il fiocco di neve nasce a terra come nel video (0.113, qui un po' più svelto) ed è un po' più grande; quando diventa bianco, dai suoi **sei esagoni si alzano colonne di energia** rosse, nere e azzurre (0.105), e da lì escono le copie rosse.
- La mano che si apre e si chiude, il pugno, l'occhio; poi una **raffica di pugni continua**, uno ogni decimo di secondo senza pause (0.105), dentro una **tempesta** di sfere di luce, esplosioni e schegge che cresce fino alla fine; le copie colpiscono con lui.
- Le scie **seguono i suoi pugni e i suoi piedi**, e quelli delle copie (0.106); **due calci** spezzano la raffica, uno di sinistro e uno di destro: corpo piegato di lato e gamba tesa in alto (0.107).
- Il fiocco di neve resta a terra **fino alla fine della mossa** (0.106); non si vede solo nelle inquadrature del bersaglio colpito dai raggi di luce.
- Il calcio finale dall'alto, il sigillo con le sagome nere, tutto bianco.
- Da dietro e dall'alto: raggi e fuochi d'artificio attorno al bersaglio sospeso; un altro pugno, poi la raffica di luce sempre più fitta fino al bianco.
- Il suo viso tra le fiamme blu; infine un'ultima esplosione **scaglia il bersaglio lontano**, a quasi 20 blocchi (0.106), mentre lui si rialza sotto una pioggia di scintille blu.
- Se il bersaglio è un giocatore, **vede anche lui tutto il film** (0.106).
- Il bersaglio sta a terra e fuori dal fiocco fino al bianco, poi resta sospeso in aria come nel video. Può morire solo quando tocca terra.
- Ha un **audio tutto suo** (0.123, scelto dall'utente), dal primo fotogramma alla fine: durante la mossa si sente solo quello. Lo sentono anche gli altri giocatori, sempre più piano fino a 48 blocchi; se la mossa si interrompe si spegne. Volume: cursore "Giocatori" di Minecraft. A vuoto restano i suoni normali.
- A vuoto: pestata e due pugni, ricarica breve. Con `cinematicCamera = false` la camera resta quella normale.
- Danno totale 60 % della vita massima.
- Config: `srU3DamagePercent`, `srU3CooldownTicks`, `srU3MissCooldownTicks`.

**G durante l'ultimate – Sfere Rosse (0.79)**: la stessa mossa delle sfere, anche nella versione salto + G, ma più forte:

- Anche qui si apre il **fiocco di neve** (0.113).
- Le sfere sono **rosse** e circa 1,65 volte più grandi, e colpiscono in un'area più larga. Rosse anche scie, esplosioni e colonne di
  fuoco a terra; attorno ad Akaza il fuoco resta blu con il contorno rosso.
- **Da terra**: 9 sfere invece di 5 (circa 4 secondi). **Salto + G**: 20 invece di 10, sempre da 6 blocchi d'altezza.
- Danno (0.140): **5 % della vita massima per ogni sfera** (`srU4OrbPercent`): 45 % con tutte e nove da terra. Un
  solo uso non può togliere più del **60 %** allo stesso avversario (0.141, `srU4MaxPercent`): dall'aria ci si arriva con 12 sfere su 20,
  le altre colpiscono e spingono senza fare danno. L'ultima sfera lancia il bersaglio più lontano.
- Portata (25 blocchi), mira e leggero inseguimento sono gli stessi. Ricarica 20 s (`srU4CooldownTicks`), separata dalla G normale.

Nella HUD i quadrati **X**, **C** e **G** sono accanto alla **Z**. Durante le mosse né Akaza né il bersaglio possono muovere la visuale.
Nella HUD il quadrato **Z** mostra la ricarica della combo.
