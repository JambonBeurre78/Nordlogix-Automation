# Minecraft Automation 0.6.0-proto : guide de test / test guide

NeoForge 1.21.1 (21.1.194+). Create 6 est optionnel / Create 6 is optional.
**Prototype** : les mondes de test peuvent casser d'une version à l'autre / test worlds may break between versions.

**Valeurs numériques et ComputerCraft** : mots `%MW` (réels), comparaisons `%X`, calculs (MOVE, ADD, SUB, MUL, DIV, MIN, MAX, SCALE), liaisons avec n'importe quel périphérique CC. Voir `docs/COMPUTERCRAFT.md`.

## Installations toutes faites : `/mca demo <nom>` (op / creatif)

Pose une installation complete (armoire garnie, cable alimente par une alimentation creative, modules, leviers, programme charge et en RUN) **au nord de toi** : regarde vers le nord. Efface la zone (17 x 7 blocs), a faire sur un terrain plat.

| Demo | Ce que c'est |
|---|---|
| `traffic_light` | Feu tricolore : leve I0 = marche, vert 5 s / orange 2 s / rouge 5 s sur 3 lampes |
| `conveyor` | Convoyeur : I0 marche, I1 arret, I2 grande vitesse, borne moteur D0 sur un moteur Create (ou signal redstone sans Create) |
| `mdg_motors` | 3 petits moteurs de Mekanism Diesel Generators (1, 2, 3 blocs) sur D0, D1, D2 : 64 / 128 / 192 tr/min, grande vitesse 128 / 192 / 256 (demande MDG + Create) |

Avec un moteur MDG a cote d'une borne moteur, la borne regle sa vitesse et **n'envoie plus de redstone** (un moteur MDG s'arrete au moindre signal redstone, comme un embrayage). L'alimentation creative donne maintenant aussi du FE aux blocs voisins (moteurs...).

## FR : monter une armoire en 5 minutes

1. **Sections d'armoire** : pose une `Section d'armoire` (1 x 2 blocs). Pose-en d'autres **à côté, même orientation** :
   elles se rejoignent en une seule armoire (jusqu'à 8 sections). Plus de sections = plus de place dans le rack
   (8 emplacements par section).
2. **Clic droit** : toutes les portes s'ouvrent, l'écran du rack apparaît. Mets dedans :
   - une **alimentation PS 10A** (10 A sur le fond de panier) ;
   - un **CPU NX-1200** (2 A) : le programme est enregistré **sur le CPU** (tu peux le sortir et le mettre dans une autre armoire) ;
   - des **cartes DI 8** (entrées I0-I7, puis I8-I15 pour la 2e carte...) et **DQ 8** (sorties Q0-Q7...), 1 A chacune ;
   - des **variateurs VF-1** (3 A chacun) : D0, D1...
   - Si l'alimentation ne suffit pas, ajoute-en une autre : sinon, défaut "alimentation surchargée".
3. **Sur le terrain** :
   - `Module d'entrée TOR` : lit la redstone autour de lui (levier, bouton, capteur...). Clic droit = voie suivante (I0, I1...).
   - `Module de sortie TOR` : émet de la redstone quand sa sortie (Q0, Q1...) est active.
   - `Boîte à bornes moteur` : voie D0..D7. Collée à un **moteur créatif / régulateur de vitesse Create** (ou un moteur
     de Mekanism Diesel Generators), elle règle sa vitesse ; sans Create, elle sort un signal redstone de 0 à 15
     (15 = 256 tr/min).
   - **Câbles façon AE2** : câble de terrain (fin) et câble dense (gros, 4 fins), neutres ou de 16 couleurs (8 câbles autour
     d'une teinture, ou clic droit avec une teinture ; seau d'eau = neutre). Deux couleurs différentes ne se branchent pas
     (lignes parallèles côte à côte), le neutre se branche sur tout. Pas de canaux.
   - **Câble de terrain** : un seul câble porte l'énergie, les signaux TOR et le bus. Relie l'armoire (n'importe quelle
     section) aux modules avec du câble ; un module collé à une section compte aussi.
   - **Modem sans fil** : posé sur un câble, il relie son réseau aux autres modems de la même fréquence (clic droit =
     fréquence 0..15) à moins de 64 blocs. Il ne transporte que les données, pas l'énergie.
   - **Énergie (comme AE2)** : l'armoire consomme du FE (2 FE/t par ampère du rack + jusqu'à 32 FE/t par variateur selon la
     vitesse). Branche n'importe quel générateur ou câble FE (Mekanism, MDG...) sur le câble de terrain ou sur l'armoire.
     En créatif : `Alimentation créative`. Sans énergie : défaut "pas d'énergie", la CPU passe en STOP.
4. **Programme** : bouton `Programme >`.
   - Clic gauche sur une case = contact NO / NF (ou instruction de sortie : bobine, S, R, TON, TOF, CTU, RES).
   - Clic droit = change de zone (I, Q, M, T, C, D, S), molette = numéro.
   - Molette sur une tempo / un compteur = consigne.
   - Panneau `Variateurs` : molette = vitesse 1, Maj + molette = vitesse 2, Ctrl + molette = rampe.
   - Modèles : marche / arrêt, clignotant, feu tricolore, compteur, **convoyeur (D0)**.
   - **RUN** pour démarrer : les contacts passants s'allument en vert (vue en ligne).
