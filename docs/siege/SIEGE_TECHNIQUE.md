# Wave Survivor — Mode Siège : fonctionnalités, configuration et plan technique (v1, 1er déc. 2026)

> Complète `docs/DESIGN_SIEGE.md` (règles du jeu validées) et le visuel `docs/siege/siege_forteresse_1.png`.
> **À valider par Yoann avant de lancer Claude Code.** Les valeurs par défaut sont des propositions, toutes réglables.

---

## 1. Principe technique
Le Siège est un **4e mode de horde** : `mode: "siege"` dans `custom_hordes.json`, avec un bloc `siege` (comme `kingdom` et `rift`), lancé depuis la **Tente de commandement** au lieu du Monolithe runique. On **réutilise au maximum** :

| Besoin | Réutilisé depuis | Adaptation |
|---|---|---|
| Plan de forteresse + repères | `RiftFortress` (plans `data/wavesurvivor/rift/fortress_<id>.json`), `ArenaBlueprint` | nouveaux repères (§3) |
| Structure naturelle | `ArenaStructure` (worldgen + blueprint, refus pente / eau) | structure en plusieurs morceaux (taille ~72 × 88) |
| Dimension dédiée | dimension `wavesurvivor:raid` / Faille (`RaidManager`) | nouvelle dimension `wavesurvivor:siege` (plateau plat) |
| Flux d'unités, plafond d'unités vivantes, escouades, décoinçage | `KingdomManager`, `KingdomMarch` | couloirs **sortants** (porte → camp) |
| Tours d'archers / casernes | `KingdomDefenses` | version **ennemie** (tirent sur les joueurs) |
| Trésor (Monnaie, Pierre, Bois, Fer, Essence) | `KingdomTreasury` | mêmes ressources, boutique = atelier de siège |
| Engins (catapulte, baliste) | `RiftEngines`, `SiegeEngineItem` | orientation libre, cible = pans de muraille |
| Charges de démolition | `DemolitionChargeItem`, `KingdomDemolition` | posables au pied d'un pan (pas réservé au Bâtisseur ? §6.3) |
| Vies, stèles, Plume du Phénix | `ConquestLives`, `KingdomLives` | vies par joueur |
| Étendard de ralliement | `StandardBannerBlock` | point de réapparition de segment |
| Soldats alliés (prisonniers) | casernes alliées du Kingdom | apparition temporaire |
| Rôles des joueurs | `KingdomRoles` | sous-ensemble utile en attaque (§6.4) |
| Points de reprise | `RiftSession` | `SiegeSession` (§9) |
| Protection des blocs | blocs protégés de la Conquête / Faille | forteresse incassable sauf pans et objectifs |
| Mutateurs, étoiles, Défi du jour, statistiques, succès | communs | — |

Nouveau paquet `com.wavesurvivor.horde.siege` (proposition) :
`SiegeManager` (machine à états), `SiegeSession` (sauvegarde), `SiegeFortress` (pose du plan, repères), `SiegeWalls` (pans à PV, fissures, effondrement), `SiegeSegments` (états, objectifs, avantages, reprise), `SiegeUnits` (rôles de siège, postes de rempart, sorties, contre-attaques), `SiegeCamp` (Tente, atelier, réapparition), `SiegeEngines2` (bélier, tour de siège, mantelet, échelle), `SiegeObjectives`, `SiegeHud`, `SiegeStructure` (worldgen), `SiegeCommand`.

---

