# Battlegrounds Blades (bgblades) — Forge 1.20.1 + Epic Fight

Combattimento in stile Roblox Battlegrounds con un nuovo personaggio: il **demone delle lame**.
Animazioni con il motore di Epic Fight (richiesto). Il personaggio esplosivo è sul ramo `forge`
(mod `bgcombat`), messo da parte.

Requisiti: Minecraft 1.20.1, Forge 47.x, Epic Fight 20.14.x, GeckoLib 4.4.x.

## Comandi

| Azione | Tasto |
|---|---|
| Trasformazione (on/off) | V |
| M1 (fendenti con le lame) | tasto attacco (sinistro) |
| Scatto (dash) | Q (+ W/A/S/D per la direzione) |
| Parata | F |
| Abilità 3 (corsa impalante, solo lama) | C |

## Trasformazione (V)

Premi V: il personaggio si piega in due, poi spalanca le braccia e **le lame escono dagli avambracci**
(dal gomito fin quasi ai piedi, sporgono di due pixel sopra e sotto il braccio) con sangue e scintille;
poi butta indietro la testa e **una spada esce dalla fronte**, uguale a quelle delle braccia, puntata in avanti e un po' in alto. Resta trasformato finché non
premi di nuovo V (lame e spada della fronte rientrano). Il combattimento (M1, scatti, parata) è attivo solo da trasformato.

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
riesce dall'avambraccio. Config: `rushFinalEnabled`, `rushFinalDashSpeed`, `rushFinalHoldTicks`.
Config: `rushCooldownTicks`, `rushStanceTicks`, `rushRunTicks`, `rushSpeed`, `rushReach`, `rushCatchDamage`,
`rushHoldForward`, `rushHoldLift`, `rushHoldDamage`, `rushHoldEvery`, `rushThrowDamage`.

## M1 con le lame

1. fendente orizzontale con il braccio destro;
2. fendente con il sinistro;
3. doppio fendente a X dall'alto;
4. braccia incrociate che si spalancano con un affondo (finale: sbalza via il bersaglio).

In aria: gli stessi fendenti; salto + 4° colpo = doppio colpo verso il basso che schianta a terra.
Ogni colpo: schizzi di sangue, scintille d'acciaio, lampo rosso.

Valori in `config/bgblades.json`.
