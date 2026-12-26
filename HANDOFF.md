# HANDOFF – bgblades 0.157.0 (branch `blades`)

Dettagli di ogni mossa: `CLAUDE.md`. Descrizione per chi gioca: `README.md`.

## 1. Obiettivo finale
Completare **Null**, il secondo personaggio, seguendo video e richieste dell'utente. Ha M1, parata, dash, ultimate e tutte e quattro le abilità (Z, X, C, G).
Prima della C: la **G, contrattacco, rifatta da capo** (0.94) sui due video "Counter-Video1/2.mp4" dell'utente.
- Guardia di mezzo secondo. Se nessuno attacca: idle, più 0,2 s senza poter agire.
- Se qualcuno attacca: nero 0,3 s → Null sospeso dietro all'avversario → l'avversario gira testa e busto di 110°, ripreso da dietro → calcio destro girando a sinistra, che se lo porta sulla gamba e lo lancia a 7 blocchi → Null scatta giù → la camera torna alla visuale di prima.

Poi (0.95): in combattimento non si può più passare nemmeno a **Default** (`CharacterSystem.select`; test `swap`).

Poi (0.96, G): sfera e scia della fase 2 attaccate al viso; film visto anche dal giocatore colpito; guardia con la gamba destra della parata e senza contorno bianco.

Poi (0.97, X): l'avversario fuori quadro non si blocca più, è attirato molto piano (`NullPullSystem.plan`, `CREEP`). Cinematica della X all'avversario: **rifiutata**.

Ultimo task (0.98): la **C** dalla descrizione dell'utente in 5 fasi: sinistro, destro e sinistro, sinistro lungo che spinge di 2 blocchi, sfera rossa caricata nella mano destra, sparo che scaraventa a 9 blocchi. Telecamera = fase 1 della Z, sempre centrata sui due.

Poi (0.99, C): sfera bianca dal contorno rosso, più piccola della mano e staccata; braccio prima verso l'alto e poi in avanti; tolti tutti gli effetti infuocati rossi (**non rimetterli**).

Poi (0.100, C): **fase 0** prima della fase 1: gamba sinistra indietro, scatto fino a 6 blocchi; se tocca qualcuno la telecamera taglia di colpo alla fase 1, altrimenti solo il primo pugno senza cambio di telecamera.

Poi (0.101, C): pose della fase 0 rifatte (accovacciato con le mani in avanti; tuffo con le gambe in avanti e braccio sinistro che si carica).

Poi (0.102, **Seiran Z**): effetti rifatti copiando "Video Project 6.mp4" fotogramma per fotogramma, dipinti e piatti (`SrPaintFx`). Rifiutati prima: comete, volumi 3D. Le altre mosse non sono cambiate.

Poi (0.103, **Seiran Z e ultimate Z/X/C**): effetti rifatti da capo come nell'immagine dell'utente, pennellate di energia con i bordi strappati (`SrPunchFx`, shader `sr_punch`); le G non cambiano. Tolti `SrPaintFx`, `sr_paint`, `sr_p_*`, `srpaintgen.py`.

