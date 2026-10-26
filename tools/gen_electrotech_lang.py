# Adds the hand-wired electrotechnics module's texts (every key holds "electrotech") to en_us.json and fr_fr.json; run again after editing.
# Device terminal lists come from ComponentType.java. ASCII only in this script: French accents are written as \u escapes and decoded.
import os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_electrotech as G

LANG = os.path.join(G.A, "lang")


def U(s):
    return s.encode("ascii").decode("unicode_escape") if "\\u" in s else s


# id -> (en name, fr name, en what, fr what, en power, fr power)
NOPOW = ("No FE draw", "Ne consomme pas de FE")
DEV = {
    "wall_box": ("Wiring Wall Box", "Coffret mural de c\\u00e2blage", "Small wall enclosure 1x1: a DIN rail inside, operators on the door",
                 "Petit coffret mural 1x1 : un rail DIN \\u00e0 l'int\\u00e9rieur, des organes de commande sur la porte", NOPOW),
    "wall_cabinet": ("Wiring Wall Cabinet", "Armoire murale de c\\u00e2blage", "Wall cabinet 1x1x0.5 with a window door: the devices show from outside",
                     "Armoire murale 1x1x0,5 \\u00e0 porte vitr\\u00e9e : on voit les appareils de l'ext\\u00e9rieur", NOPOW),
    "floor_cabinet": ("Wiring Floor Cabinet", "Armoire de c\\u00e2blage", "Floor cabinet 1x2x1 with a door; its back plate takes DIN-rail devices",
                      "Armoire 1x2x1 \\u00e0 porte ; sa platine re\\u00e7oit des appareils sur rail DIN", ("Its FE buffer (100 000 FE) feeds the supplies and the mains infeed", "Son tampon FE (100 000 FE) alimente les alims et l'arriv\\u00e9e secteur")),
    "double_cabinet": ("Wiring Double-Door Cabinet", "Armoire de c\\u00e2blage double porte", "Double-door cabinet 2x2x1: room for a whole starter or a PLC rack",
                       "Armoire double porte 2x2x1 : de la place pour un d\\u00e9part moteur entier ou un rack d'automate", ("Its FE buffer (100 000 FE) feeds the supplies and the mains infeed", "Son tampon FE (100 000 FE) alimente les alims et l'arriv\\u00e9e secteur")),
    "terminal": ("Terminal Block", "Bornier", "Feed-through terminal: its two points are joined", "Borne de passage : ses deux points sont reli\\u00e9s", NOPOW),
    "fuse": ("Fuse Holder", "Porte-fusible", "Blows when more FE per phase flows than its rating; replace it by hand",
             "Fond si plus de FE par phase le traverse que son calibre ; se remplace \\u00e0 la main", NOPOW),
    "psu24": ("24 V Power Supply", "Alimentation 24 V", "Control voltage from the cabinet's FE: L+ is 24 V, M is 0 V. Trips on a short circuit (click to reset)",
              "Tension de commande \\u00e0 partir des FE de l'armoire : L+ = 24 V, M = 0 V. D\\u00e9clenche sur un court-circuit (clic pour r\\u00e9armer)", ("Draws 2 FE/t while its output is on", "Consomme 2 FE/t tant que sa sortie est active")),
    "mains": ("Mains Infeed (FE)", "Arriv\\u00e9e secteur (FE)", "Power side source: L1 L2 L3 take FE from the cabinet buffer (feed the cabinet with any energy cable)",
              "Source du circuit de puissance : L1 L2 L3 puisent dans le tampon FE de l'armoire (alimentez-la avec un c\\u00e2ble d'\\u00e9nergie)", ("Up to 2000 FE/t per phase", "Jusqu'\\u00e0 2000 FE/t par phase")),
    "motor": ("Motor Output (FE)", "Sortie moteur (FE)", "Power side sink: U V W push FE into the blocks around the cabinet (a motor) when they are fed through closed poles",
              "Puits du circuit de puissance : U V W envoient des FE aux blocs autour de l'armoire (un moteur) quand ils sont aliment\\u00e9s par des p\\u00f4les ferm\\u00e9s", ("Up to 2000 FE/t per phase", "Jusqu'\\u00e0 2000 FE/t par phase")),
    "motor6": ("Motor Output, 6 terminals (FE)", "Sortie moteur 6 bornes (FE)", "Like the motor output but with both ends of the windings: U2 V2 W2 joined (star) give a third of the power, each end on the next phase (delta) all of it: star-delta starting",
               "Comme la sortie moteur mais avec les deux extr\\u00e9mit\\u00e9s des enroulements : U2 V2 W2 reli\\u00e9s (\\u00e9toile) donnent un tiers de la puissance, chaque extr\\u00e9mit\\u00e9 sur la phase suivante (triangle) toute la puissance : d\\u00e9marrage \\u00e9toile-triangle", ("Up to 2000 FE/t per phase", "Jusqu'\\u00e0 2000 FE/t par phase")),
    "cores": ("Cable Gland Strip (8 cores)", "Bornier de presse-\\u00e9toupe (8 conducteurs)", "The cores of the control cables on the faces set to control: core k of every strip on the same cable is one wire",
              "Les conducteurs des c\\u00e2bles de commande sur les faces r\\u00e9gl\\u00e9es en commande : le conducteur k de chaque bornier d'un m\\u00eame c\\u00e2ble est un seul fil", NOPOW),
    "configurator": ("Cabinet Configurator", "Configurateur d'armoire", "Right click a cabinet: map its outer faces (FE in / out, control cable, redstone) to the devices inside. Holding it, the faces show their colours",
                     "Clic droit sur une armoire : associe ses faces ext\\u00e9rieures (FE entr\\u00e9e / sortie, c\\u00e2ble de commande, redstone) aux appareils \\u00e0 l'int\\u00e9rieur. En main, les faces montrent leur couleur", NOPOW),
    "control_cable": ("Control Cable (8 cores)", "C\\u00e2ble de commande (8 conducteurs)", "Thin multicore cable between the control faces of cabinets and field stations; follows walls and joins itself like a pipe",
                      "C\\u00e2ble multiconducteur fin entre les faces de commande des armoires et des coffrets de terrain ; suit les murs et se raccorde comme un tuyau", NOPOW),
    "power_cable": ("Power Cable", "C\\u00e2ble de puissance", "Thin cable that carries FE from a motor output (or any source) to a motor box or a motor, never back. Off by default when Mekanism Diesel Generators is loaded (use its cables)",
                    "C\\u00e2ble fin qui porte les FE d'une sortie moteur (ou de toute source) vers un coffret moteur ou un moteur, jamais en retour. D\\u00e9sactiv\\u00e9 par d\\u00e9faut avec Mekanism Diesel Generators (utilisez ses c\\u00e2bles)", ("Up to 8000 FE/t", "Jusqu'\\u00e0 8000 FE/t")),
    "pb_start": ("Start Pushbutton (NO)", "Bouton marche (NO)", "Normally open: closes while pressed. Click it, even with the door closed", "Normalement ouvert : se ferme tant qu'il est press\\u00e9. Clic, m\\u00eame porte ferm\\u00e9e", NOPOW),
    "pb_stop": ("Stop Pushbutton (NC)", "Bouton arr\\u00eat (NC)", "Normally closed: opens while pressed", "Normalement ferm\\u00e9 : s'ouvre tant qu'il est press\\u00e9", NOPOW),
    "estop": ("Emergency Stop", "Arr\\u00eat d'urgence", "Mushroom button, NC contact: click to latch, click again to twist-release", "Coup de poing, contact NC : clic pour verrouiller, clic pour d\\u00e9verrouiller", NOPOW),
    "sel2": ("Selector Switch, 2 positions", "S\\u00e9lecteur 2 positions", "Contact closed in position 1; click to switch", "Contact ferm\\u00e9 en position 1 ; clic pour commuter", NOPOW),
    "sel3": ("Selector Switch, 3 positions", "S\\u00e9lecteur 3 positions", "13-14 closed on the left, 23-24 on the right; click (Shift: back)", "13-14 ferm\\u00e9 \\u00e0 gauche, 23-24 \\u00e0 droite ; clic (Maj : arri\\u00e8re)", NOPOW),
    "key": ("Key Switch", "Interrupteur \\u00e0 cl\\u00e9", "Contact closed with the key turned; click to turn", "Contact ferm\\u00e9 cl\\u00e9 tourn\\u00e9e ; clic pour tourner", NOPOW),
    "lamp_red": ("Pilot Lamp, Red", "Voyant rouge", "Lit when X1 is on 24 V and X2 on 0 V", "Allum\\u00e9 quand X1 est au 24 V et X2 au 0 V", NOPOW),
    "lamp_green": ("Pilot Lamp, Green", "Voyant vert", "Lit when X1 is on 24 V and X2 on 0 V", "Allum\\u00e9 quand X1 est au 24 V et X2 au 0 V", NOPOW),
    "lamp_yellow": ("Pilot Lamp, Yellow", "Voyant jaune", "Lit when X1 is on 24 V and X2 on 0 V", "Allum\\u00e9 quand X1 est au 24 V et X2 au 0 V", NOPOW),
    "lamp_white": ("Pilot Lamp, White", "Voyant blanc", "Lit when X1 is on 24 V and X2 on 0 V", "Allum\\u00e9 quand X1 est au 24 V et X2 au 0 V", NOPOW),
    "lamp_blue": ("Pilot Lamp, Blue", "Voyant bleu", "Lit when X1 is on 24 V and X2 on 0 V", "Allum\\u00e9 quand X1 est au 24 V et X2 au 0 V", NOPOW),
    "relay": ("Interface Relay", "Relais d'interface", "Coil A1/A2 (24 V); two changeover contacts: 11-12 NC / 11-14 NO and 21-22 NC / 21-24 NO",
              "Bobine A1/A2 (24 V) ; deux contacts inverseurs : 11-12 NF / 11-14 NO et 21-22 NF / 21-24 NO", NOPOW),
    "contactor": ("Contactor", "Contacteur", "Coil A1/A2; three power poles L1-T1, L2-T2, L3-T3; auxiliary 13-14 NO and 21-22 NC", "Bobine A1/A2 ; trois p\\u00f4les de puissance L1-T1, L2-T2, L3-T3 ; auxiliaires 13-14 NO et 21-22 NF", NOPOW),
    "overload": ("Thermal Overload Relay", "Relais thermique", "Trips when the FE per phase through its poles stays over its setting (click to set, Shift back); 95-96 NC opens, 97-98 NO closes; reset by hand once cooled",
                 "D\\u00e9clenche quand les FE par phase restent au-dessus de son r\\u00e9glage (clic pour r\\u00e9gler, Maj arri\\u00e8re) ; 95-96 NF s'ouvre, 97-98 NO se ferme ; r\\u00e9armement \\u00e0 la main apr\\u00e8s refroidissement", NOPOW),
    "mcb": ("Motor Circuit Breaker", "Disjoncteur moteur", "Switch (click) with three poles; trips at once above its setting, click to reset", "Interrupteur (clic) \\u00e0 trois p\\u00f4les ; d\\u00e9clenche aussit\\u00f4t au-dessus de son r\\u00e9glage, clic pour r\\u00e9armer", NOPOW),
    "timer": ("Timer Relay", "Relais temporis\\u00e9", "Coil A1/A2, contact 15-16 NC / 15-18 NO. Click: dial 1-60 s; Shift + click: on-delay / off-delay", "Bobine A1/A2, contact 15-16 NF / 15-18 NO. Clic : cadran 1-60 s ; Maj + clic : retard \\u00e0 l'appel / \\u00e0 la chute", NOPOW),
    "pot": ("Potentiometer", "Potentiom\\u00e8tre", "Analog source 0-15 on W while + is on 24 V and - on 0 V; click to turn (Shift back)", "Source analogique 0-15 sur W tant que + est au 24 V et - au 0 V ; clic pour tourner (Maj arri\\u00e8re)", NOPOW),
    "wire_blue": ("Wire, Blue", "Fil bleu", "Control wire for the wiring tool", "Fil de commande pour la pince de c\\u00e2blage", NOPOW),
    "wire_red": ("Wire, Red", "Fil rouge", "Power wire for the wiring tool", "Fil de puissance pour la pince de c\\u00e2blage", NOPOW),
    "wire_black": ("Wire, Black", "Fil noir", "Power wire for the wiring tool", "Fil de puissance pour la pince de c\\u00e2blage", NOPOW),
    "wire_earth": ("Wire, Green-Yellow", "Fil vert-jaune", "Earth wire for the wiring tool", "Fil de terre pour la pince de c\\u00e2blage", NOPOW),
    "wiring_tool": ("Wiring Tool", "Pince de c\\u00e2blage", "Click a terminal, then another: runs a wire (uses a wire item). Sneak + click: cut the newest wire of a terminal, or take a device off. Right click in the air: wire colour; Sneak + right click in the air: tester",
                    "Clic sur une borne puis sur une autre : tire un fil (consomme un fil). Accroupi + clic : coupe le dernier fil d'une borne, ou retire un appareil. Clic droit en l'air : couleur du fil ; accroupi + clic droit en l'air : testeur", NOPOW),
}
RACK = {"plc_psu": ("Nordlogix PS 10A Power Supply", "Alimentation Nordlogix PS 10A"), "plc_cpu": ("Nordlogix NX-1200 CPU", "CPU Nordlogix NX-1200"),
        "plc_di8": ("Nordlogix DI 8x24VDC Input Card", "Carte d'entr\\u00e9es Nordlogix DI 8x24VDC"), "plc_do8": ("Nordlogix DQ 8xRelay Output Card", "Carte de sorties Nordlogix DQ 8xRelais"),
        "plc_ai4": ("Nordlogix AI 4x0-15 Analog Input Card", "Carte d'entr\\u00e9es analogiques Nordlogix AI 4x0-15"), "plc_aq4": ("Nordlogix AQ 4x0-15 Analog Output Card", "Carte de sorties analogiques Nordlogix AQ 4x0-15")}