5. **PC portable d'ingénierie (NX Studio)** : pose le `PC portable` sur un câble de terrain (ou contre une section). Clic droit :
   un vrai petit TIA Portal.
   - **Arborescence du projet** : configuration des appareils (racks, adresses, références), en ligne & diagnostic (voyants,
     défauts, énergie, variateurs), Main [OB1], table de variables. En bas : **appareils accessibles** sur le bus (modems compris).
   - **Éditeur CONT (LAD) ou LOG (FBD)** par réseau (boutons LAD / FBD) : en FBD, des **portes** `&`, `>=1`, `X` (ET, OU, OU exclusif)
     avec entrées inversées (clic sur le petit trait). Palette **Instructions** à droite : choisis une instruction, puis clique sa place.
     Molette = numéro d'adresse, clic droit = zone, Suppr = enlever. Titre de réseau : clic sur le titre.
   - **Variables** : à la compilation, chaque adresse reçoit un nom (Tag_1...) ; renomme-les et commente-les dans la table, l'éditeur
     affiche les noms. Les variables partent avec le programme dans la CPU.
   - Barre d'outils : **Compiler** (erreurs bloquantes, ex. une tempo sur une sortie Q), **Charger dans l'appareil**, **Charger depuis**,
     **En ligne** (barre orange), **Visualisation** (flux vert = vrai, pointillés bleus = faux, comme TIA), RUN / STOP.
     En ligne, clique une valeur M dans la table pour la **forcer**.
   - Le projet reste dans le PC, même cassé : emporte-le vers une autre armoire.
   - **Fichiers externes (IA)** : chaque PC a un numéro et un dossier `<monde>/mcautomation/laptops/<n>/` avec `project.json`.
     Une IA (Claude Code...) peut y écrire le programme : il est rechargé en 2 s. Voir `docs/AI_PROGRAMMING.md`.
6. Exemple "convoyeur" : I0 = marche, I1 = arrêt, I2 = vitesse rapide, Q0 = voyant "en marche", D0 = le moteur.
   Le moteur monte en vitesse avec la rampe, et redescend à l'arrêt.

Retours bienvenus : bugs, idées de cartes, d'instructions, de machines à piloter.

## EN: build a cabinet in 5 minutes

1. Place `Cabinet Section` blocks (1 x 2) side by side, same facing: they join into one cabinet (up to 8 sections,
   8 rack slots each).
2. Right click: the doors open on the rack. Mount a **PS 10A power supply**, an **NX-1200 CPU** (the program is stored
   on the CPU), **DI 8 / DQ 8 cards** (I0-I7, Q0-Q7, then the next 8 per extra card) and **VF-1 drives** (D0, D1...).
   (The VF-1 drive card is legacy since 0.23: use the standalone **VF-2 drive** block and a **NET network card**, see `DRIVES.md`.)
   Watch the backplane budget (PSU 10 A; CPU 2 A, cards 1 A, drive 3 A).
3. Field: `Digital Input Module` (reads redstone), `Digital Output Module` (emits redstone), `Motor Terminal Box`
   (sets the speed of an adjacent Create creative motor / speed controller, or outputs analog redstone without
   Create). Right click = next channel.
   **Field cable**: one cable carries power, I/O signals and the bus. Run it from any cabinet section to the modules
   (a module touching a section also counts). **Wireless modem**: placed on a cable, bridges its network to every modem
   on the same frequency (right click = 0..15) within 64 blocks; data only, no power.
   **Power (AE2-like)**: the cabinet draws FE (2 FE/t per rack amp + up to 32 FE/t per drive at full speed). Plug any
   FE source into the field cable or the cabinet; creative: `Creative Power Feed`. No power = "no power" fault, CPU stops.
4. `Program >`: left click = contact / instruction type, right click = address area, wheel = address number; wheel on
   timers / counters = preset; drives panel: wheel = speed 1, shift = speed 2, ctrl = ramp. Templates included.
   **RUN**, and watch the power flow live.
5. **Engineering laptop (NX Studio)**: place the `Engineering Laptop` on a field cable (or against a section), right click: a small
   TIA Portal. Project tree (device configuration, online & diagnostics, Main [OB1], tag table, accessible devices on the bus), LAD or
   FBD per network with `&`, `>=1`, `X` gates and negated inputs, instruction palette, tag table with names and comments (default
   Tag_n names when compiling; they travel with the program into the CPU), compile / download / upload, go online (orange bar),
   monitoring (green = true, dashed blue = false), modify M bits from the tag table, RUN / STOP. The project stays in the laptop item.
   Each laptop has a folder `<world>/mcautomation/laptops/<id>/` with `project.json`: an AI assistant can write the program
   there, it is reloaded within 2 s (see `docs/AI_PROGRAMMING.md`).
6. **Cables (AE2 style)**: thin and dense field cables, neutral or in 16 colours (8 cables around a dye, or right click
   with a dye; water bucket = neutral). Two colours never join, neutral joins all. No channels.