Poi (0.104, **C dell'ultimate di Seiran**): Supernova rifatta copiando "Video Project 19.mp4" inquadratura per inquadratura (11,5 secondi). La C normale non cambia.

Poi (0.105, **C dell'ultimate di Seiran**, richieste dell'utente): colonne di energia sugli esagoni da cui escono le copie, raffica di pugni senza pause (tolti i calci in mezzo e il sorriso), tempesta di effetti ovunque.

Poi (0.106, **C dell'ultimate di Seiran**, richieste dell'utente): bersaglio scagliato lontano alla fine, film visto anche dal giocatore colpito, scie che seguono pugni e piedi al posto delle linee blu a caso, due calci dentro la raffica, fiocco di neve presente fino alla fine.

Poi (0.107): i due calci della raffica hanno la posa dell'immagine dell'utente (quella del calcio del sigillo).

Poi (0.108, **Z dell'ultimate di Seiran**): posa del bersaglio sui due pugni finali come lo stickman giallo della foto dell'utente.

0.109: bersaglio immobile nella posa e lanciato a 16 blocchi.

0.110: effetti delle M1 e della Z normale di Seiran ridotti di circa il 13 %.

0.111: gli stessi effetti ancora un po' più piccoli (0,74 della grandezza della 0.109).

0.112: le pennellate della Z anche su M1, X, C e pugno del dash di Seiran (non sulle due G).

0.113 (**Seiran**): fiocco di neve rifatto con la forma dell'immagine dell'utente e la nascita del "Video Project 28", in C e Supernova; aggiunto alla G normale e a quella dell'ultimate.

0.114 (**Seiran**): skin con i dettagli in rilievo copiata dalle immagini dell'utente; tolto il quadrato blu nell'ingresso.

0.115 (**Seiran**): capelli rifatti a ciocche di blocchi, volume aderente alla testa, due ciocche lunghe sul petto.

0.116 (**Seiran**): capelli corti (nuca e collo scoperti, strisce blu sul collo), gilet di nuovo liscio.

0.117 (**Seiran**): pantaloni più magri, con un solo scalino al ginocchio, che si piegano in un pezzo unico.

0.118 (**Seiran**): scalino dei pantaloni sottile, inclinato e su tutti i lati.

0.119 (**Seiran**): pantaloni rifatti sul contorno disegnato dall'utente.

0.120 (**Seiran**): capelli e giacca un po' più rossi.

0.121 (**Seiran**): fisico più snello (busto, vita, braccia, testa), capelli dietro più lunghi, pugni girati verso il busto, giacca corta uguale su tutti i lati.

0.122 (**Seiran**): blu di tutti gli effetti un po' più chiaro (non nel film di attivazione dell'ultimate).

0.123 (**C dell'ultimate di Seiran**): audio dell'utente sulla Supernova, al posto dei suoni di Minecraft.

0.124 (**Z dell'ultimate di Seiran**): audio dell'utente sulla parte finale con la cinematica (dalla sfera in poi).

0.125 (**Null**): aspetto suo, modello fatto in Blockbench dalle quattro immagini dell'utente; frangia sulla fronte, niente naso né bocca, contorno della parata che segue la sagoma del modello (sue richieste).

0.126 (**Null C**): rifatta da capo dall'immagine dell'utente: sfera rossa sul palmo tenuta finché il tasto resta premuto (tutti gli effetti dell'immagine a ripetizione, ci si gira per mirare), lanciata velocissima al rilascio con lo sfondo rosso. Pugni, scatto iniziale e telecamera di lato della C non ci sono più (sono nel commit a92e6242). Le regole di prima sulla C (sfera bianca, niente rosso) non valgono più.

0.127 (**Null, aspetto**): schiena liscia, niente cicatrici, spalle e braccia più piccole (richieste dell'utente).

0.128 (**Null C**): solo la sfera, rifatta come nella seconda immagine dell'utente (disco cremisi, anello sfrangiato bianco-rosa, fili di scintille). Il resto della mossa è approvato ("è tutto perfetto"): non toccarlo.

0.129 (**Null C**): la sfera è ferma, pulsa solo l'aura di luce attorno (richiesta dell'utente).

0.130 (**Null C**): nella sfera una piccola sfera bianca, rotazione continua e veloce, piccole onde solari rosse da punti casuali (richieste dell'utente).

0.131 (**ultimate di Null**): non cura più; cinematica in 9 fasi descritta dall'utente e poi 75 secondi di ultimate attiva. Richieste arrivate durante il lavoro, tutte dentro: raggi di sole/luna nelle fasi 1-4 (niente particelle nella 4), colonna = cilindro bianco pieno + cilindro azzurro scuro che ruotano insieme, fulmine gigante, detriti da tornado, buio da tempesta (non di notte), telecamera da sinistra a davanti, bianco di mezzo secondo, scossa anche per chi guarda. Le mosse speciali durante l'ultimate di Null non esistono ancora: aspettare che l'utente le chieda.

0.132 (**ultimate di Null**, richieste dell'utente): colonna e fulmini come il raggio del suo video; per chi guarda da fuori sfera che si carica in cielo, enorme scintilla quando Null spalanca gli occhi e buio da tempesta; tolte le particelle bianche all'inizio della fase 8.

0.133 (**ultimate di Null**, richieste dell'utente): detriti attorno alla colonna più lenti; per chi guarda da fuori l'esplosione finale li scaglia via fino a terra, dove si sgretolano.

0.134 (**ultimate di Null**, richiesta dell'utente): colonna tridimensionale (**approvata** dopo averla provata: non cambiarla); quella di prima e' salvata nel tag git `colonna-0.133`. Mandato anche un filmato di come la vede un altro giocatore.

0.135 (**ultimate di Null**, richieste dell'utente): premendo il tasto chi è entro 3 blocchi viene spinto via senza danni; sottotitolo "Throughout Heaven and Earth...".

0.136 (**Null**, richieste dell'utente): premendo B si cura del tutto, senza suoni; variante rossa della X (tasto C tra il pugno e l'esplosione azzurra, ultimate non attiva) in tre fasi extra, la seconda copiata da "RedVariant.mp4". Correzioni arrivate durante il lavoro, tutte dentro: mano destra, occhi del modello invariati, niente dita disegnate, avversario sempre di schiena, teletrasporto di Null all'inizio della prima fase.

Sempre 0.136: gli effetti della sfera nella seconda fase extra sono stati rifatti uguali a "RedVariant.mp4" (solo `null_face.fsh`). La versione di prima è nel tag git `sfera-fase2-prima`: per rimetterla basta riprendere da lì quel file.

Sempre 0.136: dall'attrazione in poi la X (normale e rossa) va più veloce per l'avversario e per chi guarda, non per chi la esegue: due orologi, `NullPullSystem.world` / `NullRedSystem.world` (dettagli in `CLAUDE.md`). Da provare tra due giocatori veri.

0.137 (**Null X + C**, richieste dell'utente): avversario immobilizzato in ginocchio fino a un secondo dopo la fine; per avversario ed esterni la variante comincia appena si preme C (`Beat.began`), per chi la esegue niente cambia. Da provare tra due giocatori veri.

Nella terza fase extra la sfera è ora la copia tridimensionale di quella della seconda (`NullShotFx.twin`, tipi 11-13 di `null_red`). Fase 1 e C normale: sfera di sempre.

0.138 (**Null C**, richieste dell'utente): sfera della fase extra 3 anche nella C normale, grande come prima, bianco all'80 % (0.139: circa 60 %), rosso più chiaro; tolti uncini di vetro e onde solari (`NullShotFx`, `null_red.fsh`).

0.140 (**Seiran**, richieste dell'utente, "ultime modifiche a Seiran", ne possono arrivare altre): danni nuovi (Z 17 %, X 10 %, C 12 %, G 2 % a sfera; con l'ultimate Z 35 %, X 25 %, C 60 %, G 5 % a sfera) e quarta M1 che lancia via e butta a terra come quella di Null.

0.141 (**Seiran, G dell'ultimate**, richiesta dell'utente "metti un limite"): al massimo 60 % allo stesso avversario per ogni uso (prima 100 % con le 20 sfere in salto). Il valore 60 l'ha scelto Claude (come la C, la mossa più forte): l'utente può volerlo diverso, basta `srU4MaxPercent`.

0.142 (**Seiran Z**, richiesta dell'utente): premendo di nuovo Z alla fine della prima mossa, Seiran aggiunge la mossa del "Video Project 29" (pugno infuocato, lancio lontano, capriola all'indietro): `SrAfterSystem`, `SrAfterFx`, clip `sr_s6*`. Scelte di Claude, l'utente può volerle diverse: danno in più 8 % (`srS1MorePercent`), momento in cui si può premere (dall'ultimo pugno fino a 0,3 s dopo la fine), cooldown della Z invariato.

0.143 (**Seiran Z, seguito**, richieste dell'utente con due immagini): effetti rifatti da capo copiando il video: pugno che si carica di energia blu, linea di luce dritta solo dietro la schiena del bersaglio con raggi, veli azzurri, cortina di luce e scintille (`SrSurgeFx`, shader `sr_surge`); pugno che si vede toccare il busto (prima lo mancava di mezzo blocco: pose del colpo ricalcolate, avversario meno piegato, telecamera più di lato). Rifiutati: le pennellate di prima in questa mossa, la linea curva e quella che passava anche davanti al bersaglio. Tempi e danni non sono cambiati; il lampo bianco dura un po' meno, così la linea si vede.

0.144 (**Igris**, terzo personaggio, richiesta dell'utente): **solo l'aspetto**, con mantello e cimiero simulati (`IgrisCloth`). Niente spada né mosse finché non le chiede. L'utente ha precisato a metà lavoro che il foglio con la scritta "Igris" valeva **solo per il retro**; il design viene dalle altre sette immagini. Scelte di Claude: il nome (scritto nell'immagine), lo spicchio della ruota, dash con sola polvere.

0.145 (**Igris**, richieste dell'utente): spadone della sua prima foto, grande come nella seconda, con la **punta nera** (si illuminerà di rosso quando colpirà: da fare solo quando chiederà i colpi); pose sue da fermo, in camminata e in corsa. Arrivate a metà lavoro: cimiero che si muoveva da solo (**corretto**: l'unione delle ciocche aggiungeva velocità a ogni passo) e movimento di mantello e cimiero **ridotto due volte** (`IgrisCloth.carry`). Ancora nessuna mossa.

0.146 (**Null, Z dell'ultimate = dominio "Infinite Void"**): cinque fasi dai video dell'utente, interno, barriera; dettagli in `CLAUDE.md`. Correzioni già fatte su sua richiesta: striscia e fase 4 fedeli ai video, inquadrature centrali, barriera di nuovo bianca liscia, equazioni a cono, crepe casuali, interno dietro Null in fase 5, mossa annullata e consumata se viene colpito in fase 1.

0.147 (**Igris**, richieste dell'utente): le quattro M1 con lo spadone (fendente, taglio orizzontale, montante che fa arretrare, finisher a due mani che schiaccia a terra), scie nere nelle prime tre, lama rossa e scia rossa e nera nella quarta, con un breve arco rosso scuro e particelle dal terreno. Scelte di Claude, l'utente può volerle diverse: tempi, portata (circa due blocchi), danni uguali a quelli di Null, 2,3 secondi a terra, terreno che si crepa nella quarta, punta che si accende anche nei primi tre colpi, movimento in prima persona.

0.148 (**Igris**, richiesta dell'utente con una sua immagine): spadone ridisegnato come nell'immagine; lama nera, rossa nella quarta M1 con fumo nero e rosso attorno. Scelte di Claude: il fumo c'è solo mentre la lama è rossa; nei primi tre colpi si accende ancora la sola punta.

0.149 (**Igris**, richieste dell'utente): terza M1 = fendente da in alto a destra a in basso a sinistra (il montante è stato tolto); corretta la spada che alla fine delle M1 si girava all'indietro per qualche decimo di secondo (`LayerOffAnimation` in `IgrisSword.own`).

0.150 (**Null, Z dell'ultimate**, richiesta dell'utente: rifare il dominio da capo, tutto uguale ai suoi sei file): il confronto fotogramma per fotogramma ha mostrato che regole e suoni della 0.146 corrispondevano, le immagini no. **Riscritti da zero** gli shader della fase 4 (`null_film`) e dell'interno (`null_void`). Aggiunti: scossoni misurati sul video, taglio da dietro al fotogramma 136, 0,3 s in più alla fine della fase 4 con l'ultima immagine ferma (richiesta successiva), zoom lento nella fase 5, pavimento bianco della barriera, equazioni tutte bianche, testa degli immobilizzati a 30° invece di 45°, scritte della striscia che sfumano prima. Corretto: chi era immobilizzato veniva spostato da urti e contraccolpi. **Tenuti** dalla 0.146: `NullVoidSystem` (regole), `VoidBlocks`, crepe, schegge, striscia, suoni (correlazione con i file dell'utente 0,99-1). Le equazioni restano a **cono corto con la punta sulla testa**: l'utente ha riscritto "tipo una colonna corta", ma nella 0.146 aveva rifiutato la colonna; se la vuole dritta si cambia `r` in `formulas`.

0.151 (**Null, Z dell'ultimate**, richieste dell'utente): barriera in 3 s; striscia con Null di profilo animato (testa bassa → testa verso la telecamera e braccio alzato, fermo negli ultimi 0,4 s) e sfondo senza pixel; avversario rivolto verso Null per tutta la fase 4; pausa finale 0,5 s con l'audio che si spegne in un riverbero; interno nitido che gira piano in senso antiorario con il buco nero fermo; cerchi sull'acqua che non spariscono più; scintilla azzurra e un po' più lenta; blocchi di prima visibili nella fase 3; richiesta successiva: niente detriti dei blocchi sotto il pavimento quando un avversario si schianta. Trovato e corretto da Claude: bauli e oggetti fuori dalla barriera si vedevano da dentro.

0.152 (**Null, Z dell'ultimate**, richieste dell'utente): barriera senza nessuno dentro = mossa uguale ma senza avversario nella fase 4 (funzionava già quasi tutto, mancava il lampo bianco prima del buco nero); Null si gira seguendo la telecamera quando si allontana; avversario con il braccio destro come il sinistro e girato di 45°. Scelta di Claude: i 45° sono verso la sinistra dell'immagine in entrambe le inquadrature (dove se ne va Null, poi verso il buco nero); per l'altro verso si cambia il segno di `turn` in `NullVoidFx`.

0.153 (**Null, Z dell'ultimate**, richieste dell'utente): avversari nella fase 4 con la stessa posa di dopo la fase 5 (in piedi, braccia giù, testa china; i 45° della 0.152 restano); tolto l'istante in cui all'inizio della fase 5 Null aveva ancora il braccio alzato della fase 3.

0.154 (**Null, Z dell'ultimate**, richieste dell'utente): dopo la rottura gli avversari restavano per sempre nella posa china (la clip in ciclo non veniva mai fermata): ora tornano in idle in 2 secondi e solo allora si muovono; testa sempre alla stessa inclinazione (Epic Fight ci sommava lo sguardo di prima della mossa), anche per Null; chi è dentro gira la telecamera ma il personaggio resta fermo. Scelte di Claude: 2 secondi; Null, che è dentro anche lui, dopo il film resta libero di muoversi e colpire; presi anche i giocatori che volano in creativa.

0.155 (richiesta dell'utente): barra dell'ultimate azzurra come le fiamme della X di Null. Scelta di Claude: solo quella di Null, Seiran tiene il suo blu.

0.156 (richiesta dell'utente): icone della ruota dei personaggi = busto 3D dei modelli come Igris (Seiran, Null); Default = Steve, disegnato dal gioco con la sua skin. Tolti cristallo di neve, occhio e blocco d'erba.

0.157 (richiesta dell'utente): Seiran si chiama **Akaza**, Null si chiama **Gojo**. Solo i nomi che vede il giocatore; codice, file, config e salvataggi tengono i vecchi, e il comando accetta entrambi. In questo file i nomi sono ancora quelli vecchi.

**Stato 0.157.0**: consegnata, codice su GitHub. Provata in gioco (`nullvoid`, caso `wheel`: ruota e comando). Il dominio (0.154) non è ancora provato tra due giocatori veri. Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.156.0**: consegnata, codice su GitHub. Provata in gioco (`nullvoid`, caso `wheel`). Il dominio (0.154) non è ancora provato tra due giocatori veri. Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.155.0**: consegnata, codice su GitHub. Provata in gioco (`nullvoid`, caso `bar`). Il dominio (0.154) non è ancora provato tra due giocatori veri. Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.154.0**: consegnata, codice su GitHub. Provata in gioco (`nullvoid`, casi `struck,alone,film,wake,fly`). **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.153.0**: consegnata, codice su GitHub. Provata in gioco (`nullvoid`, casi `film,struck`; il taglio della fase 5 controllato in ogni fotogramma disegnato). **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.152.0**: consegnata, codice su GitHub. Provata in gioco (`nullvoid`, casi `film,alone,struck`): blocchi tornati tutti uguali. **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.151.0**: consegnata, codice su GitHub. Provata in gioco a 1600x900 (`nullvoid`, tutti i casi; `strip` prima delle ultime correzioni all'interno, che non la toccano): interno a circa 60 fps, blocchi tornati tutti uguali (`same=true`), quarta M1 dentro la barriera senza detriti (`swept` = particelle tolte), cerchi interi fotogramma per fotogramma. **Fuga da un blocco con la barriera in 3 s**: libero solo chi fa il dash al tick 0 (33,5 blocchi) o parte durante la striscia (corsa 31,2, dash 38,8); preso chi corre (17,0) o corre saltando (17,1) dal tick 0, e chi fa il dash dopo 5 tick o più. **Non provata tra due giocatori veri**; audio controllato solo sul file, non ascoltato. Limite: quadri e cornici tolti dal server non si rivedono nella fase 3 (solo i blocchi). Una frattura creata da armi di Epic Fight (non dalle nostre mosse) dentro la barriera non è bloccata. Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.150.0**: consegnata, codice su GitHub. Provata in gioco (`nullvoid`, tutti i casi: `strip,film,outside,hit,struck,first,escape`): blocchi tornati tutti uguali, colpo in fase 1 = mossa annullata e consumata, crepe diverse a ogni colpo, chi la subisce fermo nello stesso punto. Fuga da un blocco: libero chi corre, corre saltando o fa il dash al tick 0 della barriera o durante la striscia (25,6 / 31,2 / 33,2 blocchi); preso chi cammina (18,2) o parte dopo 5 tick o più. **Non provata tra due giocatori veri** e senza sentire l'audio; fps non misurati nel gioco (nel visore l'interno costa circa 4 ms a mezza risoluzione).

**Stato precedente 0.149.0**: consegnata, codice su GitHub. Provata in gioco (`igris`, caso `m1`, viste `side,front,first,one,three`): i quattro colpi arrivano, la terza spinge ancora il bersaglio di circa un blocco, spada mai fuori posto alla fine (nessuna riga `SWORD ASTRAY`). **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Prima della 0.151 (26/12/2026)**: 0.150.0 ricompilata (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash. Da quella prova vengono le richieste della 0.151.

**Sessione precedente (26/12/2026)**: 0.149.0 scaricata da GitHub su questo PC (era alla 0.146.0), ricompilata senza errori e avviata per la prova dell'utente, ma il gioco è stato chiuso dal menu senza aprire un mondo: mosse non provate in questa sessione. Nessuna modifica alla mod. Si aspettano le sue osservazioni.

**Stato precedente 0.148.0**: consegnata, codice su GitHub. Provata in gioco (`igris`, casi `m1` e `sword`: fermo, camminata, corsa, salto, prima persona; quarta M1 da fianco, davanti e in prima persona). Dopo l'ultima correzione (attacco della lama nello shader) rivista solo la prima persona. **Non provata tra due giocatori veri.** Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.147.0**: consegnata, codice su GitHub. Provata in gioco (`igris`, casi `m1` da fianco, dietro, davanti, prima persona e a vuoto, e `rest`): tutti e quattro i colpi arrivano al bersaglio, concatenati (colpi ai tick 5, 14, 24 e 38 circa), il terzo lo porta da 1,9 a 2,8 blocchi, il quarto lo lascia a terra; nessuna abilità parte. `null` rieseguito perché il motore delle M1 è lo stesso. Dopo l'ultima prova è stata solo scurita la texture dell'arco (`ig_arc.png`). **Non provata tra due giocatori veri**, né con Igris mancino in prima persona, né con un muro dietro al bersaglio. Prossimo passo: osservazioni dell'utente.

**Stato precedente 0.146.0**: consegnata, codice su GitHub. Provata in gioco (`nullvoid`: tutti i casi; `nullz` una volta). Prova di fuga da un blocco: libero chi parte al tick 0 della barriera (cammina 20,0 blocchi, corre 25,6, corre e salta 31,2, dash 33,2) o durante la striscia (31,3 / 39,1); preso chi parte dopo 5 tick o più, anche con dash continui. **Non provata tra due giocatori veri.** Non provato: colpo in fase 1 dato da un altro giocatore o da una sua abilità (solo da un mob).

26/12/2026, nessuna modifica alla mod: 0.146.0 scaricata da GitHub su richiesta dell'utente (jar della CI di `5b6c92e5`, risorse uguali ai sorgenti, nessun errore nel log della CI, che si ferma durante la scena `nullx` rossa e non arriva a `nullvoid`); zip in `releases/`. Poi, sempre il 26/12/2026, ricompilata su questo PC (`gradlew.bat build` riuscito) e avviata con `runClient` per la prova dell'utente: arriva alla schermata iniziale senza crash; osservazioni dell'utente da aspettare.

**Stato precedente**: 0.145.0 consegnata, codice su GitHub. Provata in gioco (`igris`, casi `still,sword,move,world,rest`): spada e tre pose, salto, dash, acquattato, prima persona, inventario, muro, temporale, teletrasporto; punta del cimiero ferma entro circa 6 cm in tre secondi da fermo (soffio di vento), stoffa mai dentro i blocchi, allungamento massimo 11 %, 60 fps. `nullskin` eseguito senza errori prima dell'ultima riduzione, che tocca solo `IgrisCloth`. Non provati: due giocatori veri, molti Igris insieme, mantello in acqua, mosse altrui che lo buttano a terra. Limiti noti: passando da fermo a corsa la punta della spada può entrare un istante nel terreno; contro i muri la lama li attraversa (è solo grafica); nell'inventario la spada esce un po' dal riquadro. Prossimo passo: osservazioni dell'utente, poi i colpi con la spada quando li chiede.

## 2. File modificati e perché

**0.156.0 → 0.157.0**: `CharacterType` (nomi, `byName`), `CharacterSystem` (suggerimenti del comando), `lang/*.json`, `README.md`, `AutoTest`.

**0.155.0 → 0.156.0**: `CharacterWheel`, nuovo `SteveIcon`, nuovo `tools/wheelicons.py`, `tools/nullgen.py` (tolti i vecchi disegni), `character_seiran/null.png`, eliminata `character_default.png`; `AutoTest` (caso `wheel`).

**0.154.0 → 0.155.0**: `UltimateHud` (colori), `AutoTest` (caso `bar`; `BGCOMBAT_AUTOTEST_SLOW` = finestra normale al centro, chiesta dall'utente per guardare la prova).

**0.153.0 → 0.154.0**: `NullVoidSystem` (`WAKE`, `woken`, `land`, `shatter`), `NullVoidFx` (`stand`, `pin`, `stuck`), `BGAnimations` (`wake`, testa fissa), `CombatAction`, `ClientSetup`, `NetworkManager` (protocollo 32), `anims_null.py`, clip nuova `null_u1_wake`, `AutoTest`.

**0.152.0 → 0.153.0**: `NullVoidSystem` (`nail` con `NULL_U1_BOWED`), `NullVoidFx.camera` (altezza della testa), `CombatAction`, `BGAnimations`, `anims_null.py`, `null_ik.py`, `null_poses.py`, clip `null_u1`; eliminata la clip `null_u1_victim`; `AutoTest` (scatti di ogni fotogramma al taglio).

**0.151.0 → 0.152.0**: `NullVoidFx` (`someone` con `turn`, lampo bianco fuori dal controllo su `chosen`), `null_ik.py`/`null_poses.py` (`d_foe`, `d_foe2`), clip `null_u1_victim`, `AutoTest` (caso `alone`).

**0.150.0 → 0.151.0**: nuovi `client/fx/VoidGhosts`, `tools/nullvoidtail.py`, clip `null_u1_strip`. Cambiati: `NullVoidSystem` (tempi, `towards`), `NullVoidFx` (`strip`, `stripPose`, `paint`, `inside`, `onWater`, `sweep`, `inTheWay`), shader `null_strip`, `null_void`, `null_domain`, `null_honored` (tipo 6: azzurro se `l` = 1; la scintilla dell'ultimate non cambia), `NullHonoredFx.glint`, `EffectsManager`, `SrCompassFx.lumps`, `DustFx.colorOf`, `BGAnimations`, `CombatAction`, `null_ik.py`/`null_poses.py`/`anims_null.py`, `null_void_film.ogg`, `NetworkManager` (protocollo 31), `AutoTest`.

**0.149.0 → 0.150.0**: shader `null_film.fsh`, `null_void.fsh/.json` (riscritti), `NullVoidFx` (`CUT`, `JOLT`, `shaken`, `LAST`, `HIM`, `floor`, `half`, `pin`, zoom, colori), `NullVoidSystem` (tempi da `BOW` in poi +6 tick, `onPush` anche per chi è immobilizzato), `anims_null.py` (`D_*`, `null_u1_bowed`) e le clip `null_u1`, `null_u1_bowed`.

**0.148.0 → 0.149.0**: `anims_igris_m1.py` (clip `ig_m1_3`, `ig_m1_4`, `ig_m1_v3`), `IgrisSword` (`own`, `FIRST`), `IgrisFx.landed`, `AutoTest` (viste `one`, `three`).

**0.147.0 → 0.148.0**: nuovi `client/fx/IgrisSmoke`, shader `ig_smoke`. Cambiati: `tools/igrissword.py` (e quello che genera: `igris_sword.bbmodel`, `igris_sword_parts.png`, `igris_sword_hot.png`), `IgrisSword.heat`, `IgrisFx` (fumo, lama rossa fino al tick 18 e spenta al 24).

**0.146.0 → 0.147.0**: nuovi `client/fx/IgrisFx`, `tools/efanim/anims_igris_m1.py`, `tools/igrism1.py`, `tools/igrisfxgen.py`, clip `ig_m1_1..4` e `ig_m1_v1..4`, texture `ig_*.png` e `igris_sword_hot.png`. Cambiati: `CombatAction` (`IGRIS_M1_*`), `CharacterType` (`strikes`), `SeiranM1` (tabelle `I_*`, `smash` con la durata), `CombatSystem`, `M1System`, `ClientCombatController`, `SrM1Fx`, `BladeFx`, `AnimationSystem`, `BGAnimations`, `CineCam`, `IgrisSword` (lama accesa, prima persona), `IgrisCloth` e `FighterSkin` (posizione della lama per la scia), `NetworkManager` (protocollo 30), `AutoTest` (caso `m1`), `anims.py`, `igrissword.py`.

**0.145.0 → 0.146.0**: nuovi `combat/NullVoidSystem`, `combat/VoidBlocks`, `client/fx/NullVoidFx`, shader `null_strip/film/void/domain`, clip `null_u1*`, quattro suoni, `textures/gui/null_domain_words.png`. Cambiati: `SrUltimateSystem` (`safe` accanto a `isBusy`, timer lento), i sistemi che scelgono un bersaglio (usano `safe`), `NullShotSystem`/`SrAirSystem` (sfere contro la barriera), `NetworkManager` (`VoidMsg`, protocollo 29), `FighterSkin`, `CombatHud`, `ClientCombatController`, `AutoTest` (scena `nullvoid`). `CombatConfig` non è cambiato.

**0.144.0 → 0.145.0**: nuovi `client/IgrisSword`, `tools/igrissword.py`, `tools/igrispose.py`, `tools/efanim/anims_igris.py`, `skins/igris_sword.bbmodel`, `igris_sword_parts.png`, clip `igris_idle/walk/run`; `FighterSkin` (Tool_R, spada), `IgrisCloth` (urto con la lama, `carry`, cimiero fermo), `BGAnimations`, `AnimationSystem`, `anims.py`, `build_anims.py`, `AutoTest` (`sword`, `calm`).

**0.143.0 → 0.144.0**: nuovi `client/IgrisCloth`, `tools/igrisskin.py`, `skins/igris.bbmodel`, `igris_*.png`, `character_igris.png`; `FighterSkin` (mesh, `glow`, spalle, `shapeIgris`), `CharacterType` (`IGRIS`, `moves`), blocchi delle mosse in `M1System`, `BlockSystem`, `DashSystem`, `ClientCombatController`, `BladeClient`; `CharacterWheel` (4 spicchi: Default ora in basso a sinistra), `EffectsManager`, lingue, `NetworkManager` (protocollo 28), `tools/seiranpreview.py`, `AutoTest` (`igris`).

**0.142.0 → 0.143.0**: nuovi `SrSurgeFx`, shader `sr_surge`; `SrAfterFx` (tolti `energy` e `fire`, nuovo `surge`, inquadratura `SIDE`), `SrAfterSystem` (`NEAR` 1,36, `AWAY`), `anims_seiran_after.py` e clip `sr_s6`, `sr_s6_victim`, `AutoTest` (chat pulita nelle immagini di `srmore`).

**0.141.0 → 0.142.0**: nuovi `SrAfterSystem`, `SrAfterFx`, `anims_seiran_after.py`, clip `sr_s6`/`sr_s6_victim`/`sr_s6_dead`; `SrBarrageSystem` (`more`), `SrComboFx` (`more`), `ClientCombatController` (`askMore`), `SeiranFx`, `CineCam`, `CombatAction`, `BGAnimations`, `SrM1Fx`, `CombatConfig` (`srS1MorePercent`), `NetworkManager` (protocollo 27), `AutoTest` (`srmore`).

**0.140.0 → 0.141.0**: `SrAirSystem` (`taken`), `CombatConfig` (`srU4MaxPercent`).

**0.139.0 → 0.140.0**: `CombatConfig` (danni, `srS5OrbPercent`, `srU4OrbPercent`, versione 23 con migrazione), `SrAirSystem` (ogni sfera uguale), `SeiranM1` (`SR_FLING`, `fling` comune), `M1System`, `CombatSystem`, `CombatAction`/`BGAnimations` (`SR_M1_V5`), `SrM1Fx`, `NetworkManager` (protocollo 26), `anims_seiran_m1.py` e clip `sr_m1_v5`, `AutoTest` (`srdmg`).

**0.135.0 → 0.136.0**: nuovi `NullRedSystem`, `NullRedFx`, shader `null_face`, clip `null_s2_red*` (pose `r_*`); `NullPullSystem`, `NullShotSystem` (`cool`), `SrUltimateSystem` (cura), `NetworkManager` (protocollo 25, `RedMsg`), `NullPullFx`, `NullShotFx`, `SeiranFx.onRed`, `FighterSkin`, `BladeRenderer` (viso), `ClientCombatController`, `AutoTest` (`red*`). Non provata tra due giocatori veri.

**0.134.0 → 0.135.0**: `SrUltimateSystem` (`push`, `onFall`), `CombatConfig` (`nullUltPushRadius`, `nullUltPush`), lingue, `AutoTest` (`nullpush`).

**0.133.0 → 0.134.0**: `null_honored.fsh` (tipo 7, `wound`), `NullHonoredFx` (`hoops`, `round/high/away`), `AutoTest` (caso `watch`).

**0.132.0 → 0.133.0**: `NullHonoredFx` (`Bit`, `whirl`, `throwOff`, `crumble`, `debris`), `AutoTest` (più scatti da fuori dopo la colonna).

**0.131.0 → 0.132.0**: `NullHonoredFx` (`beam`, `loading`, `glint`, `storm`; tolti `wall` a cilindro, `bolt`, `sparkle`), `null_honored.fsh` (tipi 7-10), `AutoTest` (viste `outside` e `far`). Provato in un solo client (camera libera al posto dell'altro giocatore), non con due giocatori veri.

**0.130.0 → 0.131.0**: nuovi `NullHonoredSystem`, `NullHonoredFx`, shader `null_honored`, `sounds/null_honored.ogg`, `tools/nulleyes.py` con `null_skin_half/open/wide.png`, clip `null_ult`/`null_ult_self`; `SrUltimateSystem.honored`, `NetworkManager` (protocollo 24, `HonoredMsg`), `FighterSkin` (occhi, sagoma nera, vento nei capelli), `AnimationSystem`, `NullCounterFx` (viso condiviso), `null_ik.py` (`straight`), `AutoTest.nullUltScene`.

**0.129.0 → 0.130.0**: `null_red.fsh` (`sphere`, `outbreak`, `solid`), `AutoTest.nullCScene` (tasto tenuto 6 s in `back` e `first`).

**0.128.0 → 0.129.0**: `NullShotFx.picture`, `null_red.fsh` (`breath` in `sphere`).

**0.127.0 → 0.128.0**: `NullShotFx` (`threads`, `DISC`), `null_red.fsh` (`sphere`, `flecks`).

**0.126.0 → 0.127.0**: `tools/nullmodel.js`, `null_blockbench.bbmodel` e i file che ne escono (`skins/null.bbmodel`, `null_skin.png`, `null_parts.png`), `FighterSkin.shapeNull` e `tools/seiranpreview.py`.

**0.125.0 → 0.126.0**: `NullShotSystem`, `NullShotFx`, nuovo shader `null_red`, `SeiranFx`, `ClientCombatController`, `NetworkManager` (protocollo 23, `ShotMsg`), `ShoulderCam`, `GuardFx.redden`, `BGAnimations.aimSideOn`, `CombatAction`, `null_ik.py`/`null_poses.py`/`anims_null.py`, clip `null_s3_charge`/`null_s3_hold`/`null_s3` (tolte `_dash`/`_miss`/`_victim`/`_dead`), `NullFlame` senza la sfera, `AutoTest.nullCScene`.

**0.124.0 → 0.125.0**: nuovi `tools/nullmodel.js`, `tools/null_blockbench.bbmodel`, `tools/nullexport.py`, `skins/null.bbmodel`, `null_skin.png`, `null_parts.png`; `SeiranSkin` è diventato `FighterSkin` (serve a tutti e due); `BladeRenderer` (occhio per la G), `GuardFx` e nuovo shader `null_guard` (contorno sulla sagoma), `AutoTest` (`nullskin`), `tools/seiranpreview.py` (`BGWHO=null`).

**0.123.0 → 0.124.0**: nuovo `sounds/sr_ruin.ogg`; `SrNovaSound` è diventato `SrFilmSound` (serve a tutte e due le mosse); `SrRuinFx` (agganci), `SrNovaFx`, `ModSounds`, `sounds.json`, lingue, `AutoTest` (`u1`: suoni nel log).

**0.122.0 → 0.123.0**: nuovi `sounds/sr_nova.ogg`, `client/fx/SrNovaSound`; `SrNovaFx` (agganci), `ModSounds`, `sounds.json`, lingue, `AutoTest` (`u3`: suoni nel log). Non provato: come lo sente un altro giocatore vero.

**0.121.0 → 0.122.0**: nuovi `shaders/include/sr_light.glsl` e `tools/srlight.py`; shader `sr_flake/flame/nova/punch/punish/ruin`, `SeiranFx` (`v`, `raw`), `NullFx` (usa `raw`), `PhotonFx` (`cold`), texture blu `sr_*.png`, `srcombogen.py`, `srs4gen.py`.

**0.120.0 → 0.121.0**: `client/SeiranSkin.java` (`shape`, `body`), `client/BladeRenderer.java`, `tools/seiranpreview.py`, `tools/seiranskin.py` e i file che genera.

**0.119.0 → 0.120.0**: `tools/seiranskin.py` e i file che genera.

**0.118.0 → 0.119.0**: `tools/seiranskin.py` e i file che genera, posa `spread` in `tools/seiranpreview.py`.

**0.117.0 → 0.118.0**: `tools/seiranskin.py` e i file che genera.

**0.116.0 → 0.117.0**: `tools/seiranskin.py` e i file che genera, `tools/seiranpreview.py`, `client/SeiranSkin.java` (`Bend`).

**0.115.0 → 0.116.0**: `tools/seiranskin.py` e i file che genera.

**0.114.0 → 0.115.0**: solo `tools/seiranskin.py` e i file che genera (`seiran.bbmodel`, `seiran_skin.png`, `seiran_parts.png`).

**0.113.0 → 0.114.0**: nuovi `client/SeiranSkin`, `skins/seiran.bbmodel`, `seiran_skin.png`, `seiran_parts.png`, `tools/seiranskin.py`, `tools/seiranpreview.py`; `BladeRenderer` (layer), `SeiranFx` (sprite dell'ingresso in alpha), `AutoTest` (`skin`). Non visti negli screenshot: le braccia in prima persona, il riquadro dell'inventario, due giocatori veri.

**0.112.0 → 0.113.0**: nuovi `SrFlakeFx`, shader `sr_flake`, `sr_flake_signs.png`, `tools/srflakegen.py`; `SrCompassFx`, `SrNovaFx`, `SrNovaSystem` (`CRYSTAL`, `COPIES`), `SrAirFx`; `AutoTest` (`flake`); tolti `sr_compass*.png`.

**0.111.0 → 0.112.0**: `SrPunchFx.normal`, `energy` in `SrM1Fx`/`SrRushFx`/`SrCompassFx`, `SeiranFx` (dash), `SrComboFx`.

**0.110.0 → 0.111.0**: `SrM1Fx` (`LESS`, `FEWER`), `SrPunchFx`, `SrComboFx`.

**0.109.0 → 0.110.0**: `SrM1Fx` (`LESS`), `SrPunchFx` (`less`), `SrComboFx` (Z normale).

**0.108.0 → 0.109.0**: `anims_seiran_ruin.py` (`fold` fisso), clip `sr_u2_victim`, `SrRuinSystem` (`FLUNG` 16, arco alto 3,2).

**0.107.0 → 0.108.0**: `anims_seiran_ruin.py` (`fold`, `_two`), clip `sr_u2`/`sr_u2_victim`, `SrRuinFx.fists` (luce dietro i due), `AutoTest` (`u1`, caso `film`).

**0.106.0 → 0.107.0**: `anims_seiran_nova.py` (`_kick`), clip `sr_u5`, `SrNovaFx` (piede di ogni calcio).

**0.105.0 → 0.106.0**: `SrNovaSystem` (`FLUNG`, `SLIDE`, `KICKS`, `act`, `follow`/`where` comuni a server e client), `SrNovaFx` (`of`, `place`, `follow`, `sole`, `blows`), `SrPunchFx` (`trail`, `outline`), `ClientCombatController.applyMovement`, `anims_seiran_nova.py` (`_kick`) e clip `sr_u5`, `AutoTest.novaStruck`.

**0.104.0 → 0.105.0**: `SrNovaFx` (`columns`, `blows`, inquadrature 54-114), shader `sr_nova`, `SrNovaSystem` (`COPIES`, `PUNCH_END`), `anims_seiran_nova.py` e clip `sr_u5`.

**0.103.0 → 0.104.0**: `SrNovaSystem`, `SrNovaFx` (riscritto), nuovo shader `sr_nova`, `anims_seiran_nova.py` e clip `sr_u5`, `sr_u5_miss`, `sr_u5_victim`, `AutoTest` (`u3`, caso `film`).

**0.102.0 → 0.103.0**: nuovi `SrPunchFx`, shader `sr_punch`; `SrComboFx.energy`; `SrPunchFx.brush` in `SrRuinFx`, `SrLegsFx`, `SrNovaFx`; liste dei pezzi visibili nel pacchetto in `SrComboFx`, `SrFlame`, `SrAirFx`; `AutoTest` (fotogrammi consecutivi in `srz`).

**0.101.0 → 0.102.0**: nuovi `SrPaintFx`, shader `sr_paint`, `tools/srpaintgen.py`, texture `sr_p_*`; `SrComboFx` (`play`/`paint`), `anims_seiran_combo.py` e clip `sr_s1`, `AutoTest` (`srz`, `srbase`).

**0.100.0 → 0.101.0**: `null_ik.py`, `null_poses.py`, `anims_null.py`, clip `null_s3_dash`, `null_s3`, `null_s3_miss`.

**0.99.0 → 0.100.0**: `NullShotSystem`, `NullShotFx`, `SeiranFx` (fase 0), `CombatAction`, `BGAnimations`, `NetworkManager` (protocollo 22), pose `c_wind`/`c_dash`, clip `null_s3_dash`, `null_s3`, `null_s3_miss`, `AutoTest`.

**0.98.0 → 0.99.0**: `NullShotFx`, `NullFlame`, `null_flame.fsh` (sfera ed esplosione), `null_ik.py`/`null_poses.py`/`anims_null.py`/`null_s3.json` (braccio).

**0.97.0 → 0.98.0**: nuovi `NullShotSystem`, `NullShotFx`, clip `null_s3*` (`null_ik.py` pose `c_*`, `anims_null.py`); `NullFlame` e `null_flame.fsh` (fuoco rosso); collegamenti in `SeiranFx`, `NullFx`, `CombatHud`, `NetworkManager` (protocollo 21), `SrUltimateSystem`, `CombatSystem`, `CombatConfig`; `AutoTest.nullCScene`.

**0.96.0 → 0.97.0**: `NullPullSystem` (`plan`, `begin`/`act`), `AutoTest` (`struck` nella X).

**0.95.0 → 0.96.0**: `NullCounterFx` (film per tutti e due, `face`/`cling`/`near`), `BladeRenderer` (posizione dell'occhio), `NullCounterSystem` (il giocatore colpito si muove da solo; `act` per i test), `SeiranFx.turnLocked` (giro fluido), `AnimationSystem` (niente contorno nella G), `NetworkManager` (protocollo 20), `AutoTest` (`struck`, `struck1`), `null_ik.py`/`null_poses.py`/`null_s4.json` (guardia).

**0.93.0 → 0.94.0**

| File | Perché |
|---|---|
| `combat/NullCounterSystem.java` | Nuovi tempi; `Frame`: giro sulla gamba, lancio a sinistra, scelta del lato con più spazio |
| `client/fx/NullCounterFx.java` | Nuove inquadrature, scia dell'occhio, colpi bianchi del calcio |
| `client/fx/SeiranFx.java` | Visuale bloccata: `hisYaw`, `turnLocked` per il giocatore colpito |
| `client/fx/NullPullFx.java` | Tolto l'hitlag degli effetti della vecchia G |
| `client/AutoTest.java` | `BGCOMBAT_AUTOTEST_CASES`, tempi del test |
| `tools/efanim/null_ik.py`, `null_poses.py`, `anims_null.py`, `author.py` | Pose `g_*`, clip `null_s4*`, `O()` e `turned()` |

## 3. Decisioni e vincoli
**Regole generali**
- Rispondere in italiano. Solo asset originali. Effetti in Java.
- A ogni modifica della mod: versione nuova, zip (jar + README + preview), commit e push. Non chiedere se provare la mod: provarla e mandare lo zip.
- Test solo su Null, salvo modifiche che riguardano direttamente Seiran.
- Niente di Seiran su Null, e le M1 di Seiran non si toccano.

**G di Null (0.94)**
- La richiesta della 0.94 vale più di quelle di prima: calcio che gira, fase 3 da dietro e fase del calcio di fianco **adesso sono voluti**.
- **L'avversario sta con i piedi a terra**, fermo nella posa di fine fase 3 finché il calcio non arriva; **Null è sospeso in aria**.
- Niente aura viola davanti all'avversario (c'è nel video, l'utente l'ha fatta togliere). Nessuno sfondo finto.
- Uccide solo a `LAND`. Tempi e posizioni stanno in `NullCounterSystem`; `S4_*` in `anims_null.py` va tenuto uguale.
- Se cambia `g_run*`, va rifatta `EYE` in `NullCounterFx` (la fase 2 legge l'occhio dalla posa disegnata).
- La vecchia G è nel commit `d7af9b2`.

## 4. Tentativi falliti: NON ripetere
**Rifiutati dall'utente**
- G: sfondo nella fase 2; avversario che fluttua; aura viola; Null più in alto nella fase 2 che nel calcio (stessa altezza, 0,62).
- Dominio di Null: barriera a blocchi (rivuole quella bianca liscia); equazioni a colonna (cono con la punta sulla testa); crepe a raggiera regolare.
- Z di Null: nuvole grigie e pavimento grigio a lastre.
- Fiamme "realistiche" (fumo morbido).

**Errori tecnici**
- Stoffa di Igris: coesione delle ciocche anche per il lungo = coda a zig-zag; uscita "verso l'alto" dai blocchi = il mantello sale sui muri; urti delle gambe a piena forza = mantello sopra la testa in corsa.
- Dominio: profondità dell'acqua calcolata senza l'ondeggiamento della camminata, o solo con la matrice ma dall'occhio non spostato = cerchi tagliati o assenti.
- `tilt` nel Root si applica dopo lo yaw: girando una posa si spostano anche le gambe. Usare `O()` e `author.turned`.
- `build_anims.py` riscrive tutte le clip in CRLF: rigenerare solo quelle toccate e togliere i `\r`.
- Non compilare né cambiare i sorgenti con un client aperto; mai due client insieme.

## 5. Prossimo passo
00. **Dominio di Null (0.154)**: correzioni dell'utente dopo averlo visto; prova tra due giocatori veri (blocchi che tornano, film per chi è dentro, crepe per chi è fuori). X, C e G dell'ultimate di Null: quando le chiede.
0. **Igris**: correzioni dell'utente su spada e fumo (0.148) e sulle M1 (0.149) dopo averle provate; poi, quando li chiede, parata, colpo del dash, ingresso, abilità e ultimate.
1. **Provare la G tra due giocatori veri** (finora solo contro mob): server + 2 client con l'ultima versione, uno preme G e l'altro lo colpisce entro 0,5 s. Il lato di chi viene colpito è provato solo in un client (casi `struck`): con la latenza vera controllare che nel film si muova fluido durante il calcio e il volo, e che la telecamera torni alla sua visuale. Se qualcosa non va: `SeiranFx.onCounter` e `NullCounterFx`.
2. Applicare le eventuali correzioni dell'utente alla C e alla G di Null, e alla Z di Seiran. (Lo stile della Z è già sulle altre mosse dalla 0.112, tranne le due G.) Il film di attivazione dell'ultimate tiene il fiocco vecchio: deciso dall'utente, non riproporlo.
3. La C di Null (0.126) e la **Supernova di Seiran** tra due giocatori veri sono da provare (il lato di chi le subisce è provato solo in un client, caso `struck`). Nella stessa prova guardare anche la X di Null più veloce per avversario ed esterni (0.136) e la X + C (0.137).
4. `SeiranFx.limb` 5 e 7 (piedi) cadono dalla parte sbagliata del ginocchio quando la gamba è piegata o alzata (`BladeRenderer`: -0,72 invece di circa +0,36). La Supernova usa `SrNovaFx.sole`; le altre mosse (C normale di Seiran, Null) non sono state toccate: correggere solo se l'utente vuole, poi riguardarle.

**Verifiche fatte sulla 0.96.0**: `nullg` in tutti i casi, compresi `struck`/`struck1`.

**Sulla 0.94.0**: `nullg` in tutti i casi (nessun attacco, prima persona, terza davanti/dietro, da fuori con l'avversario che muore, muro e soffitto basso, colpo in ritardo) e `nullx`. `null` e `nullz` non ripetuti. **Non provate**: le prese di Seiran (Z, X) contro la guardia di Null.

Test (Git Bash, `JAVA_HOME` come in `CLAUDE.md`, ~2,5 min, immagini `run/screenshots/bg_nullg_*`):

```bash
BGCOMBAT_AUTOTEST=true BGCOMBAT_AUTOTEST_ONLY=nullg ./gradlew runClient
```