MSG = {
    "itemGroup.mcautomation.electrotech": ("Nordlogix Electrotechnics", "Nordlogix \\u00e9lectrotechnique"),
    "electrotech.demo.sealin": ("Seal-in start / stop circuit with an E-stop: press the green button on the open plate (or use the tester)", "Circuit marche / arr\\u00eat \\u00e0 auto-maintien avec arr\\u00eat d'urgence : appuyez sur le bouton vert de la platine ouverte (ou utilisez le testeur)"),
    "electrotech.demo.dol": ("Direct-on-line starter: put an FE consumer (a motor) next to the cabinet's side; the buffer is full", "D\\u00e9part moteur direct : placez un consommateur de FE (un moteur) contre le c\\u00f4t\\u00e9 de l'armoire ; le tampon est plein"),
    "electrotech.demo.plc": ("PLC in a wiring cabinet: the hand-wired start button drives Q0.0 through the CPU, which drives the contactor coil", "Automate dans une armoire de c\\u00e2blage : le bouton marche c\\u00e2bl\\u00e9 \\u00e0 la main pilote Q0.0 par la CPU, qui commande la bobine du contacteur"),
    "electrotech.screen.faces": ("Cabinet faces", "Faces de l'armoire"),
    "electrotech.screen.any": ("any", "tous"),
    "electrotech.screen.reset": ("Default mapping", "R\\u00e9glage par d\\u00e9faut"),
    "electrotech.face.front": ("Front (door)", "Avant (porte)"), "electrotech.face.back": ("Back", "Arri\\u00e8re"), "electrotech.face.left": ("Left", "Gauche"),
    "electrotech.face.right": ("Right", "Droite"), "electrotech.face.top": ("Top", "Dessus"), "electrotech.face.bottom": ("Bottom", "Dessous"),
    "electrotech.mode.none": ("Wall", "Paroi"), "electrotech.mode.fe_in": ("FE in", "Entr\\u00e9e FE"), "electrotech.mode.fe_out": ("FE out (motor)", "Sortie FE (moteur)"),
    "electrotech.mode.control": ("Control cable", "C\\u00e2ble de commande"), "electrotech.mode.rs_in": ("Redstone in", "Redstone entr\\u00e9e"),
    "electrotech.mode.rs_out": ("Redstone out", "Redstone sortie"),
    "electrotech.msg.estop_pressed": ("Emergency stop pressed", "Arr\\u00eat d'urgence enfonc\\u00e9"),
    "electrotech.msg.estop_released": ("Emergency stop released", "Arr\\u00eat d'urgence d\\u00e9verrouill\\u00e9"),
    "electrotech.msg.position": ("%s: position %s", "%s : position %s"),
    "electrotech.msg.reset": ("Reset", "R\\u00e9arm\\u00e9"),
    "electrotech.msg.breaker_on": ("Breaker closed", "Disjoncteur ferm\\u00e9"),
    "electrotech.msg.breaker_off": ("Breaker open", "Disjoncteur ouvert"),
    "electrotech.msg.hot": ("Still hot: wait for it to cool down", "Encore chaud : attendez qu'il refroidisse"),
    "electrotech.msg.setting_fe": ("Setting: %s FE/t per phase", "R\\u00e9glage : %s FE/t par phase"),
    "electrotech.msg.fuse_replaced": ("Fuse replaced", "Fusible remplac\\u00e9"),
    "electrotech.msg.on_delay": ("On-delay", "Retard \\u00e0 l'appel"),
    "electrotech.msg.off_delay": ("Off-delay", "Retard \\u00e0 la chute"),
    "electrotech.msg.setting_s": ("Delay: %s s", "Temporisation : %s s"),
    "electrotech.msg.level": ("Level %s / 15", "Niveau %s / 15"),
    "electrotech.msg.run": ("CPU: RUN", "CPU : RUN"),
    "electrotech.msg.stop": ("CPU: STOP", "CPU : STOP"),
    "electrotech.msg.no_room": ("No room for it here", "Pas de place ici"),
    "electrotech.msg.placed": ("%s mounted", "%s mont\\u00e9"),
    "electrotech.msg.terminal": ("%s, terminal %s", "%s, borne %s"),
    "electrotech.msg.tester": ("%s: %s", "%s : %s"),
    "electrotech.msg.tester_analog": ("%s: %s, level %s", "%s : %s, niveau %s"),
    "electrotech.msg.wire_cut": ("Wire cut at %s", "Fil coup\\u00e9 en %s"),
    "electrotech.msg.removed": ("%s removed", "%s retir\\u00e9"),
    "electrotech.msg.wire_from": ("Wire from %s: click the other terminal", "Fil depuis %s : cliquez l'autre borne"),
    "electrotech.msg.wire_cancel": ("Wire cancelled", "Fil annul\\u00e9"),
    "electrotech.msg.no_wire": ("You have no %s wire", "Vous n'avez pas de fil %s"),
    "electrotech.msg.too_far": ("Too far apart for a wire", "Trop loin pour un fil"),
    "electrotech.msg.wire_refused": ("That wire is already there (or an end is gone)", "Ce fil existe d\\u00e9j\\u00e0 (ou une extr\\u00e9mit\\u00e9 a disparu)"),
    "electrotech.msg.wired": ("Wired to %s", "C\\u00e2bl\\u00e9 sur %s"),
    "electrotech.tool.tester": ("Tester: click a terminal to read its potential", "Testeur : cliquez une borne pour lire son potentiel"),
    "electrotech.tool.wiring": ("Wiring tool", "Pince de c\\u00e2blage"),
    "electrotech.tool.color": ("Wire colour: %s", "Couleur du fil : %s"),
    "electrotech.color.blue": ("blue", "bleu"), "electrotech.color.red": ("red", "rouge"), "electrotech.color.black": ("black", "noir"),
    "electrotech.color.earth": ("green-yellow", "vert-jaune"),
    "electrotech.potential.live": ("live (24 V)", "sous tension (24 V)"), "electrotech.potential.zero": ("0 V", "0 V"),
    "electrotech.potential.short": ("SHORT CIRCUIT", "COURT-CIRCUIT"), "electrotech.potential.float": ("floating", "en l'air"),
    "electrotech.jade.cabinet": ("Wiring cabinet: %s devices, %s wires", "Armoire de c\\u00e2blage : %s appareils, %s fils"),
    "electrotech.jade.door_open": ("Door open", "Porte ouverte"), "electrotech.jade.door_closed": ("Door closed", "Porte ferm\\u00e9e"),
    "electrotech.jade.energy": ("Buffer: %s FE", "Tampon : %s FE"),
    "electrotech.jade.plc": ("PLC: %s", "Automate : %s"),
    "electrotech.jade.terminal": ("Terminal %s: %s", "Borne %s : %s"),
    "electrotech.jade.device": ("%s: %s", "%s : %s"),
    "electrotech.state.coil_on": ("coil energised", "bobine aliment\\u00e9e"), "electrotech.state.coil_off": ("coil off", "bobine hors tension"),
    "electrotech.state.lit": ("lit", "allum\\u00e9"), "electrotech.state.unlit": ("off", "\\u00e9teint"),
    "electrotech.state.pressed": ("pressed", "press\\u00e9"), "electrotech.state.released": ("released", "rel\\u00e2ch\\u00e9"),
    "electrotech.state.latched": ("latched", "verrouill\\u00e9"), "electrotech.state.closed": ("closed", "ferm\\u00e9"), "electrotech.state.open": ("open", "ouvert"),
    "electrotech.state.tripped": ("TRIPPED", "D\\u00c9CLENCH\\u00c9"), "electrotech.state.ok": ("ok", "ok"),
    "electrotech.state.heat": ("heat %s %% (setting %s FE/t)", "chaleur %s %% (r\\u00e9glage %s FE/t)"),
    "electrotech.state.supply_on": ("24 V output on", "sortie 24 V active"), "electrotech.state.supply_off": ("output off", "sortie coup\\u00e9e"),
    "electrotech.state.supply_short": ("tripped (short circuit)", "d\\u00e9clench\\u00e9e (court-circuit)"),
    "electrotech.state.timer": ("%s s, %s", "%s s, %s"), "electrotech.state.on_delay": ("on-delay", "retard \\u00e0 l'appel"),
    "electrotech.state.off_delay": ("off-delay", "retard \\u00e0 la chute"),
    "electrotech.state.contact_on": ("contact switched", "contact commut\\u00e9"), "electrotech.state.contact_off": ("contact at rest", "contact au repos"),
    "electrotech.state.run": ("RUN", "RUN"), "electrotech.state.stop": ("STOP", "STOP"),
    "electrotech.state.powered": ("powered", "aliment\\u00e9"), "electrotech.state.unpowered": ("not powered", "non aliment\\u00e9"),
    "electrotech.state.position": ("position %s", "position %s"), "electrotech.state.level": ("level %s", "niveau %s"),
    "electrotech.state.flow": ("%s FE/t", "%s FE/t"), "electrotech.state.bits": ("outputs %s", "sorties %s"),
}


