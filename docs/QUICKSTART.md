# Getting started / Premiers pas (Nordlogix 1.0.x)

Short version of what the community asks first. Every block name below is the in-game name. For a guided build use `/mca demo <name>`
(`docs/TUTORIALS.md`): `basics`, `drive`, `counter` show exactly the steps below with signs along the installation.

---

## EN

### 1. Power a PLC
1. Place a **Cabinet Section** (1 x 2). Right click: the rack opens. Mount a **Nordlogix PS 10A Power Supply** and a **Nordlogix NX-1200 CPU** (the
   program is stored on the CPU). Add a **NET-4 Network Card** if you want drives or robots.
2. The cabinet is a node of an **AE2 (ME) network**: run **ME cable** (any AE2 cable) from it to everything else (couplers, HMI, laptop).
3. Give it FE: any FE source touching the cabinet or on the ME cable (a Mekanism / MDG generator, a cable from a cube, ...). For tests only: a
   **Demo Power Source** block (infinite FE). No FE = fault "no power", the CPU stays in STOP and restarts by itself when power is back.
4. Place the **Engineering Laptop** on the ME cable, right click: NX Studio. Write the program, *Compile*, *Download*, then **RUN**.

### 2. Link the HMI to the PLC
There is no pairing step: **an HMI Operator Panel on the same ME network as the cabinet sees its PLC**.
1. Hang the panel on a wall and touch an ME cable of the network (ME cable next to it or a part on the same cable block). Panels side by side
   (same facing, full rectangle, up to 8 x 6) become one big screen.
2. Right click the panel, tab *Edit screens*: pick a tool, click the screen. Each element has a **tag**: `PLC_1.Start_PB`, a bare tag name
   (first PLC that has it), `PLC_1.%MW2`, or `UNIT.KEY` for a machine watched by a coupler (read only, e.g. `GENSET.RPM`).
3. Name the PLC tags in NX Studio (tag table) first: the HMI only writes memory bits / words (`%M`, `%MW`, `%QW`), never inputs.
4. A screen with no element shows the automatic plant overview. Elements outside a smaller panel are cut to it.

### 3. Command an MDG motor, or two MDG generators from one button
**One motor, with variable speed:** a **VF-2 drive** block touching the motor (any block of it), FE into the drive, a **NET-4 card** in the cabinet.
Drive device number 1: setpoint word `%QW9`, control word `%QW8` (run = bit 0), speed back in `%IW9`. In ST use `DRIVE_CTRL` (see `tools/demos/drive.st`).
Use the *Setpoint source = Analog word* for an rpm in `%QW9`. Put a **braking resistor** against the drive or choose *regenerative*, else a fast
slowdown trips it (overvoltage, then send a Reset).
**One motor per drive** (two drives on one motor: the last one that writes wins).

**Without a drive, through a coupler** (simple on/off or fixed speed): clip a **Network Coupler** on the ME cable facing the motor. Its name is shown when
you right click it (e.g. `SMALL_MOTOR_2`); rename it with a renamed name tag. Then `M1.SPEED := 120.0;` (rpm). If the link goes away
(PLC stopped, cable cut, coupler broken, reload) the coupler sets SPEED back to 0.

**Two generators, one Start / Stop button:** clip a coupler on each genset (names `GENSET` and `GENSET_2`, numbered by position; check with a
right click). Program:
```iecst
VAR run : BOOL; END_VAR
IF "HMI_Start" THEN run := TRUE; END_IF
IF "HMI_Stop" THEN run := FALSE; END_IF
GENSET.START   := SEL(run, 0.0, 1.0);
GENSET_2.START := SEL(run, 0.0, 1.0);
GENSET.THROTTLE   := "Load_Pct";     (* same % on both = they share the load *)
GENSET_2.THROTTLE := "Load_Pct";
```
HMI: a Button (mode Toggle or Set / Reset) on `HMI_Start`, one on `HMI_Stop`, a Set point on `Load_Pct`, a Machine element on `GENSET` / `GENSET_2`.
Both gensets must feed the same FE network; each one delivers its share of the demand, THROTTLE caps it (to be checked in your pack: loads
shown by `GENSET.LOAD` and `GENSET_2.LOAD`).

### The 5 most confusing points today
1. **Everything is the ME network** (cabinet, HMI, couplers, laptop): nothing says so in game, and the first question is "how do I wire it". 
2. **Three ways to turn a motor** (motor terminal, VF-2 drive + NET card, coupler `SPEED`) and no hint which one to use; the VF-1 card (2 speeds) is
   legacy but still listed.
3. **Unit names** (`GENSET_2`, `SMALL_MOTOR_2`) come from the machine and the block position; you only learn them by right clicking the coupler.
4. **HMI to PLC link is implicit**: tags must be named first, `PLC_1.` prefix vs bare names, empty screen = overview; and the screen size is
   the wall size (elements are now cut to a smaller panel).
5. **Drive trips** (overvoltage) after a quick slowdown without braking resistor; it stays tripped until Reset, and a program without reset logic leaves the motor stopped.

