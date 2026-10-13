# Concept : armoire d'automatisme (version 1)

Nom de travail : **Minecraft Automation**. Mod NeoForge 1.21.1, autonome. ComputerCraft et Create sont optionnels mais
fortement intégrés. Ce document décrit le jeu, pas le code.

Idée en une phrase : **on construit une armoire électrique, on y monte des automates et des cartes, on branche des machines dessus
(elles deviennent des tags), puis on programme le tout en ladder ou en Grafcet depuis un poste d'ingénierie, comme dans TIA Portal.**

---

## 1. Les quatre éléments

| Élément | Ce que c'est | Rôle |
|---|---|---|
| **Armoire** | Multibloc façon armoire Rittal, porte qui s'ouvre | Contient le matériel, alimentée en FE, chauffe |
| **Matériel** | Racks, alimentations, CPU, cartes (objets) | Se monte dans l'armoire, définit ce que l'automate sait faire |
| **Poste d'ingénierie** | Bloc « PC + écran » sur un bureau | L'éditeur : tags, ladder, Grafcet, téléchargement, mode en ligne |
| **Climatisation** | Bloc qui se pose sur le flanc ou le toit de l'armoire | Garde l'armoire froide, permet de pousser les CPU |

---

## 2. L'armoire

### Forme
- Multibloc dans l'esprit des moteurs MDG : **1 bloc de profondeur, 2 blocs de haut, 1 à 4 travées de large** (une travée = 1 bloc).
  Taille libre comme la grande tour, ou motifs fixes (1, 2, 4 travées) : à décider.
- Socle, toit, portes : modèle propre, gris RAL 7035 (le gris des vraies armoires), poignée, plaque signalétique, presse-étoupes en bas.
- Porte pleine ou **porte vitrée** (variante) : à travers la vitre on voit les LED des modules (RUN vert, défaut rouge) qui s'allument
  vraiment. Très bon pour les vidéos.

### Ouvrir la porte
- Clic droit : la porte pivote (animation), l'interface s'ouvre sur **l'intérieur de l'armoire** :
  - une **plaque de montage** avec des rails DIN (une rangée par rail) ;
  - on y glisse les objets : rack, alimentation, CPU, cartes, comme dans un inventaire, mais chaque module a une largeur (1 à 3 cases)
    et doit être sur un rail ;
  - les LED de chaque module, l'état du CPU (RUN / STOP / défaut), le sélecteur RUN / STOP physique (on peut cliquer dessus) ;
  - une jauge de température de l'armoire et l'énergie consommée.
- L'interface de l'armoire sert au **matériel et au diagnostic**. La programmation se fait au poste d'ingénierie (§ 5).
- Fermer la porte : rien de spécial, mais une **porte ouverte laisse entrer la chaleur et la poussière** (refroidissement moins bon,
  voir § 6). Petit détail réaliste et sans pénalité si on referme.

### Ports de l'armoire (cases de port comme dans MDG)
- **FE** : alimentation de l'armoire (les modules d'alimentation la transforment en « 24 V »).
- **Bornier redstone** : chaque face de borne correspond à une voie d'entrée ou de sortie d'une carte (voir § 3).
- **Port réseau** : relie l'armoire au poste d'ingénierie, aux autres armoires, et aux réseaux ComputerCraft (§ 4).

---

## 3. Le matériel (deux gammes fictives)

Deux familles, qui imitent l'esprit des deux grands constructeurs **sans aucune marque, logo ni nom déposé** :

| | Gamme « européenne » (esprit S7) | Gamme « américaine » (esprit ControlLogix) |
|---|---|---|
| Nom proposé | **Nordlogik NX-1200 / NX-1500** | **Redwell CL-5000** |
| Look | Modules étroits gris anthracite, bande pétrole, volet avant | Châssis à fentes, modules hauts, bandeau rouge |
| Adressage | Adresses + mnémoniques (`%I0.0` = `Pompe_Marche`) | Tags uniquement (`Pompe.Marche`) |
| Montage | CPU puis cartes sur le rail | Châssis 4 / 7 / 10 fentes, CPU dans n'importe quelle fente |
| Force | Cycle plus rapide | Plus de tags, réseau plus facile |

Les deux se programment dans le même éditeur. La différence est surtout un goût et un petit équilibrage, pas deux mods.

