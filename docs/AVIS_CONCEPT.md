# Automates industriels pour Minecraft : avis sur le concept

Nom de travail : **Minecraft Automation** (à renommer). Mod NeoForge 1.21.1, autonome, inspiré des Siemens S7 et Rockwell ControlLogix.
Ce document est un avis. Aucun code n'est écrit à ce stade, comme demandé.

---

## 1. Avis général

Le concept est bon, et il a une vraie place à prendre. Les mods d'automatisation actuels se rangent en deux familles :

- **le code** : ComputerCraft (Lua), OpenComputers. C'est puissant, mais beaucoup de joueurs décrochent devant un éditeur de texte ;
- **la logique visuelle** : Integrated Dynamics (variables et opérateurs), RFTools Control, la redstone vanilla et les mods de circuits.
  Ces mods ont chacun leur langage, qui ne ressemble à rien de connu hors du jeu.

Un automate qui reprend **les vraies conventions industrielles** (rack, alimentation, CPU, cartes d'E/S, ladder, RUN/STOP, visualisation
en ligne, tempos TON/TOF, compteurs) n'existe pas vraiment dans l'écosystème. Ce mod :

- parle tout de suite aux automaticiens, techniciens de maintenance et étudiants en électrotechnique ;
- reste **pédagogique** pour les autres (le ladder est le langage graphique le plus lisible qui soit) ;
- s'accorde avec l'esprit de MDG : du réalisme, des machines qui ressemblent aux vraies, et l'esthétique Mekanism / GregTech.

Le cœur du projet est un **langage, son éditeur et son moteur d'exécution**, pas des blocs. La réussite dépend presque entièrement de
la qualité de l'éditeur ladder dans une interface Minecraft. Les blocs (rack, cartes) sont la partie facile.

---

## 2. Points forts

1. **Ce qu'on bâtit est concret.** Assembler un rack (alimentation, CPU, cartes) donne une progression naturelle : les cartes se
   fabriquent, le CPU limite la taille du programme et la vitesse du cycle, l'alimentation limite le nombre de cartes. C'est ce que font
   les meilleurs mods techniques : la fabrication sert le gameplay.
2. **Le mode en ligne est le moment « wahou ».** Contacts et bobines qui s'allument en vert pendant que la machine tourne, valeurs
   des tempos qui défilent : c'est très visuel, parfait pour les vidéos (TikTok / YouTube) et donc pour la visibilité du mod.
3. **La redstone comme première entrée/sortie.** Ça marche avec tout le jeu vanilla et tous les mods dès le premier jour, sans aucune
   intégration.
4. **Une API publique de « tags ».** Si d'autres mods exposent des variables (régime, température, niveau d'un réservoir), l'automate
   devient le cerveau de toute la base. Pour MDG c'est immédiat : régime, charge, température d'eau, niveau de carburant, état de la
   protection thermique, démarrage / arrêt à distance.
5. **ComputerCraft optionnel, dans les deux sens.** Lire n'importe quel périphérique CC (et donc des centaines de blocs d'autres mods
   déjà exposés à CC) sans écrire de Lua, c'est un énorme levier de compatibilité à bas coût. Et l'automate pilotable en Lua satisfait
   les joueurs avancés.
6. **Modèles de démarrage et mode simplifié.** Ça répond à la plus grosse critique qu'on fait aux mods de ce type : « trop dur pour
   commencer ».
7. **Mod autonome.** Bon choix : il touche un public bien plus large que celui de MDG, et MDG en profite par l'intégration.

---

## 3. Risques (par ordre d'importance)

### 3.1 L'éditeur ladder dans une interface Minecraft
- Les interfaces Minecraft sont petites, à l'échelle de l'interface du jeu, sans glisser-déposer natif ni zoom. Un réseau ladder de
  10 lignes sur 8 colonnes se lit mal en 1080p avec une échelle d'interface à 3.
