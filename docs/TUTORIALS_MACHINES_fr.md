# Tutoriels des machines : le manuel Nordlogix, pas a pas

Les memes chapitres sont en jeu dans l'objet **Manuel Nordlogix** (clic droit). Chaque programme est du Structured Text pour NX Studio, verifie par `ManualTest` ; ce sont les fichiers de `src/main/resources/assets/mcautomation/manual/`.

## Pour commencer

Le manuel Nordlogix decrit chaque machine et chaque famille de pieces dans l'ordre ou vous les rencontrerez.

Utilisez la liste des chapitres a gauche ; le bouton Exemple montre un petit programme du chapitre (Structured Text ou table de tags) a saisir dans NX Studio sur un portable.

Les lecons guidees sont aussi en jeu : placez-vous sur un sol plat et tapez /mca demo pour la liste. La version longue de ce manuel est docs/TUTORIALS_MACHINES_fr.md.

## Plan de machine et IMPRIMER

Les huit machines d'usinage sont des multiblocs. Fabriquez un Plan de machine (2 papiers, une carte PCB, un colorant bleu).

1. Clic droit dans le vide : choisissez la machine dans la liste, lisez les couches (curseur ou molette : les cellules creuses sont sombres, les blocs et le nombre de trappes sont listes a droite). Cliquez une cellule plaquee, de chassis ou inox pour en faire une trappe (voir Trappes).

2. Clic droit sur un bloc : la machine est projetee en blocs fantomes, le controleur tourne vers vous. Rouge = cellule fausse ou bloquee. Une cellule creuse doit rester vide.

3. IMPRIMER (bouton, touche B, ou nouveau clic droit) : le serveur place les cellules manquantes bloc par bloc depuis votre inventaire (gratuit en creatif). Le controleur forme alors le multibloc.

4. Clic droit sur un controleur avec le plan : chaque cellule apparait posee (vert), manquante (rouge) ou fausse (orange). Sneak + clic efface la projection.

## Trappes

Un multibloc d'usinage est une salle creuse de blocs de carcasse autour de son controleur (voir Structure des multiblocs). N'importe quelle cellule de carcasse en acier plaque, de colonne de chassis ou de carcasse inox peut etre une trappe : le controleur forme la machine des que chaque cellule contient son bloc (ou une trappe) et que le nombre de chaque trappe respecte les limites de la machine.

Trappe d'energie (jaune, trois contacts) : FE. Bus d'entree d'objets (bleu, grille d'emplacements, trait en haut) et bus de sortie (orange, trait en bas) : entonnoirs, tuyaux, bras robotises, fournisseurs de schemas AE2. Bus d'objets (violet) : les deux sens, compte comme un bus d'entree et un bus de sortie. Trappe d'entree de fluide (cyan), de sortie de fluide (verte) et de refroidissement (bleu pale, double anneau) : le reservoir de refroidissement. Trappe reseau (blanche, prises) : noeud ME et mots de la carte NET.

Limites (toutes les machines) : 1 a 2 trappes d'energie, 1 a 4 bus d'entree, 1 a 4 bus de sortie, 0 a 3 trappes de fluide, 0 a 1 trappe reseau. L'ecran du plan montre le compte et le passe en rouge hors limites. Une trappe formee montre sa plaque sur chaque face tournee vers l'exterieur.

Dans l'ecran du plan : cliquez une cellule plaquee, de chassis ou inox pour en faire la trappe suivante (clic droit : precedente, retour a la carcasse apres la derniere), et 'Trappes par defaut' remet tout comme prevu. IMPRIMER construit alors votre disposition. On peut aussi poser les trappes a la main sur ces cellules, le plan n'est qu'une aide. Vitres, bobines, tuyaux et autres blocs de travail ne peuvent pas etre remplaces.

Les anciens ports d'energie, d'objets, de fluide et reseau restent valides : ce sont la trappe d'energie, le bus d'objets, la trappe de refroidissement et la trappe reseau. Les machines formees continuent de fonctionner.

## Structure des multiblocs

Les huit machines d'usinage sont des multiblocs dans le style Modern Industrialization : une salle surtout creuse (de 5 x 4 x 4 a 5 x 5 x 5 blocs) avec le controleur au milieu de la face avant, un bloc au-dessus du sol. Sa face montre un grand dessin de la machine, sombre au repos et allume pendant le travail.

La carcasse en acier plaque (niveau 1) fait les murs, les colonnes de chassis les quatre aretes verticales et la carcasse inox (niveau 2) la rangee du toit ; la carcasse refractaire (niveau 3) entoure les procedes chauds (impression, frittage, moulage). Les blocs de travail sont dans les murs et la salle : carcasse a tuyauterie (refroidissement et lubrifiant), boite d'engrenages (entrainement), carcasse filtrante, carcasse a event silencieux (toit), bloc de table a rainures en T (plan de travail), blocs de bobine de cuivre, de resistance chauffante et de bobine optique, vitre de machine et, dans la cellule FDM, un socle de robot avec un bras robot decoratif. Le bras est un modele immobile en forme de RA-6 : l'impression est faite par la logique de la machine, pas par le bras.