## Analog I/O (0.6.1)
- Rack cards **AI4** (`%IW0-3`) and **AQ4** (`%QW0-3`), values 0-15.
- Field devices: **Analog Input Module** (reads the redstone strength around it, e.g. a comparator) and **Analog Output Module** (emits `%QWn` as redstone strength).
- Try: a MOVE calculation `%QW0 = %IW0` in the Values page, a lever/comparator next to the input, a lamp next to the output.

## Refinery start-up program (0.6.4)
`/mca demo refinery` builds a cabinet (4 drives, 4 levers, 4 lamps) and loads `mcautomation_ai/examples/refinery_startup.json`
(also usable as a project file for any laptop): I0 start, I1 stop, I2 emergency shutdown, I3 product tank full. Sequence: crude pump D0,
separator D1 (+3 s), furnace Q0 and air cooler D2 (+5 s), column Q1 and vacuum pump D3 (+8 s); Q3 = all running, Q2 = alarm.
With MDG + Create the drives are MDG small motors; wire D0..D3 / Q0..Q1 to your own refinery.

## Refinery plant demo (0.7.0)
`/mca demo refinery_plant` (needs MDG, Create and Mekanism): builds the whole MDG refinery (`/mdg demo refinery_full`: 15 units, piped,
powered by two V16) and, south of it, a control room. The cabinet is powered by the V16 grid through a Mekanism cable (no creative power feed:
wait for the V16s to start, the cabinet restarts in RUN by itself once the power is back). Seven W22 motors (crude pump, separator, vacuum
pump, coker, FCC blower, gasoline pump, diesel pump) each get a motor terminal + a field cable + a wireless modem (frequency 3, range 128).
Levers: I0 start, I1 stop, I2 emergency shutdown. Program: `mcautomation_ai/examples/refinery_plant.json`.
Dev run: `./gradlew runClient -Pcreate=true -Pmekanism=true -Pmdg=<mdg jar>`.

## ME coupler (AE2, 0.8.0)
Optional: needs Applied Energistics 2 (the block only exists when it is loaded). The **ME coupler** has its back on an AE2 cable (or any ME
block) and its head against a field cable or a cabinet. Sneak + right click with an item = watch it; the stock in the ME network then appears
in `%MW8`..`%MW15` of the cabinet (first watched item = `%MW8`, 8 items max); sneak + empty hand = forget; right click = list the stocks.
In `/mca demo refinery_plant` with AE2 there is an ME bay behind the cabinet: coupler + energy acceptor (powered by the V16 grid) + drive with a
4k cell, watching petroleum coke (`%MW8`) and sulfur (`%MW9`); the coker stops while the coke stock is above 1000 (compare `%X0`).
Dev run: `./gradlew runClient -Pae2=true` (GuideME is added automatically).

## Data probe (0.9.0): machine data without ComputerCraft
Put a **Data Probe** against any machine or tank (it reads the energy, fluid and item capabilities of the block it faces) and plug it on the
field cable: probe n (channel 0..3, right click to change) gives the cabinet `%MW(16+4n)` energy %, `%MW(17+4n)` fluid mB, `%MW(18+4n)` fluid %,
`%MW(19+4n)` item count. Right click also prints the values. `%MW` now has 32 words. `/mca demo refinery_plant` runs a field cable bus through
the whole refinery (terminals on the W22 motors, probes on the product tanks), with a laptop next to the cabinet.

## Peripheral data without a computer (0.10.0)
With ComputerCraft installed (only the mod, no computer), a **Data Probe** reads the full ComputerCraft peripheral API of the block it faces:
Mekanism machines (digital miner, induction matrix, energy cubes...), MDG engines, any mod that exposes peripherals. In NX Studio, page
"ComputerCraft peripherals": the probes appear as `probe0`..`probe3` with their methods; bind one (`getEnergyFilledPercentage` -> a `%MW` tag,
`setAutoEject` <- a tag...). Bindings run natively every second. In `project.json`: `{"peripheral": "probe0", "method": "getEnergy", "tag": "Battery", "dir": "in"}`;
a dotted method digs in a table result (`getTanks.cold.amount`). Probes also keep giving the generic energy / fluid / item words (`%MW16`..).

## ME network adapter, patch cabinet, PLC to PLC (0.11.0)
- **ME Network Adapter** (`me_coupler`): back on an ME / fluix cable, head on a field cable or a cabinet. Two field networks with an adapter each on the same
  ME grid are one automation network. **Rule:** if the ME grid has a controller, an adapter only carries the bus when its own field network
  has a **Patch Cabinet** (armoire de brassage informatique, 1 x 2) touching it; without a controller it carries it freely. Test `meBridgeNeedsPatchCabinet`.
- **Auto-named probes:** a data probe is named like ComputerCraft names the machine it faces (`basicEnergyCube_0`...), numbered by position.
- **PLC to PLC:** every other cabinet on the bus is a peripheral `plc_0`, `plc_1`... (`isRunning`, `getFault`, `read.<Tag>`, `write.<Tag>`). Test `plcsAreEachOthersPeripherals`.