- Il faut dès le départ : une grille avec défilement et zoom, le placement au clavier (raccourcis comme dans TIA Portal : F2 contact NO,
  F3 NF, F7 bobine...), l'adressage par **noms de tags** (pas seulement `%I0.0`), la copie et le collage, l'annulation, la recherche.
- Sans annulation et sans copier-coller, les joueurs abandonneront au bout de 20 minutes.
- **Ma recommandation** : faire une maquette de l'éditeur (images, puis un prototype jetable) **avant tout le reste**, et la valider
  sur des joueurs qui ne connaissent pas les automates.

### 3.2 La sémantique du cycle et le rythme des ticks
- Un vrai automate lit ses entrées, exécute le programme puis écrit ses sorties, avec un cycle de 1 à 10 ms. Minecraft tourne à 20 ticks
  par seconde (50 ms). Il faut une règle claire et documentée : par exemple **un cycle par tick** (ou un cycle tous les N ticks pour les
  petits CPU), entrées figées en début de cycle, sorties écrites en fin de cycle.
- La redstone a ses propres délais (mises à jour de blocs, répéteurs) : un front montant qui dure moins d'un tick peut être raté.
  Prévoir des entrées « mémorisées » (verrouillage d'impulsion) ou l'expliquer.
- Les tempos doivent compter en temps de jeu (ticks), pas en temps réel, sinon un serveur qui rame casse les séquences.
  Le dire dans le guide (« 1 s = 20 ticks, ralentit avec le serveur »).

### 3.3 Les performances sur les serveurs
- 50 automates qui exécutent 500 échelons à chaque tick, plus de la lecture CC, peuvent coûter cher.
- Garde-fous à prévoir : budget d'instructions par cycle selon le CPU (avec un **chien de garde** qui passe en STOP avec un défaut,
  exactement comme un vrai S7 : c'est réaliste *et* ça protège le serveur), limite du nombre de lectures CC par seconde, configuration
  serveur pour les plafonds.
- Ne jamais charger un chunk pour lire une E/S distante (même piège que dans MDG).

### 3.4 La sécurité en multijoueur
- Un automate qui écrit dans des machines (démarrer un réacteur, ouvrir une vanne) via CC ou l'API est une porte d'entrée pour le
  grief. Il faut : un propriétaire, un verrouillage du programme (mot de passe ou équipe), des écritures autorisées seulement vers des
  blocs que le propriétaire peut modifier (vérification de protection de claims, comme le fait MDG avec `mayInteract`), et une option
  serveur pour couper l'écriture CC.
- Les méthodes CC appelées depuis l'automate doivent l'être **sur le fil du serveur** et rester bornées : une méthode CC qui bloque ou
  qui modifie le monde doit être explicitement autorisée.

### 3.5 Le périmètre
- La liste (ladder, tempos, compteurs, analogique, IHM, alarmes, réseau d'automates, modèles, mode simplifié, CC dans les deux sens,
  API) représente le travail de plusieurs mods. Le risque principal est de ne jamais sortir de version 1.0.
- Il faut un **produit minimal jouable** très tôt (voir § 5) et repousser IHM, réseau et analogique.

### 3.6 La compatibilité CC : la conversion des types
- Les retours Lua sont souvent des tables imbriquées (`getItemDetail()` renvoie une table de tables), des `nil` ou des chaînes. La
  conversion vers BOOL / INT / REAL doit être explicite : chemin dans la table (`fluid.amount`), valeur par défaut si `nil`, qualité du
  signal (BONNE / MAUVAISE, comme en OPC UA) visible dans le ladder.
- Les périphériques changent quand un mod se met à jour : une méthode qui disparaît ne doit pas planter l'automate. Le tag passe en
  qualité « mauvaise » et une alarme se lève.

### 3.7 L'API publique
- Une API, une fois publiée, est difficile à changer. Il faut la garder très petite au début : un fournisseur de tags par bloc
  (nom, type, lecture, écriture optionnelle, unité). La versionner (`apiVersion`) et la livrer dans un jar séparé, ou au moins dans un
  paquet `api` stable.
- Les mods tiers ne l'adopteront que si le mod a déjà des joueurs : prévoir les intégrations soi-même au début (MDG, et pourquoi pas
  Mekanism et Create par capacités génériques : énergie, fluides, vitesse de rotation).