Chaque cellule figure dans le plan : les couches montrent les cellules creuses en sombre, et IMPRIMER place tous les blocs depuis votre inventaire. Recettes : la carcasse en acier plaque se fait avec des lingots de fer et des toles d'acier (4 a la fois) ; chaque autre bloc ameliore une carcasse plaquee avec une ou deux pieces (voir le livre de recettes ou EMI). Les trappes remplacent les cellules plaquees, de chassis ou inox (voir Trappes).

Les machines construites avec les anciens plans (une boite pleine de 3 x 2 x 3 en carcasse de machine et trappes) se forment et fonctionnent toujours : le controleur accepte les deux formes, les anciens blocs, identifiants et recettes ne changent pas. La carcasse de machine, la carcasse plaquee et la carcasse inox servent toutes aux recettes de trappes.

## Cles USB et outils

Une machine ne lance que les recettes dont le programme de piece est sur sa cle USB, et il lui faut un outil d'usure.

Les cles viennent des coffres de village (outilleur, armurier, macon), d'une cle vierge + livre + un objet de reference, ou d'une copie : une cle + une cle vierge donnent deux cles. La cle vierge se fabrique avec fer, quartz, cuivre et redstone.

L'outil perd de la durabilite a chaque piece et finit par casser ; une avance plus rapide l'use plus vite (usure au carre de l'avance). Le liquide de coupe divise l'usure par deux (voir Utiliser une machine).

## Utiliser une machine

Clic droit sur le controleur : deux entrees, outil, cle USB, sortie, barre de FE, progression, etat et valeur de procede.

La machine demarre seule quand entrees, outil et cle correspondent a une recette et que la sortie a de la place. Les entrees sont consommees en fin de cycle. Un signal redstone la retient ; un comparateur lit la sortie.

Liquide de coupe : amenez un fluide quelconque a une trappe d'entree de fluide ou de refroidissement (reservoir de 4000 mB). Une coupe refroidie (fluide present au moins la moitie du cycle) use l'outil deux fois moins.

Objets : entonnoirs, tuyaux et robots voient trois emplacements (entree A, entree B, sortie en extraction seule) ; un bus d'entree ne fait qu'inserer, un bus de sortie qu'extraire. Accroupi + clic droit regle le numero d'appareil NET (0 = automatique).

## Mots NET et automate

Placez une carte NET dans le rack de l'automate ; chaque machine est un appareil dessus (1 a 8, partage avec variateurs et robots). L'appareil n utilise ces mots :

%QW(8+2n-2) commande : bit 0 = validation (une machine en reseau ne fait rien sans), bit 1 = acquittement.

%QW(9+2n-2) correction d'avance en pourcent, 10 a 150 (0 = 100).

%IW(8+3n-3) etat : bit 0 pret, 1 en marche, 2 piece en attente, 3 defaut, 4 pas de cle, 5 pas d'outil, 6 pas d'energie, 7 sortie pleine, bits 8-15 vie de l'outil en pourcent.

%IW(9+3n-3) valeur de procede (tr/min, W, C, t, m/min), %IW(10+3n-3) progression en pourcent.

L'appareil 1 est donc %QW8/9 et %IW8-10, l'appareil 2 %QW10/11 et %IW11-13. Un automate arrete retient la machine. Exemple : deux machines sur une carte.

```iecst
(* Tutorial: two machines on one NET card. Device 1 = first machine (%QW8/9, %IW8..10), device 2 = second (%QW10/11, %IW11..13).
   The press line is switched on by one HMI button and the second machine only runs while the first one has a part waiting for it. *)
VAR
  run : BOOL;
  a : INT;
  b : INT;
  aready : BOOL;
  bready : BOOL;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF

a := %IW8;
b := %IW11;
aready := (a AND 1) <> 0;
bready := (b AND 1) <> 0;

%QW8 := 0;
IF run AND aready THEN
  %QW8 := 1;
END_IF
%QW9 := 100;

%QW10 := 0;
IF run AND bready THEN
  %QW10 := 1;
END_IF
%QW11 := 100;

"A_Progress" := %IW10;
"B_Progress" := %IW13;
```

## Vue d'ensemble du réseau

Portable, arbre : Vue d'ensemble du réseau (sous Réseau). Elle liste tous les automates, châssis Redwell, armoires de brassage, variateurs, robots et contrôleurs d'usinage du réseau, groupés par réseau ME et par sous-réseau.

Chaque ligne : nom, adresse, CPU, état (RUN, STOP, DÉFAUT), temps de cycle et tags utilisés / permis. Cliquez une ligne pour sa MAC, son adresse (auto ou fixe), son sous-réseau, la cause du défaut, sa position, sa distance, son propriétaire et son verrou.

Filtres : boutons d'état, boutons ME et Sous (clic pour changer), zone de recherche. Cliquez l'en-tête d'un sous-réseau pour ne lister que ses automates.

Actions : Ouvrir (sa table des tags, pour les automates du sous-réseau du portable), Localiser (colonne de particules et coordonnées cliquables dans le chat), Marche et Arrêt (seulement si vous pouvez commander l'automate : propriétaire, équipe, opérateur, ou non verrouillé). Les appareils que le monde connaît mais que le réseau n'atteint plus sont listés hors de portée avec le temps depuis leur dernière vue.

La page se construit à l'ouverture et s'actualise toutes les quelques secondes (config network.pageRefreshTicks).

## Démo réseau : sous-réseaux et tunnels

/mca demo net_demo construit une petite usine : des automates sur quatre sous-réseaux, chacun derrière une armoire de brassage (moitié basse = le sous-réseau, moitié haute = le lien ME), deux réseaux ME et deux tunnels.

Un automate exporte un tag avec #shared (lecture) ou #shared:rw (lecture et écriture) dans son commentaire ; un autre automate, sur n'importe quel sous-réseau, l'atteint par NOM.Tag ou IP_10_30_1_10.Tag (Tag_R = la valeur numérique, Tag_Q = la qualité, VRAI = bonne).

Le niveau 1 n'a ni routage, ni VLAN, ni masques : les adresses sont des étiquettes, l'isolation vient d'un réseau AE2 par armoire. Exemple : le programme de l'automate CMD.

```iecst
(* Tutorial: PLC CMD of /mca demo net_demo. Lever 1 starts the machine on another sub-network, by its ADDRESS; lever 2 starts the robot cell two
   tunnels away, by its NAME. The producers export Enable and Go with #shared:rw in the tag comment. _Q is the quality of the link (TRUE = good). *)
VAR
  machine_ok : BOOL;
END_VAR

IP_10_30_1_10.Enable := %I0.0;
CELL.Go := %I0.1;
%Q0.0 := IP_10_30_1_10.Running;
machine_ok := IP_10_30_1_10.Running_Q;
%Q0.1 := machine_ok;
%Q0.2 := CELL.Go_Q;
```

## Fournisseur de schemas AE2

Placez un fournisseur de schemas AE2 contre une machine (ou l'un de ses ports) et encodez un schema de traitement d'une de ses recettes, avec les entrees de la recette.

La machine n'accepte un travail que si elle est libre avec la cle, l'outil et de la place pour la piece ; la piece retourne dans le reseau ME. Un cable sur la machine en fait un noeud (aucun canal utilise).

Elle remplace un assembleur moleculaire pour ces pieces. Laissez une cle USB et un outil de rechange dans la machine.

## Service par robot

Un bras robot peut alimenter une machine et la vider. Enseignez les points avec la console : P1 le coffre d'entree, P2 l'entree de la machine (face du dessus), P3 la sortie de la machine, P4 le coffre de sortie. Programme : PICK P1, PLACE P2, WAIT_INPUT 1, PICK P3, PLACE P4, JUMP 1.

L'automate leve l'entree 1 du robot quand la machine a une piece en attente (bit 2 de son etat). Robots et machines partagent la carte NET : le robot est l'appareil 1, la machine l'appareil 2.

L'etape PICK attend une source vide, rien n'est devine au temps.

```iecst
(* Tutorial: a robot (device 1) tends a machine (device 2) on one NET card.
   Robot program 1: 1 PICK P1 (chest of ingots) x1, 2 PLACE P2 (machine input), 3 WAIT_INPUT 1, 4 PICK P3 (machine output), 5 PLACE P4 (chest), 6 JUMP 1.
   Input 1 of the robot is raised by the PLC when the machine reports 'part waiting' (bit 2 of its status word %IW11). *)
VAR
  rob : ROBOT_CTRL;
  run : BOOL;
  m : INT;
  waiting : BOOL;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF

m := %IW11;
waiting := (m AND 4) <> 0;

IF waiting THEN
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 1, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);
ELSE
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);
END_IF
%QW8 := rob.CTRL;
%QW9 := 100;

%QW10 := 1;
%QW11 := 100;

"Rob_Running" := rob.RUNNING;
"Machine_Waiting" := waiting;
```

## Fraiseuse CNC

Fraise carters de moteur, dissipateurs et circuits routes. Outil : fraise (96 usages). Valeur de procede : tr/min de broche.

Programmes sur la cle : housing, heatsink (cle key_mill_housing) ; route (key_mill_pcb).

Structure : 5 x 4 x 5 blocs, creux a l'interieur (11 cellules vides), controleur au milieu de la face avant, un bloc au-dessus du sol. Murs en carcasse d'acier plaque, colonnes de chassis aux aretes, toit en carcasse inox. Blocs de travail : 14 x Vitre de machine, 6 x Carcasse a tuyauterie, 6 x Bloc de table a rainures en T, 3 x Carcasse de boite d'engrenages, 2 x Carcasse a event silencieux, 2 x Carcasse filtrante. Trappes par defaut (x de gauche a droite vu de face, y profondeur, z hauteur) : Bus d'entree d'objets (0, 0, 0), Bus de sortie d'objets (4, 0, 0), Trappe de refroidissement (4, 1, 0), Trappe d'energie (4, 2, 0), Trappe reseau (4, 1, 1) ; toute cellule plaquee, de chassis ou inox peut recevoir une trappe. Les machines construites avec l'ancien plan 3 x 2 x 3 continuent de fonctionner.

Tutoriel : construisez-la avec le plan, mettez la cle et l'outil, amenez les lingots, puis essayez l'exemple : Start valide la machine, l'automate lit etat, progression et vie de l'outil et compte les pieces finies. La correction d'avance est de 90 % ici ; baissez-la pour menager l'outil.

```iecst
(* Tutorial: CNC Milling Machine on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (rpm), %IW10 = progress %. A part is counted when the running bit falls. *)
VAR
  run : BOOL;
  st : INT;
  running : BOOL;
  fault : BOOL;
  nokey : BOOL;
  notool : BOOL;
  full : BOOL;
  life : INT;
  parts : INT;
  done : F_TRIG;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  parts := 0;
END_IF

IF run THEN
  %QW8 := 1;
ELSE
  %QW8 := 0;
END_IF
%QW9 := 90;

st := %IW8;
running := (st AND 2) <> 0;
fault := (st AND 8) <> 0;
nokey := (st AND 16) <> 0;
notool := (st AND 32) <> 0;
full := (st AND 128) <> 0;
life := SHR(st, 8) AND 255;

done(CLK := running);
IF done.Q THEN
  parts := parts + 1;
END_IF

"Lamp_Running" := running;
"Lamp_Alarm" := fault OR nokey OR notool OR full OR (life < 10);
"Process_Value" := %IW9;
"Progress_Pct" := %IW10;
"Parts" := parts;
```

## Tour CNC

Tourne arbres, rotors et jeux d'engrenages a partir de lingots. Outil : plaquette de tournage (128 usages). Valeur : tr/min. C'est la premiere machine a construire.

Programmes sur la cle : shaft, rotor (key_lathe_shaft) ; gear (key_lathe_gear).

Structure : 5 x 4 x 4 blocs, creux a l'interieur (6 cellules vides), controleur au milieu de la face avant, un bloc au-dessus du sol. Murs en carcasse d'acier plaque, colonnes de chassis aux aretes, toit en carcasse inox. Blocs de travail : 9 x Vitre de machine, 4 x Carcasse a tuyauterie, 4 x Bloc de table a rainures en T, 2 x Carcasse a event silencieux, 1 x Carcasse de boite d'engrenages, 1 x Carcasse refractaire. Trappes par defaut (x de gauche a droite vu de face, y profondeur, z hauteur) : Bus d'entree d'objets (0, 0, 0), Bus de sortie d'objets (4, 0, 0), Trappe de refroidissement (4, 1, 0), Trappe d'energie (4, 2, 0), Trappe reseau (4, 1, 1) ; toute cellule plaquee, de chassis ou inox peut recevoir une trappe. Les machines construites avec l'ancien plan 3 x 2 x 2 continuent de fonctionner.

Tutoriel : construisez-la avec le plan, mettez la cle et l'outil, amenez les lingots, puis essayez l'exemple : Start valide la machine, l'automate lit etat, progression et vie de l'outil et compte les pieces finies. La correction d'avance est de 100 % ici ; baissez-la pour menager l'outil.

```iecst
(* Tutorial: CNC Lathe on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (rpm), %IW10 = progress %. A part is counted when the running bit falls. *)
VAR
  run : BOOL;
  st : INT;
  running : BOOL;
  fault : BOOL;
  nokey : BOOL;
  notool : BOOL;
  full : BOOL;
  life : INT;
  parts : INT;
  done : F_TRIG;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  parts := 0;
END_IF

IF run THEN
  %QW8 := 1;
ELSE
  %QW8 := 0;
END_IF
%QW9 := 100;

st := %IW8;
running := (st AND 2) <> 0;
fault := (st AND 8) <> 0;
nokey := (st AND 16) <> 0;
notool := (st AND 32) <> 0;
full := (st AND 128) <> 0;
life := SHR(st, 8) AND 255;

done(CLK := running);
IF done.Q THEN
  parts := parts + 1;
END_IF

"Lamp_Running" := running;
"Lamp_Alarm" := fault OR nokey OR notool OR full OR (life < 10);
"Process_Value" := %IW9;
"Progress_Pct" := %IW10;
"Parts" := parts;
```

## Decoupeuse laser

Decoupe paquets de tolerie et flans d'acier dans la tole. Outil : lentille laser (160 usages). Valeur : puissance laser en W.

Programmes sur la cle : lamination, blank (key_laser_sheet).

Structure : 5 x 5 x 4 blocs, creux a l'interieur (9 cellules vides), controleur au milieu de la face avant, un bloc au-dessus du sol. Murs en carcasse d'acier plaque, colonnes de chassis aux aretes, toit en carcasse inox. Blocs de travail : 13 x Vitre de machine, 9 x Bloc de table a rainures en T, 6 x Bloc de bobine optique, 5 x Carcasse filtrante, 2 x Carcasse a event silencieux, 1 x Carcasse de boite d'engrenages. Trappes par defaut (x de gauche a droite vu de face, y profondeur, z hauteur) : Bus d'entree d'objets (1, 0, 0), Bus de sortie d'objets (3, 0, 0), Trappe d'entree de fluide (4, 1, 0), Trappe de refroidissement (4, 3, 0), Trappe d'energie (4, 1, 1), Trappe reseau (4, 1, 3) ; toute cellule plaquee, de chassis ou inox peut recevoir une trappe. Les machines construites avec l'ancien plan 3 x 3 x 2 continuent de fonctionner.

Tutoriel : construisez-la avec le plan, mettez la cle et l'outil, amenez les lingots, puis essayez l'exemple : Start valide la machine, l'automate lit etat, progression et vie de l'outil et compte les pieces finies. La correction d'avance est de 100 % ici ; baissez-la pour menager l'outil.

```iecst
(* Tutorial: Laser Cutter on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (W), %IW10 = progress %. A part is counted when the running bit falls. *)
VAR
  run : BOOL;
  st : INT;
  running : BOOL;
  fault : BOOL;
  nokey : BOOL;
  notool : BOOL;
  full : BOOL;
  life : INT;
  parts : INT;
  done : F_TRIG;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  parts := 0;
END_IF

IF run THEN
  %QW8 := 1;
ELSE
  %QW8 := 0;
END_IF
%QW9 := 100;

st := %IW8;
running := (st AND 2) <> 0;
fault := (st AND 8) <> 0;
nokey := (st AND 16) <> 0;
notool := (st AND 32) <> 0;
full := (st AND 128) <> 0;
life := SHR(st, 8) AND 255;

done(CLK := running);
IF done.Q THEN
  parts := parts + 1;
END_IF

"Lamp_Running" := running;
"Lamp_Alarm" := fault OR nokey OR notool OR full OR (life < 10);
"Process_Value" := %IW9;
"Progress_Pct" := %IW10;
"Parts" := parts;
```

## Imprimante 3D filament

Imprime boitiers plastique et engrenages imprimes a partir de filament (lent mais sans moule). Outil : buse (256 usages). Valeur : temperature de buse en C (215).

Programmes sur la cle : casing, printed_gear (key_fdm_print).

Structure : 5 x 5 x 5 blocs, creux a l'interieur (22 cellules vides), controleur au milieu de la face avant, un bloc au-dessus du sol. Murs en carcasse d'acier plaque, colonnes de chassis aux aretes, toit en carcasse inox. Blocs de travail : 23 x Vitre de machine, 3 x Carcasse refractaire, 2 x Bloc de table a rainures en T, 1 x Carcasse a event silencieux, 1 x Socle de robot, 1 x Bras robot decoratif. Trappes par defaut (x de gauche a droite vu de face, y profondeur, z hauteur) : Bus de sortie d'objets (0, 0, 0), Bus d'entree d'objets (4, 4, 1), Trappe d'energie (4, 1, 0), Trappe reseau (4, 0, 0) ; toute cellule plaquee, de chassis ou inox peut recevoir une trappe. Les machines construites avec l'ancien plan 3 x 2 x 2 continuent de fonctionner.

Tutoriel : construisez-la avec le plan, mettez la cle et l'outil, amenez les lingots, puis essayez l'exemple : Start valide la machine, l'automate lit etat, progression et vie de l'outil et compte les pieces finies. La correction d'avance est de 80 % ici ; baissez-la pour menager l'outil.

```iecst
(* Tutorial: Filament 3D Printer on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (C), %IW10 = progress %. A part is counted when the running bit falls. *)
VAR
  run : BOOL;
  st : INT;
  running : BOOL;
  fault : BOOL;
  nokey : BOOL;
  notool : BOOL;
  full : BOOL;
  life : INT;
  parts : INT;
  done : F_TRIG;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  parts := 0;
END_IF

IF run THEN
  %QW8 := 1;
ELSE
  %QW8 := 0;
END_IF
%QW9 := 80;

st := %IW8;
running := (st AND 2) <> 0;
fault := (st AND 8) <> 0;
nokey := (st AND 16) <> 0;
notool := (st AND 32) <> 0;
full := (st AND 128) <> 0;
life := SHR(st, 8) AND 255;

done(CLK := running);
IF done.Q THEN
  parts := parts + 1;
END_IF

"Lamp_Running" := running;
"Lamp_Alarm" := fault OR nokey OR notool OR full OR (life < 10);
"Process_Value" := %IW9;
"Progress_Pct" := %IW10;
"Parts" := parts;
```

## Imprimante SLS metal

Fritte le carter de precision a partir de 4 poudres metalliques et d'une cartouche d'argon (600 ticks, 220 FE/t). Pas d'outil. Valeur : puissance laser en W. Fournissez l'argon avec la poudre.

Programmes sur la cle : precision (key_sls_metal).

Structure : 5 x 4 x 5 blocs, creux a l'interieur (12 cellules vides), controleur au milieu de la face avant, un bloc au-dessus du sol. Murs en carcasse d'acier plaque, colonnes de chassis aux aretes, toit en carcasse inox. Blocs de travail : 11 x Vitre de machine, 10 x Bloc de resistance chauffante, 6 x Bloc de table a rainures en T, 4 x Carcasse refractaire, 2 x Carcasse a event silencieux. Trappes par defaut (x de gauche a droite vu de face, y profondeur, z hauteur) : Bus de sortie d'objets (0, 0, 0), Bus d'entree d'objets (0, 1, 4), Trappe d'entree de fluide (4, 1, 0), Trappe d'energie (4, 2, 0), Trappe reseau (4, 3, 2) ; toute cellule plaquee, de chassis ou inox peut recevoir une trappe. Les machines construites avec l'ancien plan 3 x 2 x 2 continuent de fonctionner.

Tutoriel : construisez-la avec le plan, mettez la cle et l'outil, amenez les lingots, puis essayez l'exemple : Start valide la machine, l'automate lit etat, progression et vie de l'outil et compte les pieces finies. La correction d'avance est de 100 % ici ; baissez-la pour menager l'outil.

```iecst
(* Tutorial: Metal SLS Printer on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (W), %IW10 = progress %. A part is counted when the running bit falls. *)
VAR
  run : BOOL;
  st : INT;
  running : BOOL;
  fault : BOOL;
  nokey : BOOL;
  notool : BOOL;
  full : BOOL;
  life : INT;
  parts : INT;
  done : F_TRIG;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  parts := 0;
END_IF

IF run THEN
  %QW8 := 1;
ELSE
  %QW8 := 0;
END_IF
%QW9 := 100;

st := %IW8;
running := (st AND 2) <> 0;
fault := (st AND 8) <> 0;
nokey := (st AND 16) <> 0;
notool := (st AND 32) <> 0;
full := (st AND 128) <> 0;
life := SHR(st, 8) AND 255;

done(CLK := running);
IF done.Q THEN
  parts := parts + 1;
END_IF

"Lamp_Running" := running;
"Lamp_Alarm" := fault OR nokey OR notool OR full OR (life < 10);
"Process_Value" := %IW9;
"Progress_Pct" := %IW10;
"Parts" := parts;
```

## Presse plieuse

Plie des coques de boitier dans la tole d'acier. Outil : matrice de pliage (200 usages). Valeur : force de pliage en tonnes (40 t).

Programmes sur la cle : enclosure (key_brake_bend).

Structure : 5 x 4 x 4 blocs, creux a l'interieur (6 cellules vides), controleur au milieu de la face avant, un bloc au-dessus du sol. Murs en carcasse d'acier plaque, colonnes de chassis aux aretes, toit en carcasse inox. Blocs de travail : 9 x Vitre de machine, 6 x Carcasse a tuyauterie, 6 x Bloc de table a rainures en T, 1 x Carcasse a event silencieux. Trappes par defaut (x de gauche a droite vu de face, y profondeur, z hauteur) : Bus d'entree d'objets (0, 0, 0), Bus de sortie d'objets (4, 0, 0), Trappe de refroidissement (4, 1, 0), Trappe d'energie (4, 2, 0), Trappe reseau (4, 1, 1) ; toute cellule plaquee, de chassis ou inox peut recevoir une trappe. Les machines construites avec l'ancien plan 3 x 2 x 2 continuent de fonctionner.

Tutoriel : construisez-la avec le plan, mettez la cle et l'outil, amenez les lingots, puis essayez l'exemple : Start valide la machine, l'automate lit etat, progression et vie de l'outil et compte les pieces finies. La correction d'avance est de 100 % ici ; baissez-la pour menager l'outil.

```iecst
(* Tutorial: Press Brake on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (t), %IW10 = progress %. A part is counted when the running bit falls. *)
VAR
  run : BOOL;
  st : INT;
  running : BOOL;
  fault : BOOL;
  nokey : BOOL;
  notool : BOOL;
  full : BOOL;
  life : INT;
  parts : INT;
  done : F_TRIG;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  parts := 0;
END_IF

IF run THEN
  %QW8 := 1;
ELSE
  %QW8 := 0;
END_IF
%QW9 := 100;

st := %IW8;
running := (st AND 2) <> 0;
fault := (st AND 8) <> 0;
nokey := (st AND 16) <> 0;
notool := (st AND 32) <> 0;
full := (st AND 128) <> 0;
life := SHR(st, 8) AND 255;

done(CLK := running);
IF done.Q THEN
  parts := parts + 1;
END_IF

"Lamp_Running" := running;
"Lamp_Alarm" := fault OR nokey OR notool OR full OR (life < 10);
"Process_Value" := %IW9;
"Progress_Pct" := %IW10;
"Parts" := parts;
```

## Tireuse de fil

Etire le cuivre en 6 fils de bobinage par lingot (2 a la main). Outil : filiere (256 usages). Valeur : vitesse de ligne en m/min.

Programmes sur la cle : copper_wire (key_wire_draw).

Structure : 5 x 4 x 4 blocs, creux a l'interieur (3 cellules vides), controleur au milieu de la face avant, un bloc au-dessus du sol. Murs en carcasse d'acier plaque, colonnes de chassis aux aretes, toit en carcasse inox. Blocs de travail : 9 x Vitre de machine, 6 x Bloc de bobine de cuivre, 4 x Carcasse a tuyauterie, 2 x Carcasse a event silencieux, 2 x Carcasse de boite d'engrenages, 1 x Bloc de table a rainures en T. Trappes par defaut (x de gauche a droite vu de face, y profondeur, z hauteur) : Bus d'entree d'objets (0, 0, 0), Bus de sortie d'objets (4, 0, 0), Trappe d'entree de fluide (4, 1, 0), Trappe d'energie (4, 2, 0), Trappe reseau (4, 1, 1) ; toute cellule plaquee, de chassis ou inox peut recevoir une trappe. Les machines construites avec l'ancien plan 3 x 2 x 2 continuent de fonctionner.

Tutoriel : construisez-la avec le plan, mettez la cle et l'outil, amenez les lingots, puis essayez l'exemple : Start valide la machine, l'automate lit etat, progression et vie de l'outil et compte les pieces finies. La correction d'avance est de 120 % ici ; baissez-la pour menager l'outil.

```iecst
(* Tutorial: Wire Drawing Machine on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (m/min), %IW10 = progress %. A part is counted when the running bit falls. *)
VAR
  run : BOOL;
  st : INT;
  running : BOOL;
  fault : BOOL;
  nokey : BOOL;
  notool : BOOL;
  full : BOOL;
  life : INT;
  parts : INT;
  done : F_TRIG;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  parts := 0;
END_IF

IF run THEN
  %QW8 := 1;
ELSE
  %QW8 := 0;
END_IF
%QW9 := 120;

st := %IW8;
running := (st AND 2) <> 0;
fault := (st AND 8) <> 0;
nokey := (st AND 16) <> 0;
notool := (st AND 32) <> 0;
full := (st AND 128) <> 0;
life := SHR(st, 8) AND 255;

done(CLK := running);
IF done.Q THEN
  parts := parts + 1;
END_IF

"Lamp_Running" := running;
"Lamp_Alarm" := fault OR nokey OR notool OR full OR (life < 10);
"Process_Value" := %IW9;
"Progress_Pct" := %IW10;
"Parts" := parts;
```

## Presse a injection

Moule 4 boitiers plastique a partir de 2 charges en un cycle, bien plus vite que l'imprimante. Outil : moule (512 usages). Valeur : temperature de fusion en C.

Programmes sur la cle : casing_mould (key_inject_mould).

Structure : 5 x 4 x 4 blocs, creux a l'interieur (2 cellules vides), controleur au milieu de la face avant, un bloc au-dessus du sol. Murs en carcasse d'acier plaque, colonnes de chassis aux aretes, toit en carcasse inox. Blocs de travail : 9 x Vitre de machine, 4 x Carcasse a tuyauterie, 4 x Bloc de table a rainures en T, 3 x Carcasse refractaire, 2 x Bloc de resistance chauffante, 1 x Carcasse a event silencieux, 1 x Carcasse de boite d'engrenages. Trappes par defaut (x de gauche a droite vu de face, y profondeur, z hauteur) : Bus de sortie d'objets (0, 0, 0), Bus d'entree d'objets (1, 1, 3), Trappe de refroidissement (4, 1, 0), Trappe d'energie (4, 2, 0), Trappe reseau (4, 1, 1) ; toute cellule plaquee, de chassis ou inox peut recevoir une trappe. Les machines construites avec l'ancien plan 3 x 2 x 2 continuent de fonctionner.

Tutoriel : construisez-la avec le plan, mettez la cle et l'outil, amenez les lingots, puis essayez l'exemple : Start valide la machine, l'automate lit etat, progression et vie de l'outil et compte les pieces finies. La correction d'avance est de 100 % ici ; baissez-la pour menager l'outil.

```iecst
(* Tutorial: Injection Moulding Press on NET device 1 (words %QW8/%QW9 out, %IW8..%IW10 in).
   Start / Stop on the HMI; the machine needs bit 0 of %QW8 (enable). %QW9 is the feed override in percent (10..150).
   %IW8 status: bit0 ready, 1 running, 2 part waiting, 3 fault, 4 no key, 5 no tool, 6 no power, 7 output full, bits 8-15 tool life %.
   %IW9 = process value (C), %IW10 = progress %. A part is counted when the running bit falls. *)
VAR
  run : BOOL;
  st : INT;
  running : BOOL;
  fault : BOOL;
  nokey : BOOL;
  notool : BOOL;
  full : BOOL;
  life : INT;
  parts : INT;
  done : F_TRIG;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF
IF "HMI_Reset" THEN
  parts := 0;
END_IF

IF run THEN
  %QW8 := 1;
ELSE
  %QW8 := 0;
END_IF
%QW9 := 100;

st := %IW8;
running := (st AND 2) <> 0;
fault := (st AND 8) <> 0;
nokey := (st AND 16) <> 0;
notool := (st AND 32) <> 0;
full := (st AND 128) <> 0;
life := SHR(st, 8) AND 255;

done(CLK := running);
IF done.Q THEN
  parts := parts + 1;
END_IF

"Lamp_Running" := running;
"Lamp_Alarm" := fault OR nokey OR notool OR full OR (life < 10);
"Process_Value" := %IW9;
"Progress_Pct" := %IW10;
"Parts" := parts;
```

## Moteurs et chaine PCB

Les moteurs sont des composants fabriques a partir de pieces usinees : micro moteur, petit moteur, moteur moyen (rotor + carter + toles + fil de bobinage + engrenages), servo moteur (petit moteur + codeur + variateur servo + carter de precision) et moteur pas a pas (micro moteur + pilote pas a pas).

Chaine PCB : la presse PCB (substrat + cuivre) fait une carte cuivree, la fraiseuse la route, le four de refusion la peuple avec un kit CMS (pic 245 C), et une carte peuplee est le coeur de chaque variateur.

Ordre : tour, fraiseuse, decoupeuse laser, puis imprimante filament, tireuse de fil, SLS, plieuse, presse a injection, presse PCB, four de refusion.

## Bras robots

Les RA-3 (portee 2), RA-6 (3), GA-8 (4) et RA-12 (6) sont la meme machine en quatre tailles : jusqu'a 8 points enseignes, 4 programmes de 16 etapes (PICK, PLACE, PICK_SKIP, WAIT_INPUT, WAIT_TICKS, JUMP, HOME, END).

Enseignez avec la console : clic droit sur le robot, puis accroupi + clic droit sur une face de bloc pour memoriser P1, P2... Filtres : un id, un #tag ou mod:*.

Placez un cable d'energie contre la base (40 FE par mouvement) et, pour l'automate, une carte NET : ROBOT_CTRL empaquette marche, acquittement, programme et entrees dans un mot.

Exemple : le programme de service du chapitre precedent.

```iecst
(* Tutorial: a robot (device 1) tends a machine (device 2) on one NET card.
   Robot program 1: 1 PICK P1 (chest of ingots) x1, 2 PLACE P2 (machine input), 3 WAIT_INPUT 1, 4 PICK P3 (machine output), 5 PLACE P4 (chest), 6 JUMP 1.
   Input 1 of the robot is raised by the PLC when the machine reports 'part waiting' (bit 2 of its status word %IW11). *)
VAR
  rob : ROBOT_CTRL;
  run : BOOL;
  m : INT;
  waiting : BOOL;
END_VAR

IF "HMI_Start" THEN
  run := TRUE;
END_IF
IF "HMI_Stop" THEN
  run := FALSE;
END_IF

m := %IW11;
waiting := (m AND 4) <> 0;

IF waiting THEN
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 1, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);
ELSE
  rob(RUN := run, RESET := "HMI_Reset", PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);
END_IF
%QW8 := rob.CTRL;
%QW9 := 100;

%QW10 := 1;
%QW11 := 100;

"Rob_Running" := rob.RUNNING;
"Machine_Waiting" := waiting;
```

## Capteurs

Inductif IS-1 (metal), capacitif CS-1 (tout bloc), photoelectrique PE-1 (faisceau, 3 blocs), Hall HE-1 (aimant), niveau LV-1 (pourcentage d'un reservoir ou chaudron), temperature TS-1 et angle AS-1.

Placez un capteur sur la rangee de cables ME de l'armoire ; chacun alimente un bit d'entree TOR ou un mot analogique (niveau : %IW5 dans la lecon). Un capteur devant la sortie d'une machine compte les pieces ; un capteur de niveau sur le reservoir de liquide de coupe previent avant l'usure de l'outil.

L'exemple compte les pieces et surveille le niveau.

```iecst
(* Tutorial: an inductive sensor (I0.0) in front of a machine output and a level sensor (%IW5 in percent) on its coolant tank.
   The sensor counts parts; the coolant alarm lights below 20 %. *)
VAR
  c : CTU;
  low : BOOL;
END_VAR

c(CU := "I0_0", R := "HMI_Reset", PV := 100);
"Parts" := c.CV;
low := %IW5 < 20;
"Coolant_Low" := low;
```

## Chassis Redwell

Chassis Redwell RX : un bloc avec 8 emplacements de cartes sur sa face. Des chassis cote a cote s'assemblent comme les sections d'armoire ; une armoire est un chassis derriere une vitre, jusqu'a 8 sections cote a cote. La section de gauche porte le controleur. Seules les cartes Redwell conviennent.

Commencez par alimentation + CPU, ajoutez DI-8 / DO-8 pour contacts et voyants, AI-4 / AQ-4 pour l'analogique, une carte NET pour machines, variateurs et robots, et une carte HSC pour les codeurs.

Les lecons 1 a 4 (/mca demo basics) construisent exactement ce rack.

## Bases de l'automate

L'automate tourne dans le rack : mettez la CPU en RUN, ouvrez NX Studio sur le portable et ecrivez un programme en Structured Text ou en ladder. Adresses : bits %I / %Q, mots %IW / %QW, memoire %M. Les tags donnent des noms aux adresses (table de tags).

Chaque lecon guidee est un petit projet : /mca demo basics, counter, traffic, analog, drive, robot, sensors, encoder, servo. Voir docs/ST_LANGUAGE.md et docs/TAG_TABLE_fr.md.

Une machine n'a besoin que de la carte NET et de son bit de validation.

