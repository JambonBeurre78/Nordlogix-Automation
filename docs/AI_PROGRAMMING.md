# Programmer l'automate avec une IA (Claude Code, etc.) / Programming the PLC with an AI

## FR

Chaque PC portable d'ingénierie a un numéro (affiché dans la barre de titre : `Field PG #1`) et un dossier dans la
sauvegarde du monde, comme un ordinateur ComputerCraft :

```
<monde>/mcautomation/laptops/<numéro>/
  project.json   le projet (variables + réseaux) : toi, ton IA et le jeu l'écrivent
  errors.txt     résultat du dernier chargement (OK + compilation, ou la liste des problèmes)
  status.json    état en direct de l'automate connecté (RUN/STOP, défauts, valeur de chaque variable)
  README.md      le format du fichier, écrit pour une IA
```

- En solo : `<monde>` = `.minecraft/saves/<nom du monde>`. Sur un serveur : le dossier du monde **sur la machine du serveur**.
- Ce que tu modifies dans le PC en jeu est écrit dans `project.json`. Ce qu'on écrit dans `project.json` est rechargé
  dans le PC en 2 secondes (page « Fichiers externes (IA) » du PC : message vert, ou rouge avec le problème).
- Le programme n'est envoyé dans l'automate que quand tu cliques **Charger dans l'appareil**, sauf si tu actives
  **Chargement auto** sur la page « Fichiers externes ».

### Avec Claude Code

```bash
cd "<monde>/mcautomation/laptops/1"
claude
```

Puis par exemple :

> Lis README.md et status.json. Écris dans project.json un programme pour un convoyeur : marche par Start_PB (%I0.0),
> arrêt par Stop_PB (%I0.1), préavis clignotant de 3 secondes sur %Q0.1 avant que le variateur %D0 démarre, grande
> vitesse avec %I0.2. Vérifie errors.txt après chaque écriture.

L'IA écrit le fichier, lit `errors.txt`, corrige ; tu cliques Charger dans l'appareil, et elle peut suivre le résultat
dans `status.json` (`"sameProgram": true`, valeurs en direct).

## EN

Every engineering laptop has a number (title bar: `Field PG #1`) and a folder in the world save, like a ComputerCraft
computer: `<world>/mcautomation/laptops/<id>/` with `project.json` (read and written), `errors.txt`, `status.json` and
`README.md` (the format, written for an AI). Edits made in the game go to `project.json`; changes to `project.json` are
loaded within 2 seconds. Download to the controller stays a button in the game, unless Auto download is switched on.
Run your AI coding assistant (for example `claude`) in that folder and ask it to read README.md and write the program.
