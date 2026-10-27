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
Robot : `ROBOT_CTRL  RUN := Marche, PROGRAM := 0, STATUS := %IW8, STEPW := %IW9, CTRL => %QW8`.

## Les leçons en LAD / FBD

`/mca demo <leçon> lad` (ou `fbd`) construit la leçon avec son programme en LAD au lieu du Structured Text : counter, traffic, analog
(aussi `fbd`), drive et robot (basics est déjà en LAD). L'IHM, les repères et le comportement sont les mêmes : `LessonLanguagesTest`
fait tourner le programme ST et le programme LAD sur les mêmes entrées et compare toutes les sorties. Les autres leçons restent en ST pour l'instant.