### 3.8 Le public
- Les vrais automaticiens seront exigeants sur les détails (« un TON ne marche pas comme ça »). C'est un avantage si c'est juste,
  un handicap sinon. S'aligner sur la norme **CEI 61131-3** (noms, comportements des blocs) évite les débats.
- À l'inverse, pour le joueur moyen, le vocabulaire (« bobine », « front montant ») doit être expliqué en jeu (infobulles, guide).

---

## 4. Idées supplémentaires

### Gameplay et réalisme
- **Gammes de CPU** façon S7-1200 / S7-1500 / ControlLogix : taille mémoire, temps de cycle, nombre de cartes par rack, nombre de
  tempos et compteurs. Le petit CPU dès le début de partie, le gros en fin de partie.
- **Défauts réalistes** : LED SF / BF / RUN / STOP sur le CPU, tampon de diagnostic (« Défaut chien de garde », « Carte retirée en
  RUN », « Alimentation surchargée »), défaut si on retire une carte en marche.
- **Carte mémoire** (objet) : le programme s'enregistre dessus, on la copie sur un autre CPU, on l'échange entre joueurs. Excellent
  pour partager des programmes et pour les modèles de démarrage.
- **Forçage de variables** en ligne (comme dans TIA Portal), avec un voyant « FORCE » sur le CPU : indispensable pour déboguer.
- **Simulation** (PLCSIM) : faire tourner le programme sans rack, entrées pilotées à la main dans l'interface.
- **Références croisées** : où est utilisé un tag, qui écrit une bobine (double affectation = avertissement).
- **Blocs fonctionnels plus tard** : comparaisons, MOVE, opérations, mise à l'échelle analogique (SCALE), PID, détection de fronts
  (R_TRIG / F_TRIG), bascules SR / RS, sous-programmes.
- **Texte structuré (ST)** en option, plus tard, pour les joueurs qui veulent écrire : c'est le pont naturel vers Lua.
- **Grafcet / SFC** : très parlant pour des séquences (démarrage d'un groupe électrogène, cycle d'une machine). Idéal en mode simplifié.

### Entrées / sorties
- Cartes **DI / DO redstone** (8 ou 16 voies, une face par voie, ou un « bornier » déporté relié par câble).
- **Cartes analogiques** : redstone 0-15 en entrée (comparateurs), puis grandeurs physiques via l'API (température, débit, niveau).
- **E/S déportées** (ET 200) : un petit bloc de cartes posé loin du rack, relié par un câble « Profinet » ou sans fil, pour ne pas tout
  ramener au rack. C'est réaliste et ça règle le problème des faces limitées.
- **Capteurs dédiés** : détecteur de niveau, thermocouple, capteur de vitesse sur arbre Create, capteur de présence. Ils donnent du
  sens aux cartes analogiques.

### IHM, alarmes, réseau (version 2)
- **Pupitre IHM** (bloc écran façon Siemens Comfort Panel) : boutons, voyants, valeurs, synoptique simple configuré dans l'interface.
  Visible dans le monde comme un vrai écran.
- **Alarmes** : liste horodatée (en temps de jeu), acquittement, son de klaxon, message dans le chat optionnel.
- **Réseau d'automates** : échanges de tags entre CPU (comme un `PUT` / `GET` S7), puis un SCADA en fin de partie.
- **Historique / courbes** (trend) d'un tag sur l'IHM.

### Prise en main
- **Mode simplifié** : des « blocs logiques » (ET, OU, tempo, compteur) qui se convertissent en ladder, pour montrer au joueur ce
  qu'il a construit.
- **Modèles** : marche / arrêt avec auto-maintien, démarrage étoile-triangle, feux de circulation, pompe de relevage avec niveau haut /
  bas, séquence de démarrage d'un groupe électrogène MDG.
