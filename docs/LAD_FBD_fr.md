# LAD et FBD dans NX Studio (sans Structured Text)

NX Studio 0.29. Le LAD (ladder) et le FBD ont maintenant les memes possibilites que le Structured Text (ST). Un bloc de reseau est
stocke en ST : LAD, FBD et ST executent **le meme code** (test `LadFbdParityTest`). Version anglaise : `LAD_FBD.md` (avec l'audit).

## Mode d'emploi

1. Selectionnez un reseau (clic sur son titre), ou rien : le premier reseau libre sera utilise.
2. Palette, **Bibliotheque de blocs...** : tapez pour chercher (`ton`, `echelle`, `scale`), choisissez une categorie, cliquez un bloc.
3. L'**editeur de broches** s'ouvre : une ligne par broche nommee, avec son type. Cliquez un champ et tapez (constante, `"Nom de repere"`,
   `%I0.0`, expression). `...` ouvre la recherche dans la table des reperes. Entree valide, Tab passe a la broche suivante, Echap ferme.
4. Le bloc est dessine sous les contacts : entrees a gauche, sorties a droite. En surveillance, la valeur de chaque broche s'affiche
   et les fils passent au vert quand le courant circule.
5. **Condition** (ligne `IF` sous le titre d'un reseau selectionne) : expression BOOL en serie avec les contacts, par exemple
   `Niveau > 50.0`. Le bouton `f` choisit une comparaison dans la bibliotheque.
6. **Commentaire** : ligne sous la condition, de longueur libre.

Un bloc s'execute seulement quand son reseau est alimente (EN). Sans contact ni condition, il s'execute toujours.

## Schemas

Auto-maintien marche / arret :
```
 |--| |--[ Marche ]--|/|--[ Arret ]--+---------------( )-- Run
 |--| |--[ Run    ]--|/|--[ Arret ]--+
```
Temporisation :
```
 |--| |-- Validation --+
                       v
           +-------------------------+
       EN -| TON    ton_3            |- ENO
       IN  | Run                     | Q   Voyant
       PT  | T#2s                    | ET  -
           +-------------------------+
```
Compteur : `CTU  CU := Impulsion, R := RAZ, PV := 10, Q => Plein, CV => %MW3`.

Mise a l'echelle (deux reseaux) : `Tmp := NORM_X(MIN := 0.0, VALUE := Brut, MAX := 1000.0)` puis `Sortie := SCALE_X(MIN := 0.0, VALUE := Tmp, MAX := 100.0)`.

PID : `PID  PV := Niveau, SP := 50.0, KP := 2.0, TI := 10.0, MIN := 0.0, MAX := 100.0, OUT => Pompe`.

Variateur : `DRIVE_CTRL  RUN := Marche, PRESET := 3, STATUS := %IW8, CTRL => %QW8, RUNNING => Voyant`.
Robot : `ROBOT_CTRL  RUN := Marche, PROGRAM := 0, STATUS := %IW8, STEPW := %IW9, HOME := Origine, CTRL => %QW8`.

### Une cellule robot sans Structured Text (0.30)
Les petits blocs robot (categorie *motion*) construisent le mot de commande morceau par morceau : chacun ajoute ses bits au mot `CTRL_IN`.
En LAD, un reseau chacun :
```
 |--| |-- Marche -------[ ROBOT_HOME         HOME := Marche, CTRL_IN := 0,    CTRL => %MW5  ]
 |--| |-- Acquit -------[ ROBOT_FAULT_RESET  RESET := Acquit, CTRL_IN := %MW5, CTRL => %MW5  ]
 |--| |-- Run ----------[ ROBOT_START        START := Run, PROGRAM := 0, CTRL_IN := %MW5, CTRL => %QW8 ]
 |-- (toujours) ---------[ ROBOT_DONE        STATUS := %IW8,  DONE => Cycle_Fini, HOMED => A_Origine, FAULT => Rob_Defaut ]
 |--| |-- Cycle_Fini --|/|-- Run_Maintien ---------------------------------( ) Voyant_Repos
```
En FBD, les memes blocs cables en ligne (la sortie `CTRL` d'un bloc vers la broche `CTRL_IN` du suivant, ecrite comme le mot memoire `%MW5`) :
```
 Marche --> [ROBOT_HOME]--%MW5--> [ROBOT_FAULT_RESET]--%MW5--> [ROBOT_START]--> %QW8      %IW8 --> [ROBOT_DONE] --> DONE / HOMED / FAULT
               HOME                   RESET <-- Acquit            START <-- Run
```
Un demarrage passe toujours par HOME (le bras revient a l'origine et le programme repart a l'etape 1) ; `HOME := Marche` rend simplement cela visible
a l'appui du bouton. `ROBOT_CTRL` fait tout dans un seul bloc (entree `HOME`, sortie `HOMED`). Fichiers : `robot_lad.json` (petits blocs),
`robot_cell_lad.json` (deux robots, interverrouillage).

## Les leçons en LAD / FBD

`/mca demo <leçon> lad` (ou `fbd`) construit la leçon avec son programme en LAD au lieu du Structured Text : counter, traffic, analog
(aussi `fbd`), drive, robot et, depuis la 0.30, **robot_sort, robot_palletize, robot_tending, robot_cell et la demo robot_factory** (basics est déjà en LAD).
L'IHM, les repères et le comportement sont les mêmes : `LessonLanguagesTest` fait tourner le programme ST et le programme LAD sur les mêmes entrées
scriptées et compare toutes les sorties, les bits mémoire et les mots vers les robots ; `DemoTests` construit chaque leçon robot en LAD et refait les
mêmes vérifications que la version ST. Les leçons LAD gardent leur état dans des bits %M3.x et des mots %MW10.. (un bloc contient 30 réseaux : la
demo robot_factory est faite de deux blocs, le second appelé par le premier). Seule drive_keypad reste en ST.

## Reperes types (0.31) et PID avec valeurs analogiques

La table des reperes a une colonne **Type de donnees** (voir `TAG_TABLE.md`). Le `PID` travaille en REAL. Une cellule de mot (`%MW`, `%IW`, `%QW`) est un INT,
sauf si le repere est de type **Real** (`%MD3`, cellule REAL). Exemple (un reseau LAD ou une boite FBD) :
```
 |-- (toujours) --[ PID  PV := Level, SP := 50.0, KP := 2.0, TI := 10.0, MIN := 0.0, MAX := 100.0, OUT => Pump_Cmd ]
```
avec `Level` (Real, `%MD0`, alimente par `INT_TO_REAL(IN := Raw_Level)`, `Raw_Level` etant l'entree analogique Int `%IW0`) et `Pump_Cmd` (Real, `%QD0`). Une sortie REAL
peut aller directement sur une adresse de mot : `OUT => %QW8`. Les blocs de conversion sont dans la bibliotheque (categorie *convert*) : `INT_TO_REAL`, `REAL_TO_INT`...
Un REAL mis dans un INT donne : `impossible de mettre un REAL dans un INT (utilise REAL_TO_INT, ou une variable de type Real)`.
