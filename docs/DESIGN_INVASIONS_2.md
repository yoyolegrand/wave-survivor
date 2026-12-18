# Wave Survivor — Invasions : nouveaux déclencheurs (design v1, 1er déc. 2026)

> Suite de l'audit (`docs/AUDIT_MODES.md` §G). Existant (1.7) : 3 invasions livrées (Invasion de Pillards, Razzia des Sables, Meute des Neiges), déclenchées uniquement par le **Mauvais présage** (roulette), délai global de 5 min, jamais pendant une horde.

## 0. Décisions de Yoann (1er déc. 2026)
- Nouveaux déclencheurs retenus : **jauge de menace**, **représailles**, **défi volontaire**.
- **Rumeurs** : finalement retenues (même jour) avec les **Foyers** — à 75 % de menace, « attaque probable dans 1 à 3 jours », pour les foyers et les villages. Voir **`docs/DESIGN_FOYERS.md`**, qui étend ce système aux bases des joueurs (lit = foyer léger, Cœur du foyer = foyer établi).
- **Aucun joueur près du village** au moment où l'invasion doit partir → elle est **reportée** (rien n'est perdu).
- **Choix de l'invasion selon le biome du village**.
- Le Mauvais présage reste un déclencheur.

## 1. Villages suivis
- Un village est identifié par sa **cloche** (point de rassemblement). Seuls les villages **connus** sont suivis : un joueur y est resté au moins 30 s (rayon 48 blocs). Données sauvegardées avec le monde.
- En entrant dans un village connu : petite barre **« Menace de <village> : 62 % »** (quelques secondes, et en continu si la menace dépasse 75 %).
- Le **Carnet du Survivant** gagne une liste « Villages » : nom, distance, menace, invasions repoussées / perdues.

## 2. Jauge de menace (0 → 100 %)
**Elle monte** (valeurs par défaut, réglables) :
| Source | Gain |
|---|---|
| Chaque jour de jeu (village connu) | +4 % |
| Rang de Renaissance du joueur le plus haut | ×(1 + 10 % par rang) sur les gains |
| Niveau de la zone (option modpack, ex. Auto Leveling) | +1 % par niveau et par jour |
| Patrouille de pillards apparue à moins de 128 blocs | +5 % |
| **Représailles** (§3) | +40 à +60 % d'un coup |

**Elle baisse** :
| Action | Effet |
|---|---|
| Tuer un capitaine de patrouille près du village | −20 % |
| Nettoyer un avant-poste de pillards à moins de 256 blocs | −40 % |
| Repousser une invasion | remise à 0 % |
| Village perdu | remise à 25 % |

**Seuils** : **75 %** → **rumeur** (« Une attaque sur <village> est probable dans 1 à 3 jours ») ; **100 %** → invasion à la **prochaine tombée de la nuit** si un joueur est à moins de 64 blocs, sinon **reportée** (§5).

## 3. Représailles
Plutôt qu'un déclencheur séparé, les représailles **font bondir la jauge** du village connu le plus proche (≤ 256 blocs), ce qui garde un seul système lisible :
| Événement | Bond de menace | Message |
|---|---|---|
| Avant-poste de pillards rasé (bannière prise ou tous les pillards tués) | +60 % | « Les pillards jurent de se venger de <village> » |
| Horde ou Kingdom perdu à moins de 256 blocs du village | +40 % | « Ta défaite a attiré l'attention sur <village> » |
| Rituel de l'Autel souillé accompli / autel profané | +50 % | « Une souillure s'éveille près de <village> » |
Remarque : nettoyer un avant-poste **baisse** la menace des autres villages (−40 %) mais **déclenche des représailles** sur le plus proche : un vrai choix (le joueur peut s'y préparer).

## 4. Défi volontaire : la Lettre de défi
- Objet **Lettre de défi** (fabrication proposée : papier + plume + émeraude + bannière d'illager ; aussi chez le Colporteur). Clic droit **sur la cloche** d'un village → écran de lancement (le même onglet « Le mode » : invasion choisie selon le biome, difficulté, durée, récompenses) → confirmation.
- Récompenses normales ; délai par village (déf. 1 jour de jeu) pour éviter le farm.
- Utile aux joueurs qui aiment le mode, aux serveurs (événement à heure fixe), et pour tester.

## 5. Report quand personne n'est là
- Une invasion due (jauge à 100 % ou représailles) est **mise en attente** sur le village.
- Elle part à la **première nuit** où un joueur entre à moins de 64 blocs.
- Pas de limite de durée par défaut (option : après X jours d'absence, la menace redescend à 75 % sans invasion).
- Plusieurs villages en attente : une seule invasion à la fois (règle actuelle), les autres attendent.

## 6. Choix de l'invasion selon le biome
- Chaque invasion déclare ses **biomes** (tags) et un poids : Razzia des Sables → déserts / badlands ; Meute des Neiges → biomes enneigés ; Invasion de Pillards → par défaut (tous les autres).
- La roulette (Mauvais présage, menace, représailles, défi) ne tire que parmi les invasions compatibles avec le biome du village ; s'il n'y en a aucune, toutes sont possibles.
- Réglable par invasion dans l'éditeur (champ « Biomes »).

## 7. Garde-fous
- Tout est **activable / désactivable** séparément ; multiplicateur global de fréquence.
- Délai **par village** et délai **global** (le délai de 5 min actuel est gardé).
- Jamais pendant une horde, une Faille ou une Conquête ; jamais en difficulté Paisible.
- Villages de structures d'autres mods : suivis seulement s'ils ont une cloche.

## 8. Configuration (`invasions.json`, ajouts proposés)
```json
{
  "threat": { "enabled": true, "perDay": 4, "rankBonusPct": 10, "zoneLevelPerDay": 1, "patrolNearby": 5,
              "captainKill": -20, "outpostCleared": -40, "warnAt": 75, "triggerAt": 100, "afterLossReset": 25,
              "playerRadius": 64, "knownVillageSeconds": 30, "maxPostponeDays": 0 },
  "retaliation": { "enabled": true, "radius": 256, "outpostRazed": 60, "hordeLost": 40, "taintedAltar": 50 },
  "challengeLetter": { "enabled": true, "villageCooldownDays": 1 },
  "biomeSelection": true,
  "frequencyMultiplier": 1.0
}
```
Par invasion (éditeur) : `biomes: ["#minecraft:is_desert", …]`, `weight`.

## 9. Encore à traiter (prochaines séances)
- **Préparation** de 60-90 s (Réserve du village, défenses du Kingdom).
- **Villageois acteurs** selon leur métier.
- **Objectifs** pendant les vagues.
- **Suite** : village allié / ruine occupée.
- **Contenu** : plus d'invasions à thème, chef à la dernière vague.