### Modules (objets craftés)
- **Alimentations** (2 A, 5 A, 10 A) : chaque module consomme du courant, l'alimentation limite ce qu'on peut monter.
- **CPU** (3 niveaux) : taille mémoire, nombre de tags, temps de cycle, nombre de cartes. Petit CPU en début de partie.
- **Cartes TOR** : DI 8 / DI 16, DO 8 / DO 16 (redstone, une voie = une borne sur le bornier de l'armoire).
- **Cartes analogiques** : AI 4 / AO 4 (redstone 0-15, ou valeur exacte via les tags d'autres mods).
- **Carte réseau** (fictive « FieldNet ») : relie l'armoire au reste (poste, autres armoires, E/S déportées).
- **Carte ComputerCraft** : voir § 4.
- **Carte Create Link** : voir § 7.
- **Carte mémoire** : le programme est dessus ; on la retire, on la copie, on l'échange entre joueurs.

### E/S déportées
- Petit bloc « îlot d'E/S » (esprit ET 200) à poser à côté d'une machine, relié à l'armoire par le réseau. Il évite de tirer de la
  redstone sur 50 blocs et donne une raison d'avoir une seule armoire pour toute une usine.

---

## 4. Brancher des machines : les tags se créent tout seuls

C'est le cœur de l'idée : **brancher un appareil sur l'armoire crée ses tags.**

### Avec ComputerCraft (chemin principal quand CC est là)
- L'armoire se comporte comme un ordinateur sur un **réseau de modems filaires CC**. On met un modem filaire sur une machine,
  un câble réseau CC jusqu'au port réseau de l'armoire, on active le modem : c'est exactement le geste CC que les joueurs connaissent.
- L'armoire voit le périphérique (`mekanism:energy_cube_0`, `mdg_engine_2`...) et le liste dans **la table des appareils**.
- Pour chaque appareil, elle **propose des tags** à partir de ses méthodes :
  - méthodes de lecture sans argument (`getEnergy()`, `getRpm()`, `isRunning()`) → tags en lecture, cochés par défaut ;
  - méthodes d'écriture (`setThrottle(x)`, `start()`) → tags en écriture, **décochées par défaut** (sécurité) ;
  - tables imbriquées → on choisit le chemin (`getTank().amount`).
- Nom par défaut : `<appareil>.<valeur>` (`CUBE1.Energy`, `V16_1.Rpm`), modifiable.
- Type déduit à la première lecture (BOOL / INT / REAL / STRING), modifiable.
- Période de lecture par appareil (1 s par défaut, plafond serveur), écritures seulement sur changement de valeur.
- Un appareil débranché : ses tags passent en **qualité MAUVAISE** (visible en rouge dans l'éditeur) et une alarme se lève ; le programme
  continue avec la dernière valeur ou une valeur de repli.

### Sans ComputerCraft
- Redstone par le bornier et les îlots d'E/S.
- Notre propre API de tags (petite et versionnée) : MDG l'implémente directement (moteurs, raffinerie, petits moteurs), d'autres mods
  pourront suivre.

### Dans l'autre sens
- L'armoire est elle-même un **périphérique CC** (`plc_cabinet`) : `getTag`, `setTag` (seulement les tags marqués « accessibles à
  distance »), `getMode`, `listTags`, `getAlarms`. Un joueur Lua peut faire un écran de supervision sans toucher au ladder.

---

## 5. Le poste d'ingénierie (le « TIA Portal »)

### Le bloc
- Un bureau avec une tour de PC et un écran (1 x 1 ou 2 x 1). L'écran affiche une vraie miniature de l'éditeur quand quelqu'un l'utilise.
- Il se relie aux armoires par le réseau (câble FieldNet ou réseau CC), ou plus simplement avec un **câble de programmation** (objet) :
  clic sur le poste, clic sur l'armoire, le lien est fait.

### L'éditeur (plein écran)
Disposition volontairement proche de TIA Portal / Studio 5000, pour que les vrais automaticiens s'y retrouvent :

```
+-------------------+--------------------------------------------+------------------+
| Arborescence      |  Éditeur (ladder ou Grafcet)               | Instructions     |
|  Armoire 1        |                                            |  -| |-  -|/|-   |
|   CPU NX-1500     |   Réseau 1 : Marche pompe                  |  -( )-  -(S)-    |
|    Matériel       |   --| Marche |--+--|/ Arret |-----( Pompe )|  TON TOF CTU     |
|    Tags           |   --| Pompe  |--+                          |  CMP MOVE ...    |
|    Programmes     |                                            |  Grafcet: étape  |
|     Main (LAD)    |                                            |  transition      |
|     Seq1 (GRAF)   |                                            |                  |
|   Appareils       |--------------------------------------------+------------------+
|    CUBE1          |  Table de tags / références croisées / diagnostics / sortie   |
+-------------------+---------------------------------------------------------------+
| [Compiler] [Charger dans l'automate] [En ligne] [RUN] [STOP]        Cycle : 2 ticks |
+-------------------------------------------------------------------------------------+
```

- **Ladder** : contacts NO / NF, fronts, bobines, SET / RESET, TON / TOF / TP, compteurs, comparaisons, MOVE, calculs, mise à
  l'échelle. Raccourcis clavier façon TIA (F2 contact, F3 contact NF, F7 bobine...), copier / coller, annuler, recherche.
- **Grafcet (SFC)** : étapes, transitions (une condition ladder), actions sur les étapes, divergences ET / OU. Parfait pour une
  séquence : démarrage d'un groupe électrogène, cycle d'une machine.
- **Table de tags** : tous les tags (internes, cartes, appareils CC), type, adresse, valeur en ligne, qualité, commentaire.
- **Charger dans l'automate** : animation de transfert, l'automate passe en STOP le temps du chargement (comme en vrai), ou
  chargement « à chaud » pour un petit changement si le CPU le permet (niveau 3).
- **En ligne** : contacts et bobines passants en vert, valeurs des tempos qui défilent, étape active du Grafcet en surbrillance,
  **forçage** de variables (voyant FORCE sur le CPU).
- **Simulation** : faire tourner le programme dans le poste sans armoire, entrées cliquables.
- **Modèles** : marche / arrêt avec auto-maintien, feu tricolore, pompe de relevage, démarrage étoile-triangle, séquence de
  démarrage d'un moteur MDG.

---

## 6. La chaleur et la climatisation

### Le modèle de chaleur
- Chaque module dégage de la chaleur (une petite valeur par module ; les CPU poussés en dégagent beaucoup plus).
- L'armoire perd sa chaleur vers l'air autour. La température de l'air dépend :
  - du biome (désert, Nether : chaud ; neige : froid) ;
  - **de ce qu'il y a autour** : à côté d'un V16 MDG ou dans une salle des machines, l'air est chaud ;
  - de la porte (ouverte = moins bien).
- Paliers de température de l'armoire :
  - **< 35 °C** : normal ;
  - **35 à 50 °C** : avertissement, les CPU poussés redescendent à leur vitesse normale ;
  - **50 à 60 °C** : défaut, LED rouge, l'automate passe en STOP s'il est réglé pour ;
  - **> 60 °C** : un module peut griller (comme les pièces des moteurs MDG), à remplacer.
- Dans un biome normal, sans machines chaudes autour et sans pousser le CPU, **pas besoin de clim** : la clim n'est jamais une taxe
  pour le début de partie.

### Les climatiseurs (blocs qui se posent sur l'armoire)
| Modèle | Entrée | Sortie | Puissance de froid |
|---|---|---|---|
| **Ventilation filtrée** | FE (peu) | - | Ramène l'armoire vers la température de l'air, pas en dessous |
| **Climatiseur** (esprit Rittal Blue e) | FE | - | Descend sous la température ambiante, consomme selon la chaleur à évacuer |
| **Échangeur air / eau** | Eau froide | Eau chaude | Gros froid, presque sans FE : branché sur une tour de refroidissement MDG ou une boucle d'eau |

Pour l'échangeur air / eau : port d'eau froide en entrée, port d'eau chaude en sortie, débit proportionnel à la chaleur évacuée.
Sans eau froide (ou si l'eau chaude n'est pas évacuée), il ne refroidit plus. C'est la même logique que le moteur synchrone 5 MW de MDG,
et ça boucle naturellement avec les tours de refroidissement.

### Le bonus : pousser les automates
- Chaque CPU a un réglage **« performance »** (dans l'interface de l'armoire) : Normal, Poussé, Maximal.
  - **Normal** : 1 cycle tous les 2 ticks, chaleur normale.
  - **Poussé** : 1 cycle par tick, plus d'instructions par cycle, chaleur x2.
  - **Maximal** : 1 cycle par tick, budget d'instructions x4, plus de tags CC lus par seconde, chaleur x4.
- Le CPU ne tient ces modes **que si l'armoire reste sous 30 °C** ; au-dessus, il redescend tout seul (avec un message de
  diagnostic). Sans clim, on reste en Normal ; avec une bonne clim (ou un échangeur sur une boucle d'eau froide), on gagne un vrai
  bonus. C'est l'idée de la salle blanche GregTech : un investissement qui rend plus fort tant qu'on l'entretient.
- Côté serveur, le budget reste plafonné par la config, donc pas de risque de faire ramer.

---

## 7. Create : commander les Redstone Links

- **Carte Create Link** (seulement si Create est installé) : 8 voies. Chaque voie a deux cases de fréquence, comme un vrai Redstone
  Link de Create : on y pose les deux objets qui forment la fréquence.
- Chaque voie est soit **émettrice** (un tag BOOL ou INT 0-15 → le signal part sur la fréquence), soit **réceptrice** (le signal
  de la fréquence → un tag).
- L'armoire rejoint directement le réseau de liens sans fil de Create : on commande des contraptions, des trains, des portes, des
  embrayages à distance, sans un seul bloc de redstone posé.
- À vérifier en premier au moment de coder : Create permet d'ajouter un « lien virtuel » à son réseau sans poser de bloc ; c'est la
  seule partie qui dépend d'une API interne de Create.
- Plus tard, dans le même esprit : lire les **stressomètres / tachymètres** Create comme des tags, et une carte « gare » pour les
  trains (destination, présence).

---

## 8. Intégration avec MDG (optionnelle)

- Chaque moteur MDG expose ses tags par notre API (avec ou sans CC) : état, régime, charge, températures, carburant, huile, défauts ;
  écritures : démarrer, arrêter, cran, gaz.
- Raffinerie : niveaux des bacs, débits, état de chaque unité ; petits moteurs : consigne de vitesse, température de bobinage.
- Démo phare : une **centrale pilotée par automate** (délestage, deuxième V16 qui démarre au-dessus de 80 % de charge, pompes en
  cascade sur la raffinerie), armoire vitrée climatisée par un échangeur branché sur la petite tour de refroidissement.

---

## 9. Ce qu'il faut verrouiller dès le départ

- **Le cycle** : entrées lues au début, programme, sorties écrites à la fin, temps en ticks de jeu (le guide le dit : « une seconde
  de tempo ralentit avec le serveur »).
- **Les performances** : budget d'instructions par cycle selon le CPU, chien de garde (STOP + défaut si dépassé, comme un vrai
  automate), lectures CC limitées par seconde et plafonnées par la config serveur, jamais de chunk chargé pour une E/S.
- **La sécurité** : propriétaire et verrou du programme, écritures CC décochées par défaut, écriture refusée vers un bloc que le
  propriétaire ne pourrait pas modifier (protections de claims), option serveur pour couper toutes les écritures.
- **Aucune marque** : ni Siemens, S7, TIA, Rockwell, Allen-Bradley, Logix, Studio 5000 dans les noms, textures ou textes.

---

## 10. Découpage proposé

| Étape | Contenu |
|---|---|
| 0 | Maquettes : armoire (porte fermée / ouverte / vitrée), intérieur, éditeur ladder, poste d'ingénierie. Choix du nom et des gammes |
| 1 | Armoire 1 travée, alimentation, CPU niveau 1, DI 8 / DO 8 redstone, poste d'ingénierie, ladder de base (contacts, bobines, SET / RESET, TON / TOF, CTU), RUN / STOP, mode en ligne, carte mémoire |
| 2 | Carte ComputerCraft et tags automatiques, armoire comme périphérique CC |
| 3 | Chaleur, ventilation, climatiseur, échangeur air / eau, modes « Poussé » / « Maximal » |
| 4 | Grafcet, modèles, simulation, guide GuideME + Ponder |
| 5 | Carte Create Link, API de tags + intégration MDG |
| 6 | Gamme américaine complète, E/S déportées, réseau entre armoires, IHM, alarmes |

---

## 11. Décisions à prendre

1. Armoire à **taille libre** (1 à 4 travées détectées) ou **motifs fixes** ?
2. Programmation **seulement au poste d'ingénierie**, ou aussi une version simplifiée dans l'armoire (pour le début de partie) ?
3. Les deux gammes dès la version 1, ou la gamme européenne d'abord ?
4. Le nom du mod.