---

## FR

### 1. Alimenter un automate
1. Pose une **Section d'armoire** (1 x 2). Clic droit : le rack s'ouvre. Monte une **alimentation Nordlogix PS 10A** et un **CPU Nordlogix NX-1200**
   (le programme est enregistre sur le CPU). Ajoute une **carte reseau NET-4** pour les variateurs ou les robots.
2. L'armoire est un noeud d'un **reseau ME (AE2)** : tire du **cable ME** vers tout le reste (coupleurs, IHM, PC portable).
3. Donne-lui du FE : toute source de FE collee a l'armoire ou au cable ME (generateur Mekanism / MDG, cable d'un cube...). Pour tester seulement : un bloc
   **Demo Power Source** (FE infini). Sans FE : defaut "pas d'energie", la CPU reste en STOP et repart seule au retour du courant.
4. Pose le **PC portable d'ingenierie** sur le cable ME, clic droit : NX Studio. Ecris le programme, *Compiler*, *Charger*, puis **RUN**.

### 2. Relier l'IHM a l'automate
Il n'y a rien a apparier : **un panneau IHM sur le meme reseau ME que l'armoire voit son automate**.
1. Accroche le panneau au mur, contre un cable ME du reseau. Des panneaux cote a cote (meme sens, rectangle plein, jusqu'a 8 x 6) font un seul grand ecran.
2. Clic droit sur le panneau, onglet *Edit screens* : choisis un outil, clique sur l'ecran. Chaque element a un **tag** : `PLC_1.Start_PB`, un nom seul
   (premier automate qui l'a), `PLC_1.%MW2`, ou `UNITE.CLE` pour une machine surveillee par un coupleur (lecture seule, ex. `GENSET.RPM`).
3. Nomme d'abord les tags dans NX Studio : l'IHM n'ecrit que des bits / mots memoire (`%M`, `%MW`, `%QW`), jamais les entrees.
4. Un ecran sans element montre la vue d'ensemble automatique. Les elements hors d'un panneau plus petit sont coupes a ses bords.

### 3. Commander un moteur MDG, ou deux generateurs MDG avec un seul bouton
**Un moteur a vitesse variable :** un bloc **variateur VF-2** contre le moteur (n'importe quel bloc), du FE dans le variateur, une **carte NET-4** dans
l'armoire. Variateur numero 1 : consigne `%QW9`, commande `%QW8` (marche = bit 0), vitesse en retour `%IW9`. En ST : `DRIVE_CTRL` (`tools/demos/drive.st`).
Source de consigne *Analog word* pour des tr/min dans `%QW9`. Colle une **resistance de freinage** au variateur (ou choisis *regeneratif*), sinon un
ralentissement rapide le declenche (surtension, puis Reset). **Un seul variateur par moteur** (a deux, le dernier qui ecrit gagne).

**Sans variateur, par un coupleur** (marche / arret ou vitesse fixe) : clipse un **Coupleur reseau** sur le cable ME, face au moteur. Son nom s'affiche au clic
droit (ex. `SMALL_MOTOR_2`), renomme-le avec une etiquette renommee. Puis `M1.SPEED := 120.0;` (tr/min). Si le lien disparait (automate arrete,
cable coupe, coupleur casse, rechargement du monde), le coupleur remet SPEED a 0.

**Deux generateurs, un seul bouton Marche / Arret :** un coupleur sur chaque groupe (noms `GENSET` et `GENSET_2`, numerotes par position ; verifie au clic
droit). Programme : voir le bloc ST ci-dessus. IHM : un bouton (mode Toggle ou Set / Reset) sur `HMI_Start`, un sur `HMI_Stop`, une consigne sur `Load_Pct`,
un element Machine sur `GENSET` et `GENSET_2`. Les deux groupes doivent alimenter le meme reseau FE ; la meme valeur de THROTTLE sur les deux
partage la charge (a verifier dans ton pack avec `GENSET.LOAD` et `GENSET_2.LOAD`).

### Les 5 points les plus confus aujourd'hui
1. **Tout est le reseau ME** (armoire, IHM, coupleurs, portable) : rien ne le dit en jeu, et la premiere question est "comment je le cable".
2. **Trois facons de faire tourner un moteur** (borne moteur, VF-2 + carte NET, coupleur `SPEED`) sans indication de laquelle choisir ; la carte VF-1 (2 vitesses) est ancienne mais encore listee.
3. **Les noms d'unites** (`GENSET_2`, `SMALL_MOTOR_2`) viennent de la machine et de sa position ; on ne les connait qu'en faisant un clic droit sur le coupleur.
4. **Le lien IHM - automate est implicite** : tags a nommer d'abord, prefixe `PLC_1.` ou nom seul, ecran vide = vue d'ensemble ; la taille de l'ecran est celle du mur.
5. **Le variateur declenche** (surtension) apres un ralentissement rapide sans resistance de freinage ; il reste en defaut jusqu'au Reset, et un programme sans logique de reset laisse le moteur arrete.