## 2. Déroulement (machine à états)
```
PRÉPARATION → INVESTISSEMENT (vagues) → BRÈCHE → INFILTRATION (segments) → DONJON → VICTOIRE
                    └──────────── défaite : tous les joueurs à 0 vie ────────────┘
```
- **Préparation** (30 s, réglable) : la place forte « se réveille » (portes fermées, tireurs en poste), les joueurs posent leurs premiers engins. Bouton **Prêt** (comme les pauses existantes).
- **Investissement** : vagues = **cycles de sortie**. Chaque vague : tireurs de rempart renouvelés, une ou plusieurs **sorties** (porte ouverte → unités d'assaut + saboteurs → porte refermée quand la sortie est morte ou après X s).
  - **Brèche qui tarde** : à partir de la vague `breachExpectedWave` (déf. 5), chaque vague sans brèche applique un **durcissement** cumulatif (déf. +20 % d'unités par sortie, +10 % de PV, +1 sortie toutes les 2 vagues) — décision validée.
- **Brèche** : premier pan à 0 PV → effondrement → ouverture de la basse-cour ; le premier **étendard de ralliement** se plante dans la brèche (réapparition). La porte principale peut aussi tomber sous le bélier (même effet).
- **Infiltration** : segments dans l'ordre du plan (graphe : un segment s'ouvre quand un segment voisin est tenu). Chaque segment tire un **objectif** (§5). Les **casernes** ennemies envoient des contre-attaques vers les segments tenus.
- **Donjon** : s'ouvre quand tous les segments requis sont tenus (déf. tous). Seigneur + garde ; à sa mort, **coffre de victoire** + retour au camp.
- **Vagues** : le compteur affiché suit les phases (déf. 10 au total) ; une vague d'infiltration se termine quand son segment est pris (pas de minuteur dur, mais contre-attaques qui montent avec le temps).

---

## 3. Le plan de la forteresse (blueprint + repères)
Format `ArenaBlueprint` (palette + couches) dans `data/wavesurvivor/siege/<id>.json` (mod) ou `config/wavesurvivor/siege/<id>.json` (joueur, prioritaire). Le premier plan : `pillager_manor` (le visuel validé).

**Repères (markers)** — tout est piloté par eux, rien en dur :
| Repère | Rôle |
|---|---|
| `camp` (+ `camp_size`) | emplacement de la Tente et du camp |
| `field` (boîte) | champ d'investissement (couverts, chariots à piller, ressources) |
| `wall_panel` (boîtes, `id`, `hp`) | pans de muraille destructibles (3 sur la façade) |
| `gate` (boîte, `hp`) | porte principale : herse (sorties), cible du bélier |
| `rampart_post` (positions, `group`) | postes des tireurs de rempart (rattachés à un pan ou une tour) |
| `tower` (boîtes, `hp`, `posts`) | tours ennemies (tireurs) — destructibles par engins → leurs postes se taisent |
| `sortie_spawn` | point d'apparition des sorties (derrière la porte) |
| `bailey` (boîte) | basse-cour |
| `segment` (boîtes, `id`, `neighbors`, `rally`, `objective_points`) | segments de l'enceinte intérieure, graphe de voisinage, point de l'étendard, emplacements possibles des objectifs |
| `inner_gate` / `segment_door` | portes internes (herses) ouvertes à la prise d'un segment |
| `barracks` (positions, `segment`, `hp`) | casernes ennemies (contre-attaques) |
| `keep` (boîte), `keep_door`, `lord_spawn`, `victory_chest` | donjon, seigneur, coffre |
| `loot_cart`, `supply` | chariots et réserves à piller (ressources) |
| `prisoner_cell` | cellules de prisonniers (objectif « libérer ») |
| `powder_store` | dépôts de poudre (objectif « faire sauter ») |
| `mechanism` | treuils de herse / pont-levis (objectif « actionner ») |

Un **outil de repères** en jeu (comme la baguette de chemin du Kingdom) permettra plus tard de créer ses propres forteresses ; au début, plans livrés + plans JSON.

---

## 4. Murailles et protections
- **Blocs de la forteresse protégés** (comme la Conquête) : on ne casse rien à la pioche, sauf : pans (`wall_panel`) par dégâts, portes par le bélier, objectifs.
- **PV des pans** (déf. 600 pour un pan, 400 pour la porte ; ×1 + 25 % par joueur en plus). Dégâts : catapulte 40 (×1,5 sur structure comme dans la Faille → 60), baliste 5, charge explosive 150, bélier 25 par coup (porte uniquement), sorts explosifs d'Iron's (réglable, déf. ×0,5).
- **Fissures progressives** : à 75 / 50 / 25 % de PV, une part croissante des blocs du pan passe en version fissurée (échange de blocs comme les `blockSwaps` de la Faille).
- **Effondrement** à 0 PV : blocs du pan retirés par tranches avec poussière, sons, quelques blocs qui tombent (entités de bloc qui se posent en gravats) ; le passage devient franchissable. Les tireurs de ce pan tombent avec lui.
- **Réparation ennemie** (option, déf. non) : entre deux vagues, les pans regagnent X % si aucun joueur n'est à proximité.

---

## 5. Segments : objectifs, avantages, reprise
### 5.1 Objectifs (tirés au hasard, liste et poids configurables)
| Clé | Objectif | Détail technique |
|---|---|---|
| `captain` | Abattre le capitaine | un défenseur du segment est désigné capitaine (lueur, nom, PV ×3) |
| `banner` | Planter et tenir l'étendard | zone de capture autour du point `rally` : X s (déf. 30) sans ennemi majoritaire |
| `barracks` | Détruire la caserne | bloc-entité à PV (dégâts mêlée, engins, charges) |
| `mechanism` | Actionner le mécanisme | clic maintenu sur le treuil, la herse monte en X s (déf. 20) pendant une vague de défenseurs ; interrompue si on s'éloigne |
| `powder` | Faire sauter la poudrière | poser une charge puis la protéger X s (déf. 10) des saboteurs |
| `prisoners` | Libérer les prisonniers | ouvrir les cellules (clic) → **soldats alliés temporaires** (modèle des soldats de caserne du Kingdom, déf. 3 soldats, 120 s) |
Chaque segment déclare ses objectifs **possibles** (repères présents) ; le tirage se fait parmi eux avec les poids de la horde.

### 5.2 Prise et avantages
- Segment pris → herse vers le(s) voisin(s) ouverte, **étendard de ralliement** planté = point de réapparition, **avantage** appliqué (liste configurable, un par segment) :
  `towers_silenced` (les postes de rempart voisins se taisent), `supply_chest` (coffre de ravitaillement), `weaken_sorties` (−10 % PV aux sorties), `barracks_cut` (caserne voisine coupée), `regen_aura` (régénération I près de l'étendard), `cheap_engines` (atelier −15 %).
### 5.3 Reprise par l'ennemi
- Les casernes envoient des **contre-attaquants** vers les segments tenus (flux avec plafond, comme les brèches du Kingdom).
- Segment **perdu** si l'étendard est abattu (PV de l'étendard, déf. 200) **ou** si les ennemis restent majoritaires X s (déf. 20) dans la zone. Perte = point de réapparition + avantage retirés, herse refermée vers le segment suivant si personne ne le tient. On le reprend avec le même objectif (ou un « tenir l'étendard » simplifié — à décider en test).

---

## 6. Joueurs : camp, atelier, engins, rôles
### 6.1 Tente de commandement (bloc)
- Posée **devant une place forte naturelle** (emplacement `camp`) ou n'importe où pour la **dimension** (portail).
- Écran (reprend l'écran de confirmation de l'autel) : forteresse, difficulté (étoiles), mutateurs, nombre de vies, lancement.
- Pendant la partie : **réapparition**, coffre de ravitaillement, **atelier de siège** (boutique), panneau du trésor.
### 6.2 Ressources (trésor du Kingdom)
- **Monnaie** : butin de siège lâché par les ennemis (selon le rôle : tireurs → flèches + monnaie, saboteurs → poudre + monnaie…), chariots pillés.
- **Bois / Pierre** : arbres et rochers du champ et du camp (blocs naturels, déjà géré par `KingdomTreasury`).
- **Fer** : réserves de la basse-cour, forge (segment).
- **Essence** : pans effondrés, segments pris, capitaines tués.
### 6.3 Atelier de siège (catalogue par défaut, prix à équilibrer en test)
| Objet | Rôle | Base |
|---|---|---|
| **Charge explosive** | 150 dégâts à un pan, mèche 4 s ; détruit si un saboteur l'atteint avant | `DemolitionChargeItem` étendue |
| **Mantelet** | bouclier mobile posé (2 × 2), arrête les flèches, PV 100, se ramasse et se repose | nouveau bloc-entité |
| **Échelle** (option) | posée contre un pan intact : monter sur le chemin de ronde ; renversable par les défenseurs | nouveau bloc |
| **Bélier** | entité poussée par 1-2 joueurs (clic maintenu) jusqu'à la porte, puis frappe toute seule | nouvelle entité |
| **Catapulte / Baliste** | comme la Faille | `RiftEngines` |
| **Tour de siège mobile** | entité 5 × 5 × 14 avançant lentement (joueur aux commandes), PV 400 ; arrivée contre un pan → passerelle sur le chemin de ronde | nouvelle entité |
| **Réparation d'engin**, **soins**, **flèches** | consommables | boutique existante |
### 6.4 Rôles des joueurs (les 9 rôles du Kingdom) en Siège — proposition
| Rôle | Effet en Siège |
|---|---|
| **Bâtisseur** (`builder`) | engins −20 %, répare les engins, seul à poser les échelles (option) |
| **Commandant** (`commander`) | donne des ordres aux soldats libérés (suivre / tenir le segment) |
| **Chasseur de primes** (`bounty_hunter`) | capitaines marqués pour toute l'équipe, bonus de butin sur eux |
| **Intendant** (`quartermaster`) | atelier −10 %, coffre de ravitaillement du camp plus fourni |
| **Récupérateur** (`scavenger`) | butin de siège et chariots +50 % |
| **Alchimiste** (`alchemist`) | fioles du Kingdom (soins, feu…) disponibles à l'atelier |
| **Augure** (`augur`) | annonce la prochaine sortie (moment et composition) |
| **Arcaniste** (`arcanist`) | voit les objectifs (mécanismes, poudrières, cellules) à travers les murs |
| **Mineur** (`miner`) | non proposé (pas de gisements en Siège), comme aujourd'hui sans gisements |
### 6.5 Vies
- Vies par joueur (déf. 3, réglable). Mort → **stèle** ; Plume du Phénix ; sinon réapparition au point tenu le plus avancé (camp, brèche, segment). 0 vie → spectateur ; tous à 0 → défaite. keepInventory pendant la partie.

---

## 7. Ennemis : rôles de siège
Nouveau champ par monstre dans l'onglet Mobs : **`siege_mode_role`** (distinct du `siege_role` Kingdom bélier / sapeur / grimpeur, qui reste valable pour les unités de Kingdom).
| Rôle | Comportement |
|---|---|
| `rampart` (tireur de rempart) | ancré à un `rampart_post` (laisse de 2 blocs, ne descend pas), vise le joueur visible le plus proche dans `range` (déf. 40) ; **vraies flèches / projectiles** du monstre ; un monstre sans attaque à distance reçoit une compétence de tir par défaut (flèche) ; remplacé à chaque vague tant que son poste existe |
| `assault` (unité d'assaut) | apparaît en sortie, couloir porte → camp (`KingdomMarch` inversé), engage les joueurs |
| `saboteur` | sortie, cible en priorité engins, charges, mantelets, étendards ; sinon joueurs |
| `defender` (+ `captain`) | tient un segment (patrouille dans sa boîte) |
| `counter` (contre-attaquant) | sort des casernes vers les segments tenus |
| `guard` | garde du seigneur (donjon) |
Composition **par vague et par rôle** (listes pondérées comme les vagues de horde) + plafond d'unités vivantes par rôle. Le seigneur = entrée `boss` (n'importe quelle entité, compétences, sorts Iron's).

---

## 8. Configuration (`custom_hordes.json`, mode `siege`) — exemple
```json
{
  "id": "pillager_manor", "name": "Le manoir fortifié", "mode": "siege",
  "siege": {
    "fortress": "pillager_manor",
    "location": "both",                  // "structure", "dimension" ou "both"
    "waves": 10, "breachExpectedWave": 5,
    "lateBreach": { "extraUnitsPct": 20, "extraHpPct": 10, "extraSortieEvery": 2 },
    "prepSeconds": 30, "livesPerPlayer": 3,
    "walls": { "panelHp": 600, "gateHp": 400, "hpPerExtraPlayerPct": 25, "enemyRepairPct": 0,
               "damage": { "catapult": 60, "ballista": 5, "charge": 150, "ram": 25, "spellMult": 0.5 } },
    "sorties": { "perWave": 1, "durationSeconds": 60, "openSeconds": 8 },
    "segments": { "order": "graph", "objectives": { "captain": 3, "banner": 3, "barracks": 2, "mechanism": 1, "powder": 1, "prisoners": 1 },
                  "advantages": ["towers_silenced", "supply_chest", "weaken_sorties", "barracks_cut", "regen_aura", "cheap_engines"],
                  "bannerHp": 200, "loseAfterSeconds": 20, "holdSeconds": 30 },
    "prisoners": { "soldiers": 3, "seconds": 120 },
    "units": { "1": { "rampart": [...], "assault": [...], "saboteur": [...] }, "6": { "defender": [...], "counter": [...] }, "10": { "guard": [...] } },
    "lord": { "entity": "...", "hp": 600 },
    "workshop": { "charge": {"money": 20}, "mantlet": {"wood": 16}, "ram": {"wood": 40, "iron": 8}, "catapult": {...}, "ballista": {...}, "siege_tower": {"wood": 80, "iron": 16}, "ladder": {"wood": 8} },
    "rewards": { "victoryChest": "...", "pr": 40, "keys": 2, "consolationPerSegment": 4 }
  }
}
```
(Les `[...]` = listes d'unités au format habituel des vagues.)

## 9. Éditeur (onglet « Siège »)
- **Général** : forteresse (liste des plans), lieu, vagues, brèche attendue, durcissement, préparation, vies.
- **Murailles** : PV, dégâts par source, réparation ennemie.
- **Unités** : grille vagues × rôles (comme les vagues de horde), plafonds, seigneur et garde.
- **Segments** : poids des objectifs, avantages proposés, PV de l'étendard, temps de capture / de perte, prisonniers.
- **Atelier** : catalogue et prix.
- **Récompenses**.
- **Vérification** (panneau existant) : plan introuvable, repères manquants (pas de `gate`, segment sans voisin…), rôles sans unités, `/ws doctor` (boss d'un autre mod dont l'IA ignore les postes ou les couloirs).

## 10. Sauvegarde, commandes, interface
- **SiegeSession** (comme `RiftSession`) : reprise à la vague d'investissement atteinte (PV des pans conservés), puis au **dernier segment pris** ; donjon : reprise à son ouverture. Proposé « Reprendre / Abandonner » au retour.
- **Commandes** : `/ws siege start <horde>`, `stop`, `skip` (vague suivante), `breach <pan>`, `capture <segment>`, `lose <segment>`, `debug` (affiche repères et zones).
- **HUD** : PV des pans et de la porte, segment en cours + objectif, segments tenus (mini-plan), vies, trésor, prochaine sortie ; liste « Que faire maintenant » (réutilise celle du Kingdom).
- **Codex** : page « Le Siège » ; **succès** : première place forte prise, sans mort, sans perdre de segment, en moins de X min, toutes les casernes détruites.
- **Renommage** : la phase « Siège » de la Faille devient **« Encerclement »** dans les textes (wslang FR/EN), identifiants internes inchangés.

## 11. Structure naturelle et dimension
- **Structure naturelle** (`siege_pillager_manor`) : rare, plaines / taïga / savane, refuse l'eau et la pente (comme les arènes) ; posée **en plusieurs morceaux** (taille ~72 × 88 + champ ~50) ; garde « endormie » (quelques défenseurs passifs) ; repérable à la Boussole des Vestiges ; une fois prise : marquée conquise (coffre de première victoire, comme les arènes), relançable ou non (option).
- **Dimension `wavesurvivor:siege`** : plateau plat 128 × 192 généré par partie, plan posé à coordonnées fixes, retour à la Tente à la fin. Choisie par défaut quand la Tente n'est pas devant une structure.

## 12. Étapes de développement proposées (pour Claude Code)
1. **Cœur en dimension** : mode `siege`, Tente, dimension, pose du plan `pillager_manor`, protections, machine à états, vies, session, commandes de debug.
2. **Investissement** : postes de rempart (tireurs ancrés, vraies flèches), sorties (couloirs inversés), pans à PV + fissures + effondrement, catapulte/baliste, charges, trésor et atelier.
3. **Engins nouveaux** : bélier, mantelet, tour de siège mobile (échelles en option).
4. **Infiltration** : segments, graphe, objectifs (capitaine, étendard, caserne d'abord ; mécanisme, poudre, prisonniers ensuite), avantages, reprise.
5. **Donjon et récompenses** : seigneur, garde, coffre, PR, succès, Codex.
6. **Éditeur** : onglet Siège complet + vérification + `/ws doctor`.
7. **Structure naturelle** dans le monde.
8. **Finitions** : HUD, renommage Encerclement, sons, équilibrage, tests multi.

## 13. Risques identifiés
- **IA des monstres d'autres mods sur les remparts** (certains refusent de rester en place ou n'ont pas de tir) → ancrage par laisse + compétence de tir par défaut ; `/ws doctor` signale les cas.
- **Nombre de flèches** (perf) → `ArrowCleaner` existant, plafond de tireurs actifs, cadence réglable.
- **Taille de la structure naturelle** (génération multi-morceaux) → commencer par la dimension (étape 1), la structure en étape 7.
- **Engins mobiles** (tour de siège, bélier) sur terrain irrégulier → champ d'investissement aplani dans le plan.
