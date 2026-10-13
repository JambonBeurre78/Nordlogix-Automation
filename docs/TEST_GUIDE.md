# Minecraft Automation 0.2.0-proto : guide de test / test guide

NeoForge 1.21.1 (21.1.194+). Create 6 est optionnel / Create 6 is optional.
**Prototype** : les mondes de test peuvent casser d'une version à l'autre / test worlds may break between versions.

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
   - Tout se relie tout seul à l'armoire la plus proche dans un rayon de 16 blocs.
4. **Programme** : bouton `Programme >`.
   - Clic gauche sur une case = contact NO / NF (ou instruction de sortie : bobine, S, R, TON, TOF, CTU, RES).
   - Clic droit = change de zone (I, Q, M, T, C, D, S), molette = numéro.
   - Molette sur une tempo / un compteur = consigne.
   - Panneau `Variateurs` : molette = vitesse 1, Maj + molette = vitesse 2, Ctrl + molette = rampe.
   - Modèles : marche / arrêt, clignotant, feu tricolore, compteur, **convoyeur (D0)**.
   - **RUN** pour démarrer : les contacts passants s'allument en vert (vue en ligne).
5. Exemple "convoyeur" : I0 = marche, I1 = arrêt, I2 = vitesse rapide, Q0 = voyant "en marche", D0 = le moteur.
   Le moteur monte en vitesse avec la rampe, et redescend à l'arrêt.

Retours bienvenus : bugs, idées de cartes, d'instructions, de machines à piloter.

## EN: build a cabinet in 5 minutes

1. Place `Cabinet Section` blocks (1 x 2) side by side, same facing: they join into one cabinet (up to 8 sections,
   8 rack slots each).
2. Right click: the doors open on the rack. Mount a **PS 10A power supply**, an **NX-1200 CPU** (the program is stored
   on the CPU), **DI 8 / DQ 8 cards** (I0-I7, Q0-Q7, then the next 8 per extra card) and **VF-1 drives** (D0, D1...).
   Watch the backplane budget (PSU 10 A; CPU 2 A, cards 1 A, drive 3 A).
3. Field: `Digital Input Module` (reads redstone), `Digital Output Module` (emits redstone), `Motor Terminal Box`
   (sets the speed of an adjacent Create creative motor / speed controller, or outputs analog redstone without
   Create). Right click = next channel. They link to the nearest cabinet within 16 blocks.
4. `Program >`: left click = contact / instruction type, right click = address area, wheel = address number; wheel on
   timers / counters = preset; drives panel: wheel = speed 1, shift = speed 2, ctrl = ramp. Templates included.
   **RUN**, and watch the power flow live.