- **Livre GuideME + Ponder** : un chapitre par notion (contact, bobine, auto-maintien, tempo), avec des exercices.
- **Défis / succès** : « Premier auto-maintien », « Feu tricolore », « Station de pompage automatique ».

### Intégration avec MDG (optionnelle, via l'API)
- Tags exposés par chaque moteur MDG : état (OFF / CRANKING / RUNNING...), régime, charge, température, carburant, huile, défaut,
  protection thermique ; écritures : démarrer, arrêter, cran, gaz.
- Tags des moteurs triphasés : vitesse de consigne, courant, température de bobinage ; réarmement de la protection.
- Une scène de démonstration « centrale pilotée par automate » : délestage, démarrage d'un second groupe quand la charge dépasse 80 %,
  pompes de la raffinerie en cascade. Très bon contenu vidéo pour les deux mods.

### ComputerCraft (précisions sur ce qui est proposé)
- Carte « CC Interface » : à la pose, elle liste les méthodes du périphérique voisin ; on associe une méthode à un tag (`getEnergy()`
  vers `TANK1_ENERGY`), avec un chemin dans la table de retour, un type, une période de lecture (≥ 1 s par défaut, plafond serveur).
- Écritures explicites : un tag en écriture déclenche l'appel seulement sur front montant (ou sur changement de valeur), jamais à
  chaque cycle, et seulement pour les méthodes cochées « autorisées en écriture ».
- L'automate comme périphérique CC : `getTag`, `setTag` (si autorisé), `getMode`, `setMode`, `getAlarms`, `listTags`. Le Lua lit
  sans risque, écrit seulement les tags marqués « accessibles à distance ».

---

## 5. Proposition de feuille de route (sans code pour l'instant)

| Étape | Contenu | Pourquoi d'abord |
|---|---|---|
| 0 | Maquettes de l'éditeur ladder et de l'interface du rack (images), nom du mod | Le plus gros risque, à valider avant d'écrire du code |
| 1 (MVP) | Rack (alimentation, CPU, DI 8, DO 8 redstone), ladder NO / NF / bobine / SET / RESET, TON / TOF / CTU, RUN / STOP, vue en ligne, carte mémoire | Un produit jouable et filmable |
| 2 | Modèles de démarrage, mode simplifié, guide GuideME + Ponder | Le public non initié |
| 3 | API de tags, intégration MDG, carte analogique | Le lien avec MDG et les autres mods |
| 4 | Carte CC Interface, automate comme périphérique CC | La compatibilité massive |
| 5 | IHM, alarmes, E/S déportées, réseau d'automates | Fin de partie |

---

## 6. Idées de noms (à choisir)

- **Industrial Logic** ou **Ladder Logic Industries**
- **PLC Craft** (simple, se trouve bien sur CurseForge)
- **Rackwork** (rack + clockwork)
- **ScanCycle**
- **Automaton Industries**
- **Mekanism-like** : **Logic Controllers** / **Programmable Controllers**

À vérifier avant de choisir : que le nom n'est pas déjà pris sur CurseForge et Modrinth, et qu'il n'utilise aucune marque (pas de
« Siemens », « S7 », « Allen-Bradley », « TIA » dans le nom ni dans les textures).

---

## 7. En résumé

- **Pour** : un créneau libre, un réalisme qui colle à l'esprit de MDG, un mode en ligne très visuel, une compatibilité énorme grâce à
  la redstone et à CC, et une valeur pédagogique réelle.
- **Contre** : l'éditeur ladder dans une interface Minecraft est difficile à bien faire, il faut cadrer le cycle par rapport aux ticks,
  borner les performances et la sécurité en multijoueur, et le périmètre est très large.
- **Conseil** : valider d'abord l'éditeur avec des maquettes, sortir un MVP court (rack, DI / DO redstone, ladder de base, tempos,
  compteurs, mode en ligne), et garder l'API toute petite et versionnée dès le départ.