def js(s):
    return '"' + U(s).replace("\\", "\\\\").replace('"', '\\"') + '"'


def build(types):
    en, fr = {}, {}
    for id_, d in DEV.items():
        ne, nf, we, wf, (pe, pf) = d
        if id_ in ("wall_box", "wall_cabinet", "floor_cabinet", "double_cabinet", "control_cable", "power_cable"):
            key_item = "electrotech_" + id_
            en["block.mcautomation." + key_item], fr["block.mcautomation." + key_item] = ne, nf
        else:
            key_item = "electrotech_" + id_
            en["item.mcautomation." + key_item], fr["item.mcautomation." + key_item] = ne, nf
            if id_ in types:
                en["electrotech.component." + id_], fr["electrotech.component." + id_] = ne, nf
        en["tip.mcautomation.%s.what" % key_item], fr["tip.mcautomation.%s.what" % key_item] = we, wf
        en["tip.mcautomation.%s.power" % key_item], fr["tip.mcautomation.%s.power" % key_item] = pe, pf
        if id_ in types:
            names = ", ".join(n for n, u, v in types[id_]["terms"])
            ch_e, ch_f = "Terminals: " + names, "Bornes : " + names
        elif id_.endswith("cabinet") and id_ not in ("control_cable", "power_cable") or id_ == "wall_box":
            k = G.KINDS[id_]
            ch_e = "Plate: %d cells x %d levels (a device is 1-6 cells wide)" % (k[9], k[11])
            ch_f = "Platine : %d cellules x %d niveaux (un appareil fait 1 \\u00e0 6 cellules)" % (k[9], k[11])
        else:
            ch_e, ch_f = "Wires between terminals", "Fils entre bornes"
        en["tip.mcautomation.%s.channels" % key_item], fr["tip.mcautomation.%s.channels" % key_item] = ch_e, ch_f
    for id_, (ne, nf) in RACK.items():
        en["electrotech.component." + id_], fr["electrotech.component." + id_] = ne, nf
    for k, (e, f) in MSG.items():
        en[k], fr[k] = e, f
    return en, fr


def patch(path, entries):
    text = open(path, encoding="utf-8").read()
    # drop the lines of an earlier run, then append before the closing brace
    lines = [l for l in text.rstrip().split("\n")]
    body = [l for l in lines[1:-1] if "electrotech" not in l.split(":")[0]]
    if body and not body[-1].rstrip().endswith(","):
        body[-1] = body[-1].rstrip() + ","
    add = ['  %s: %s' % (js(k), js(v)) for k, v in entries.items()]
    out = [lines[0]] + body + [(",\n".join(add))] + [lines[-1]]
    open(path, "w", encoding="utf-8").write("\n".join(out) + "\n")


if __name__ == "__main__":
    types = G.read_types()
    en, fr = build(types)
    patch(os.path.join(LANG, "en_us.json"), en)
    patch(os.path.join(LANG, "fr_fr.json"), fr)
    print(len(en), "keys")
