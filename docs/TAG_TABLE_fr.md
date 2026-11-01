# La table des reperes et ses types de donnees (NX Studio 0.31)

Idee de la table de reperes facon TIA : Ratrix1234 (Discord). Version anglaise : `TAG_TABLE.md`.

La table des reperes (arbre du projet, *Reperes PLC*) fonctionne comme celle de TIA Portal : **Nom, Type de donnees, Adresse, Visu, Remanent, Commentaire**.

## Types et adresses

| Type | Adresse | Cellule |
|---|---|---|
| Bool | `%I0.1` `%Q0.1` `%M0.1` (aussi `%IX0.1`, `%T3`, `%C1`, `%D0`, `%S0`) | un bit |
| Byte | `%IB0` `%QB0` `%MB0` (0..3) | 8 bits de la zone (`%MB1` = `%M1.0`..`%M1.7`) |
| Word, Int, UInt, Char | `%IW3` `%QW3` `%MW3` | une cellule de mot, vue 16 bits |
| DWord, DInt, UDInt, Real, Time | `%ID3` `%QD3` `%MD3` | la meme cellule, vue 32 bits |

L'adresse est **verifiee selon le type** (`%MW3` refuse pour un Real, `%MB4` n'existe pas). Changer le type vers une autre taille deplace le repere a la **prochaine adresse
libre** de cette taille dans la meme famille (I, Q, M). Date, String et LReal ne sont pas proposes : les cellules sont des flottants (un DInt garde 24 bits exacts,
un Time est en millisecondes jusqu'a 4,6 heures).

Un repere qui chevauche un autre (octet `%MB0` et bit `%M0.3`) affiche son adresse en rouge, avec l'avertissement dans l'infobulle et la barre d'etat.
Les anciens projets se chargent sans changement : un repere sans type est Bool sur un bit, Real sur une cellule de mot.

## Ou le type sert

- **Structured Text** voit le repere avec son type : un `Int` boucle sur 16 bits, un `Byte` est l'octet, un `Real` est un flottant. DINT vers REAL demande `DINT_TO_REAL`
  (le message l'indique). Une broche de sortie liee a une adresse (`OUT => %QW8`) prend la vue flottante.
- **LAD / FBD** : le selecteur d'operande d'un contact ou d'une bobine ne liste que des reperes Bool ; celui d'une broche filtre selon le type de la broche et indique
  « son type de donnees ne convient pas ici » si vous tapez le nom d'un repere qui ne convient pas.
- **Visu** : la colonne Visu et les vues IHM / SCADA affichent la valeur selon le type (`12.50`, `T#1m30s`, `16#00FF`, `'A'`). Les champs de valeur IHM lisent le type du repere.
- **Remanent** : un bit M ou un mot MW remanent garde sa valeur lors d'un *RUN a froid*.
- Les fichiers de projet stockent `"type"` et `"retain"` par repere.

## Clavier et souris

Cliquez le nom, l'adresse ou le commentaire pour saisir ; **Tab** : nom > liste des types > adresse > commentaire > ligne suivante ; Entree valide, Echap annule. Dans la liste des
types : fleches, premiere lettre, Entree. Haut / Bas choisissent une ligne, Entree ou F2 la renomme, Inser ajoute, Suppr supprime, Ctrl+F filtre. Un clic sur un en-tete trie
(encore : inverse). La molette ne fait que defiler ; pour ecrire une valeur en ligne, cliquez-la et tapez (`12`, `16#FF`, `T#5s`). La ligne d'ajout cree un repere du type choisi dans
une zone : `IW`, `QW` (analogique) servent a creer les reperes analogiques a la main.
