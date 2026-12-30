# HANDOFF – bgblades 0.250.0 (branch `blades`)

Dettagli di ogni mossa: `CLAUDE.md`. Descrizione per chi gioca: `README.md`.

## 1. Obiettivo finale
Completare **Gojo**, il secondo personaggio, seguendo video e richieste dell'utente. Ha M1, parata, dash, ultimate e tutte e quattro le abilità (Z, X, C, G).
Prima della C: la **G, contrattacco, rifatta da capo** (0.94) sui due video "Counter-Video1/2.mp4" dell'utente.
- Guardia di mezzo secondo. Se nessuno attacca: idle, più 0,2 s senza poter agire.
- Se qualcuno attacca: nero 0,3 s → Gojo sospeso dietro all'avversario → l'avversario gira testa e busto di 110°, ripreso da dietro → calcio destro girando a sinistra, che se lo porta sulla gamba e lo lancia a 7 blocchi → Gojo scatta giù → la camera torna alla visuale di prima.

Poi (0.95): in combattimento non si può più passare nemmeno a **Default** (`CharacterSystem.select`; test `swap`).

Poi (0.96, G): sfera e scia della fase 2 attaccate al viso; film visto anche dal giocatore colpito; guardia con la gamba destra della parata e senza contorno bianco.

Poi (0.97, X): l'avversario fuori quadro non si blocca più, è attirato molto piano (`GojoPullSystem.plan`, `CREEP`). Cinematica della X all'avversario: **rifiutata**.

Ultimo task (0.98): la **C** dalla descrizione dell'utente in 5 fasi: sinistro, destro e sinistro, sinistro lungo che spinge di 2 blocchi, sfera rossa caricata nella mano destra, sparo che scaraventa a 9 blocchi. Telecamera = fase 1 della Z, sempre centrata sui due.

Poi (0.99, C): sfera bianca dal contorno rosso, più piccola della mano e staccata; braccio prima verso l'alto e poi in avanti; tolti tutti gli effetti infuocati rossi (**non rimetterli**).

Poi (0.100, C): **fase 0** prima della fase 1: gamba sinistra indietro, scatto fino a 6 blocchi; se tocca qualcuno la telecamera taglia di colpo alla fase 1, altrimenti solo il primo pugno senza cambio di telecamera.

Poi (0.101, C): pose della fase 0 rifatte (accovacciato con le mani in avanti; tuffo con le gambe in avanti e braccio sinistro che si carica).

Poi (0.102, **Akaza Z**): effetti rifatti copiando "Video Project 6.mp4" fotogramma per fotogramma, dipinti e piatti (`SrPaintFx`). Rifiutati prima: comete, volumi 3D. Le altre mosse non sono cambiate.

Poi (0.103, **Akaza Z e ultimate Z/X/C**): effetti rifatti da capo come nell'immagine dell'utente, pennellate di energia con i bordi strappati (`SrPunchFx`, shader `sr_punch`); le G non cambiano. Tolti `SrPaintFx`, `sr_paint`, `sr_p_*`, `srpaintgen.py`.

