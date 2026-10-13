# ComputerCraft : lire n'importe quelle machine / read any machine

## FR

L'armoire est un **périphérique ComputerCraft** (`nx_plc`, sur chaque section). Un ordinateur CC fait le pont avec les autres
périphériques (machines Mekanism, moteurs et tours de Mekanism Diesel Generators, tout ce que CC voit) :

1. Pose un ordinateur (avancé, de préférence) **contre une section d'armoire**, et relie les machines à lire à cet ordinateur
   (contre lui, ou par des modems filaires + câbles).
2. En op : `/mca bridge <id de l'ordinateur>` copie `plc_bridge.lua` en `startup.lua` (ou copie-le à la main). Redémarre
   l'ordinateur : il affiche `plc_bridge: right`.
3. PC portable > **Périphériques ComputerCraft** : la liste des périphériques vus par l'ordinateur, leurs méthodes. Un clic sur
   une méthode crée une **liaison** vers un mot `%MW` (les méthodes `set...`, `start...`, `stop...` deviennent des sorties).
4. **Valeurs & calculs** : compare ces valeurs (`%X0..`), fais des calculs, mets-les à l'échelle ; les bits `%X` servent de
   contacts dans les réseaux. Les valeurs sont visibles en ligne (visualisation) et dans `status.json`.

Une liaison **IN** lit la méthode chaque seconde dans la variable ; une liaison **OUT** appelle la méthode avec la valeur de la
variable quand elle change (par exemple démarrer une machine).

## EN

The cabinet is a ComputerCraft peripheral (`nx_plc`, on every section). A CC computer bridges the other peripherals (Mekanism
machines, Mekanism Diesel Generators engines and towers, anything CC can see): put a computer against a cabinet section, wire the
machines to it, run `/mca bridge <computer id>` (or copy `plc_bridge.lua` as `startup.lua`), restart the computer, then in the
laptop open **ComputerCraft peripherals** and click a method to bind it to a `%MW` word. **Values & calculations** compares and
scales them (`%X0..` bits usable as contacts). IN bindings read the method every second, OUT bindings call it when the tag changes.