Poi (0.104, **C dell'ultimate di Akaza**): Supernova rifatta copiando "Video Project 19.mp4" inquadratura per inquadratura (11,5 secondi). La C normale non cambia.

Poi (0.105, **C dell'ultimate di Akaza**, richieste dell'utente): colonne di energia sugli esagoni da cui escono le copie, raffica di pugni senza pause (tolti i calci in mezzo e il sorriso), tempesta di effetti ovunque.

Poi (0.106, **C dell'ultimate di Akaza**, richieste dell'utente): bersaglio scagliato lontano alla fine, film visto anche dal giocatore colpito, scie che seguono pugni e piedi al posto delle linee blu a caso, due calci dentro la raffica, fiocco di neve presente fino alla fine.

Poi (0.107): i due calci della raffica hanno la posa dell'immagine dell'utente (quella del calcio del sigillo).

Poi (0.108, **Z dell'ultimate di Akaza**): posa del bersaglio sui due pugni finali come lo stickman giallo della foto dell'utente.

0.109: bersaglio immobile nella posa e lanciato a 16 blocchi.

0.110: effetti delle M1 e della Z normale di Akaza ridotti di circa il 13 %.

0.111: gli stessi effetti ancora un po' più piccoli (0,74 della grandezza della 0.109).

0.112: le pennellate della Z anche su M1, X, C e pugno del dash di Akaza (non sulle due G).

0.113 (**Akaza**): fiocco di neve rifatto con la forma dell'immagine dell'utente e la nascita del "Video Project 28", in C e Supernova; aggiunto alla G normale e a quella dell'ultimate.

0.114 (**Akaza**): skin con i dettagli in rilievo copiata dalle immagini dell'utente; tolto il quadrato blu nell'ingresso.

0.115 (**Akaza**): capelli rifatti a ciocche di blocchi, volume aderente alla testa, due ciocche lunghe sul petto.

0.116 (**Akaza**): capelli corti (nuca e collo scoperti, strisce blu sul collo), gilet di nuovo liscio.

0.117 (**Akaza**): pantaloni più magri, con un solo scalino al ginocchio, che si piegano in un pezzo unico.

0.118 (**Akaza**): scalino dei pantaloni sottile, inclinato e su tutti i lati.

0.119 (**Akaza**): pantaloni rifatti sul contorno disegnato dall'utente.

0.120 (**Akaza**): capelli e giacca un po' più rossi.

0.121 (**Akaza**): fisico più snello (busto, vita, braccia, testa), capelli dietro più lunghi, pugni girati verso il busto, giacca corta uguale su tutti i lati.

0.122 (**Akaza**): blu di tutti gli effetti un po' più chiaro (non nel film di attivazione dell'ultimate).

0.123 (**C dell'ultimate di Akaza**): audio dell'utente sulla Supernova, al posto dei suoni di Minecraft.

0.124 (**Z dell'ultimate di Akaza**): audio dell'utente sulla parte finale con la cinematica (dalla sfera in poi).

0.125 (**Gojo**): aspetto suo, modello fatto in Blockbench dalle quattro immagini dell'utente; frangia sulla fronte, niente naso né bocca, contorno della parata che segue la sagoma del modello (sue richieste).

0.126 (**Gojo C**): rifatta da capo dall'immagine dell'utente: sfera rossa sul palmo tenuta finché il tasto resta premuto (tutti gli effetti dell'immagine a ripetizione, ci si gira per mirare), lanciata velocissima al rilascio con lo sfondo rosso. Pugni, scatto iniziale e telecamera di lato della C non ci sono più (sono nel commit a92e6242). Le regole di prima sulla C (sfera bianca, niente rosso) non valgono più.

0.127 (**Gojo, aspetto**): schiena liscia, niente cicatrici, spalle e braccia più piccole (richieste dell'utente).

0.128 (**Gojo C**): solo la sfera, rifatta come nella seconda immagine dell'utente (disco cremisi, anello sfrangiato bianco-rosa, fili di scintille). Il resto della mossa è approvato ("è tutto perfetto"): non toccarlo.

0.129 (**Gojo C**): la sfera è ferma, pulsa solo l'aura di luce attorno (richiesta dell'utente).

0.130 (**Gojo C**): nella sfera una piccola sfera bianca, rotazione continua e veloce, piccole onde solari rosse da punti casuali (richieste dell'utente).

0.131 (**ultimate di Gojo**): non cura più; cinematica in 9 fasi descritta dall'utente e poi 75 secondi di ultimate attiva. Richieste arrivate durante il lavoro, tutte dentro: raggi di sole/luna nelle fasi 1-4 (niente particelle nella 4), colonna = cilindro bianco pieno + cilindro azzurro scuro che ruotano insieme, fulmine gigante, detriti da tornado, buio da tempesta (non di notte), telecamera da sinistra a davanti, bianco di mezzo secondo, scossa anche per chi guarda. Le mosse speciali durante l'ultimate di Gojo non esistono ancora: aspettare che l'utente le chieda.

0.132 (**ultimate di Gojo**, richieste dell'utente): colonna e fulmini come il raggio del suo video; per chi guarda da fuori sfera che si carica in cielo, enorme scintilla quando Gojo spalanca gli occhi e buio da tempesta; tolte le particelle bianche all'inizio della fase 8.

0.133 (**ultimate di Gojo**, richieste dell'utente): detriti attorno alla colonna più lenti; per chi guarda da fuori l'esplosione finale li scaglia via fino a terra, dove si sgretolano.

0.134 (**ultimate di Gojo**, richiesta dell'utente): colonna tridimensionale (**approvata** dopo averla provata: non cambiarla); quella di prima e' salvata nel tag git `colonna-0.133`. Mandato anche un filmato di come la vede un altro giocatore.

0.135 (**ultimate di Gojo**, richieste dell'utente): premendo il tasto chi è entro 3 blocchi viene spinto via senza danni; sottotitolo "Throughout Heaven and Earth...".

0.136 (**Gojo**, richieste dell'utente): premendo B si cura del tutto, senza suoni; variante rossa della X (tasto C tra il pugno e l'esplosione azzurra, ultimate non attiva) in tre fasi extra, la seconda copiata da "RedVariant.mp4". Correzioni arrivate durante il lavoro, tutte dentro: mano destra, occhi del modello invariati, niente dita disegnate, avversario sempre di schiena, teletrasporto di Gojo all'inizio della prima fase.

Sempre 0.136: gli effetti della sfera nella seconda fase extra sono stati rifatti uguali a "RedVariant.mp4" (solo `gojo_face.fsh`). La versione di prima è nel tag git `sfera-fase2-prima`: per rimetterla basta riprendere da lì quel file.

Sempre 0.136: dall'attrazione in poi la X (normale e rossa) va più veloce per l'avversario e per chi guarda, non per chi la esegue: due orologi, `GojoPullSystem.world` / `GojoRedSystem.world` (dettagli in `CLAUDE.md`). Da provare tra due giocatori veri.

0.137 (**Gojo X + C**, richieste dell'utente): avversario immobilizzato in ginocchio fino a un secondo dopo la fine; per avversario ed esterni la variante comincia appena si preme C (`Beat.began`), per chi la esegue niente cambia. Da provare tra due giocatori veri.

Nella terza fase extra la sfera è ora la copia tridimensionale di quella della seconda (`GojoShotFx.twin`, tipi 11-13 di `gojo_red`). Fase 1 e C normale: sfera di sempre.

0.138 (**Gojo C**, richieste dell'utente): sfera della fase extra 3 anche nella C normale, grande come prima, bianco all'80 % (0.139: circa 60 %), rosso più chiaro; tolti uncini di vetro e onde solari (`GojoShotFx`, `gojo_red.fsh`).

0.140 (**Akaza**, richieste dell'utente, "ultime modifiche ad Akaza", ne possono arrivare altre): danni nuovi (Z 17 %, X 10 %, C 12 %, G 2 % a sfera; con l'ultimate Z 35 %, X 25 %, C 60 %, G 5 % a sfera) e quarta M1 che lancia via e butta a terra come quella di Gojo.

0.141 (**Akaza, G dell'ultimate**, richiesta dell'utente "metti un limite"): al massimo 60 % allo stesso avversario per ogni uso (prima 100 % con le 20 sfere in salto). Il valore 60 l'ha scelto Claude (come la C, la mossa più forte): l'utente può volerlo diverso, basta `srU4MaxPercent`.

0.142 (**Akaza Z**, richiesta dell'utente): premendo di nuovo Z alla fine della prima mossa, Akaza aggiunge la mossa del "Video Project 29" (pugno infuocato, lancio lontano, capriola all'indietro): `SrAfterSystem`, `SrAfterFx`, clip `sr_s6*`. Scelte di Claude, l'utente può volerle diverse: danno in più 8 % (`srS1MorePercent`), momento in cui si può premere (dall'ultimo pugno fino a 0,3 s dopo la fine), cooldown della Z invariato.

0.143 (**Akaza Z, seguito**, richieste dell'utente con due immagini): effetti rifatti da capo copiando il video: pugno che si carica di energia blu, linea di luce dritta solo dietro la schiena del bersaglio con raggi, veli azzurri, cortina di luce e scintille (`SrSurgeFx`, shader `sr_surge`); pugno che si vede toccare il busto (prima lo mancava di mezzo blocco: pose del colpo ricalcolate, avversario meno piegato, telecamera più di lato). Rifiutati: le pennellate di prima in questa mossa, la linea curva e quella che passava anche davanti al bersaglio. Tempi e danni non sono cambiati; il lampo bianco dura un po' meno, così la linea si vede.

0.144 (**Igris**, terzo personaggio, richiesta dell'utente): **solo l'aspetto**, con mantello e cimiero simulati (`IgrisCloth`). Niente spada né mosse finché non le chiede. L'utente ha precisato a metà lavoro che il foglio con la scritta "Igris" valeva **solo per il retro**; il design viene dalle altre sette immagini. Scelte di Claude: il nome (scritto nell'immagine), lo spicchio della ruota, dash con sola polvere.

0.145 (**Igris**, richieste dell'utente): spadone della sua prima foto, grande come nella seconda, con la **punta nera** (si illuminerà di rosso quando colpirà: da fare solo quando chiederà i colpi); pose sue da fermo, in camminata e in corsa. Arrivate a metà lavoro: cimiero che si muoveva da solo (**corretto**: l'unione delle ciocche aggiungeva velocità a ogni passo) e movimento di mantello e cimiero **ridotto due volte** (`IgrisCloth.carry`). Ancora nessuna mossa.

0.146 (**Gojo, Z dell'ultimate = dominio "Infinite Void"**): cinque fasi dai video dell'utente, interno, barriera; dettagli in `CLAUDE.md`. Correzioni già fatte su sua richiesta: striscia e fase 4 fedeli ai video, inquadrature centrali, barriera di nuovo bianca liscia, equazioni a cono, crepe casuali, interno dietro Gojo in fase 5, mossa annullata e consumata se viene colpito in fase 1.

0.147 (**Igris**, richieste dell'utente): le quattro M1 con lo spadone (fendente, taglio orizzontale, montante che fa arretrare, finisher a due mani che schiaccia a terra), scie nere nelle prime tre, lama rossa e scia rossa e nera nella quarta, con un breve arco rosso scuro e particelle dal terreno. Scelte di Claude, l'utente può volerle diverse: tempi, portata (circa due blocchi), danni uguali a quelli di Gojo, 2,3 secondi a terra, terreno che si crepa nella quarta, punta che si accende anche nei primi tre colpi, movimento in prima persona.

0.148 (**Igris**, richiesta dell'utente con una sua immagine): spadone ridisegnato come nell'immagine; lama nera, rossa nella quarta M1 con fumo nero e rosso attorno. Scelte di Claude: il fumo c'è solo mentre la lama è rossa; nei primi tre colpi si accende ancora la sola punta.

0.149 (**Igris**, richieste dell'utente): terza M1 = fendente da in alto a destra a in basso a sinistra (il montante è stato tolto); corretta la spada che alla fine delle M1 si girava all'indietro per qualche decimo di secondo (`LayerOffAnimation` in `IgrisSword.own`).

0.150 (**Gojo, Z dell'ultimate**, richiesta dell'utente: rifare il dominio da capo, tutto uguale ai suoi sei file): il confronto fotogramma per fotogramma ha mostrato che regole e suoni della 0.146 corrispondevano, le immagini no. **Riscritti da zero** gli shader della fase 4 (`gojo_film`) e dell'interno (`gojo_void`). Aggiunti: scossoni misurati sul video, taglio da dietro al fotogramma 136, 0,3 s in più alla fine della fase 4 con l'ultima immagine ferma (richiesta successiva), zoom lento nella fase 5, pavimento bianco della barriera, equazioni tutte bianche, testa degli immobilizzati a 30° invece di 45°, scritte della striscia che sfumano prima. Corretto: chi era immobilizzato veniva spostato da urti e contraccolpi. **Tenuti** dalla 0.146: `GojoVoidSystem` (regole), `VoidBlocks`, crepe, schegge, striscia, suoni (correlazione con i file dell'utente 0,99-1). Le equazioni restano a **cono corto con la punta sulla testa**: l'utente ha riscritto "tipo una colonna corta", ma nella 0.146 aveva rifiutato la colonna; se la vuole dritta si cambia `r` in `formulas`.

0.151 (**Gojo, Z dell'ultimate**, richieste dell'utente): barriera in 3 s; striscia con Gojo di profilo animato (testa bassa → testa verso la telecamera e braccio alzato, fermo negli ultimi 0,4 s) e sfondo senza pixel; avversario rivolto verso Gojo per tutta la fase 4; pausa finale 0,5 s con l'audio che si spegne in un riverbero; interno nitido che gira piano in senso antiorario con il buco nero fermo; cerchi sull'acqua che non spariscono più; scintilla azzurra e un po' più lenta; blocchi di prima visibili nella fase 3; richiesta successiva: niente detriti dei blocchi sotto il pavimento quando un avversario si schianta. Trovato e corretto da Claude: bauli e oggetti fuori dalla barriera si vedevano da dentro.

0.152 (**Gojo, Z dell'ultimate**, richieste dell'utente): barriera senza nessuno dentro = mossa uguale ma senza avversario nella fase 4 (funzionava già quasi tutto, mancava il lampo bianco prima del buco nero); Gojo si gira seguendo la telecamera quando si allontana; avversario con il braccio destro come il sinistro e girato di 45°. Scelta di Claude: i 45° sono verso la sinistra dell'immagine in entrambe le inquadrature (dove se ne va Gojo, poi verso il buco nero); per l'altro verso si cambia il segno di `turn` in `GojoVoidFx`.

0.153 (**Gojo, Z dell'ultimate**, richieste dell'utente): avversari nella fase 4 con la stessa posa di dopo la fase 5 (in piedi, braccia giù, testa china; i 45° della 0.152 restano); tolto l'istante in cui all'inizio della fase 5 Gojo aveva ancora il braccio alzato della fase 3.

0.154 (**Gojo, Z dell'ultimate**, richieste dell'utente): dopo la rottura gli avversari restavano per sempre nella posa china (la clip in ciclo non veniva mai fermata): ora tornano in idle in 2 secondi e solo allora si muovono; testa sempre alla stessa inclinazione (Epic Fight ci sommava lo sguardo di prima della mossa), anche per Gojo; chi è dentro gira la telecamera ma il personaggio resta fermo. Scelte di Claude: 2 secondi; Gojo, che è dentro anche lui, dopo il film resta libero di muoversi e colpire; presi anche i giocatori che volano in creativa.

0.155 (richiesta dell'utente): barra dell'ultimate azzurra come le fiamme della X di Gojo. Scelta di Claude: solo quella di Gojo, Akaza tiene il suo blu.

0.156 (richiesta dell'utente): icone della ruota dei personaggi = busto 3D dei modelli come Igris (Akaza, Gojo); Default = Steve, disegnato dal gioco con la sua skin. Tolti cristallo di neve, occhio e blocco d'erba.

0.157 (richiesta dell'utente): il primo personaggio si chiama **Akaza** (prima `Seiran`), il secondo **Gojo** (prima `Null`) in ciò che vede il giocatore.

0.158 (richiesta dell'utente): gli stessi nomi in tutto il progetto: classi, costanti, file (168 rinominati con `git mv`), animazioni, shader, texture, suoni, config, test, strumenti Python e Blockbench, documenti (anche le parti vecchie di questo file, quindi per le versioni prima della 0.158 i nomi dei file qui scritti sono quelli nuovi). Mondi e config già esistenti valgono ancora: vedi "Nomi" in `CLAUDE.md`. Protocollo di rete 33 (client e server devono avere la stessa versione). Rimessa in `tools/gojogen.py` la funzione `drops`, cancellata per errore nella 0.156 (il gioco non ne risentiva).

0.159 (**Gojo, Z dell'ultimate**, richiesta dell'utente): dopo la fase 5 la tinta scura che aveva solo Gojo ce l'hanno tutti quelli dentro la barriera, con armatura e oggetti (`GojoVoidFx.lit`, stessi valori `LIGHT`). Gojo non è cambiato.

0.160 (**Gojo, C**, richiesta dell'utente): sfera copiata dal suo video "Red.mp4" (18 fotogrammi a 30 fps, disegni a 24 al secondo): tipo 14 `drawn` di `gojo_red`. Provato prima il bordo Fresnel sulla vecchia sfera con il cuore bianco: non gli piacevano né con né senza, tolto. Prima versione della copia rifiutata ("sfocata o pixellata"): rifatta con tinte piatte e bordi di un pixel. Tralasciato solo il lampo scuro del fotogramma 3 del video, che è della scena.

**Stato 0.160.0**: consegnata, codice su GitHub. Provata in gioco (`gojoc`, casi `back,first,close`, finestra normale): sfera nitida da vicino, da dietro e in prima persona, shader caricato. Provata anche la X + C (`gojox`, caso `red`): la sua sfera è come prima. File: `gojo_red.fsh`, `GojoShotFx`, `AutoTest` (caso `close`). I test non devono ingrandire la finestra (richiesta dell'utente). 

0.161 (**Gojo, C**, richiesta dell'utente): sfera resa tridimensionale (tipo 14 `ball` di `gojo_red`), con rotazione a 3 giri al secondo; **scelta dall'utente** al posto di quella piatta della 0.160, tolta dal codice e salvata nel tag `sfera-C-piatta`.

**Stato 0.161.0**: consegnata, codice su GitHub. Provata in gioco (`gojoc`, casi `back,first,close`, finestra normale). Dopo la consegna solo pulizia del codice (piatta tolta, aspetto identico): nessuno zip nuovo. Prossimo passo: nessuno in sospeso sulla C.

0.162 (**Gojo, C**, richiesta dell'utente): la C di prima (tenuta e lanciata al rilascio) è ora quella dell'**ultimate**, con in più schermo che trema mentre la sfera carica è tenuta (a lui e a chi è entro 3 blocchi), più danno, lancio più lontano, esplosione più grande. La C **senza ultimate** parte da sola un secondo dopo il tasto, con la sfera più piccola del 20 %. Tutte e due correggono la traiettoria verso l'avversario senza inseguirlo, quella dell'ultimate molto di più. Scelte di Claude, l'utente può volerle diverse: danno 50 % (`gojoU3DamagePercent`, la normale resta 35 %), ricarica in comune, esplosione 1,7 volte (danno ad area da 2,4 a 4 blocchi), errore di mira perdonato 6° / 18° (`BEND`, `BEND_ULT`), forza del tremito (`TREMBLE`), tasto rilasciato prima del secondo = la C normale parte lo stesso.

**Stato 0.162.0**: consegnata, codice su GitHub. File: `GojoShotSystem`, `GojoShotFx`, `EffectsManager` (`rumble`), `AkazaFx`, `NetworkManager` (protocollo 34), `CombatConfig`, `AutoTest`. Provata in gioco (`gojoc`): normale `back,tap,aside,wide,first,outside,wall,broken,struck,near,up`, ultimate `back,tap,outside,struck,aside,wide,near,apart`; `gojox` caso `red`: X + C come prima. Misure: la normale prende chi è 1,1 blocchi fuori mira a 12 blocchi e manca chi è a 3,4, quella dell'ultimate prende a 3,4 e manca a 6; lancio 12 contro 24 blocchi; tremito a 2,5 blocchi sì, a 4,5 no. Nei test il muro di `wall` resta in piedi: non mettere `struck` dopo `wall` nella stessa prova. **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Dopo la 0.162 (26/12/2026)**: avviata con `runClient` per la prova dell'utente, chiusa normalmente. Le osservazioni dell'utente sono la 0.163.

0.163 (**Gojo, C dell'ultimate**, richieste dell'utente): animazione in tre fasi prima della sfera tenuta (mano davanti al mento con telecamera davanti e sfondo che diventa nero; piccola sfera vicino alla mano; braccio steso, telecamera che torna, sfera grande con onda d'urto snella ed effetti che nascono poco alla volta), intoccabile fino a un secondo dopo, poi annullata da qualunque danno; quadrato della C viola come la Z; tremito un po' più debole. Scie più snelle nella C normale, più veloci e numerose in quella dell'ultimate. Corretto dall'utente in corso d'opera: sfera della fase 2 molto più piccola e più vicina alla mano. Scelte di Claude: durata 2,5 s; ricarica intera se annullata; in terza persona da dietro la telecamera torna direttamente sopra la spalla (è lì che la C la porta comunque); gli altri giocatori vedono solo i gesti; fermo durante l'animazione anche con la visuale.

**Stato 0.163.0**: consegnata, codice su GitHub. File: `GojoShotSystem`, `GojoShotFx`, `ShoulderCam`, `BGAnimations`, `CombatAction`, `CombatHud`, `FighterSkin`, `AkazaFx` (`unlook`), `SrUltimateSystem`, `CombatSystem`, `SrBarrageSystem`, `SrRushSystem`, `NetworkManager` (protocollo 35), `AutoTest`, `gojo_ik.py`, `anims_gojo.py`. Provata in gioco (`gojoc`): ultimate `back,first,front,night,tap,hurt,broken,struck,near`, normale `back,struck`; `gojox` caso `red`. Misure: colpi e spinte ai tick 10, 25, 45 e 64 senza effetto (posizione ferma), al tick 76 danno, spinta e mossa annullata. **Non provati**: due giocatori veri, C dentro il Dominio, pioggia. Prossimo passo: osservazioni dell'utente.

0.164 (**Gojo, dominio**, richieste dell'utente): se il tempo dell'ultimate finisce mentre lui è dentro la sua barriera, le mosse dell'ultimate restano fino alla rottura; sfondo nero della C dell'ultimate visibile anche dentro. Causa: l'interno del dominio si disegnava dopo gli sfondi delle altre mosse e li copriva; ora si disegna per primo, quindi dentro si vedono anche il nero della X e lo sfondo rosso della C. Scelta di Claude: a tempo scaduto la barra è vuota e segna 0.

**Stato 0.164.0**: consegnata, codice su GitHub. File: `SrUltimateSystem`, `GojoVoidSystem`, `UltimateHud`, `GojoVoidFx`, `NetworkManager` (protocollo 36), `AutoTest` (caso `late`). Provata in gioco in terza persona (`gojovoid`, `late`): tempo scaduto al tick 420 della prova, C dell'ultimate tenuta e lanciata al 660-735, ultimate spenta alla rottura; fuori dalla barriera finisce normalmente; X e C con il nero dentro. **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Sessione successiva (26/12/2026)**: nessuna modifica alla mod. 0.161.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

0.165 (**Gojo, C dell'ultimate**, richiesta dell'utente): piccola esplosione di energia rossa quando la sfera compare nella fase 2 (`GojoShotFx.birth`, mezzo secondo, con un suono breve scelto da Claude).

**Stato 0.165.0**: consegnata insieme alla 0.164 (il cui zip non è stato mandato a parte), codice su GitHub. File: `GojoShotFx`. Provata in gioco (`gojoc`, ultimate, caso `back`). Prossimo passo: osservazioni dell'utente.

0.166 (**Gojo, C dell'ultimate**, richiesta dell'utente): alla fine dell'animazione la sfera si gonfia fino a 1,75 volte la sua misura emettendo l'onda d'urto e torna normale in circa 0,4 secondi (`GojoShotFx.swell`; valori scelti da Claude).

**Stato 0.166.0**: consegnata, codice su GitHub. File: `GojoShotFx`. Provata in gioco (`gojoc`, ultimate, casi `back,first`). Con il lancio immediato (tocco breve) la sfera parte mentre si sta ancora sgonfiando: non guardato da vicino. Prossimo passo: osservazioni dell'utente.

**Dopo la 0.166 (26/12/2026)**: avviata con `runClient` per la prova dell'utente, chiusa normalmente. Osservazioni dell'utente da aspettare.

0.167 (**Gojo, C normale**, richiesta dell'utente dopo il confronto tra le due sfere): sfera poco più piccola, da 0,8 a 0,7 di quella dell'ultimate (circa 0,22 blocchi invece di 0,25; valore scelto da Claude). Quella dell'ultimate non cambia.

**Stato 0.167.0**: consegnata, codice su GitHub. File: `GojoShotFx`. Provata in gioco (`gojoc` normale, casi `back,close`): colpisce con lo stesso danno di prima. Prossimo passo: osservazioni dell'utente.

**Dopo la 0.167 (26/12/2026)**: avviata con `runClient` per la prova dell'utente, chiusa normalmente. Osservazioni dell'utente da aspettare.

0.168 (**Gojo, C dell'ultimate**, richiesta dell'utente: "fin troppo poco fluido"): le tre fasi e i loro passaggi resi fluidi. Misurando ogni fotogramma sono usciti: telecamera che partiva e si fermava a velocità piena, mano a velocità costante con un salto di 0,1 blocchi alla fine, nero con gli spigoli, un secondo di immobilità, sfera che in prima persona sobbalzava per un fotogramma al rientro, shader creati a metà film. Tutti corretti; durata quasi uguale (2,6 s). Dettagli in `CLAUDE.md`.

**Stato precedente 0.168.0**: consegnata, codice su GitHub. Avviata con `runClient` il 27/12/2026 perché l'utente la provi: attendere le sue osservazioni. File: `GojoShotFx`, `GuardFx`, `BGAnimations`, `AnimationSystem`, `GojoShotSystem` (tempi), `AutoTest`, `anims_gojo.py`, clip `gojo_u3_*`. Provata in gioco (`gojoc`, ultimate): misura in `back,first,up`, foto in `back,front`, `hurt` (intoccabile fino al tick 72, poi annullata) e `tap`. Resta, solo la prima volta dopo l'avvio, un fotogramma lento (~40 ms) quando parte l'onda d'urto. **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

27/12/2026, nessuna modifica alla mod: 0.168.0 scaricata da GitHub su richiesta dell'utente e compilata qui senza errori (il jar della CI era ancora quello della 0.167.0); zip in `releases/`. Non avviata in questa sessione.

27/12/2026, sessione successiva, nessuna modifica alla mod: 0.168.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

0.169 (**Muichiro**, quarto personaggio, richiesta dell'utente con due sue immagini; il nome l'ha scelto Claude): **solo l'aspetto**, niente mosse. Richieste dell'utente, in ordine: capelli lunghi e haori bianco con la fisica (haori "animato ma non troppo"), ciuffo bianco, cicatrici precise, bocca sì e naso no; **spada eliminata**; viso rifatto; provati e scartati la coda alta (`STYLE = "tail"`) e i capelli corti a punte (`"spiky"`), scelti i capelli sciolti della prima immagine (`"long"`), punte sempre verde acqua; **braccia nello stile di Akaza e Gojo** (i blocchi di Gojo), petto liscio, pantaloni della prima versione (quelli a blocchi di Gojo rifiutati), **testa a cubo** (quella con il mento modellato rifiutata).

0.170 (**Muichiro**, richiesta dell'utente: "meno fisica realistica per i vestiti e capelli"): `MuichiroCloth` più calma: `CARRY` 0,78 / `LIFT` 0,92 (erano 0,45 / 0,75), vento e vortici a `WIND` 0,35, richiamo alla forma da fermo `SHAPE` 0,014 (haori) e `KEEP` 0,016 (capelli: radice con la testa, punte con la schiena), smorzamento `DAMP` 5. Con solo vento, trascinamento e smorzamento i capelli non cambiavano quasi: serve `KEEP`. Il test scrive anche `sway:` = distanza media dalla forma da fermo.

0.171 (**Muichiro**, richiesta dell'utente con due sue immagini: la katana): spada e fodero come due pezzi separati, appesi al bacino sul **fianco sinistro** (prima aveva detto destra, poi ha corretto), spada **chiusa nel fodero**: la sfodererà con le M1, quando l'utente le chiederà. Poi: "spada più lunga e verde meno acceso", "ancora più lunga, e messa poco più in alto" (`LONG` 14,6 → 19,4 → 24; y 12,4 → 13,6). Il haori resta sotto il fodero (`strap`). Errori corretti: `hip` scritto a righe (il gioco non leggeva più haori e capelli: ora 12 numeri di fila); fodero dentro la scatola della coscia (il bordo del haori si arricciava).

0.172 (**Muichiro**, richiesta dell'utente: "spada ancora più lunga"): `LONG` 24 → 30, fodero 30,6, impugnatura 8,7; inclinazione 20° → 16° e curva più dolce, così la punta resta sopra il terreno.

0.173 (**Muichiro**, richiesta dell'utente con "Video Project 30.mp4" e un'immagine): quattro M1 con la katana. Seconda = taglio orizzontale da sinistra a destra al posto del calcio; effetti copiati dal video; tagli per terra in tutte tranne la seconda. Scelte di Claude, da confermare: tempi della catena, danni per colpo, movimento con cui sfodera e rinfodera, la quarta che spinge senza buttare a terra (come nel video), effetti ridotti in prima persona (altrimenti riempivano lo schermo).

0.174 (**Muichiro**, richieste dell'utente, la guardia con tre foto una dopo l'altra: vale la terza): tolti tutti gli effetti arancioni e rossi, piccola scintilla gialla sul colpo; spadata alla fine del dash avanti se tocca qualcuno; parata; quarta M1 che butta a terra. Scelte di Claude, da confermare: direzione della spadata (dal basso a sinistra all'alto a destra), danno e stordimento uguali al pugno del dash degli altri, distanza del lancio (circa 6 blocchi), schianto di sola polvere.

0.175 (**Muichiro**, richiesta dell'utente: il dash avanti che tocca un bersaglio copiato da un suo video di The Hinokami Chronicles 2): tuffo, taglio a giro intero bianco e poi verde, attimo fermi insieme, bersaglio sbalzato indietro. Scelte di Claude, da confermare: scintilla gialla piccola al posto della stella arancione del video (l'utente aveva tolto l'arancione), distanza dello sbalzo (~1,2 blocchi), danno e stordimento come prima. Corretto anche il blocco dell'immagine al primo uso degli effetti (shader letto prima).

0.176 (**Muichiro**, richiesta dell'utente: colpo e reazione del bersaglio nello stesso momento, soprattutto quarta M1 e dash). Causa: la reazione partiva quando la notizia del colpo tornava dal server, 1-2 tick dopo la lama. Ora il server decide 3 tick prima e i client mostrano tutto al contatto della lama. Un primo tentativo che partiva solo a inizio tick era in anticipo di mezzo tick nel dash: scartato. Tolto anche il fermo dei due nel dash (6 tick, copiato dal video): l'utente non vuole che il bersaglio si blocchi; ora è sbalzato al contatto, senza pause.

0.177 (**Muichiro**, richiesta dell'utente): quarta M1 = taglio diagonale dall'alto a sinistra al basso a destra.

Prova rifiutata dopo la 0.177 (**Muichiro**, nessuna versione consegnata): l'utente aveva chiesto un modello più realistico, poi capelli corti bianchi a punte, occhi nuovi e niente bocca; dopo averli chiesti ha voluto prima il corpo e poi anche la testa "come prima". L'aspetto resta quindi quello della 0.177. Il lavoro è nel tag git locale `muichiro-testa-bianca` (testa: `tools/muichirosculpt.py`; corpo realistico: `tools/muichirosculpt_corpo.py`, mai portato nel gioco); riprenderlo solo se l'utente lo chiede.

0.186 (**Gojo**, richiesta dell'utente dopo aver provato la 0.185): nella **parata** la testa segue di nuovo lo sguardo, come prima della 0.185. Il resto della 0.185 "va bene".

0.187 (**Muichiro**, richiesta dell'utente con tre foto): cappello di paglia nero a cono, fatto con Blockbench e inclinato in avanti come nelle foto; occhi un po' più vicini e nello stile di Gojo (quadretti), sempre verdi; capelli lasciati quelli della 0.180. Poi cappello **un po' più grande** (richiesta dell'utente, prima della consegna): `WIDE` 9,4 → 10,6, `HIGH` 4,9 → 5,5. Provata e scartata: cicatrice di traverso più in basso (sembrava una bocca).

0.188 (**X dell'ultimate di Gojo, Sfera blu**, richiesta dell'utente da due video e un'immagine): mani del video più veloci, piccola sfera tra le mani, passaggio fluido al braccio teso, sfera enorme a 5 blocchi che attira tutto, X di nuovo per farla esplodere. Correzioni dell'utente durante il lavoro: sfera **tridimensionale** (la prima era un disegno piatto), con **nucleo bianco e azzurro ben visibili e Fresnel** (una versione con gusci blu scuro copriva il nucleo: rifiutata), poi approvata; **tolto lo schermo azzurro** per chi è vicino; nastri azzurri e neri e onda d'urto **rifatti** perché somigliavano troppo a quelli di Akaza.

0.189 (**Sfera blu**, richieste dell'utente dopo averla provata): sfera a 7 blocchi e attrazione a 7 (10 dentro il dominio, senza blocchi che volano), nastri azzurri e neri da ogni direzione a caso, schermo azzurro solo per chi è entro 2 blocchi dalla superficie della sfera e mai per chi fa la mossa.

0.190 (**G dell'ultimate di Gojo, Sfera viola**, richiesta dell'utente dal suo "Purple.mp4" in 3 fasi): mani unite, sfera blu a sinistra e rossa a destra che si avvicinano, fusione in una gigantesca sfera viola che lo segue, sparo (dopo 2 s o con G), 80 % di danno, gambe che restano se il colpo uccide. Corretti durante le prove: la mano destra non toccava il braccio sinistro; le gambe non morivano (l'ultimo colpo era annullato da `safe`); la sfera che si rimpicciolisce passava sopra le teste; nuvole disegnate sopra il vortice; taglio piatto sul golem.

0.191 (**Sfera viola**, richieste dell'utente dopo averla provata): sfere che partono dopo 0,2 s, a velocità costante, e si fondono prima (0,7 s invece di 1,05); braccia orizzontali nella fase 1, mano destra a metà del braccio sinistro nella fase 2; viola subito nella posizione finale, crescita in 0,75 s, vortice 3,5 volte più veloce, sparo dopo 1 s, 65 blocchi prima di rimpicciolirsi.

0.192 (**Sfera viola**, richieste dell'utente): le due sfere partono dopo 0,4 s, più lente ma sempre più veloci avvicinandosi; transizione con il braccio sinistro che si alza (mano verso l'alto) e poi si abbassa disteso in avanti mentre la mano destra gli si appoggia a metà.

0.193 (**Sfera viola**, richiesta dell'utente): accelerazione più alta delle due sfere (da 0,4 a 6,5 blocchi al secondo; prima da 0,5 a 4,3), stessa durata.

0.194 (richieste dell'utente). **Sfera viola**: scie, linee e puntini della rossa e della blu solo mentre accelerano; crescita in 20 tick invece di 15; braccia al passo delle sfere (stessa curva). **Sfera blu (X)**: ora ha il disegno della viola in azzurro, piena e con un nucleo bianco più grande; quella di prima è nel tag git `sfera-blu-prima`. "Dello stesso colore della sfera blu" è stato inteso come colore della sfera, con il nucleo bianco: detto all'utente. Prima tinta più scura della vecchia, schiarita misurandola.

0.195 (**Sfera rossa della C**, normale e dell'ultimate, richiesta dell'utente): disegno della sfera viola in rosso, senza nucleo bianco; grandezza, effetti attorno e velocità di rotazione di prima. Quella vecchia è nel tag git `sfera-rossa-prima`.

0.196 (richieste dell'utente). **Sfera viola**: partenza a 0,15 s, fulmini solo da vicino, schermo che trema leggermente entro 10 blocchi (dalla superficie) mentre vola, ricarica 35 s. **Sfera blu**: a 10 blocchi, attira da 10 (15 nel dominio), sempre più forte avvicinandosi.

0.197 (richieste dell'utente). Le sfere viola e blu attraversano blocchi e terreno senza romperli, ma mai la parete di un dominio (da dentro o da fuori). La viola fa tremare lo schermo entro 10 blocchi anche prima dello sparo, a Gojo molto meno.

0.198 (richiesta dell'utente): tre gamerule. `shortCooldowns` (ogni ricarica un secondo), `noUltimateAnimation` (ultimate senza animazione), `ultimateType` (`none` = barra chiusa da lucchetto e catene; `onlyHeal` = cura e basta; `normal`, anche con durata 60-100 secondi o `infinite`, che finisce ripremendo il tasto). Scelte di Claude, l'utente può volerle diverse: il secondo si conta dalla fine della mossa; vale anche per lo scatto; `normal` senza numero dura 75 secondi come prima; senza animazione Gojo cura e spinge via lo stesso; l'ultimate infinita non si spegne durante una mossa né nel primo secondo; passando a `none` o `onlyHeal` quella attiva finisce; il dominio di Gojo resta una volta sola per ultimate anche se è infinita.

0.238 (**ultimate di Gojo**, richieste dell'utente): tenuto l'ease-out ma più fluido: parte alla velocità del movimento lineare della 0.235 e frena senza scalini; la fase successiva comincia 0,65 s dopo che la telecamera si è fermata; nel suo film la colonna non si restringe più (gli altri la vedono ancora chiudersi) e da dentro la colonna lo sfondo è tutto bianco; tremolio che cresce e finisce più forte (4,8° invece di 2,75°, solo nel suo film: per gli altri la forza è quella di prima). Il film dura 1 s in più, perché con quella velocità iniziale serve più tempo per frenare. File: `GojoHonoredSystem` (tempi), `GojoHonoredFx` (`glide`, `shake`, `felt`, `shut`, `heart`), `anims_gojo.py`, `gojo_ult.json`, `gojo_ult_self.json`, `AutoTest`. Gif: `releases/confronto-telecamera-colonna-2.gif` (solo in locale).

**Stato precedente 0.238.0**: consegnata, codice su GitHub. Provato in gioco: `gojoult` con `film` (posizione della telecamera a ogni tick) e `outside`. Non provato: muri vicini, due giocatori veri; voce non ascoltata (parte sempre a `VIDEO`, come prima). Prossimo passo: osservazioni dell'utente.

29/12/2026, sessione successiva, nessuna modifica alla mod: 0.238.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

29/12/2026 (**Z dell'ultimate di Gojo, fase 4**, richiesta dell'utente; mod non cambiata, ancora 0.238.0): fase 4 attuale salvata nel tag git `dominio-fase4-0.238`; seconda versione nel tag `dominio-fase4-fermo`: nel passaggio da Gojo all'avversario, l'avversario non entra più da destra scivolando a sinistra e ingrandendosi, ma emerge dalla macchia bianca già nel posto e nella grandezza finali e resta fermo fino al taglio da dietro. Cambiano solo `GojoVoidFx` (`FOE` a una sola riga, velo bianco `veil`) e `gojo_film.fsh` (`white`, macchia centrata su di lui); linee, luci, tempi e resto della fase 4 uguali. Confronto: `releases/confronto-fase4-avversario-fermo.gif` (solo in locale). Provate in gioco tutte e due con `gojovoid`, caso nuovo `shots` (uno scatto a tick, avversario husk). Non provata: con un giocatore vero come avversario. **Non era quello che voleva l'utente**: il passaggio deve restare quello della vecchia.

Seconda proposta (tag `dominio-fase4-fermo-2`, mod non cambiata): passaggio identico alla vecchia (entra da destra nella macchia bianca); tolto solo il fluttuare **dopo** il cambio di inquadratura: `FOE` si ferma al fotogramma 95 (`.852, .37, 6.5`) insieme allo sfondo, e nello shader si fermano anche le luci strappate (`slide`). Prima scivolava a sinistra e si ingrandiva fino al 137. Misurato in gioco (`shots`): fermo entro 1 pixel, prima circa 140. Confronto: `releases/confronto-fase4-avversario-fermo-2.gif` (solo in locale). **Scelta dell'utente dopo il confronto: "tieni la vecchia"**; le due proposte sono scartate, la mod resta la 0.238.0.

29/12/2026: l'utente ha diviso la fase 4 del dominio in **sottofase 1** (Gojo, telecamera che si allontana, passaggio all'avversario) e **sottofase 2** (avversario da dietro, lampo bianco, buco nero); confine = `CUT` 136. Solo nomi, mod non cambiata. Provata la 0.238.0 con `runClient`: nessun crash.

29/12/2026 (**dominio di Gojo, fase 4, sottofase 1, punto 3**, richiesta dell'utente; mod non cambiata, ancora 0.238.0): terza proposta, tag `dominio-fase4-camera`: a scivolare e zoomare è la telecamera. Fino al fotogramma 91 uguale alla vecchia; poi avversario, linee, luci e macchia bianca si muovono insieme (`GojoVoidFx.foe` e `glided` in `gojo_film.fsh`: stessi numeri, cambiarli insieme), rallentando fino al 136, e lui finisce dove finiva prima. "Verso sinistra" inteso come verso dello spostamento a schermo, quello di prima. Provata in gioco (`shots`, husk). Confronto: `releases/confronto-fase4-telecamera.gif` (solo in locale).

Poi, su richiesta dell'utente, la stessa con in più uno **zoom lento sull'avversario** dopo lo scivolamento, fino alla fine della sottofase 1: tag `dominio-fase4-camera-zoom` (comincia piano al fotogramma 104, costante dal 116 al taglio 136; inquadratura da 4,8 a 3,65 blocchi, valore scelto da Claude). Provata in gioco (`shots`, husk). Confronto con la vecchia: `releases/confronto-fase4-telecamera-zoom.gif` (solo in locale). Provato e tolto dall'utente (non riproporlo): spostamento lento della telecamera insieme allo zoom per portare l'avversario al centro. **Scelta dell'utente dopo il confronto: "tieni la vecchia"**: scartate tutte le proposte sul punto 3, la mod resta la 0.238.0. Prossimo passo: le sue prossime richieste.

29/12/2026 (**dominio di Gojo, fase 4, cambio di inquadratura più fluido**, richiesta dell'utente): proposta nel tag `dominio-fase4-fluida` (`GojoVoidFx.soft` = uscita di Gojo ed entrata dell'avversario senza gradini di velocità; in `gojo_film.fsh` nuvole, linee e luci sfumano invece di essere sostituite al fotogramma 73, la macchia bianca entra da destra e cambia forma di continuo, linee da ventaglio a parallele poco alla volta). Dopo il cambio l'avversario si muove come nella vecchia. Misura: differenza massima tra due tick vicini da 45 a 24 (il massimo che resta è a 218-219, quando le linee si riaprono a ventaglio). Il puntino bianco dei tick 223-230 c'è anche nella vecchia. Provata in gioco (`shots`, husk). Confronto: `releases/confronto-fase4-cambio-fluido.gif` (solo in locale). **Scelta dell'utente: "quella nuova"**: messa nella mod.

**Stato 0.239.0**: consegnata con il cambio di inquadratura fluido (`GojoVoidFx.java`, `gojo_film.fsh`; caso di test `shots` in `AutoTest`). Provato in gioco: `gojovoid` con `shots` contro un husk, sugli stessi sorgenti. Non provato: un giocatore vero al posto del mob, barriera vuota (`alone`). Prossimo passo: le osservazioni dell'utente.

29/12/2026, nessuna modifica alla mod: 0.239.0 scaricata da GitHub su richiesta dell'utente (jar della CI di `89df7662`, risorse uguali ai sorgenti); zip in `releases/`, cartella del progetto allineata. Non avviata in questa sessione.

29/12/2026, sessione successiva, nessuna modifica alla mod: 0.239.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

**Stato attuale 0.250.0 (30/12/2026)**: dominio di Gojo, fase 4, sottofase 2: tremolio 1,3 volte più ampio, richiesta dell'utente ("poco più intenso"; il valore è scelto da Claude). File: `GojoVoidFx.java` (`HARDER`). Provata in gioco (`gojovoid`, `shots`, husk): spostamento del corpo circa +25 %, sottofase 1 e finale uguali. Attenzione nei confronti: due registrazioni di `shots` possono essere sfasate di un tick, allinearle prima di giudicare. Confronto: `releases/confronto-fase4-tremolio.gif` (solo in locale, vecchia a sinistra). **Non provati**: un giocatore vero come avversario, barriera vuota. Prossimo passo: le osservazioni dell'utente.

**Stato precedente 0.249.0 (30/12/2026)**: dominio di Gojo, fase 4: tolto solo lo spostamento in diagonale dell'avversario, l'ingrandimento resta (richiesta dell'utente dopo aver scartato la 0.247). File: `GojoVoidFx.java` (`FOE`). Provata in gioco (`gojovoid`, `shots`, husk): dopo l'entrata il centro del corpo resta entro 1 pixel su 854x480 (prima 14 a sinistra e 7,5 tra su e giù), altezza da 167 a 194 pixel come nella vecchia. Confronto: `releases/confronto-fase4-avversario-solo-ingrandimento.gif` (solo in locale, vecchia a sinistra). **Non provati**: un giocatore vero come avversario, barriera vuota. **Scelta dell'utente dopo il confronto: "tieni la nuova".**

**Stato precedente 0.248.0 (30/12/2026)**: dominio di Gojo, fase 4 rimessa com'era nella 0.246 (scelta dell'utente dopo il confronto: "torna alla vecchia"). `GojoVoidFx.java` ripreso dal tag `dominio-fase4-0.246`: i sorgenti in `src` sono identici alla 0.246.0, compilata, non riavviata. Versione scartata nel tag `dominio-fase4-fermo-3`.

**Stato precedente 0.247.0 (30/12/2026, scartata)**: dominio di Gojo, fase 4: tolto il leggero movimento in diagonale dell'avversario segnalato dall'utente con `Error.mp4`. Causa: arrivato al suo posto (fotogramma 104) l'inquadratura continuava a scorrere a sinistra, a salire e a stringersi fino al taglio (`FOE`, chiavi 116 e 137, tolte). File: `GojoVoidFx.java`. Provata in gioco (`gojovoid`, caso `shots`, husk), uno scatto a tick, vecchia e nuova: entrata uguale, poi fermo al pixel per 20 tick (prima circa 20 pixel in su e a sinistra su 854x480); sfondo uguale. Restando fermo non cresce più nemmeno di grandezza (prima circa il 15 % in quel tratto): detto all'utente. Confronto: `releases/confronto-fase4-avversario-senza-diagonale.gif` (solo in locale, vecchia a sinistra). Vecchia versione: tag `dominio-fase4-0.246`. **Non provati**: un giocatore vero come avversario, barriera vuota. Prossimo passo: la scelta dell'utente dopo il confronto.

**Stato precedente 0.246.0 (30/12/2026)**, quattro richieste dell'utente su Genos:
1. **Raffica della Z** ("un po' storta e non ha molto senso"). Causa: a ogni pugno tutto il corpo ruotava di 40° piegato in avanti, quindi cadeva di lato, e tra un pugno e l'altro le braccia si aprivano come ali. Ora corpo dritto, ruota solo il petto, nove pugni alternati ogni 3 tick, braccia accese dal lato della loro spalla. Tempi e finale uguali. La vecchia: tag `z-genos-0.245`.
2. **Volo**: fermo a mezz'aria senza tasti, sprint steso a 1,45 blocchi a tick, passaggi graduali. Prima andava sempre avanti da solo.
3. **Salto + C**: sale a 2 blocchi e resta fermo lì con i propulsori di schiena e gambe, visuale libera, poi scende.
4. **Danni**: Z 17, X 12, C 15, G 20. Scelte di Claude da confermare: fiammata del volo 12 (prima 25), seguito della Z con X rimasto a 12 in più.

Provato in gioco (`genos`, casi `z`, `f`, `c`, contro husk): le viste sono elencate in `CLAUDE.md`. **Non provati**: due giocatori veri, server dedicato, acqua, dentro un dominio.

30/12/2026, sessione successiva, nessuna modifica alla mod: su un PC fermo alla 0.239.0 è stata prima ricompilata e avviata quella; poi il progetto è stato portato alla 0.246.0 da GitHub, ricompilato (`gradlew.bat build` riuscito) e avviato con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare. **A inizio sessione fare `git fetch`**: senza, `git status` dice "allineato" anche quando su GitHub ci sono versioni nuove.

30/12/2026, sessione successiva, nessuna modifica alla mod: 0.246.0 ricompilata di nuovo (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: si avvia senza crash. Su questo PC gli zip in `releases/` si fermano alla 0.239.0 (il jar della 0.246.0 è in `build/libs/`). Osservazioni dell'utente da aspettare.

**Stato precedente 0.245.0 (30/12/2026)**: X dell'ultimate di Genos: la scena al rallentatore la vede anche il giocatore colpito. Provata in prima persona, in terza da dietro e con un muro alle spalle, facendo subire la mossa da un husk; film di chi esegue e interruzione rifatti. **Non provata** tra due giocatori veri.

30/12/2026, sessione successiva, nessuna modifica alla mod: 0.245.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

**Stato precedente 0.244.0 (30/12/2026)**: X dell'ultimate di Genos, colpo a vuoto rifatto dal "Video Project 39.mp4" e audio diviso in due (volo dal tasto, calcio dal colpo). Durante il lavoro l'utente ha segnalato che l'animazione a vuoto andava a scatti: la clip ricominciava da capo al lancio, le pose restavano ferme e cambiavano in 2 tick, frenata brusca, fiamma che cambiava forma di colpo. Corretto e misurato (velocità massima degli arti nei cambi di posa da 2,2 a 0,8 blocchi a tick, frenata regolare 1,7 → 0).
Provata in gioco (`genos`, caso `ux`): a vuoto dalla visuale normale, di lato, in prima persona, contro un muro, su e giù da un rialzo di 3 blocchi, bersaglio a 32 blocchi incontrato in volo; a segno: film, subita dal giocatore, interrotta prima del lancio (danni uguali alla 0.243: 236 su 400). **Non provati**: due giocatori veri, acqua, burroni, dentro un dominio, vista `missnight`; audio non ascoltati (solo che partono e cambiano al tick giusto).

**Stato precedente 0.243.0 (30/12/2026)**: X dell'ultimate di Genos, calcio in testa al rallentatore e presa con le gambe al collo, dal "Video Project 38.mp4" e dall'audio dell'utente. Corretta due volte dall'utente durante il lavoro: lo schianto va **all'indietro**, non in avanti; poi un suo disegno del percorso (dritto rasoterra, arco che sale tornando indietro, giù in verticale), seguito alla lettera.
Provata in gioco (`genos`, caso `ux`): film, di lato, da vicino, prima persona, a vuoto, di corsa, di lato in corsa, a 3 blocchi, muro dietro al bersaglio, dentro una casa bassa, sotto una tettoia, gradino, buca, enderman, uccisione, stordimento prima del lancio, notte, giocatore che la subisce; X normale rieseguita una volta (caso `x`, vista `struck`). Danni misurati su un husk da 400: 236. Difetto trovato e corretto: la protezione dei due annullava anche i danni della mossa. **Non provati**: due giocatori veri, dentro un dominio; audio non ascoltato (solo che parte, dura e si ferma quando deve). Limite noto: un enderman può schivare lo schianto teletrasportandosi. In prima persona, per qualche tick della capriola, il corpo del bersaglio copre la vista.

**Stato precedente 0.242.0**: aggiunta la G dell'ultimate di Genos, la fornace (video "Video Project 37.mp4" e audio dell'utente): fiammata a cono lunga 70 blocchi, larga 14 alla bocca e 84 in fondo. Protocollo di rete 60. Provato in gioco (`genos`, caso `ug`, tutte le viste): tempi, audio, danno ai bordi, muro, collina, mira che gira, uccisione, stordimento, mossa subita, prima persona, circa 60 fps. **Non provata tra due giocatori veri né dentro un dominio di Gojo.**
Trovato e corretto durante le prove: durante il film il server non riceveva lo sguardo e il fuoco partiva nella direzione di prima (`PosRot` in `GenosFurnaceFx`).
Rifiutati dall'utente: guscio rosso in aria, cono riconoscibile, nebbia a terra (rossa e arancione/nera/bianca), tornado di fuoco dietro Genos. Rimasti dietro di lui: ventaglio di fiamme, getti, anelli, crepe infuocate.

30/12/2026, sessione successiva, nessuna modifica alla mod: 0.242.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

**Stato 0.241.0**: raggio della C dell'ultimate di Genos rifatto come laser di plasma tridimensionale con punte lungo i bordi ; **non si può più puntare verso terra** (richiesta dell'utente). Protocollo di rete 59 invariato. Provato in gioco (`genos`, caso `uc`: di lato, muro, muro a meno di un blocco, sguardo in basso e in alto, prima e terza persona, mira che gira, chi è colpito, uccisione, stordimento, scia): shader caricato, nessun errore. **Non provato tra due giocatori veri**, su terreno irregolare e dentro un dominio.
Visto una sola volta: in uno scatto (`trail` 114) mancavano per un fotogramma tutti gli effetti di Genos; non riprodotto in 84 scatti di fila e 1576 fotogrammi registrati, causa sconosciuta. Se ricapita, partire da `GenosFx.onRender` e `GenosFire.end`.
Rifiutati dall'utente: raggio piatto ("troppo 2D"), raggio tridimensionale a fiammata ("sembra troppo un raggio di fuoco"), bordi del tutto dritti. Scartate durante le prove: punte piene (sembravano corna), stella della bocca dentro il tubo (macchia grigia in terza persona), bagliore pieno visto lungo il raggio (disco giallo piatto).

30/12/2026, sessione successiva, nessuna modifica alla mod: 0.241.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

0.236-0.237 (**ultimate di Gojo**, richieste dell'utente): cambio di inquadratura durante la colonna in ease-out ripido, con frenata drastica appena fuori dalla colonna (la 0.236 era in ease-in: l'utente aveva sbagliato parola), e posizione finale un po' più lontana (29,5 blocchi invece di 25,3). File: `GojoHonoredFx.java` (`shot`), `gojo_column.fsh` (impulso bianco attenuato da vicino). Quello di prima: tag git `inquadratura-colonna-0.235`. Gif di confronto: `releases/confronto-telecamera-colonna.gif` (solo su questo PC).

**Stato precedente 0.237.0**: consegnata, codice su GitHub. Provato in gioco: `gojoult` con `film`. Non provato: con muri vicini (lì la telecamera si accorcia da sola, come prima). L'utente ha tenuto l'ease-out, da rendere più fluido (0.238).

0.235 (**ultimate di Gojo**, richiesta dell'utente con una descrizione dettagliata): colonna azzurra rifatta come cilindro pieno di energia, con vortice, fulmini, puntini, impulsi e luce a terra. Quella di prima: tag git `colonna-0.234`. Mandate due gif di confronto (vecchia a sinistra, nuova a destra), da fuori e dal film di Gojo: `releases/confronto-colonna-esterno.gif`, `releases/confronto-colonna-film.gif` (solo su questo PC).
File: `GojoColumnFx.java` e shader `gojo_column.*` nuovi; `GojoHonoredFx.java` (`pillar`, `low`, `beam`, `bolt`; tolti `hoops`, il vecchio `beam`, le scintille verticali); `AutoTest.java` (casi `column`, `tour`, `film`).
Corretto durante le prove: riflessi lilla, cima grigia, cima che dal basso sembrava una cupola solida o aveva due corna ai lati, bianco grigiastro mentre la telecamera esce dalla colonna.

**Stato precedente 0.235.0**: consegnata, codice su GitHub. Provati in gioco: `gojoult` con `column`, `tour`, `film`. Non provati: due giocatori veri, terreno irregolare o edifici davanti alla colonna, di notte, prestazioni su PC lenti. **Scelta dell'utente dopo il confronto: "tieni la nuova"**, non cambiarla. Alla prossima versione si può togliere il tipo 7 (colonna vecchia, non più usato) da `gojo_honored.fsh`.

0.234 (**Genos**, attivazione dell'ultimate, richiesta dell'utente con "Video Project 31.mp4" e una foto): film di 8,6 s senza la scena dell'altro personaggio, posa sospesa con fulmini e propulsori delle spalle, pestata con piccola onda d'urto; terreno bruciato; aura di fuoco, piccoli fulmini e fiamme sulle braccia finché dura. Durante il lavoro l'utente ha chiesto in più una nebbia rossastra su tutto il pavimento, da Genos fino a 10 blocchi, **lasciando** anche il fumo dietro di lui.

File: `GenosUltSystem`, `GenosUltFx` (nuovi), `SrUltimateSystem` (ramo di Genos, barra), `CharacterType.ultimate`, `CombatAction.GENOS_ULT`, `FighterSkin` (pezzi `FIN`), `GenosFire` e `ge_fire.fsh` (tipi 24-27), `GenosShotFx` (`Scar.kind`, `stays`), `GenosFx`, `GenosHand.ULT`, `UltimateHud`, `CombatHud`, `AkazaFx.onBarrage`, clip `ge_ult`, modello Genos (`GEN.thrusters`), `AutoTest.genosU/genosBar`. Protocollo di rete 58.

Provati e tolti: telecamera tra le gambe come nel video (le cosce a blocchi coprono le braccia), zolle spaccate di Epic Fight (coprivano la bruciatura e la visuale), pinne delle spalle legate al braccio (si piegavano con lui). Scelte di Claude da confermare: percentuali della barra uguali agli altri (M1 1 %, l'ultima 2 %, Z e X 4 %, C e G 5 %), nessuna cura, nessun danno a chi è vicino, suoni di Minecraft al posto dell'audio del video, sottotitolo "Mi serve più velocità!", nero a terra per 75 s.

**Stato 0.234.0**: consegnata, codice su GitHub. Provati in gioco: `u` (`film`, `side` no, `front`, `first`, `walls`, `near`, tutte le `aura*`), `bar` (percentuali giuste; le quattro abilità colpiscono anche con l'ultimate attiva), `gojopush` (la spinta di Gojo usa lo stesso codice). Non provati: due giocatori veri, terreno molto irregolare, l'attivazione di Akaza (il suo ramo non è cambiato). Prossimo passo: osservazioni dell'utente.

0.233 (**Genos**, salto + X, richiesta dell'utente): vola 7 secondi a 6 blocchi d'altezza dove guarda il giocatore; X di nuovo o lo scadere del tempo = la fiammata della prima mossa, dove guarda il giocatore. Durante il lavoro l'utente ha chiesto un volo più veloce: da 12 a 19 blocchi al secondo; e, dopo la fiammata, una capriola all'indietro per il rinculo prima di tornare a terra (prima scendeva piano).

Scelte di Claude, l'utente può volerle diverse: danno 25 % a tutti quelli nel cono, ricarica 18 s in comune con la X da terra, colpito in volo la mossa finisce, intoccabile solo durante la fiammata, rallenta se guarda molto in basso.

File: `GenosFlySystem`, `GenosFlyFx` (nuovi), `GenosBlazeFx` (fiammata in ogni direzione), `GenosGrabSystem`, `GenosGrabFx`, `GenosFx`, `GenosHand`, `AkazaFx`, `BGAnimations`, `CombatAction`, `ClientCombatController`, `ShoulderCam`, `CineCam`, `CombatHud`, `NetworkManager` (protocollo 57), `CombatConfig`, `anims_genos_m1.py`, `genos_ik.py`, clip `ge_fly*`, `AutoTest`.

**Stato 0.233.0**: consegnata, codice su GitHub. Provata in gioco: `f` (tutte le viste; `front` è inquadrata male, guardare `side`), `z` (`film`), `x` (`view`). Non provati: due giocatori veri. Prossimo passo: osservazioni dell'utente.

0.232 (**Genos**, Z, richiesta dell'utente con un suo video): dopo il pugno che scaglia via non gira più attorno al nemico: subito propulsione e fiammata. Dopo la fiammata, premendo X: il braccio destro afferra il nemico per il collo, Genos lo raggiunge, il braccio si riattacca, giri su se stesso e lancio. Z di prima: tag git `z-genos-0.231`.

Corretto dall'utente: in una prima versione il braccio sostituiva la fiammata; la mossa 1 deve farsi sempre tutta e il braccio viene dopo.

Scelte di Claude, l'utente può volerle diverse: danno del seguito 12 % in più, tasto valido dalla fiammata per circa 1,8 s, lancio a 14 blocchi, durata dei giri 1,4 s, nessuna ricarica consumata alla X.

Corretto durante le prove: a volte il nemico finiva dietro un muro sottile durante la raffica (difetto già presente prima, anche nella X); scoppio del lancio che spuntava oltre il muro; inquadratura del braccio troppo lontana.

File: `GenosHurl`, `GenosHurlFx` (nuovi), `GenosBlazeSystem`, `GenosBlazeFx`, `GenosRushSystem`, `GenosGrabSystem`, `GenosGrabFx`, `GenosFx`, `GenosHand`, `CineCam`, `CombatHud`, `ClientCombatController`, `NetworkManager` (protocollo 56), `CombatConfig`, `anims_genos_hurl.py` (nuovo), `anims_genos_m1.py`, `genos_ik.py`, clip `ge_s1_blaze*`, `ge_s1_hurl*`, `AutoTest`.

**Stato precedente 0.232.0**: consegnata, codice su GitHub. Provata in gioco: `z` (`film,hole,kill,miss,struck,hurtlate` e tutte le `arm*` tranne `armside,armback,armfront,armtight`) e `x` (`wall,view`). Non provati: due giocatori veri. Prossimo passo: osservazioni dell'utente.

0.231 (**Genos**, G, richiesta dell'utente): mentre sale fa un giro completo su se stesso e arretra di 3 blocchi; poi cade dove guarda il giocatore, non più sul nemico scelto dalla mossa. G di prima: tag git `g-genos-0.230`.

Scelte di Claude, l'utente può volerle diverse: giro attorno all'asse verticale (non una capriola), 3 blocchi indietro, sospeso in cima circa 0,8 s per mirare (0,3 s in più), cerchio arancione a terra visto solo da lui, sguardo che in salita resta da solo su ciò che guardava da terra, distanza massima 16 blocchi, nessun aiuto alla mira in cima.

Corretto durante le prove: quando il server riposizionava il giocatore gli azzerava l'inclinazione dello sguardo; telecamera sotto terra guardando vicino; Genos tagliato fuori dall'immagine nella picchiata; schianto tra due muri con la telecamera addosso al nemico.

File: `GenosDropSystem`, `GenosDropFx`, `GenosFx`, `GenosHand`, `CineCam`, `NetworkManager` (protocollo 55), `anims_genos_m1.py`, `genos_ik.py`, `genos_poses.py`, clip `ge_s4`, `AutoTest`.

**Stato precedente 0.231.0**: consegnata, codice su GitHub. Provata in gioco: `g` (`film,side,first,left,right,firstleft,near,far,behind,level,wall,backwall,house,roof,step,run,strafe,two,kill,hurt,struck,miss,away`). Non provati: due giocatori veri; le altre mosse di Genos (non toccate). Prossimo passo: osservazioni dell'utente.

0.230 (**Genos**, richieste dell'utente con due video): Z più lenta, calcio rotante al rallentatore, fiammata finale come un colpo solo che non dura, film a più inquadrature; nuova G: sale di 13 blocchi e scende in picchiata con un calcio. Z di prima: tag git `z-genos-0.229`.

Scelte di Claude, l'utente può volerle diverse: tempi (Z circa 9 s in tutto, G circa 3 s), inquadrature, danno della G 30 % (6 decimi a chi è vicino), ricarica 20 s / 4 s, scelta del bersaglio in cima, intoccabile in volo, si può parare.

Corretto durante le prove: in un corridoio stretto la fiammata copriva la telecamera; nella picchiata Genos usciva dall'immagine; schianto tutto bianco in prima persona (per lui e per chi è colpito); usata in corsa scivolava dopo l'atterraggio; fermato mentre si carica continuava l'animazione.

File: nuovi `combat/GenosDropSystem`, `client/fx/GenosDropFx`, `client/fx/GenosFilm`, clip `ge_s4` (con `data/`); toccati `GenosRushSystem`, `GenosBlazeSystem`, `GenosRushFx`, `GenosBlazeFx`, `GenosFx`, `GenosFire`, `ge_fire.fsh`, `GenosHand`, `CineCam`, `CharacterType`, `CombatAction`, `CombatConfig`, `SrUltimateSystem`, `CombatHud`, `AkazaFx`, `SrComboFx`, `BGAnimations`, `NetworkManager` (protocollo 54), `anims_genos_m1.py`, `genos_ik.py`, `genos_poses.py`, `AutoTest`; clip `ge_s1`, `ge_s1_victim`, `ge_s1_blaze`, `ge_s1_blazed` rifatte.

**Stato precedente 0.230.0**: consegnata, codice su GitHub. Provata in gioco: `g` (tutte le viste), `z` (`film,side,front,first,flame,tight,wall,hole,viewfirst,viewtight,run,strafe,kill,struck,miss,hurtlate`), `x` e `c` (invariate), pugno del dash. Non provati: due giocatori veri; viste `far`, `up`, `hurt` della Z. Prossimo passo: osservazioni dell'utente.

0.229 (**Genos**, Z, richiesta dell'utente con video e foto): dopo la raffica, in automatico: destro che scaglia a 7 blocchi, rotazione su se stesso lungo una mezzaluna fino alle spalle del nemico, calcio destro rotante (10 blocchi), spinta dei propulsori, fiammata a cono con le mani unite (12 blocchi) e scia bruciata. Sostituisce il montante e la Z premuta di nuovo della 0.226 (tag git `z-genos-prima`). Corretto durante le prove: fiamma troppo bianca, lingue di fuoco che sembravano disegni separati, inquadratura troppo stretta, tinta rossa sul giocatore colpito.

Scelte di Claude, l'utente può volerle diverse: danno totale 33 % (era 25 + 8), tempi (4,6 s dal pugno alla fine), 5 giri, fiamma lunga 14 blocchi per 1 secondo, che colpisce solo il bersaglio, intoccabili durante la sequenza, scia per 30 s senza cambiare i blocchi.

File: nuovi `combat/GenosBlazeSystem`, `client/fx/GenosBlazeFx`, clip `ge_s1_blaze`, `ge_s1_blazed` (con `data/`); eliminati `GenosRiseSystem`, `GenosRiseFx`, `ge_s1_more`, `ge_s1_struck`; toccati `GenosRushSystem`, `GenosRushFx`, `GenosFx`, `GenosFire`, `ge_fire.fsh`, `GenosShotFx`, `GenosCam`, `FighterSkin`, `GenosHand`, `CineCam`, `AkazaFx`, `SrM1Fx`, `SrComboFx`, `ClientCombatController`, `GenosGrabSystem`, `CombatAction`, `CombatConfig` (solo commenti), `NetworkManager` (protocollo 53), `BGAnimations`, `anims_genos_m1.py`, `genos_ik.py`, `genos_poses.py`, `AutoTest`.

**Stato precedente 0.229.0**: consegnata, codice su GitHub. Provata in gioco: `z` (`side,first,film,viewfirst,spin,flame,flamefront,wall,hole,tight,run,strafe,kill,miss,hurt,hurtlate,struck`), `x` e `c` (`side,view,back`: invariate). Non provati: due giocatori veri; viste `far`, `up`, `front`. Con un muro subito dietro al nemico la sequenza resta raccolta in poco spazio e la fiamma è corta. Prossimo passo: osservazioni dell'utente.

0.228 (**Genos**, richieste dell'utente): pugno alla fine dello scatto in avanti, parata di Akaza, volo della X da 13 a 7 tick, terza abilità (C): braccio steso, mano aperta con cerchio arancione nel palmo, sfera di fuoco tenuta finché il tasto è premuto, lancio, bruciature nere su terreno e muri. Mentre si lavorava ha chiesto: sfera "piccolissima, grande quanto il cerchio" in mano e grande solo da lanciata; energia che si incanala nel palmo. Prime prove scartate: sfera di raggio 0,36, 0,29 e 0,16; correnti larghe e corte (sembravano fiammelle staccate). "deve essere più veloce e un po lenta" sulla X è stato letto come "è un po' lenta": da correggere se intendeva altro.

Scelte di Claude, l'utente può volerle diverse: danno 20 % (metà ai vicini), ricarica 12 s / 3 s se interrotta, carica di 1,2 s, bruciature per 30 s senza cambiare i blocchi.

File: nuovi `combat/GenosShotSystem`, `client/fx/GenosShotFx`, clip `ge_dash_punch`, `ge_s3*` (con `data/`); toccati `FighterSkin` (mano aperta), `GenosHand`, `GenosFx`, `GenosFire`, `ge_fire.fsh`, `GenosGrabSystem`, `GenosGrabFx`, `anims_genos_grab.py`, `anims_genos_m1.py`, `genos_ik.py`, `genosmodel.js` e modello esportato, `akazapreview.py`, `genosm1.py`, `BGAnimations`, `CombatAction`, `CharacterType`, `CombatConfig`, `NetworkManager` (protocollo 52), `AkazaFx`, `CombatHud`, `ShoulderCam`, `CineCam`, `AutoTest`.

**Stato precedente 0.228.0**: consegnata, codice su GitHub. Provata in gioco: `c` (`back,palm,hand,first,ground,wall,stairs,up,down,tap,hurt,struck,run,splash`), `dash` (tutte), `x` (`side,view,viewfirst,struck,wall,roof,hole,kill`). Non provati: due giocatori veri. Prossimo passo: osservazioni dell'utente.

28/12/2026, sessione successiva, nessuna modifica alla mod: cartella di questo PC portata dalla 0.220.0 alla 0.228.0, compilata (`gradlew.bat build` riuscito); zip in `releases/`, con anteprima di Genos fatta da `tools/akazapreview.py`. Non avviata.

0.227 (**Genos**, X nuova e visuale, due richieste dell'utente): X = tre colpi, braccio destro che si stacca e porta via il nemico per il collo per 15 blocchi, volo obliquo di Genos (5 blocchi in alto), incontro, braccio riattaccato, schianto a terra; il nemico si aggrappa al braccio e scalcia. Poi "sposta la visuale in modo che le mosse si vedano bene": nella Z premuta di nuovo e nella X la visuale va di fianco e torna. Scelte di Claude, l'utente può volerle diverse: danno 28 %, ricarica 18 s / 4 s a vuoto, distanza e lato della visuale.

File: nuovi `combat/GenosGrabSystem`, `client/fx/GenosGrabFx`, `client/fx/GenosCam`, `tools/efanim/anims_genos_grab.py`, clip `ge_s2*` (con `data/`); toccati `GenosRiseSystem`, `GenosRushSystem`, `GenosRiseFx`, `GenosFx`, `GenosHand`, `FighterSkin`, `CineCam`, `CharacterType`, `CombatAction`, `BGAnimations`, `SrUltimateSystem`, `CombatConfig`, `NetworkManager` (protocollo 51), `CombatHud`, `AkazaFx`, `SrComboFx`, `SrM1Fx`, `AutoTest`, `anims.py`, `genos_ik.py`, `genos_poses.py`, `genosm1.py`.

Difetti trovati e corretti nelle prove: nemico finito in cima a un muro; braccio in volo che sembrava un moncone; getti spariti con Genos fuori vista; in prima persona la visuale usciva dalla nuca; in un corridoio la visuale finiva addosso al muro.

**Stato precedente 0.227.0**: consegnata, codice su GitHub. Provata in gioco (`x`: tutte le viste elencate in CLAUDE.md; `z`: `first,more,moreback,morefirst`; `m1`: `first`). Non provati: due giocatori veri. Prossimo passo: osservazioni dell'utente.

0.226 (**Genos**, Z, due richieste dell'utente): l'ultimo pugno è un montante che butta il nemico in aria a 7 blocchi (prima lo lanciava via); premendo di nuovo Z Genos si carica, vola da lui e lo scaglia a terra con un calcio destro rotante. Scelte di Claude, l'utente può volerle diverse: calcio 8 % della vita massima, nemico scagliato a terra in diagonale, visuale che segue in alto, circa un secondo e mezzo per premere.

File: nuovi `combat/GenosRiseSystem`, `client/fx/GenosRiseFx`, clip `ge_s1_more`, `ge_s1_struck` (con `data/`); toccati `GenosRushSystem` (`TOP`, `UP`, `again`, `rise`, `Flight`), `GenosRushFx`, `GenosFx`, `GenosHand`, `CineCam`, `SrM1Fx`, `SrComboFx`, `AkazaFx`, `ClientCombatController`, `CombatAction`, `BGAnimations`, `CombatConfig`, `NetworkManager` (protocollo 50), `AutoTest`, `genos_ik.py`, `genos_poses.py`, `anims_genos_m1.py`, clip `ge_s1`, `ge_s1_victim`.

Difetti trovati e corretti nelle prove: danno da caduta in più dopo il montante; esplosione del calcio che copriva la gamba; gamba che si fermava prima del corpo; con un giocatore come bersaglio il volo finiva subito (la seconda parte non partiva) e l'altezza era 5,9 invece di 7.

**Stato precedente 0.226.0**: consegnata, codice su GitHub. Provata in gioco (`z`: `more,moreback,morefirst,morelate,morekill,morestruck,morewall,moreroof,miss,kill,struck,hurt,strafe,wall,up`; `m1`: `side,first`). Non provati: due giocatori veri. Prossimo passo: osservazioni dell'utente.

0.225 (**Genos**, Z, richiesta dell'utente con un suo video: "la raffica di pugni deve essere più simile a questa", senza copiare gli ultimi due pugni del video): raffica rifatta, un colpo a tick per 19 tick, corpo che ruota piegato in avanti, braccia piene e accese attorno al bersaglio con scie, palle e anelli arancioni. Colpo finale, danno totale (25 %) e ricarica come prima. Nel video le fiamme stanno dietro le spalle: qui restano ai gomiti, per la regola "niente di acceso su petto e schiena"; l'utente può volerle diverse.

File: `GenosRushSystem` (`RUSH0/1`, tempi, `ON`/`DIST`), `GenosRushFx` (`Arm`, `flurry`, `arms`, `streaks`), `GenosFx`, `GenosFire` e `ge_fire.fsh` (tipi 10 e 11), `GenosHand` (`rush()`), `CineCam`, `FighterSkin` (`limb`/`ofArm` pubblici), `AutoTest` (vista `video`); `genos_ik.py`, `genos_poses.py` (`z_l*`, `z_r*`), `anims_genos_m1.py`, clip `ge_s1`, `ge_s1_victim`. Attenzione: ricalcolare con `genos_ik.py ... z_l,z_r` cambia anche `z_rest` (comincia per `z_r`) e la rovina: rimetterla da git.

**Stato precedente 0.225.0**: consegnata, codice su GitHub. Provata in gioco (`z`): di lato, dall'inquadratura del video, da dietro, prima persona, a vuoto, muro, uccisione, subita dal giocatore, in corsa, di lato in movimento, da 7 blocchi, gradino, interrotta. Non provati: due giocatori veri. Prossimo passo: osservazioni dell'utente sulla raffica; poi, **solo quando li chiede**, X, C, G, parata, pugno del dash, ultimate, fessure arancioni sul petto.

0.224 (**Genos**, richiesta dell'utente in 5 fasi più gli effetti): prima abilità, Z: baricentro basso e braccia indietro, propulsori dei gomiti che si accendono, scatto, 6 pugni alternati con scintille, piccole esplosioni e cerchi d'urto, l'ultimo con tutta la propulsione sul braccio destro, esplosione grande e nemico lanciato lontano; immagini residue delle braccia, scie arancioni e bianche, telecamera al ritmo dei colpi. Scelte di Claude, l'utente può volerle diverse: ordine sinistro-destro (così il sesto è il destro), danno 25 %, ricarica 15 s (4 s a vuoto), portata 7,5 blocchi, lancio di circa 11 blocchi per un mob e 8 per un giocatore, può essere fermato solo mentre si carica.

File: nuovi `combat/GenosRushSystem`, `client/fx/GenosRushFx`, clip `ge_s1`, `ge_s1_victim`, `ge_s1_dead`; toccati `CombatAction`, `CharacterType` (`abilities()`), `CombatConfig` (`genosS1*`), `NetworkManager` (protocollo 49), `BGAnimations`, `AnimationSystem`, `ClientCombatController`, `CombatHud` (un quadrato, Z), `CineCam`, `AkazaFx`, `GenosFx`, `GenosFire`, `ge_fire.fsh` (tipo 9), `GenosHand`, `FighterSkin` (`arm`), `SrComboFx`, `SrM1Fx`, `AkazaM1` (`wide`), `AutoTest` (`genosZ`), i sistemi che scelgono un bersaglio (saltano chi è nella mossa: `CombatSystem`, `SrRushSystem`, `SrUltimateSystem`, `GojoBlueSystem`, `GojoCounterSystem`, `GojoPurpleSystem`, `GojoVoidSystem`); `anims_genos_m1.py`, `genos_ik.py`, `genos_poses.py`.

Difetti trovati e corretti nelle prove: chi doveva morire restava con 0,6 di vita (la caduta di Epic Fight rende intoccabili); un giocatore lanciato cadeva dopo 2 blocchi invece di 8; contro un muro Genos finiva addosso al bersaglio.

**Stato precedente 0.224.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, `z`): di lato, da dietro, di fronte, prima persona, a vuoto, in corsa, di lato in movimento, da 7 blocchi, muro, gradino, uccisione, subita dal giocatore, interrotta durante la carica; riprovate `m1` di lato e `look`. Non provati: due giocatori veri; gli altri personaggi (toccati solo i punti in comune). Prossimo passo: osservazioni dell'utente sulla Z; poi, **solo quando li chiede**, X, C, G, parata, pugno del dash, ultimate, fessure arancioni sul petto.

0.223 (**Genos**, richiesta dell'utente): le quattro M1 spinte dai propulsori (diretto destro, sinistro veloce con scia, destro caricato con esplosione, calcio rotante che lancia via), piastre delle braccia che si aprono, linee arancioni accese durante le M1 e per 5 secondi dopo, poi si spengono piano fumando. Fiamme lungo le braccia: fatte e **tolte dall'utente durante il lavoro** ("al massimo piccoli effetti di fumo bianco"). Aggiunte da Claude: braccia e gamba del modello in prima persona (prima la mano restava ferma).

File: `AkazaM1` (`G_*`), `CombatAction`, `CharacterType`, `CombatSystem`, `M1System`, `BGAnimations`, `NetworkManager` (protocollo 48), `client/`: `FighterSkin` (`opening`, `limb`), `GenosHand`, `CineCam`, `AutoTest` (`genosScenes`), `fx/GenosFx`, `fx/GenosFire`, `fx/SrM1Fx`, `fx/BladeFx`, shader `ge_fire`; `tools/efanim/anims_genos_m1.py`, `genos_ik.py`, `genos_poses.py`, `tools/genosm1.py`; clip `ge_m1_*`.

**Stato precedente 0.223.0**: consegnata, codice su GitHub. Provata in gioco (`genos`: `m1` di lato, da vicino, da dietro, di fronte, a vuoto e in prima persona, `cool`, `look`); con il fumo bianco riprovate di lato, da vicino, da dietro, in prima persona e il raffreddamento. Non provati: due giocatori veri; gli altri personaggi (toccati solo i punti in comune: tabelle delle M1, `SrM1Fx`, `FighterSkin`). Prossimo passo: osservazioni dell'utente sulle M1; poi, **solo quando li chiede**, parata, pugno del dash, abilità, ultimate, fessure arancioni sul petto.

28/12/2026, sessione successiva, nessuna modifica alla mod: 0.223.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

0.222 (**Genos**, richiesta dell'utente con quattro nuove tavole: "cancella quello che hai fatto ora e ricrealo da capo, devi utilizzare Blockbench", alto come gli altri, addominali più stretti del petto): modello nuovo costruito in Blockbench. Durante il lavoro ha chiesto anche: occhi copiati nel dettaglio (misurati sulle tavole) e testa un po' più piccola, "non troppo" (0,9). Sempre da tenere per dopo: fessure arancioni sul petto, fuoco sulle braccia, fumo. Versione di prima: tag git `genos-0.221`.

**Stato precedente 0.222.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, tutta la scena: ogni lato, braccia nere e accese, camminata, prima persona, inventario, ruota). Non provata tra due giocatori veri; gli altri personaggi non riprovati (`FighterSkin.box` legge ora i prefissi `glow_`, `ember_`, `pauldron_`, che nei loro cubi non ci sono). Prossimo passo: osservazioni dell'utente sull'aspetto; poi, **solo quando li chiede**, M1 con le braccia che si accendono (`FighterSkin.kindle`), fumo, fessure sul petto.

28/12/2026, sessione successiva, nessuna modifica alla mod: 0.222.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

0.221 (**Genos**, richiesta dell'utente con un'immagine a blocchi: "devi copiarlo uguale", solo gli addominali più stretti del petto): aspetto rifatto da capo su una sola griglia di quadretti: capelli a listelli, iride gialla, placche sulla mascella, maglietta strappata sui fianchi, fascia gialla, pantaloni neri strappati, braccia a piastre, accenno di naso e bocca, proporzioni dell'immagine (quelle di Minecraft, non più il corpo di Akaza). Rifiutati prima della consegna: un adattamento del modello di prima e braccia più grosse. Da tenere per dopo, detto dall'utente: fessure arancioni sul petto, fuoco sulle braccia, fumo. Prima versione: tag git `genos-prima`.

**Stato precedente 0.221.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, tutta la scena: ogni lato, braccia nere e accese, prima persona, inventario, ruota). Non provata tra due giocatori veri; gli altri personaggi non sono stati riprovati (è cambiata solo `shapeGenos`). Prossimo passo: osservazioni dell'utente sull'aspetto; poi, **solo quando li chiede**, M1 con le braccia che si accendono (`FighterSkin.kindle`), fumo, fessure sul petto.

0.220 (scelta dell'utente dopo il confronto): anche la C dell'ultimate di Gojo è senza filamenti rossi attorno alla sfera. Quella con i filamenti resta salvata nel tag git `c-ultimate-gojo-filamenti`: l'utente pensa di aggiungere in futuro effetti simili.

**Stato precedente 0.220.0**: consegnata, codice su GitHub. Provate in gioco: `gojoc` con l'ultimate (`film`; prima persona sulla stessa versione prima di togliere il codice inutilizzato) e `gojox` `red` (nessun errore; usa ancora `threads`). Danno uguale (200 → 101,6). Non provato: due giocatori veri. Prossimo passo: gli effetti nuovi attorno alla sfera, quando l'utente li chiede.

28/12/2026, nessuna modifica alla mod: 0.220.0 scaricata da GitHub su richiesta dell'utente (jar della CI di `b29f7f1e`, risorse uguali ai sorgenti); zip in `releases/`, cartella del progetto allineata. Non avviata in questa sessione.

28/12/2026, sessione successiva, nessuna modifica alla mod: 0.220.0 ricompilata (`gradlew.bat build` riuscito), non avviata. `git status` pulito da Git Bash.

0.219 (richiesta dell'utente): nella C normale di Gojo non ci sono più filamenti rossi attorno alla sfera (scie, filamenti dalla mano a terra, fili di scintille). La C dell'ultimate e la X + C non cambiano. Versione di prima: tag git `c-gojo-filamenti`.

**Stato precedente 0.219.0**: consegnata, codice su GitHub. Provate in gioco: `gojoc` normale (`back,first,outside,close`, confrontata con le stesse immagini di prima) e dell'ultimate (`back`: filamenti ancora presenti). Non provato: due giocatori veri. Le strisce rosse nell'istante del lancio (`around`, `behind`) sono rimaste: fanno parte del lancio, non della sfera; toglierle solo se l'utente lo chiede. Prossimo passo: le sue osservazioni.

Dopo la 0.219 (richiesta dell'utente, mod non cambiata): C dell'ultimate di Gojo salvata com'è (tag `c-ultimate-gojo-filamenti`) e confrontata con una versione senza filamenti (tag `c-ultimate-gojo-senza-filamenti`: tolte le tre chiamate a `strokes`, `strands`, `threads` in `GojoShotFx.picture`), riprese in gioco con `gojoc` e l'ultimate, caso nuovo `film` (uno scatto a tick); la seconda anche in prima persona. Danno e punto d'arrivo dell'avversario uguali. Confronto in `build/anteprima/c_ultimate_gojo_filamenti.gif` e `.png` (solo in locale). Scelta fatta nella 0.220: senza filamenti.

0.218 (richiesta dell'utente): nella X di Gojo l'avversario a volte ruotava o finiva fuori posto rispetto all'inquadratura. Causa: client e server calcolavano due direzioni diverse quando la mossa partiva in movimento; in salita e in discesa la telecamera non seguiva il dislivello. Spiegazione in CLAUDE.md.

**Stato precedente 0.218.0**: consegnata, codice su GitHub. Misurato prima e dopo in 9 situazioni (corsa, di lato, attaccati, dopo una M1, gradini in su e in giù, muro): rotazione sbagliata da 60° a 0° dopo il primo pugno, scarto del server da 4 blocchi a 0,2. Riprovati `gojox` `back,struck,red,watch`. Non provato: due giocatori veri, connessione lenta. L'utente ha deciso di non toccare la Z ("va bene così"): non riproporlo. Prossimo passo: le sue prossime richieste.

0.217 (richiesta dell'utente con un'immagine): lampi della X di Gojo ridisegnati: irregolari, a volte curvi, con rami che rientrano oppure no. Quelli di prima: tag git `x-gojo-lampi-prima`. Confronti in `build/anteprima/x_gojo_1_azzurra_e_lampi_vecchi.gif`, `x_gojo_2_azzurra_e_lampi_nuovi.gif`, `x_gojo_3_lampi_vecchi_e_nuovi.gif` (solo in locale).

**Stato precedente 0.217.0**: consegnata, codice su GitHub. Provate in gioco con i lampi: `gojox` `film,first,red` (versione finale) e `back,struck` (stesso disegno, prima dell'ultimo ritocco allo spessore vicino alla telecamera); danno uguale (200 → 131,1). Non provato: due giocatori veri. Primo tentativo scartato: tratti troppo lisci e lunghi, punte tagliate dritte. L'utente ha scelto i lampi nuovi e prova la mod di persona. Prossimo passo: le sue osservazioni.

0.216 (richieste dell'utente): la X di Gojo a volte finisce con un'esplosione di lampi neri e rossi, con il suo suono, al posto di quella azzurra. Regole della probabilità in CLAUDE.md e in `combat/BlackFlash`. L'audio non si interrompe più nella X + C. Confronto in `build/anteprima/x_gojo_lampi.gif` e `x_gojo_lampi_lento.gif` (solo in locale).

**Stato precedente 0.216.0**: consegnata, codice su GitHub. Provate in gioco: `gojox` con i lampi (`film,outside,struck,red`) e senza (`back,outside`); danno uguale (200 → 131,1 in tutti e due i casi); probabilità contate su 400.000 mosse simulate (5,1 / 10,0 / 15,0 / 20,0 / 35,1 %). Non provato: due giocatori veri, ascolto a orecchio del suono (il test dice solo che viene suonato e per quanto). Prossimo passo: osservazioni dell'utente.

0.215 (scelta dell'utente dopo il confronto): la X di Gojo (e la X + C) non ha più filamenti attorno alla mano, solo le fiamme. La versione con i filamenti azzurri è nel tag `x-gojo-filamenti`.

**Stato precedente 0.215.0**: consegnata, codice su GitHub. Provate in gioco: `gojox` (`film,red`) e `gojoblue` (`back`, perché il file dei filamenti è lo stesso della Sfera blu). Non provato: due giocatori veri. Prossimo passo: osservazioni dell'utente.

0.214 (richieste dell'utente): 1) C dell'ultimate di Gojo: effetti attorno alla sfera più lenti (`CALM` 0,72); 2) X di Gojo: i filamenti neri attorno alle fiamme sono diventati azzurri; 3) G: salvata com'è (tag `g-gojo-prima`) e fatta una seconda versione con l'avversario sempre di schiena (tag `g-gojo-schiena`), scartata: l'utente ha scelto **quella di prima**, che è quella nella mod. Confronto in `build/anteprima/g_gojo_confronto.gif` e `.png` (solo in locale).

Dopo la 0.214 (richiesta dell'utente, mod non cambiata): X di Gojo salvata com'è (tag `x-gojo-filamenti`) e confrontata con una versione senza filamenti azzurri (tag `x-gojo-senza-filamenti`, solo `GojoBlueFx.FIST` 0), tutte e due riprese in gioco con `gojox` caso `film`. Confronto in `build/anteprima/x_gojo_filamenti.gif` e `.png` (solo in locale).

**Stato precedente 0.214.0**: consegnata, codice su GitHub. Provate in gioco: `gojoc` con l'ultimate (`back,first`), `gojox` (`back`; `red` con lo stesso cambio dei filamenti), `gojog` vecchia (`film`) e nuova (`film,first,struck,outside`; dopo l'ultimo ritocco al taglio solo `film`). Danno e punto d'arrivo dell'avversario uguali nelle due G. Non provato: due giocatori veri. Tentativo rifiutato: togliere anche le punte scure delle esplosioni della X (stella in luce additiva = riquadro bianco): l'utente vuole cambiati solo i filamenti. Scelta fatta nella 0.215: senza filamenti.

0.213 (richiesta dell'utente): l'attrazione della X di Gojo (e della X + C) ha due andamenti. Per chi la esegue è 1,2 finché l'avversario non sta per arrivare al rallentatore, poi scende gradualmente a 1,1 (tick 84-104) e il rallentatore va a 1,1: dall'inizio dell'attrazione al pugno 3,5 s. Per l'avversario e per chi guarda è a velocità costante, senza rallentatore, 0,31 blocchi a tick: pugno dopo 1,15 s (nella 0.202 circa 1,45). Scelta di Claude: "la velocità della 1,2" per gli altri = quella media con cui nel film l'avversario esce dall'inquadratura.

**Stato precedente 0.213.0**: consegnata, codice su GitHub. Contiene anche Genos (0.203-0.212, fatto in un'altra sessione): i due lavori sono stati uniti qui, e la X, consegnata come 0.203.0 solo in locale, ha preso il numero 0.213.0. Dopo l'unione riprovati `gojox` (`film,watch`) e `genos`. Provata in gioco prima dell'unione (`gojox`: `film,watch,wall,outside,back,first,miss,red,struck,redwatch,redstruck,redwall`): distanza a ogni tick come voluta, danno (35 %, con la rossa 69 %) e ritorno della telecamera come prima. Non provata tra due giocatori veri. Prossimo passo: osservazioni dell'utente.

0.203 (**Genos**, personaggio nuovo, richiesta dell'utente con sette immagini, "ispirandoti al design di Gojo e Akaza"): **solo l'aspetto**. Braccia nere dalla prima e terza immagine, pugni chiusi con dita ad artiglio (il dettaglio a cui tiene di più), capelli e occhi da tutte, jeans dalla prima, maglietta dalla sesta e settima. Durante il lavoro ha chiesto: occhi più stretti; via gli spuntoni dritti dalle spalle, solo la mezzaluna curva; capelli più lunghi dietro. Il nome "Genos" l'ha scelto Claude.

0.204 (**Genos**, richieste dell'utente con un'immagine segnata in rosso): tolto il blocco del bacino che sporgeva dalle cosce (ora cintura sottile e jeans in un pezzo solo), petto più largo, ciuffi in più in cima alla testa, braccia un po' più piccole.

0.205 (**Genos**, richieste dell'utente): ciuffi in cima rifatti (quelli dritti a corona "non hanno senso"), testa più piccola, braccia riportate alla grandezza di prima (quelle rimpicciolite della 0.204 non sono piaciute).

0.206 (**Genos**, richieste dell'utente): petto meno largo (nella 0.204 era stato allargato troppo) e busto più corto (spalle e testa più in basso, vita dei jeans più alta), addominali più stretti per far risaltare il petto; occhi rifatti con la forma di una sua immagine, stesso stile a quadretti, poi resi più stretti e più corti; capelli ricostruiti da zero ciocca per ciocca da due suoi disegni (corti anche dietro, frangia a ciocche separate, cima voluminosa), controllati da fronte, profilo, dietro e alto; le versioni con ciocche distribuite a caso sono state scartate; braccia un po' più piccole (tra 0.204 e 0.205).

0.207 (**Genos**, richiesta dell'utente): braccia più grandi (0,84; nella 0.206 erano 0,70).

0.208 (**Genos**, richiesta dell'utente): braccia a metà (0,77) tra quelle piccole della 0.206 e quelle troppo grandi della 0.207.

0.209 (**Genos**, richiesta dell'utente con tre immagini): braccia rifatte: gusci neri lisci sopra un nucleo di fuoco, con la crepa che va dall'anello della spalla al polso; tolte tutte le spine, la mezzaluna e gli artigli, spalle a calotta e pugni a piastre lisce. Di base nere; accese si vedono solo nel test e nell'anteprima (`BGHOT=1`), finché non ci sono le M1. Braccia di prima: tag git `braccia-genos-prima`.

0.210 (**Genos**, richiesta dell'utente: "un po' più in stile Minecraft"): spalle, braccia e pugni a blocchi squadrati e quadretti, stessa disposizione del fuoco; mano in prima persona ridisegnata. Versione liscia: tag git `braccia-genos-lisce`.

0.211 (**Genos**, richiesta dell'utente): corpo e braccia con le misure di Akaza; testa piccola invariata; spalle meno sporgenti.

0.212 (**Genos**, richiesta dell'utente): spalle e avambracci circa il 10 % più grandi; il resto come nella 0.211.

**Stato precedente 0.212.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, tutta la scena). Non provata tra due giocatori veri. File: `tools/genosskin.py` (`GROW`) e i file che genera. Prossimo passo: osservazioni dell'utente; poi, **solo quando le chiede**, le M1 con le braccia che si accendono e le fessure arancioni sul petto.

**Stato precedente 0.211.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, tutta la scena). Non provata tra due giocatori veri. File: `FighterSkin` e `tools/akazapreview.py` (`shapeGenos`), `tools/genosskin.py` (blocchi `pauldron_*`) e i file che genera. Prossimo passo: osservazioni dell'utente; poi, **solo quando le chiede**, le M1 con le braccia che si accendono e le fessure arancioni sul petto.

**Stato precedente 0.210.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, tutta la scena). Non provata tra due giocatori veri. File: `tools/genosskin.py` (`block`, `lamp`, `arms`, `hand`, `paint_skin`) e i file che genera. Prossimo passo: osservazioni dell'utente; poi, **solo quando le chiede**, le M1 con le braccia che si accendono e le fessure arancioni sul petto.

**Stato precedente 0.209.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, tutta la scena). Non provata tra due giocatori veri. File: `tools/genosskin.py` (`arms`, `egg`, `gloss`, `lava`) e i file che genera. Prossimo passo: osservazioni dell'utente sulle braccia nuove; poi, **solo quando le chiede**, le M1 con le braccia che si accendono e le fessure arancioni sul petto.

**Stato precedente 0.208.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, tutta la scena). Non provata tra due giocatori veri. File: `FighterSkin` e `tools/akazapreview.py` (`shapeGenos`), icona. Prossimo passo: osservazioni dell'utente sull'aspetto; poi, **solo quando le chiede**, le M1 con le braccia che si accendono e le fessure arancioni sul petto.

**Stato precedente 0.207.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, tutta la scena). Non provata tra due giocatori veri. File: `FighterSkin` e `tools/akazapreview.py` (`shapeGenos`), icona. Prossimo passo: osservazioni dell'utente sull'aspetto; poi, **solo quando le chiede**, le M1 con le braccia che si accendono e le fessure arancioni sul petto.

**Stato precedente 0.206.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, tutta la scena). Non provata tra due giocatori veri. File: `tools/genosskin.py` (`waist`, `denim`, maglietta, `eye_rows`, capelli: tabelle `LOCKS` e `TOP`), `FighterSkin` e `tools/akazapreview.py` (`shapeGenos`), risorse generate. Prossimo passo: osservazioni dell'utente sull'aspetto; poi, **solo quando le chiede**, le M1 con le braccia che si accendono e le fessure arancioni sul petto.

**Stato precedente 0.205.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, tutta la scena). Non provata tra due giocatori veri. File: `tools/genosskin.py` (`hair`: `crown`), `FighterSkin` e `tools/akazapreview.py` (`shapeGenos`), risorse generate. Prossimo passo: osservazioni dell'utente sull'aspetto; poi, **solo quando le chiede**, le M1 con le braccia che si accendono e le fessure arancioni sul petto.

**Stato precedente 0.204.0**: consegnata, codice su GitHub. Provata in gioco (`genos`, tutta la scena). Non provata tra due giocatori veri. File: `tools/genosskin.py` (`waist`, `jeans_pictures`, `hair`), `FighterSkin` e `tools/akazapreview.py` (`shapeGenos`), risorse generate. Prossimo passo: osservazioni dell'utente sull'aspetto; poi, **solo quando le chiede**, le M1 con le braccia che si accendono e le fessure arancioni sul petto.

**Stato precedente 0.203.0**: consegnata, codice su GitHub. Provata in gioco (`genos`): fermo da ogni lato, braccia nere e accese, camminata, corsa, salto, prima persona, ruota, inventario, passaggio a Gojo e ritorno; M1, Z e ultimate non partono. In prima persona si vede il braccio di Minecraft dipinto (niente rilievo). Non provati: due giocatori veri; gli altri personaggi non riprovati (toccati solo ruota e disegno in comune di `FighterSkin`). Prossimo passo: osservazioni dell'utente sull'aspetto, poi le M1 con le braccia che si accendono (`FighterSkin.kindle`) e le fessure arancioni sul petto (`VENTS` in `tools/genosskin.py`), **solo quando le chiede**.

0.202 (superata dalla 0.213 sui tempi; scelta dell'utente dopo i confronti): la X di Gojo (e la X + C) ha l'attrazione 1,2 volte più veloce: 3,30 s dall'inizio dell'attrazione al pugno invece di 3,95, mossa 9,05 s invece di 9,70. L'attrazione di prima è nel tag `x-gojo-prima`.

**Stato precedente 0.202.0** (X superata dalla 0.213): consegnata, codice su GitHub. Provata in gioco (`gojox`: `back,wall,outside,first,miss,redwatch,redwall`, e prima nella copia della 1,2 `film,red,struck,watch`): danno, posizioni e ritorno della telecamera come prima. Non provata tra due giocatori veri. Prossimo passo: osservazioni dell'utente.

28/12/2026, nessuna modifica alla mod: 0.202.0 scaricata da GitHub su richiesta dell'utente (jar della CI di `96b2d40f`, risorse uguali ai sorgenti); zip in `releases/`. Non avviata in questa sessione. Cartella del progetto sul PC dell'utente portata dalla 0.180.0 alla 0.202.0.

28/12/2026, sessione successiva, nessuna modifica alla mod: 0.202.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

0.201 (richiesta dell'utente; quanto dice sull'attrazione è superato dalla 0.202): nella X (e X + C) di Gojo i nastri azzurri e neri attorno alle fiamme svaniscono quando lo sfondo diventa nero; le fiamme restano. **Attrazione dell'avversario: nella mod è quella di prima** (tag `x-gojo-prima`); preparate quattro versioni solo da confrontare, 1,1 / 1,2 / 1,3 / 1,4 volte più veloci (tag `x-gojo-1.1` … `x-gojo-1.4`), filmati in `build/anteprima/x_gojo_confronto_1_1.gif` … `_1_4.gif`. Dall'inizio dell'attrazione al pugno: 3,95 s ora, poi 3,60 / 3,30 / 3,05 / 2,80 s.

**Stato 0.201.0** (superato dalla 0.202): consegnata, codice su GitHub. Provata in gioco (`gojox`: `film,back,red,first,outside`): nastri assenti nel nero, fiamme presenti, danno e telecamera come prima. Le quattro versioni dell'attrazione provate in copie a parte (`film` tutte; `back` la 1,1; `struck,wall` la 1,4): stesso danno, avversario fuori quadro fino al rientro. X + C con l'attrazione 1,1 e 1,2: provata dopo, vedi sotto. Non provata tra due giocatori veri.

28/12/2026, stessa sessione, nessuna modifica alla mod (0.201.0): l'utente ha ristretto la scelta dell'attrazione a **1,1 e 1,2**. Giocate la vecchia, la 1,1 e la 1,2 con `gojox` `film,red,struck,watch`: danno, posizioni finali, X + C e ritorno della telecamera uguali. Mossa intera 9,7 s / 9,35 s / 9,05 s. Filmati della mossa intera `build/anteprima/x_gojo_intera_vecchia_1_1.gif` e `_1_2.gif`. Nel test il tasto C della X + C ora segue `PUNCH`, e `film` scatta dall'inizio della mossa.

0.200 (scelta dell'utente dopo i confronti): la Z di Gojo ha la raffica 1,1 volte più veloce (3,7 s invece di 4,05; mossa 7,45 s invece di 7,8); tutto il resto uguale. La Z di prima è nel tag `z-gojo-prima`.

**Stato 0.200.0** (superato dalla 0.201): consegnata, codice su GitHub. Z 1,1 provata in gioco (`gojoz`, tutti i casi in una copia a parte, `back,miss` nel progetto). Non provata tra due giocatori veri. File: `GojoComboSystem`, `GojoComboFx`, `anims_gojo.py`, clip `gojo_s1`, `gojo_s1_victim`. **Prossimo passo: osservazioni dell'utente su Z, X e X + C.**

0.199 (richieste dell'utente; quanto dice qui sotto sulla Z è superato dalla 0.200). X e X + C di Gojo: tolto il tornado attorno alla mano con le fiamme azzurre; al suo posto i nastri azzurri e neri della Sfera blu, più corti (`GojoBlueFx.fist`). Z di Gojo: **nella mod non è cambiata**. L'utente ha chiesto di salvarla (tag `z-gojo-prima`), di velocizzare la raffica dei pugni e di confrontarle, precisando che non vuol dire che vuole la nuova; la prima prova (1,6 volte più veloce) era troppo, la seconda era 1,3 volte (raffica da 4,05 a 3,1 s, mossa intera da 7,8 a 6,85 s, stessi 19 colpi e stesso danno), nel tag `z-gojo-veloce`. **Scelta dell'utente dopo il confronto: tiene la vecchia**; la proposta è scartata.

**Stato 0.199.0** (superato dalla 0.200): consegnata, codice su GitHub. Provata in gioco: `gojox` (`back,red`, e `outside` con i nastri un po' più sottili), `gojoblue` (`back,outside`: la Sfera blu usa lo stesso disegno), `gojoz` caso `film` con la proposta in una copia a parte. Non provati: prima persona della X, due giocatori veri. Confronto delle due Z: `build/anteprima/z_gojo_confronto.gif`. Dopo la scelta l'utente ha chiesto altre quattro versioni della Z da confrontare una alla volta con la vecchia: raffica 1,1 / 1,2 / 1,4 / 1,5 volte più veloce (3,7 / 3,4 / 2,9 / 2,7 s invece di 4,05), nei tag `z-gojo-1.1`, `z-gojo-1.2`, `z-gojo-1.4`, `z-gojo-1.5`; provate in gioco (`gojoz`, caso `film`) in copie a parte, confronti in `build/anteprima/z_gojo_confronto_1_1/1_2/1_4/1_5.gif`. Nella mod c'è sempre la vecchia; nessuno zip nuovo. Per l'utente la più accettabile finora è la **1,1**. Su sua richiesta provate in gioco di seguito la vecchia e la 1,1 (`gojoz`, casi `back,front,first,outside,miss`, in copie a parte): stesso danno (58,2 su 200), chi ha poca vita muore, la telecamera torna esatta in tutte le visuali, a vuoto uguale, nessun errore della mod; non provata tra due giocatori veri. Poi l'utente ha scelto la 1,1: è nella 0.200 (i 5 file da riprendere dal tag sono elencati in `CLAUDE.md`); osservazioni su X e X + C.

**Stato 0.198.0** (superato dalla 0.199): consegnata, codice su GitHub. Provata in gioco (`rules`, 25 controlli su 25): G, scatto e X dell'ultimate di Gojo, Z a vuoto e ultimate di Akaza, tutti i valori di `ultimateType`, valori sbagliati rifiutati, salvataggio. Le altre mosse usano lo stesso codice ma non sono state riprovate una per una. Non provati: due giocatori veri, server dedicato, spegnimento dell'ultimate infinita dentro il dominio.

28/12/2026, sessione successiva, nessuna modifica alla mod: 0.198.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

**Stato 0.197.0** (superato dalla 0.198): consegnata, codice su GitHub. Provate in gioco `gojopurple` (`through,first,struck,inwall,outwall`) e `gojoblue` (`through,back,inwall,outwall`): muro di pietra intatto (540 blocchi su 540), avversari oltre il muro colpiti, nessuno oltre la parete del dominio toccato; tremito prima dello sparo 0,50 per l'avversario a 4 blocchi, 0,23 per Gojo. La sfera attraversa i blocchi, i corpi attirati no (restano contro il muro). Guardando in orizzontale la viola è in parte sotto il terreno. Non provati: due giocatori veri.

28/12/2026, sessione successiva, nessuna modifica alla mod: 0.197.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. `git status` pulito da Git Bash, rifacimento di Muichiro assente in questa cartella. Osservazioni dell'utente da aspettare.

28/12/2026, altra sessione, nessuna modifica alla mod: 0.197.0 ricompilata in una copia a parte (`git archive`), build riuscita; `runClient` interrotto subito su richiesta dell'utente, quindi non provata. Nella cartella di lavoro una seconda sessione stava scrivendo la 0.198 (regole `shortCooldowns`, `noUltimateAnimation`, `ultimateType`): due `gradlew` insieme nella stessa cartella fanno fallire la compilazione (`class file not found`), usarne uno alla volta.

**Stato 0.196.0** (superato dalla 0.197): consegnata, codice su GitHub. Provate in gioco: `gojopurple` (`back,first,side,turn,struck,kill,broken`; tremito misurato fino a 0,91 per chi viene attraversato, 0 oltre i 10 blocchi) e `gojoblue` (`back,struck,look,domain,outside`; 60 fps). Non provati: due giocatori veri, sfera blu con Gojo vicino alla parete del dominio (a 10 blocchi può finire oltre).

**Stato 0.195.0** (superato dalla 0.196): consegnata, codice su GitHub; confronto mandato all'utente (`build/anteprima/sfera_rossa_confronto.png/.gif`), poi avviata con `runClient` il 28/12/2026 perché la provasse: **ha scelto la nuova**. Provata in gioco (`gojoc`): normale `close,back,first`, ultimate `close,front`. Non provata tra due giocatori veri.

**Stato 0.194.0** (superato dalla 0.195): consegnata, codice su GitHub; confronto vecchia/nuova mandato all'utente (`build/anteprima/sfera_blu_confronto.png/.gif`): **ha scelto la nuova**. Provate in gioco: `gojopurple` (`pose,side,back,broken,first,turn,kill`; lancio automatico al 64) e `gojoblue` (`look,first,back`, 60 fps). Non provati: due giocatori veri, parete del dominio, al chiuso; la blu nuova vista da dentro.

**Stato 0.193.0** (superato dalla 0.194): consegnata, codice su GitHub. Provata in gioco (`gojopurple`, casi `back,first`): partenza al tick 8, contatto sempre al 24 insieme alla posa. Il resto è quello della 0.192. Non provati: due giocatori veri, parete del dominio, al chiuso.

**Stato 0.192.0** (superato dalla 0.193): consegnata, codice su GitHub. Provata in gioco (`gojopurple`, casi `pose,side,back,broken`): sfere a contatto e posa finale insieme (tick 24), sparo al 59, stordimento che annulla. Regole di danno e distanza invariate dalla 0.191. Non provati: due giocatori veri, parete del dominio, al chiuso.

**Stato 0.191.0** (superato dalla 0.192): consegnata, codice su GitHub. Provata in gioco (`gojopurple`): contatto delle sfere e posa finale nello stesso istante, posizione della viola giusta dal primo tick, sparo da solo 20 tick dopo che è completa, danno 80 % a 40 e 68 blocchi, poi 75 / 45 / 25 % (a 75, 80 e 84), niente a 91; mira girando e guardando in alto e in basso, prima persona, colpo mortale, stordimento, giocatore colpito. Dopo l'ultimo ritocco (partenza a 0,2 s) riprovati `pose,side,back`. Non provati: due giocatori veri, parete del dominio, al chiuso.

**Stato 0.190.0** (superato dalla 0.191): consegnata, codice su GitHub. Provata in gioco (`gojopurple`, tutti i casi): distanze sullo stesso bersaglio 80 % fino a 35 blocchi, poi 75 / 55 / 25 % (a 45, 49 e 54 blocchi), niente a 62; ognuno colpito una volta; husk, mucca, golem e giocatore ridotti alle gambe e poi morti; sfera che segue lo sguardo girando e guardando in su e in giù; stordimento che annulla. Dopo le ultime correzioni riprovati solo `far,kill,front`. Senza regressioni X dell'ultimate (`gojoblue`) e G normale (`gojog`). Scelte di Claude, non chieste: intoccabile fino a sfera completa, passa attraverso i blocchi senza romperli, si ferma sulla parete di un dominio, parata inutile, ricarica 30 s. L'armatura riduce il danno; un mob a difficoltà facile fa meno danno a un giocatore (nel test 45 % invece di 80). Non provati: due giocatori veri, parete del dominio, al chiuso.

**Stato 0.189.0** (superato dalla 0.190): consegnata, codice su GitHub. Provata in gioco (`gojoblue`, casi `first,outside,struck,domain`): distanza 7,00; fuori preso chi è a 7 blocchi e non chi è a 9; nel dominio preso anche chi è a 8,6 e non chi è a 12; tinta 0 per chi esegue, fino a 1 per il giocatore preso e di nuovo 0 dopo l'esplosione; nel dominio nessun blocco e onda regolare. Non provata: due giocatori veri, contro un muro, al chiuso; tinta di chi è vicino ma non preso (si vede solo dal codice).

27/12/2026, nessuna modifica alla mod: 0.189.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: si avvia senza crash. `git status` pulito, rifacimento di Muichiro assente in questa cartella. Osservazioni dell'utente da aspettare.

**Stato 0.188.0** (superato dalla 0.189): consegnata, codice su GitHub. Provata in gioco (`gojoblue`, tutti i casi): distanza sempre 5,00 blocchi girando e guardando in su e in giù; 5 % al secondo nel nucleo, 10 % all'esplosione; giocatore attirato, tenuto e lanciato via (`struck`); X di nuovo dopo 80, 110 e 120 tick; colpi annullati al tick 15 e non all'80; stordimento = fine senza onda; circa 60 fps. **Non provati**: due giocatori veri, sfera contro un muro o al chiuso, tremito dello schermo (non misurato, solo negli scatti). L'ultima modifica ai nastri e all'onda è stata guardata nei casi `front,outside,first`, non da dentro la sfera.

**Stato precedente 0.187.0**: consegnata, codice su GitHub. Provata in gioco (`muichiro`, casi `still,move,world,rest,m1,guard`): 32 misure di stoffa e capelli su 32 regolari, al massimo 0,307 ms a passo, 60 fps, spada sempre a posto; la coda resta sotto la tesa. Non provata tra due giocatori veri. File: nuovi `tools/muichirohat.js`, `tools/muichiro_hat.bbmodel`; `tools/muichirohair.py` (`hat`, `under`), `tools/muichiroskin.py` (occhi), risorse generate.

27/12/2026, nessuna modifica alla mod: 0.187.0 scaricata da GitHub su un altro PC (cartella pulita, era alla 0.186.0) e compilata senza errori; zip in `releases/`, non avviata. L'utente ha chiesto di **cancellare il modello di Muichiro non utilizzato**: qui non c'è (cercato in Documenti, Desktop, Download, git e Blockbench) e tutti i file `muichiro*` del progetto sono usati, quindi non è stato cancellato niente. È il rifacimento descritto qui sotto, che sta solo sull'altro PC: **l'utente ha confermato che va cancellato**.

27/12/2026, sessione successiva, nessuna modifica alla mod: 0.187.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: si avvia senza crash e l'utente ha aperto un mondo. Qui `git status` è pulito e il rifacimento di Muichiro da cancellare non c'è. Osservazioni dell'utente da aspettare.

Cartella di lavoro sul PC dell'utente (`Minecraft-Mod-BGCOMBAT`): il rifacimento di Muichiro mai salvato su git (`muichirofigure.py`, `muichiromodel.js`, corpo scolpito) è stato cancellato il 28/12/2026 su conferma dell'utente e la cartella allineata alla 0.202.0. Non è recuperabile e non va cercato.

**Stato precedente 0.186.0**: consegnata, codice su GitHub. Provata in gioco (`gojohead`, caso `block`): parata tenuta guardando a livello e 60° in su e in giù, la testa segue; tutte le altre clip ferme come nella 0.185. La guardia della G è una mossa: lì la testa resta ferma. File: `CombatAction` (`keepsHead`), `BGAnimations`, `AutoTest`. Prossimo passo: osservazioni dell'utente.

27/12/2026, nessuna modifica alla mod: 0.186.0 scaricata da GitHub su richiesta dell'utente (jar della CI di `77349480`, risorse uguali ai sorgenti); zip in `releases/`. Non avviata in questa sessione. La cartella di lavoro è rimasta alla 0.180.0 perché contiene modifiche non salvate su Muichiro (`muichiroskin.py`, `muichirofigure.py`, `muichiromodel.js`, `FighterSkin`, texture): vanno salvate con un commit prima di allinearla a GitHub.

27/12/2026, nessuna modifica alla mod: 0.186.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

0.185 (**Gojo**, richiesta dell'utente): nelle mosse e nell'attivazione dell'ultimate la testa si alzava o abbassava troppo se prima si guardava in alto o in basso. Causa: Epic Fight somma lo sguardo alla posa della testa; era già corretto solo nel dominio (0.154) e nella prima clip della C dell'ultimate. Ora la testa è fissa in tutte le clip `gojo_*`, comprese M1, parata (tolta nella 0.186), dash in avanti e quelle di chi subisce (estensione scelta da Claude). Nella C la testa segue ancora la mira insieme al busto (**approvato dall'utente**); prima lo sguardo contava due volte. Non toccati: dash laterali e indietro (clip in comune con gli altri personaggi) e gli altri personaggi.

**Stato precedente 0.185.0**: consegnata, codice su GitHub. Provata in gioco (`gojohead`): scarto della testa guardando 60° in su o in giù 0,1° in ogni clip (51° nella C = mira; `gojo_u1_wake` torna apposta alla posa normale); giocate davvero M1, G a vuoto, Z a vuoto, C e i primi 5 secondi dell'ultimate (0,2° al massimo). Non provate giocandole: X, X + C, Z e G con bersaglio (controllate solo sulla clip); due giocatori veri. File: `BGAnimations`, `CombatAction` (`isGojoClip`), `AutoTest`. Avviata con `runClient` il 27/12/2026 per la prova dell'utente. Prossimo passo: sue osservazioni.

0.184 (**Gojo**, dominio, richiesta dell'utente): **fase 4 rimessa esattamente com'era nella 0.180.0**, con la sola differenza del buco nero che gira fino alla fine. Fase 5 invariata (ronzio del beacon). Tutti i ritocchi della fase 4 delle 0.181-0.183 (passaggi nuovi, tremolii) sono tolti: non riproporli.

**Stato precedente 0.184.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`, caso `struck`); non provata tra due giocatori veri. File: `gojo_film.fsh`, `GojoVoidFx`. Prossimo passo: osservazioni dell'utente.

27/12/2026, nessuna modifica alla mod: 0.184.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare. Nota: su questo PC PowerShell usa il git di devkitPro (senza `autocrlf`) e segna come modificati 199 file che cambiano solo negli a capo; con Git Bash la cartella è pulita. Fare i commit da Git Bash.

0.183 (**Gojo**, dominio, fase 4): rivisto il cambio di inquadratura originale, l'utente lo ha trovato ancora "troppo strano" e ha chiesto di migliorarlo. Ripresa la telecamera che gira in uno spazio unico: linee, luci, nuvole, macchia bianca e avversario si muovono insieme, senza il salto al fotogramma 73. Tremolio leggero poco dopo l'arrivo, forte da dietro fino al buco nero.

**Stato precedente 0.183.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`, caso `struck`): guardate le immagini fisse, non il movimento in tempo reale; non provata tra due giocatori veri. File: `gojo_film.fsh`, `GojoVoidFx`. Prossimo passo: sapere dall'utente se il passaggio ora va bene; se no, l'originale è nel commit `9b2aef83`.

0.182 (**Gojo**, dominio, fase 4, richieste dell'utente): il passaggio da Gojo all'avversario della 0.181 "sembrava strano per lo sfondo". Provata una telecamera che gira in uno spazio unico con tutto lo sfondo: rifiutata. L'utente ha voluto **il cambio di inquadratura di prima (0.180)** con in più solo un leggero tremolio poco dopo che l'avversario è inquadrato. Tremolio dal taglio da dietro raddoppiato, solo finché non spunta il buco nero (prolungarlo dopo è stato rifiutato), poi inquadratura ferma.

**Stato precedente 0.182.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`, caso `struck`). Non provata tra due giocatori veri. File: `gojo_film.fsh`, `GojoVoidFx`, `AutoTest`. Prossimo passo: osservazioni dell'utente.

0.181 (**Gojo**, richieste dell'utente): dominio, fase 4: la telecamera arriva sull'avversario con un solo movimento, si ferma e trema appena (prima continuava a stringere e a scorrere piano: "modo ambiguo"; una prova con il cambio istantaneo è stata rifiutata: il passaggio deve rimanere); buco nero che gira anche nell'ultimo mezzo secondo; fase 5 con il ronzio del beacon di Minecraft. G: telecamera più vicina (1,14 invece di 1,38 blocchi) quando l'avversario visto da dietro si gira. Scelte di Claude, l'utente può volerle diverse: ampiezza del tremolio, posizione dell'avversario (un po' a destra), volume del ronzio, quanto è più vicina la G.

**Stato precedente 0.181.0**: consegnata, codice su GitHub. Provata in gioco: `gojovoid` caso `struck` (passaggio, avversario fermo, buco nero che gira fino all'ultimo tick, due tracce del beacon attive da `BOW` a poco dopo `OPEN`) e `gojog` caso `back`. Il ronzio è controllato dai volumi nel log, non ascoltato. Non provata tra due giocatori veri. File: `GojoVoidFx`, `gojo_film.fsh`, `GojoCounterFx`, `AutoTest`. Prossimo passo: osservazioni dell'utente.

0.180 (**Muichiro**, richiesta dell'utente): sul viso restano **solo occhi e cicatrici**; tolti naso, bocca, segno verde, graffi e orecchio disegnato della 0.179 (rifiutati: non riproporli). Occhi un po' più distanti tra loro (centro a 2,05 dal mezzo del viso, prima 1,80). Rimesso il ciuffo interno a sinistra, che era stato tolto solo per il segno verde. I ciuffi `back_*` restano.

**Stato precedente 0.180.0**: consegnata, codice su GitHub. Scaricata da GitHub, compilata e avviata con `runClient` il 27/12/2026 perché l'utente la provi: attendere le sue osservazioni. Lo zip della 0.180.0 non è nella `releases/` di questo PC. Provata in gioco (`muichiro`, casi `still,move,world,rest,m1,guard`). Non provata tra due giocatori veri. File: `tools/muichiroskin.py`, `tools/muichirohair.py`, risorse generate.

0.179 (**Muichiro**, richieste dell'utente): ciuffi in più tra la coda e quelli davanti (`back_*`), naso e bocca disegnati, e tutti i dettagli del viso delle sue immagini: segno verde su fronte e guancia sinistra, cicatrice di traverso sul naso, stella sulla guancia, graffi, tagli sul sopracciglio destro, orecchio disegnato. Tolte le due cicatrici grandi sulla guancia destra (erano della prima immagine, nelle nuove non ci sono) e il ciuffo interno a sinistra, che copriva il segno verde.

**Stato precedente 0.179.0**: consegnata, codice su GitHub. Provata in gioco (`muichiro`, casi `still,move,world,rest,m1,guard`). Non provata tra due giocatori veri. File: `tools/muichiroskin.py` (`face_picture`, `ear`), `tools/muichirohair.py` (`head`), risorse generate.

0.178 (**Muichiro**, richiesta dell'utente con quattro immagini): testa sempre quadrata; capelli nuovi (coda alta nera con cordone, ciuffi sulla fronte, ciocche davanti alle orecchie, punte verdi), occhi verdi copiati, niente naso né bocca. Via il ciuffo bianco e il verde acqua, che nelle immagini non ci sono. Dal viso sono stati copiati **solo gli occhi**: il segno verde delle immagini non c'è e le cicatrici sono quelle di prima. Corpo, vestiti e katana non toccati.

**Stato precedente 0.178.0**: consegnata, codice su GitHub. Provata in gioco (`muichiro`, casi `still,move,world,rest,m1,guard`): 32 misure di stoffa e capelli su 32 regolari, al massimo 0,31 ms a passo, 60 fps. Non provata tra due giocatori veri.

**Stato precedente 0.177.0**: consegnata, codice su GitHub. Provata in gioco (`muichiro` `m1` di lato, da dietro e in prima persona). Non provate: le stesse cose della 0.176.0.

**Stato precedente 0.176.0**: consegnata, codice su GitHub. Misurato in gioco contro un husk (`muichiro` `m1,guard`, righe `SYNC`): scintilla e piega entro circa 0,1 tick dal contatto in tutte le M1 e nel dash; M1 di Igris riprovate (codice in comune). **Non provate**: due giocatori veri (con ping oltre circa 40-50 ms la reazione può arrivare un po' dopo), bersaglio giocatore, colpi parati, muri e terreno irregolare.

**Stato precedente 0.173.0**: consegnata, codice su GitHub. Provata in gioco (`muichiro`: `m1` di lato, da dietro, davanti, prima persona, a vuoto, una sola M1; `rest`). La catena arriva alla quarta, ogni colpo fa danno, il bersaglio va da circa 2,6 a 6,3 blocchi, la spada torna nel fodero. M1 di Igris riprovate di lato (motore in comune): regolari, clip invariate. **Non provate**: due giocatori veri, terreno irregolare (scale, acqua, dislivelli) per i tagli a terra.

**Stato precedente 0.172.0**: consegnata, codice su GitHub. Provata in gioco (`muichiro`, tutti i casi): 32 misure su 32 regolari. Restano validi i limiti della 0.171 (il fodero entra nei muri alle spalle; non provata tra due giocatori veri; lama sfoderata vista solo in anteprima). Prossimo passo: osservazioni dell'utente, poi le M1.

27/12/2026, nessuna modifica alla mod: 0.172.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Osservazioni dell'utente da aspettare.

**Stato precedente 0.171.0**: consegnata, codice su GitHub. Provata in gioco (`muichiro`, tutti i casi): 32 misure su 32 regolari, al massimo 0,275 ms a passo. A braccio fermo la mano sinistra sta appoggiata sul fodero. La lama sfoderata è stata vista solo nell'anteprima. Il fodero non urta i blocchi: con le spalle a un muro ci entra. **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente, poi le M1.

**Stato precedente 0.170.0**: consegnata, codice su GitHub. Provata in gioco (`muichiro`, tutti i casi) e confrontata con la 0.169. **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente su Muichiro.

**Stato precedente 0.169.0**: consegnata, codice su GitHub. Provata in gioco (`muichiro`, tutti i casi: fermo, corsa, salto, dash, muro, temporale, teletrasporto, inventario, prima persona, ruota): stoffa mai persa né dentro i blocchi, ~0,3 ms a passo, 60 fps. **Non provata tra due giocatori veri**; Akaza e Gojo non riprovati (non toccati, a parte la ruota). Prossimo passo: osservazioni dell'utente su Muichiro.

**Stato 0.159.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`, casi `wake,struck`): scuriti husk, husk con armatura e spada, mucca (non disegnata da Epic Fight) e il giocatore immobilizzato; alla rottura tornano tutti normali; blocchi uguali (`same=true`). In `struck` chi fa la mossa è un husk al posto di Gojo e resta non scurito: è solo del test. **Non provata tra due giocatori veri**, né con Igris o Akaza dentro. Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.158.0**: consegnata, codice su GitHub. Provata in gioco: `gojovoid` (wheel, film), `gojo`, `gojoz`, `gojox` (red), `gojoc`, `gojog`, `gojoult` (back), `gojoskin`, `srbase`; config con i nomi vecchi letta e convertita. Provate poi anche G (`g4`), attivazione (`ult`) e le quattro mosse dell'ultimate di Akaza (`u1`, `u2`, `u3`, `u4`): nessun difetto. Non riprovato: Igris. Il dominio (0.154) non è ancora provato tra due giocatori veri. Prossimo passo: osservazioni dell'utente.

**Prima della 0.159 (26/12/2026)**: 0.158.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Provata circa 10 minuti in un mondo, chiusa normalmente. Aprendo un mondo di prima della 0.158 Forge segnala 5 suoni mancanti con i nomi vecchi (`null_*`): innocuo. Da quella prova viene la richiesta della 0.159.

**Stato precedente 0.157.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`, caso `wheel`: ruota e comando). Il dominio (0.154) non è ancora provato tra due giocatori veri. Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.156.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`, caso `wheel`). Il dominio (0.154) non è ancora provato tra due giocatori veri. Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.155.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`, caso `bar`). Il dominio (0.154) non è ancora provato tra due giocatori veri. Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.154.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`, casi `struck,alone,film,wake,fly`). **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.153.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`, casi `film,struck`; il taglio della fase 5 controllato in ogni fotogramma disegnato). **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.152.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`, casi `film,alone,struck`): blocchi tornati tutti uguali. **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.151.0**: consegnata, codice su GitHub. Provata in gioco a 1600x900 (`gojovoid`, tutti i casi; `strip` prima delle ultime correzioni all'interno, che non la toccano): interno a circa 60 fps, blocchi tornati tutti uguali (`same=true`), quarta M1 dentro la barriera senza detriti (`swept` = particelle tolte), cerchi interi fotogramma per fotogramma. **Fuga da un blocco con la barriera in 3 s**: libero solo chi fa il dash al tick 0 (33,5 blocchi) o parte durante la striscia (corsa 31,2, dash 38,8); preso chi corre (17,0) o corre saltando (17,1) dal tick 0, e chi fa il dash dopo 5 tick o più. **Non provata tra due giocatori veri**; audio controllato solo sul file, non ascoltato. Limite: quadri e cornici tolti dal server non si rivedono nella fase 3 (solo i blocchi). Una frattura creata da armi di Epic Fight (non dalle nostre mosse) dentro la barriera non è bloccata. Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.150.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`, tutti i casi: `strip,film,outside,hit,struck,first,escape`): blocchi tornati tutti uguali, colpo in fase 1 = mossa annullata e consumata, crepe diverse a ogni colpo, chi la subisce fermo nello stesso punto. Fuga da un blocco: libero chi corre, corre saltando o fa il dash al tick 0 della barriera o durante la striscia (25,6 / 31,2 / 33,2 blocchi); preso chi cammina (18,2) o parte dopo 5 tick o più. **Non provata tra due giocatori veri** e senza sentire l'audio; fps non misurati nel gioco (nel visore l'interno costa circa 4 ms a mezza risoluzione).

**Stato precedente 0.149.0**: consegnata, codice su GitHub. Provata in gioco (`igris`, caso `m1`, viste `side,front,first,one,three`): i quattro colpi arrivano, la terza spinge ancora il bersaglio di circa un blocco, spada mai fuori posto alla fine (nessuna riga `SWORD ASTRAY`). **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Prima della 0.151 (26/12/2026)**: 0.150.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Da quella prova vengono le richieste della 0.151.

**Sessione precedente (26/12/2026)**: 0.149.0 scaricata da GitHub su questo PC (era alla 0.146.0), ricompilata senza errori e avviata per la prova dell'utente, ma il gioco è stato chiuso dal menu senza aprire un mondo: mosse non provate in questa sessione. Nessuna modifica alla mod. Si aspettano le sue osservazioni.

**Stato precedente 0.148.0**: consegnata, codice su GitHub. Provata in gioco (`igris`, casi `m1` e `sword`: fermo, camminata, corsa, salto, prima persona; quarta M1 da fianco, davanti e in prima persona). Dopo l'ultima correzione (attacco della lama nello shader) rivista solo la prima persona. **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.147.0**: consegnata, codice su GitHub. Provata in gioco (`igris`, casi `m1` da fianco, dietro, davanti, prima persona e a vuoto, e `rest`): tutti e quattro i colpi arrivano al bersaglio, concatenati (colpi ai tick 5, 14, 24 e 38 circa), il terzo lo porta da 1,9 a 2,8 blocchi, il quarto lo lascia a terra; nessuna abilità parte. `gojo` rieseguito perché il motore delle M1 è lo stesso. Dopo l'ultima prova è stata solo scurita la texture dell'arco (`ig_arc.png`). **Non provata tra due giocatori veri**, né con Igris mancino in prima persona, né con un muro dietro al bersaglio. Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.146.0**: consegnata, codice su GitHub. Provata in gioco (`gojovoid`: tutti i casi; `gojoz` una volta). Prova di fuga da un blocco: libero chi parte al tick 0 della barriera (cammina 20,0 blocchi, corre 25,6, corre e salta 31,2, dash 33,2) o durante la striscia (31,3 / 39,1); preso chi parte dopo 5 tick o più, anche con dash continui. **Non provata tra due giocatori veri.** Non provato: colpo in fase 1 dato da un altro giocatore o da una sua abilità (solo da un mob).

26/12/2026, nessuna modifica alla mod: 0.146.0 scaricata da GitHub su richiesta dell'utente (jar della CI di `5b6c92e5`, risorse uguali ai sorgenti, nessun errore nel log della CI, che si ferma durante la scena `gojox` rossa e non arriva a `gojovoid`); zip in `releases/`. Poi, sempre il 26/12/2026, ricompilata su questo PC (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash; osservazioni dell'utente da aspettare.

**Stato precedente**: 0.145.0 consegnata, codice su GitHub. Provata in gioco (`igris`, casi `still,sword,move,world,rest`): spada e tre pose, salto, dash, acquattato, prima persona, inventario, muro, temporale, teletrasporto; punta del cimiero ferma entro circa 6 cm in tre secondi da fermo (soffio di vento), stoffa mai dentro i blocchi, allungamento massimo 11 %, 60 fps. `gojoskin` eseguito senza errori prima dell'ultima riduzione, che tocca solo `IgrisCloth`. Non provati: due giocatori veri, molti Igris insieme, mantello in acqua, mosse altrui che lo buttano a terra. Limiti noti: passando da fermo a corsa la punta della spada può entrare un istante nel terreno; contro i muri la lama li attraversa (è solo grafica); nell'inventario la spada esce un po' dal riquadro. Prossimo passo: osservazioni dell'utente, poi i colpi con la spada quando li chiede.

## 2. File modificati e perché
**0.245.0 → 0.246.0**: `genos_ik.py`/`genos_poses.py` (pose `e_*`, `f_idle*`, `f_dart*`), `anims_genos_m1.py` (`ge_s1`, `ge_s1_victim`, `ge_s1_blaze`, `ge_fly_idle`, `ge_fly_dart`), `GenosRushSystem`/`GenosRushFx` (`BLOWS`, `HEIGHTS`, `flurry`), `GenosFlySystem` (`steer` con `want`, `about`), `GenosFlyFx` (`wish`, `lean`, `swept`, `dart`, getti in `posed`), `GenosShotSystem`/`GenosShotFx` (`air`, `top`, `climb`, `hover`), `BGAnimations` (`lean`, `hang`), `GenosHand`, `CineCam`, `CombatConfig` (versione 25), `NetworkManager` (protocollo 63), `AutoTest`.

**0.244.0 → 0.245.0**: `GenosKickFx` (`share`, `unshare`, `seen`), `CineCam` (`GENOS_U2_VICTIM`), `SrComboFx` (contorno del bersaglio spento), `AutoTest` (viste `struck*`, rinascita e cura prima della prova).

**0.243.0 → 0.244.0**: `GenosKickSystem` (volo a vuoto, `meet`, `Frame.way`), `GenosKickFx` (`flight`, `down`, `burning`, `trace`), `AnimationSystem` (`playFrom`, clip che partono a metà), `BGAnimations` (`flow` per `GENOS_U2*`, `forget`), `SrFilmSound` (`swap`, `leave`), `NetworkManager` (protocollo 62), `CombatAction.GENOS_U2_DOWN`, `GenosFx`, `GenosHand`, `CineCam`, `AkazaFx`, `ModSounds`, `sounds.json`, testi, `anims_genos_kick.py`, posa `l_dive`, clip `ge_u2_miss`/`ge_u2_down`, `AutoTest`.

**0.242.0 → 0.243.0**: nuovi `GenosKickSystem`, `GenosKickFx`, `anims_genos_kick.py`, clip `ge_u2*`, `genos_kick.ogg`; pose `l_*` in `genos_ik.py`/`genos_poses.py`; `ge_fire.fsh` e `GenosFire` (sette tipi nuovi); collegamenti in `GenosRushSystem` (anche `onAttacked`), `SrUltimateSystem`, `NetworkManager` (protocollo 61, `KickMsg`), `AkazaFx`, `GenosFx`, `GenosUltFx`, `GenosFurnaceFx` (`block` condiviso), `GenosHand`, `CineCam`, `CombatHud`, `SrFilmSound` (`with`), `SrComboFx`, `SrM1Fx`, `BGAnimations`, `CombatAction`, `CombatConfig`, `ModSounds`, testi e `AutoTest` (`genosUX`).


**0.241.0 → 0.242.0** (G dell'ultimate di Genos): nuovi `GenosFurnaceSystem`, `GenosFurnaceFx`, `GenosConeFx`, `ge_cone.fsh/vsh/json`, clip `ge_u4`, `genos_furnace.ogg`; `FighterSkin`, `GenosHand`, `GenosFx` (ordine di disegno), `GenosUltFx`, `GenosCannonFx`, `AkazaFx`, `SrComboFx`, `SrM1Fx`, `BGAnimations`, `CineCam`, `CombatHud`, `CombatAction`, `CombatConfig` (`genosU4*`), `NetworkManager` (protocollo 60), `ModSounds`, `SrUltimateSystem`, `GenosRushSystem`, lingue, `AutoTest` (`ug`); `tools/genosmodel.js` e `genos_blockbench.bbmodel` (fornace), `anims_genos_m1.py`, `genos_ik.py`, `akazapreview.py`.

**0.240.0 → 0.241.0** (raggio laser di Genos): nuovi `GenosBeamFx`, `ge_beam.fsh/json`; `GenosCannonFx` (`solid`, punte, fulmini ambra, luce della bocca), `GenosFire` e `ge_fire.fsh` (tolto il raggio piatto, aggiunti `SPIKE` e `AMBER`), `GenosFx` (ordine di disegno); `GenosCannonSystem.look`, `BGAnimations` (braccio mai sotto l'orizzonte), `AutoTest` (viste nuove).

**0.239.0 → 0.240.0** (C dell'ultimate di Genos): nuovi `GenosCannonSystem`, `GenosCannonFx`, clip `ge_u3`, `genos_cannon.ogg`; `ge_fire.fsh` e `GenosFire` (raggio, lampo, anello, lingue, spire, ruota, onda di fuoco, terreno bruciato), `GenosFx`, `GenosUltFx` (`calm`), `FighterSkin`, `GenosHand`, `tools/genosmodel.js` e `genos_blockbench.bbmodel` (blocco e lame), `anims_genos_m1.py`, `genos_ik.py`, `SrUltimateSystem`, `GenosRushSystem`, `CombatAction`, `CombatConfig` (`genosU3*`), `NetworkManager` (protocollo 59), `ModSounds`, lingue, `CombatHud`, `CineCam`, `ShoulderCam`, `AutoTest` (`uc`).

**0.221.0 → 0.222.0**: nuovi `tools/genosmodel.js`, `tools/genos_blockbench.bbmodel`, `tools/genosexport.py`; tolto `tools/genosskin.py`; `FighterSkin` (`shapeGenos`, `box`, corpo dipinto di Genos nascosto), `tools/akazapreview.py`, risorse `genos*`, icona di Genos.

**0.220.0 → 0.221.0**: `tools/genosskin.py`, `tools/akazapreview.py`, `FighterSkin` (`shapeGenos`), risorse `genos*`, icona di Genos.

**0.219.0 → 0.220.0**: `client/fx/GojoShotFx.java`, `AutoTest` (`gojoc`, caso `film`).

**0.218.0 → 0.219.0**: solo `client/fx/GojoShotFx.java` (e i documenti).

**0.217.0 → 0.218.0**: `GojoPullSystem`, `GojoPullFx`, `AkazaFx` (`onBarrage`), `NetworkManager` (protocollo 47), `AutoTest` (`gojoXLineScene`).

**0.216.0 → 0.217.0**: solo `client/fx/BlackFlashFx.java` (e i documenti).

**0.215.0 → 0.216.0**: nuovi `BlackFlash`, `BlackFlashFx`, `gojo_black_flash.ogg`; `GojoPullSystem`, `GojoPullFx`, `AkazaFx` (fase 54), `SrFilmSound` (`alone`), `GojoFlame` (`putOut`), `ModSounds`, `sounds.json`, lingue, `NetworkManager` (protocollo 46), `AutoTest`.

**0.214.0 → 0.215.0**: `GojoBlueFx` (tolto `fist`), `GojoPullFx` (tolto `bands`).

**0.213.0 → 0.214.0**: `GojoShotFx` (`CALM`), `GojoBlueFx` (`fist`), `AutoTest` (caso `film` di `gojog`). Solo nel tag `g-gojo-schiena`: `GojoCounterSystem`, `GojoCounterFx`, `anims_gojo.py`, clip `gojo_s4_hit`, `gojo_s4_victim`.

**0.212.0 → 0.213.0**: `GojoPullSystem` (`way`, `film`, `drawn`, tempi, `PACE`), `GojoPullFx` (`away`), `anims_gojo.py`, clip `gojo_s2`, `gojo_s2_victim`, `AutoTest` (righe `pull watch`).

**0.211.0 → 0.212.0**: `tools/genosskin.py`, `skins/genos.bbmodel`, `genos_parts.png`, `genos_embers.png`, icona di Genos.

**0.210.0 → 0.211.0**: `FighterSkin`, `tools/akazapreview.py`, `tools/genosskin.py`, `skins/genos.bbmodel`, `genos_parts.png`, `genos_embers.png`, icona di Genos.

**0.209.0 → 0.210.0**: `tools/genosskin.py`, `skins/genos.bbmodel`, `genos_skin.png`, `genos_parts.png`, `genos_embers.png`, icona di Genos.

**0.208.0 → 0.209.0**: `tools/genosskin.py`, `skins/genos.bbmodel`, `genos_parts.png`, `genos_embers.png`, icona di Genos.

**0.207.0 → 0.208.0**: `FighterSkin` e `tools/akazapreview.py` (`shapeGenos`), icona di Genos.

**0.206.0 → 0.207.0**: `FighterSkin` e `tools/akazapreview.py` (`shapeGenos`), icona di Genos.

**0.205.0 → 0.206.0**: `tools/genosskin.py`, `tools/akazapreview.py`, `FighterSkin` (`shapeGenos`), risorse `genos*`.

**0.204.0 → 0.205.0**: `tools/genosskin.py`, `tools/akazapreview.py`, `FighterSkin` (`shapeGenos`), risorse `genos*`.

**0.203.0 → 0.204.0**: `tools/genosskin.py`, `tools/akazapreview.py`, `FighterSkin` (`shapeGenos`), risorse `genos*`.

**0.202.0 → 0.203.0**: nuovi `tools/genosskin.py`, `genos.bbmodel`, `genos_skin/parts/embers.png`, `character_genos.png`; `CharacterType`, `FighterSkin` (`GENOS`, `kindle`, terzo passaggio, `Side.ember`), `CharacterWheel` (6 spicchi), `NetworkManager` (45), lingue, `tools/akazapreview.py`, `AutoTest` (`genosScenes`, punti della ruota).

**0.201.0 → 0.202.0**: `GojoPullSystem` (tempi, `HASTE`), `GojoPullFx` (`DARK0`, `DARK1`), `anims_gojo.py`, clip `gojo_s2`, `gojo_s2_victim`.

**0.200.0 → 0.201.0**: `GojoPullFx` (`bands`), `GojoBlueFx` (`fist`), `AutoTest` (`gojox`: caso `film`).

**0.199.0 → 0.200.0**: `GojoComboSystem` (`quick`, tempi), `GojoComboFx`, `anims_gojo.py` (`S1_NOW`, `_quick`), clip `gojo_s1`, `gojo_s1_victim`.

**0.198.0 → 0.199.0**: `GojoPullFx` (tolto `twister`), `GojoBlueFx` (`fist`, `send`, `spiral` con `bare`), `AutoTest` (`gojoz`: `BGCOMBAT_AUTOTEST_CASES`, caso `film`).

**0.197.0 → 0.198.0**: nuovi `combat/MoveRules`, `registry/UltimateRule`, `META-INF/accesstransformer.cfg` (e `build.gradle`); `ModGameRules`, `SrUltimateSystem` (`begin`, `without`, `endless`), tutti i sistemi con una ricarica, `DashDirection`, `NetworkManager` (`RulesMsg`, `UltimateMsg`, protocollo 44), `ClientNetworkHandler`, `ClientCombatController`, `AkazaFx` (`shorten`), `CombatHud`, `UltimateHud` (`chained`, ∞), lingue, `AutoTest` (`rules`).

**0.196.0 → 0.197.0**: `GojoPurpleSystem`, `GojoBlueSystem`, `GojoVoidSystem` (`keep`, `kept`; tolto `wall`), `GojoVoidFx` (`kept`, `parted`), `GojoPurpleFx`, `GojoBlueFx`, `AutoTest`.

**0.195.0 → 0.196.0**: `GojoPurpleSystem` (tempi), `GojoPurpleFx` (`pair`, `onTick`), `GojoBlueSystem` (distanze, `pull`), `GojoBlueFx`, `CombatConfig` (versione 24), `anims_gojo.py`, clip `gojo_u4*`, `AutoTest`.

**0.194.0 → 0.195.0**: solo `gojo_red.fsh` (`ball`, `cloud`, `turned`).

**0.193.0 → 0.194.0**: `GojoPurpleSystem` (`FULL`, `nearing`), `GojoPurpleFx` (`apart`, `one`), `BGAnimations`, `anims_gojo.py` (`_Paced`), clip `gojo_u4`, `gojo_blue.fsh` (`sphere`), `AutoTest` (caso `look`).

**0.192.0 → 0.193.0**: solo `GojoPurpleFx.apart`.

**0.191.0 → 0.192.0**: `GojoPurpleSystem` (MOVE, MEET, FULL), `GojoPurpleFx.apart`, `gojo_ik.py` (pose `n_rise`, `n_up`, `n_fall` al posto di `n_mid`), `gojo_poses.py`, `anims_gojo.py`, clip `gojo_u4`, `AutoTest`.

**0.190.0 → 0.191.0**: `GojoPurpleSystem` (tempi, `grown`, `ahead`, `want`, `follow`, `FAR`), `GojoPurpleFx` (`apart` costante, luce nel punto della fusione), `gojo_purple.fsh` (vortice), `BGAnimations`, `gojo_ik.py`, `gojo_poses.py`, `anims_gojo.py`, clip `gojo_u4*`, `AutoTest`. Rete e config invariate.

**0.189.0 → 0.190.0**: nuovi `combat/GojoPurpleSystem`, `client/fx/GojoPurpleFx`, `client/fx/LegsOnly`, shader `gojo_purple`, clip `gojo_u4*`; `gojo_ik.py`, `gojo_poses.py`, `anims_gojo.py`; `CombatAction`, `BGAnimations`, `AnimationSystem`, `ClientCombatController` (seconda G), `ClientLimbs`, `LimbLayer`, `FighterSkin` (solo gambe), `AkazaFx`, `SrComboFx`, `SrM1Fx`, `CombatHud`, `CombatSystem`, `GojoVoidSystem` (`wall`), `SrBarrageSystem`, `SrRushSystem`, `SrUltimateSystem`, `CombatConfig` (`gojoU4*`), `NetworkManager` (protocollo 43), `AutoTest` (`gojopurple`).

**0.188.0 → 0.189.0**: `GojoBlueSystem` (distanze, `reach`, `holds`), `GojoVoidSystem.holds` e `shatter` (chi è nella sfera ci resta se il dominio si rompe), `GojoVoidFx.holds`, `GojoBlueFx` (`whirl`, `spiral`, `bits`, `tint`/`onGui`), `AutoTest` (caso `domain`). Rete e config invariate.

**0.187.0 → 0.188.0**: nuovi `combat/GojoBlueSystem`, `client/fx/GojoBlueFx`, shader `gojo_blue`, clip `gojo_u2*`; `gojo_ik.py`, `gojo_poses.py`, `anims_gojo.py` (pose e clip); `CombatAction`, `CombatConfig`, `CombatSystem`, `MobControl`, `SrUltimateSystem`, `SrBarrageSystem`, `SrRushSystem`, `NetworkManager` (regole, intoccabilità, protocollo 42); `ClientCombatController`, `CombatHud`, `AnimationSystem`, `BGAnimations`, `AkazaFx`, `SrM1Fx`, `SrComboFx` (collegamenti); `AutoTest` (`gojoBlueScene`).

**0.186.0 → 0.187.0**: nuovi `tools/muichirohat.js`, `tools/muichiro_hat.bbmodel`; `tools/muichirohair.py`, `tools/muichiroskin.py`, `muichiro.bbmodel`, `muichiro_skin/parts.png`, `character_muichiro.png`.

**0.185.0 → 0.186.0**: `CombatAction` (`keepsHead`), `BGAnimations`, `AutoTest` (`gojohead`, caso `block`).

**0.184.0 → 0.185.0**: `BGAnimations` (testa fissa per tutte le clip di Gojo), `CombatAction` (`isGojoClip`), `AutoTest` (`gojohead`).

**0.177.0 → 0.178.0**: nuovo `tools/muichirohair.py`; `tools/muichiroskin.py` (viso, foglio dei pezzi 2048, tolti i capelli di prima), `tools/akazapreview.py` (luce arrotondata, viste in parallelo), `FighterSkin` (`Side.round`, pezzi `soft_`), `muichiro.bbmodel`, `muichiro_cloth.json`, `muichiro_*.png`, icona.

**0.176.0 → 0.177.0**: `anims_muichiro_m1.py`, clip `mu_m1_4` e `mu_m1_v4`, `muichiro_blade.json`, `MuichiroFx` (`FURROWS`, `TOUCH`).

**0.175.0 → 0.176.0**: `AkazaM1` (`LEAD`, `hold`, `U_FLING`), `AttackDefinition`, `CombatSystem`, `CombatAction`, `DashSystem`, `ClientNetworkHandler` (`show`), `MuichiroFx` (`await`, `TOUCH`, `sync`), `AnimationSystem` (`playReaction`), `BGAnimations` (`struck`), `ClientCombatController`, `NetworkManager` (41); clip `mu_m1_v3`, `mu_m1_v4`, `mu_dash_v`; `AutoTest` (righe `SYNC`).

**0.174.0 → 0.175.0**: `MuichiroFx`, shader `mu_slash` (tipi 3, 11-13), `CombatAction` (`MUICHIRO_DASH_V`), `DashSystem` (`LET_GO`, `muichiro`), `M1System`, `CombatSystem`, `ClientCombatController` (avvicinamento), `MuichiroBlade`, `MuichiroKatana`, `BGAnimations`, `NetworkManager` (40); clip `mu_dash_slash`, `mu_dash_v`, `muichiro_blade.json`; `anims_muichiro_m1.py`; `AutoTest`.

**0.173.0 → 0.174.0**: `MuichiroFx`, shader `mu_slash`, `SrM1Fx`, `EffectsManager` (schianto), `BladeFx`; `CombatAction`, `CharacterType` (`parries`), `BlockSystem`, `DashSystem`, `ClientCombatController`, `AkazaM1` (`U_FLING`), `M1System`, `CombatSystem`, `NetworkManager` (39), `AnimationSystem`, `BGAnimations`, `MuichiroBlade`, `MuichiroKatana`; clip `mu_dash_slash`, `mu_block_*`, `mu_m1_v4`; `anims_muichiro_m1.py`, `build_anims.py`, `muichirom1.py`; `AutoTest` (caso `guard`).

**0.172.0 → 0.173.0**: nuovi `client/MuichiroBlade`, `client/fx/MuichiroFx`, shader `mu_slash`, `skins/muichiro_blade.json`, clip `mu_m1_*`, `tools/efanim/anims_muichiro_m1.py`, `tools/muichirom1.py`; `CombatAction`, `CharacterType`, `AkazaM1` (tabelle `U_*`), `CombatSystem`, `BGAnimations`, `NetworkManager` (38), `AnimationSystem`, `BladeFx`, `SrM1Fx`, `CineCam`, `FighterSkin`, `MuichiroKatana` (fodero ↔ mano, prima persona), `IgrisSword` (`arm` visibile), `anims_igris_m1.py` (agganci per Muichiro, clip di Igris invariate), `AutoTest`.

**0.171.0 → 0.172.0**: `tools/muichirokatana.py` e i file che genera.

**0.170.0 → 0.171.0**: nuovi `client/MuichiroKatana`, `tools/muichirokatana.py`, `skins/muichiro_katana.bbmodel`, `muichiro_katana_parts.png`; `FighterSkin` (`KATANA`), `MuichiroCloth` (`HIP`, `strap`), `tools/muichiroskin.py` (`hip`), `tools/akazapreview.py`.

**0.169.0 → 0.170.0**: `MuichiroCloth` (valori, richiamo dei capelli, misura `sway`).

**0.168.0 → 0.169.0**: nuovi `client/MuichiroCloth`, `tools/muichiroskin.py`, `skins/muichiro.bbmodel`, `skins/muichiro_cloth.json`, `muichiro_*.png`, `character_muichiro.png`; `CharacterType` (`MUICHIRO`), `FighterSkin` (`shapeMuichiro`), `IgrisCloth` (solo visibilità di alcuni metodi), `CharacterWheel` (5 spicchi), `NetworkManager` (protocollo 37), `AutoTest` (`muichiro`), `lang/*.json`, `tools/akazapreview.py` (`BGWHO=muichiro`, `BGBARE=1` = senza haori e capelli).

**0.158.0 → 0.159.0**: `GojoVoidFx` (`LIGHT`, `lit`, `onLiving`), `FighterSkin` (usa `LIGHT`), `AutoTest` (`wake`: husk con armatura e mucca).

**0.157.0 → 0.158.0**: rinomina in tutto il progetto (162 file di testo modificati, 168 rinominati); a mano solo `CharacterType`, `CombatConfig`, `NetworkManager` (protocollo 33), `tools/gojogen.py`.

**0.156.0 → 0.157.0**: `CharacterType` (nomi, `byName`), `CharacterSystem` (suggerimenti del comando), `lang/*.json`, `README.md`, `AutoTest`.

**0.155.0 → 0.156.0**: `CharacterWheel`, nuovo `SteveIcon`, nuovo `tools/wheelicons.py`, `tools/gojogen.py` (tolti i vecchi disegni), `character_akaza/gojo.png`, eliminata `character_default.png`; `AutoTest` (caso `wheel`).

**0.154.0 → 0.155.0**: `UltimateHud` (colori), `AutoTest` (caso `bar`; `BGCOMBAT_AUTOTEST_SLOW` = finestra normale al centro, chiesta dall'utente per guardare la prova).

**0.153.0 → 0.154.0**: `GojoVoidSystem` (`WAKE`, `woken`, `land`, `shatter`), `GojoVoidFx` (`stand`, `pin`, `stuck`), `BGAnimations` (`wake`, testa fissa), `CombatAction`, `ClientSetup`, `NetworkManager` (protocollo 32), `anims_gojo.py`, clip nuova `gojo_u1_wake`, `AutoTest`.

**0.152.0 → 0.153.0**: `GojoVoidSystem` (`nail` con `GOJO_U1_BOWED`), `GojoVoidFx.camera` (altezza della testa), `CombatAction`, `BGAnimations`, `anims_gojo.py`, `gojo_ik.py`, `gojo_poses.py`, clip `gojo_u1`; eliminata la clip `gojo_u1_victim`; `AutoTest` (scatti di ogni fotogramma al taglio).

**0.151.0 → 0.152.0**: `GojoVoidFx` (`someone` con `turn`, lampo bianco fuori dal controllo su `chosen`), `gojo_ik.py`/`gojo_poses.py` (`d_foe`, `d_foe2`), clip `gojo_u1_victim`, `AutoTest` (caso `alone`).

**0.150.0 → 0.151.0**: nuovi `client/fx/VoidGhosts`, `tools/gojovoidtail.py`, clip `gojo_u1_strip`. Cambiati: `GojoVoidSystem` (tempi, `towards`), `GojoVoidFx` (`strip`, `stripPose`, `paint`, `inside`, `onWater`, `sweep`, `inTheWay`), shader `gojo_strip`, `gojo_void`, `gojo_domain`, `gojo_honored` (tipo 6: azzurro se `l` = 1; la scintilla dell'ultimate non cambia), `GojoHonoredFx.glint`, `EffectsManager`, `SrCompassFx.lumps`, `DustFx.colorOf`, `BGAnimations`, `CombatAction`, `gojo_ik.py`/`gojo_poses.py`/`anims_gojo.py`, `gojo_void_film.ogg`, `NetworkManager` (protocollo 31), `AutoTest`.

**0.149.0 → 0.150.0**: shader `gojo_film.fsh`, `gojo_void.fsh/.json` (riscritti), `GojoVoidFx` (`CUT`, `JOLT`, `shaken`, `LAST`, `HIM`, `floor`, `half`, `pin`, zoom, colori), `GojoVoidSystem` (tempi da `BOW` in poi +6 tick, `onPush` anche per chi è immobilizzato), `anims_gojo.py` (`D_*`, `gojo_u1_bowed`) e le clip `gojo_u1`, `gojo_u1_bowed`.

**0.148.0 → 0.149.0**: `anims_igris_m1.py` (clip `ig_m1_3`, `ig_m1_4`, `ig_m1_v3`), `IgrisSword` (`own`, `FIRST`), `IgrisFx.landed`, `AutoTest` (viste `one`, `three`).

**0.147.0 → 0.148.0**: nuovi `client/fx/IgrisSmoke`, shader `ig_smoke`. Cambiati: `tools/igrissword.py` (e quello che genera: `igris_sword.bbmodel`, `igris_sword_parts.png`, `igris_sword_hot.png`), `IgrisSword.heat`, `IgrisFx` (fumo, lama rossa fino al tick 18 e spenta al 24).

**0.146.0 → 0.147.0**: nuovi `client/fx/IgrisFx`, `tools/efanim/anims_igris_m1.py`, `tools/igrism1.py`, `tools/igrisfxgen.py`, clip `ig_m1_1..4` e `ig_m1_v1..4`, texture `ig_*.png` e `igris_sword_hot.png`. Cambiati: `CombatAction` (`IGRIS_M1_*`), `CharacterType` (`strikes`), `AkazaM1` (tabelle `I_*`, `smash` con la durata), `CombatSystem`, `M1System`, `ClientCombatController`, `SrM1Fx`, `BladeFx`, `AnimationSystem`, `BGAnimations`, `CineCam`, `IgrisSword` (lama accesa, prima persona), `IgrisCloth` e `FighterSkin` (posizione della lama per la scia), `NetworkManager` (protocollo 30), `AutoTest` (caso `m1`), `anims.py`, `igrissword.py`.

**0.145.0 → 0.146.0**: nuovi `combat/GojoVoidSystem`, `combat/VoidBlocks`, `client/fx/GojoVoidFx`, shader `gojo_strip/film/void/domain`, clip `gojo_u1*`, quattro suoni, `textures/gui/gojo_domain_words.png`. Cambiati: `SrUltimateSystem` (`safe` accanto a `isBusy`, timer lento), i sistemi che scelgono un bersaglio (usano `safe`), `GojoShotSystem`/`SrAirSystem` (sfere contro la barriera), `NetworkManager` (`VoidMsg`, protocollo 29), `FighterSkin`, `CombatHud`, `ClientCombatController`, `AutoTest` (scena `gojovoid`). `CombatConfig` non è cambiato.

**0.144.0 → 0.145.0**: nuovi `client/IgrisSword`, `tools/igrissword.py`, `tools/igrispose.py`, `tools/efanim/anims_igris.py`, `skins/igris_sword.bbmodel`, `igris_sword_parts.png`, clip `igris_idle/walk/run`; `FighterSkin` (Tool_R, spada), `IgrisCloth` (urto con la lama, `carry`, cimiero fermo), `BGAnimations`, `AnimationSystem`, `anims.py`, `build_anims.py`, `AutoTest` (`sword`, `calm`).

**0.143.0 → 0.144.0**: nuovi `client/IgrisCloth`, `tools/igrisskin.py`, `skins/igris.bbmodel`, `igris_*.png`, `character_igris.png`; `FighterSkin` (mesh, `glow`, spalle, `shapeIgris`), `CharacterType` (`IGRIS`, `moves`), blocchi delle mosse in `M1System`, `BlockSystem`, `DashSystem`, `ClientCombatController`, `BladeClient`; `CharacterWheel` (4 spicchi: Default ora in basso a sinistra), `EffectsManager`, lingue, `NetworkManager` (protocollo 28), `tools/akazapreview.py`, `AutoTest` (`igris`).

**0.142.0 → 0.143.0**: nuovi `SrSurgeFx`, shader `sr_surge`; `SrAfterFx` (tolti `energy` e `fire`, nuovo `surge`, inquadratura `SIDE`), `SrAfterSystem` (`NEAR` 1,36, `AWAY`), `anims_akaza_after.py` e clip `sr_s6`, `sr_s6_victim`, `AutoTest` (chat pulita nelle immagini di `srmore`).

**0.141.0 → 0.142.0**: nuovi `SrAfterSystem`, `SrAfterFx`, `anims_akaza_after.py`, clip `sr_s6`/`sr_s6_victim`/`sr_s6_dead`; `SrBarrageSystem` (`more`), `SrComboFx` (`more`), `ClientCombatController` (`askMore`), `AkazaFx`, `CineCam`, `CombatAction`, `BGAnimations`, `SrM1Fx`, `CombatConfig` (`srS1MorePercent`), `NetworkManager` (protocollo 27), `AutoTest` (`srmore`).

**0.140.0 → 0.141.0**: `SrAirSystem` (`taken`), `CombatConfig` (`srU4MaxPercent`).

**0.139.0 → 0.140.0**: `CombatConfig` (danni, `srS5OrbPercent`, `srU4OrbPercent`, versione 23 con migrazione), `SrAirSystem` (ogni sfera uguale), `AkazaM1` (`SR_FLING`, `fling` comune), `M1System`, `CombatSystem`, `CombatAction`/`BGAnimations` (`SR_M1_V5`), `SrM1Fx`, `NetworkManager` (protocollo 26), `anims_akaza_m1.py` e clip `sr_m1_v5`, `AutoTest` (`srdmg`).

**0.135.0 → 0.136.0**: nuovi `GojoRedSystem`, `GojoRedFx`, shader `gojo_face`, clip `gojo_s2_red*` (pose `r_*`); `GojoPullSystem`, `GojoShotSystem` (`cool`), `SrUltimateSystem` (cura), `NetworkManager` (protocollo 25, `RedMsg`), `GojoPullFx`, `GojoShotFx`, `AkazaFx.onRed`, `FighterSkin`, `BladeRenderer` (viso), `ClientCombatController`, `AutoTest` (`red*`). Non provata tra due giocatori veri.

**0.134.0 → 0.135.0**: `SrUltimateSystem` (`push`, `onFall`), `CombatConfig` (`gojoUltPushRadius`, `gojoUltPush`), lingue, `AutoTest` (`gojopush`).

**0.133.0 → 0.134.0**: `gojo_honored.fsh` (tipo 7, `wound`), `GojoHonoredFx` (`hoops`, `round/high/away`), `AutoTest` (caso `watch`).

**0.132.0 → 0.133.0**: `GojoHonoredFx` (`Bit`, `whirl`, `throwOff`, `crumble`, `debris`), `AutoTest` (più scatti da fuori dopo la colonna).

**0.131.0 → 0.132.0**: `GojoHonoredFx` (`beam`, `loading`, `glint`, `storm`; tolti `wall` a cilindro, `bolt`, `sparkle`), `gojo_honored.fsh` (tipi 7-10), `AutoTest` (viste `outside` e `far`). Provato in un solo client (camera libera al posto dell'altro giocatore), non con due giocatori veri.

**0.130.0 → 0.131.0**: nuovi `GojoHonoredSystem`, `GojoHonoredFx`, shader `gojo_honored`, `sounds/gojo_honored.ogg`, `tools/gojoeyes.py` con `gojo_skin_half/open/wide.png`, clip `gojo_ult`/`gojo_ult_self`; `SrUltimateSystem.honored`, `NetworkManager` (protocollo 24, `HonoredMsg`), `FighterSkin` (occhi, sagoma nera, vento nei capelli), `AnimationSystem`, `GojoCounterFx` (viso condiviso), `gojo_ik.py` (`straight`), `AutoTest.gojoUltScene`.

**0.129.0 → 0.130.0**: `gojo_red.fsh` (`sphere`, `outbreak`, `solid`), `AutoTest.gojoCScene` (tasto tenuto 6 s in `back` e `first`).

**0.128.0 → 0.129.0**: `GojoShotFx.picture`, `gojo_red.fsh` (`breath` in `sphere`).

**0.127.0 → 0.128.0**: `GojoShotFx` (`threads`, `DISC`), `gojo_red.fsh` (`sphere`, `flecks`).

**0.126.0 → 0.127.0**: `tools/gojomodel.js`, `gojo_blockbench.bbmodel` e i file che ne escono (`skins/gojo.bbmodel`, `gojo_skin.png`, `gojo_parts.png`), `FighterSkin.shapeGojo` e `tools/akazapreview.py`.

**0.125.0 → 0.126.0**: `GojoShotSystem`, `GojoShotFx`, nuovo shader `gojo_red`, `AkazaFx`, `ClientCombatController`, `NetworkManager` (protocollo 23, `ShotMsg`), `ShoulderCam`, `GuardFx.redden`, `BGAnimations.aimSideOn`, `CombatAction`, `gojo_ik.py`/`gojo_poses.py`/`anims_gojo.py`, clip `gojo_s3_charge`/`gojo_s3_hold`/`gojo_s3` (tolte `_dash`/`_miss`/`_victim`/`_dead`), `GojoFlame` senza la sfera, `AutoTest.gojoCScene`.

**0.124.0 → 0.125.0**: nuovi `tools/gojomodel.js`, `tools/gojo_blockbench.bbmodel`, `tools/gojoexport.py`, `skins/gojo.bbmodel`, `gojo_skin.png`, `gojo_parts.png`; `AkazaSkin` è diventato `FighterSkin` (serve a tutti e due); `BladeRenderer` (occhio per la G), `GuardFx` e nuovo shader `gojo_guard` (contorno sulla sagoma), `AutoTest` (`gojoskin`), `tools/akazapreview.py` (`BGWHO=gojo`).

**0.123.0 → 0.124.0**: nuovo `sounds/sr_ruin.ogg`; `SrNovaSound` è diventato `SrFilmSound` (serve a tutte e due le mosse); `SrRuinFx` (agganci), `SrNovaFx`, `ModSounds`, `sounds.json`, lingue, `AutoTest` (`u1`: suoni nel log).

**0.122.0 → 0.123.0**: nuovi `sounds/sr_nova.ogg`, `client/fx/SrNovaSound`; `SrNovaFx` (agganci), `ModSounds`, `sounds.json`, lingue, `AutoTest` (`u3`: suoni nel log). Non provato: come lo sente un altro giocatore vero.

**0.121.0 → 0.122.0**: nuovi `shaders/include/sr_light.glsl` e `tools/srlight.py`; shader `sr_flake/flame/nova/punch/punish/ruin`, `AkazaFx` (`v`, `raw`), `GojoFx` (usa `raw`), `PhotonFx` (`cold`), texture blu `sr_*.png`, `srcombogen.py`, `srs4gen.py`.

**0.120.0 → 0.121.0**: `client/AkazaSkin.java` (`shape`, `body`), `client/BladeRenderer.java`, `tools/akazapreview.py`, `tools/akazaskin.py` e i file che genera.

**0.119.0 → 0.120.0**: `tools/akazaskin.py` e i file che genera.

**0.118.0 → 0.119.0**: `tools/akazaskin.py` e i file che genera, posa `spread` in `tools/akazapreview.py`.

**0.117.0 → 0.118.0**: `tools/akazaskin.py` e i file che genera.

**0.116.0 → 0.117.0**: `tools/akazaskin.py` e i file che genera, `tools/akazapreview.py`, `client/AkazaSkin.java` (`Bend`).

**0.115.0 → 0.116.0**: `tools/akazaskin.py` e i file che genera.

**0.114.0 → 0.115.0**: solo `tools/akazaskin.py` e i file che genera (`akaza.bbmodel`, `akaza_skin.png`, `akaza_parts.png`).

**0.113.0 → 0.114.0**: nuovi `client/AkazaSkin`, `skins/akaza.bbmodel`, `akaza_skin.png`, `akaza_parts.png`, `tools/akazaskin.py`, `tools/akazapreview.py`; `BladeRenderer` (layer), `AkazaFx` (sprite dell'ingresso in alpha), `AutoTest` (`skin`). Non visti negli screenshot: le braccia in prima persona, il riquadro dell'inventario, due giocatori veri.

**0.112.0 → 0.113.0**: nuovi `SrFlakeFx`, shader `sr_flake`, `sr_flake_signs.png`, `tools/srflakegen.py`; `SrCompassFx`, `SrNovaFx`, `SrNovaSystem` (`CRYSTAL`, `COPIES`), `SrAirFx`; `AutoTest` (`flake`); tolti `sr_compass*.png`.

**0.111.0 → 0.112.0**: `SrPunchFx.normal`, `energy` in `SrM1Fx`/`SrRushFx`/`SrCompassFx`, `AkazaFx` (dash), `SrComboFx`.

**0.110.0 → 0.111.0**: `SrM1Fx` (`LESS`, `FEWER`), `SrPunchFx`, `SrComboFx`.

**0.109.0 → 0.110.0**: `SrM1Fx` (`LESS`), `SrPunchFx` (`less`), `SrComboFx` (Z normale).

**0.108.0 → 0.109.0**: `anims_akaza_ruin.py` (`fold` fisso), clip `sr_u2_victim`, `SrRuinSystem` (`FLUNG` 16, arco alto 3,2).

**0.107.0 → 0.108.0**: `anims_akaza_ruin.py` (`fold`, `_two`), clip `sr_u2`/`sr_u2_victim`, `SrRuinFx.fists` (luce dietro i due), `AutoTest` (`u1`, caso `film`).

**0.106.0 → 0.107.0**: `anims_akaza_nova.py` (`_kick`), clip `sr_u5`, `SrNovaFx` (piede di ogni calcio).

**0.105.0 → 0.106.0**: `SrNovaSystem` (`FLUNG`, `SLIDE`, `KICKS`, `act`, `follow`/`where` comuni a server e client), `SrNovaFx` (`of`, `place`, `follow`, `sole`, `blows`), `SrPunchFx` (`trail`, `outline`), `ClientCombatController.applyMovement`, `anims_akaza_nova.py` (`_kick`) e clip `sr_u5`, `AutoTest.novaStruck`.

**0.104.0 → 0.105.0**: `SrNovaFx` (`columns`, `blows`, inquadrature 54-114), shader `sr_nova`, `SrNovaSystem` (`COPIES`, `PUNCH_END`), `anims_akaza_nova.py` e clip `sr_u5`.

**0.103.0 → 0.104.0**: `SrNovaSystem`, `SrNovaFx` (riscritto), nuovo shader `sr_nova`, `anims_akaza_nova.py` e clip `sr_u5`, `sr_u5_miss`, `sr_u5_victim`, `AutoTest` (`u3`, caso `film`).

**0.102.0 → 0.103.0**: nuovi `SrPunchFx`, shader `sr_punch`; `SrComboFx.energy`; `SrPunchFx.brush` in `SrRuinFx`, `SrLegsFx`, `SrNovaFx`; liste dei pezzi visibili nel pacchetto in `SrComboFx`, `SrFlame`, `SrAirFx`; `AutoTest` (fotogrammi consecutivi in `srz`).

**0.101.0 → 0.102.0**: nuovi `SrPaintFx`, shader `sr_paint`, `tools/srpaintgen.py`, texture `sr_p_*`; `SrComboFx` (`play`/`paint`), `anims_akaza_combo.py` e clip `sr_s1`, `AutoTest` (`srz`, `srbase`).

**0.100.0 → 0.101.0**: `gojo_ik.py`, `gojo_poses.py`, `anims_gojo.py`, clip `gojo_s3_dash`, `gojo_s3`, `gojo_s3_miss`.

**0.99.0 → 0.100.0**: `GojoShotSystem`, `GojoShotFx`, `AkazaFx` (fase 0), `CombatAction`, `BGAnimations`, `NetworkManager` (protocollo 22), pose `c_wind`/`c_dash`, clip `gojo_s3_dash`, `gojo_s3`, `gojo_s3_miss`, `AutoTest`.

**0.98.0 → 0.99.0**: `GojoShotFx`, `GojoFlame`, `gojo_flame.fsh` (sfera ed esplosione), `gojo_ik.py`/`gojo_poses.py`/`anims_gojo.py`/`gojo_s3.json` (braccio).

**0.97.0 → 0.98.0**: nuovi `GojoShotSystem`, `GojoShotFx`, clip `gojo_s3*` (`gojo_ik.py` pose `c_*`, `anims_gojo.py`); `GojoFlame` e `gojo_flame.fsh` (fuoco rosso); collegamenti in `AkazaFx`, `GojoFx`, `CombatHud`, `NetworkManager` (protocollo 21), `SrUltimateSystem`, `CombatSystem`, `CombatConfig`; `AutoTest.gojoCScene`.

**0.96.0 → 0.97.0**: `GojoPullSystem` (`plan`, `begin`/`act`), `AutoTest` (`struck` nella X).

**0.95.0 → 0.96.0**: `GojoCounterFx` (film per tutti e due, `face`/`cling`/`near`), `BladeRenderer` (posizione dell'occhio), `GojoCounterSystem` (il giocatore colpito si muove da solo; `act` per i test), `AkazaFx.turnLocked` (giro fluido), `AnimationSystem` (niente contorno nella G), `NetworkManager` (protocollo 20), `AutoTest` (`struck`, `struck1`), `gojo_ik.py`/`gojo_poses.py`/`gojo_s4.json` (guardia).

**0.93.0 → 0.94.0**

| File | Perché |
|---|---|
| `combat/GojoCounterSystem.java` | Nuovi tempi; `Frame`: giro sulla gamba, lancio a sinistra, scelta del lato con più spazio |
| `client/fx/GojoCounterFx.java` | Nuove inquadrature, scia dell'occhio, colpi bianchi del calcio |
| `client/fx/AkazaFx.java` | Visuale bloccata: `hisYaw`, `turnLocked` per il giocatore colpito |
| `client/fx/GojoPullFx.java` | Tolto l'hitlag degli effetti della vecchia G |
| `client/AutoTest.java` | `BGCOMBAT_AUTOTEST_CASES`, tempi del test |
| `tools/efanim/gojo_ik.py`, `gojo_poses.py`, `anims_gojo.py`, `author.py` | Pose `g_*`, clip `gojo_s4*`, `O()` e `turned()` |

## 3. Decisioni e vincoli
**Regole generali**
- Rispondere in italiano. Solo asset originali. Effetti in Java.
- A ogni modifica della mod: versione nuova, zip (jar + README + preview), commit e push. Non chiedere se provare la mod: provarla e mandare lo zip.
- Test solo su Gojo, salvo modifiche che riguardano direttamente Akaza.
- Niente di Akaza su Gojo, e le M1 di Akaza non si toccano.

**G di Gojo (0.94)**
- La richiesta della 0.94 vale più di quelle di prima: calcio che gira, fase 3 da dietro e fase del calcio di fianco **adesso sono voluti**.
- **L'avversario sta con i piedi a terra**, fermo nella posa di fine fase 3 finché il calcio non arriva; **Gojo è sospeso in aria**.
- Niente aura viola davanti all'avversario (c'è nel video, l'utente l'ha fatta togliere). Nessuno sfondo finto.
- Uccide solo a `LAND`. Tempi e posizioni stanno in `GojoCounterSystem`; `S4_*` in `anims_gojo.py` va tenuto uguale.
- Se cambia `g_run*`, va rifatta `EYE` in `GojoCounterFx` (la fase 2 legge l'occhio dalla posa disegnata).
- La vecchia G è nel commit `d7af9b2`.

## 4. Tentativi falliti: NON ripetere
**Rifiutati dall'utente**
- Genos, X dell'ultimate a vuoto: animazione a scatti (pose ferme e cambi in 2-3 tick, 0.244).
- Genos, X dell'ultimate: schianto in avanti (deve andare all'indietro, 0.243).
- Gojo: testa fissa durante la parata (0.185).
- Muichiro: modello realistico, testa scolpita e capelli bianchi a punte (tag `muichiro-testa-bianca`); effetti arancioni e rossi (0.173); parata con la lama in basso davanti al viso e parata con la lama in avanti e la mano dietro la guardia (sostituite prima della consegna).
- G: sfondo nella fase 2; avversario che fluttua; aura viola; Gojo più in alto nella fase 2 che nel calcio (stessa altezza, 0,62).
- Dominio di Gojo: barriera a blocchi (rivuole quella bianca liscia); equazioni a colonna (cono con la punta sulla testa); crepe a raggiera regolare.
- Z di Gojo: nuvole grigie e pavimento grigio a lastre.
- Fiamme "realistiche" (fumo morbido).

**Errori tecnici**
- `ge_cone`: le costanti dei colori vanno dichiarate prima delle funzioni che le usano, altrimenti lo shader non si carica (log "cone shader not loaded") e manca tutto il fuoco.
- `ge_fire`: `seed` è il canale rosso moltiplicato per 37; usato come forza dà bianco (braci della scia): lì serve `vertexColor.r`.
- Test del dash con la telecamera staccata (`camAt`): il client non manda la posizione, il server crede il giocatore fermo e il colpo non trova nessuno.
- Stoffa di Igris: coesione delle ciocche anche per il lungo = coda a zig-zag; uscita "verso l'alto" dai blocchi = il mantello sale sui muri; urti delle gambe a piena forza = mantello sopra la testa in corsa.
- Dominio: profondità dell'acqua calcolata senza l'ondeggiamento della camminata, o solo con la matrice ma dall'occhio non spostato = cerchi tagliati o assenti.
- `tilt` nel Root si applica dopo lo yaw: girando una posa si spostano anche le gambe. Usare `O()` e `author.turned`.
- `build_anims.py` riscrive tutte le clip in CRLF: rigenerare solo quelle toccate e togliere i `\r`.
- Non compilare né cambiare i sorgenti con un client aperto; mai due client insieme.

## 5. Prossimo passo
00000. **Genos (0.246)**: osservazioni dell'utente su raffica, volo fermo e sprint, salto + C, danni nuovi (anche la fiammata del volo e il seguito della Z, non nominati da lui). Da provare: due giocatori veri.
00000. **X dell'ultimate di Genos (0.243-0.244)**: osservazioni dell'utente su colpo a vuoto (fluidità, 45 blocchi, chi è incontrato in volo viene colpito), cambio di audio, percorso, rallentatore, effetti, audio, danno (60 % in tutto) e ricarica (30 s). Da provare: due giocatori veri, dentro un dominio. Poi, solo quando la chiede, la Z dell'ultimate.
00000. **G dell'ultimate di Genos (0.242)**: osservazioni dell'utente su fiammata ed effetti dietro di lui, danno (70 % in tutto) e ricarica (35 s). Da provare: due giocatori veri, dentro un dominio. 
00000. **C dell'ultimate di Genos (0.241)**: osservazioni dell'utente sul raggio laser (forma, punte, colori), danno (50 % in tutto) e ricarica (25 s). Da provare: due giocatori veri, terreno irregolare, dentro un dominio.
00000. **Dominio di Gojo, fase 4 (0.250)**: osservazioni dell'utente sul tremolio della sottofase 2 (il resto è approvato); resta la prova con un giocatore vero come avversario e con la barriera vuota (`alone`).
00000. **Inquadratura della colonna di Gojo (0.238)**: ease-out scelto dall'utente; resta da provarla con muri vicini.
00000. **Colonna di Gojo (0.235)**: approvata; resta da provarla tra due giocatori veri, di notte e con edifici o terreno irregolare davanti.
00000. **Genos (0.234)**: osservazioni dell'utente sull'attivazione dell'ultimate (film, nebbia, aura, fiamme, suoni); poi, solo quando le chiede, le mosse dell'ultimate. Ancora aperte: osservazioni sul volo (velocità, altezza, mira, capriola, danno 25 %, ricarica) e sulla Z (propulsione subito dopo il pugno, colpo di fuoco, film) e sul seguito con X (presa, giri, lancio, danno 12 %, tempo per premere), sulla G (giro, arretramento, mira, tempo sospeso, altezza, danno 30 %, ricarica, inquadrature), sulla C (sfera, correnti, bruciature, danno), sul pugno dello scatto, sulla X (percorso, danno, ricarica), sulla visuale spostata, sulla raffica della Z e sulle quattro M1; poi, solo quando le chiede, le fessure arancioni sul petto; prova tra due giocatori veri.
00000. **X di Gojo (0.213)**: osservazioni dell'utente sui due andamenti dell'attrazione (film e altri giocatori); prova tra due giocatori veri.
0000. **Gamerule (0.198)**: osservazioni dell'utente su lucchetto e catene, secondo contato dalla fine della mossa e dominio una sola volta nell'ultimate infinita; prova su server dedicato con due giocatori.
0000. **G e X dell'ultimate di Gojo (0.197)**: osservazioni dell'utente su passaggio nei blocchi, altezza della viola e tremito; prova tra due giocatori veri.
0000. **X dell'ultimate di Gojo (0.189)**: osservazioni dell'utente su distanze, nastri da ogni direzione e schermo azzurro; prova tra due giocatori veri, contro un muro e al chiuso.
000. **Gojo, testa (0.185-0.186)**: osservazioni dell'utente dopo la prova.
000. **Gojo (0.181-0.184)**: osservazioni dell'utente su fase 4, ronzio della fase 5 e inquadratura della G.
000. **Muichiro (0.187)**: osservazioni dell'utente su cappello e occhi nuovi; correzioni dell'utente sulla spadata del dash dopo averla provata; prova tra due giocatori veri e su terreno irregolare. Abilità e ultimate solo quando le chiede.
000. **Dominio di Gojo (0.164)**: correzioni dell'utente su mosse a tempo scaduto e sfondo nero dentro.
000. **C dell'ultimate di Gojo (0.163-0.168)**: correzioni dell'utente dopo averla provata; tra due giocatori veri: intoccabilità, tremito per chi è vicino e curva della sfera.
00. **Dominio di Gojo (0.159)**: correzioni dell'utente dopo averlo visto; prova tra due giocatori veri (blocchi che tornano, film per chi è dentro, crepe per chi è fuori). Le quattro mosse dell'ultimate di Gojo ci sono tutte (Z 0.146, C 0.162, X 0.188, G 0.190).
0. **Igris**: correzioni dell'utente su spada e fumo (0.148) e sulle M1 (0.149) dopo averle provate; poi, quando li chiede, parata, colpo del dash, ingresso, abilità e ultimate.
1. **Provare la G tra due giocatori veri** (finora solo contro mob): server + 2 client con l'ultima versione, uno preme G e l'altro lo colpisce entro 0,5 s. Il lato di chi viene colpito è provato solo in un client (casi `struck`): con la latenza vera controllare che nel film si muova fluido durante il calcio e il volo, e che la telecamera torni alla sua visuale. Se qualcosa non va: `AkazaFx.onCounter` e `GojoCounterFx`.
2. Applicare le eventuali correzioni dell'utente alla C e alla G di Gojo, e alla Z di Akaza. (Lo stile della Z è già sulle altre mosse dalla 0.112, tranne le due G.) Il film di attivazione dell'ultimate tiene il fiocco vecchio: deciso dall'utente, non riproporlo.
3. La C di Gojo (0.126) e la **Supernova di Akaza** tra due giocatori veri sono da provare (il lato di chi le subisce è provato solo in un client, caso `struck`). Nella stessa prova guardare anche la X di Gojo più veloce per avversario ed esterni (0.136) e la X + C (0.137).
4. `AkazaFx.limb` 5 e 7 (piedi) cadono dalla parte sbagliata del ginocchio quando la gamba è piegata o alzata (`BladeRenderer`: -0,72 invece di circa +0,36). La Supernova usa `SrNovaFx.sole`; le altre mosse (C normale di Akaza, Gojo) non sono state toccate: correggere solo se l'utente vuole, poi riguardarle.

**Verifiche fatte sulla 0.96.0**: `gojog` in tutti i casi, compresi `struck`/`struck1`.

**Sulla 0.94.0**: `gojog` in tutti i casi (nessun attacco, prima persona, terza davanti/dietro, da fuori con l'avversario che muore, muro e soffitto basso, colpo in ritardo) e `gojox`. `gojo` e `gojoz` non ripetuti. **Non provate**: le prese di Akaza (Z, X) contro la guardia di Gojo.

Test (Git Bash, `JAVA_HOME` come in `CLAUDE.md`, ~2,5 min, immagini `run/screenshots/bg_gojog_*`):

```bash
BGCOMBAT_AUTOTEST=true BGCOMBAT_AUTOTEST_ONLY=gojog ./gradlew runClient
```
