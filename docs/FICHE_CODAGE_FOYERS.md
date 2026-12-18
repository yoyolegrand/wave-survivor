# Wave Survivor — Fiche de codage : Foyers, Invasions 2, écran Construire et chantiers de l'audit

> Rédigée le 1er déc. 2026 pour Claude Code. Rassemble ce qui a été décidé avec Yoann dans :
> `docs/AUDIT_MODES.md` (v2), `docs/DESIGN_INVASIONS_2.md`, `docs/DESIGN_FOYERS.md` (v2, §8).
> Maquettes : `docs/interface/foyers/1_construire.png`, `2_coeur_vue_ensemble.png` ; `docs/interface/modes/1_onglet_mode_horde.png`, `2_frises_des_modes.png`.
>
> **Hors de ce chantier** : le mode **Siège** (`DESIGN_SIEGE.md`, mis de côté) ; le tronc commun vies / monnaies / bilan (`AUDIT_MODES.md` §F, pas encore tranché) ; la suite des invasions (préparation, villageois acteurs, objectifs, village allié / ruine, nouvelles invasions à thème : `DESIGN_INVASIONS_2.md` §9) ; 2e Faille, 3e Kingdom, profondeur de la Conquête.

---

## 0. Règles pour tout le chantier

1. **Ressources = celles du Kingdom, affichées comme dans le Kingdom.** Partout (écran Construire, Cœur du foyer, réserve, coûts, HUD, fiches de défense, messages) on utilise **les 5 ressources de `KingdomTreasury.Res`** dans cet ordre : **Monnaie, Pierre, Bois, Fer, Essence**, avec **les mêmes icônes et couleurs** que `TreasuryHud` / `KingdomCosts.Cost.icon()` :
   | Ressource | Clé | Icône | Couleur |
   |---|---|---|---|
   | Monnaie | `money` | émeraude | `0xFF55FF55` |
   | Pierre | `stone` | pierre taillée (cobblestone) | `0xFFBBBBBB` |
   | Bois | `logs` | bûche de chêne | `0xFFD9A066` |
   | Fer | `iron` | lingot de fer | `0xFFE8E8E8` |
   | Essence | `essence` | éclat d'améthyste | `0xFFD58CFF` |
   Mêmes noms (`kingdom.res.*`, `kingdom.res.short.*`). **Aucune nouvelle monnaie, aucune autre icône.** Créer un petit utilitaire client partagé (ex. `client/ResourceStyle.java` : icône, couleur, nom court / long, dessin d'une ligne de coût) et faire passer `TreasuryHud`, `MonolithShopScreen`, `DefenseSheetScreen` et les nouveaux écrans par lui.
2. **Ne rien casser au Kingdom.** Chaque refonte commune (trésor, défenses, catalogue, écran) garde **exactement** le comportement et les valeurs actuels du Kingdom par défaut. Test de non-régression Kingdom à chaque lot.
3. **Nom de code : `hearth`.** Le mot « foyer » existe déjà dans le code pour les **foyers de corruption** de l'objectif Purification du Kingdom (`GisementEntity.isFoyer()`, `KingdomObjectives`, `KingdomMap.FOYER`, `TreasuryHud` kind `"foyer"`). Le nouveau système vit dans **`horde/hearth/`**, classes `Hearth*`, clés de langue `hearth.*`. Le joueur, lui, lit « Foyer » / « Cœur du foyer » (FR) et « Hearth » / « Hearth Core » (EN).
4. **Tout est réglable** dans des JSON de `config/wavesurvivor/` (rechargés par `/ws reload`), **activable / désactivable** séparément. Valeurs ci-dessous = valeurs par défaut.
5. **Textes FR + EN** (wslang) pour chaque clé. Pages du Codex et du Carnet mises à jour.
6. **Garde-fous communs** (valent pour les invasions et les assauts de foyer) : jamais pendant une horde, une Faille, une Conquête ou une autre invasion / un autre assaut ; **un seul assaut ou invasion à la fois sur le serveur** ; jamais en Paisible ; aucun calcul quand personne n'est connecté ; chunks chargés seulement pendant l'assaut.
7. Avant de coder chaque lot : **présenter à Yoann le plan** (fichiers touchés, nouvelles classes, paquets, configs). Livrer **lot par lot**, avec une fiche de test `docs/TESTS_<lot>.md`, et attendre son retour de test avant le lot suivant.

---

## Lot 1 — Stabilité (audit §C.1, décisions du 1er déc.)

### 1.1 Garde-fou de phase (`PhaseWatchdog`)
Service commun que chaque mode à phases appelle (Kingdom, Faille, Conquête, invasions, assauts de foyer).
- Un mode **déclare** sa phase courante : nom, nombre d'assauts / vagues prévus, durée max attendue, cible attendue (boss, unité clé).
- Contrôles chaque seconde :
  - **phase trop longue** (durée × 2, réglable) → passe à la phase suivante proprement ;
  - **assaut / vague en trop** (ex. « assaut 5 sur 4 » de la Faille) → bloque le lancement et termine la phase ;
  - **boss introuvable** (mort hors champ, despawn, chunk déchargé) → le fait réapparaître au point prévu, ou valide la phase s'il est mort ;
  - **boss ou unité bloqué** (ne s'est pas rapproché de sa cible de plus de 2 blocs en 30 s, réglable) → téléportation sur le chemin (point de passage suivant du couloir), 2e fois → remplacement par une unité équivalente, 3e fois → retiré et compté comme tué ;
  - **monstre hors chemin** (cubes de magma qui ne suivent pas les couloirs, monstres volants) → même traitement.
- Chaque intervention : **ligne dans le log** (`[WS-Watchdog] mode / phase / cause / action`) + compteur lu par `/ws doctor`. Message discret aux joueurs seulement si une phase est sautée.
- Réutiliser `KingdomStuckGuard` si c'est déjà une partie de ça (l'étendre plutôt que dupliquer).
- **Priorité** : brancher en premier sur l'**Encerclement / le Siège de la Faille** (boss Echo of Tyros qui ne vient pas, boucle d'assauts, cubes de magma) — si le correctif déjà demandé n'est pas fait, il passe par ce garde-fou.
- Config `config/wavesurvivor/watchdog.json` : activé, multiplicateurs de durée, délais de blocage, actions autorisées par mode.

### 1.2 `/ws doctor`
Commande (op niveau 2) qui produit un rapport coloré dans le chat **et** un fichier `logs/wavesurvivor-doctor-<date>.txt`. Vérifie :
- **Mods requis** par chaque horde / mode installé (Iron's Spells, Dungeons & Combat, Cataclysm…) : ✓ / ✗ et quelles hordes sont touchées.
- **Configs** : chaque JSON de `config/wavesurvivor/` se lit sans erreur ; champs inconnus ou hors bornes signalés.
- **Identifiants inconnus** dans les hordes, invasions, bâtiments : entités, objets, bénédictions, tags de biomes.
- **Contenus livrés** (salles `.nbt` de la Conquête, forteresses de la Faille) : présents, version attendue, pas masqués par une ancienne copie (point 1.1 de `A_FAIRE_PLUS_TARD.md`).
- **Données sauvegardées** : sessions de mode bloquées (« partie en cours » sans joueurs), foyers / villages suivis cohérents (Lot 4-5).
- **Garde-fou** : nombre d'interventions par mode depuis le démarrage, les 10 dernières.
- Résumé final : « 0 erreur, 2 avertissements ».

### 1.3 Tests de fumée
`docs/TESTS_FUMEE.md` : **15 à 20 vérifications essentielles par mode** (Horde, Sans fin, Boss Rush, Défi du jour, Kingdom, Faille, Conquête, Invasions, puis Foyers), à refaire à chaque version. Courtes, une ligne chacune, cochables.

---

## Lot 2 — Onglet « Le mode » à l'autel (audit §E et §E.1)

Maquettes : `docs/interface/modes/1_onglet_mode_horde.png`, `2_frises_des_modes.png`.
- `AltarConfirmScreen` gagne un onglet **Le mode** à côté du lancement. Même fiche ouverte depuis le lanceur de la Conquête, la barre d'alerte d'invasion et le Codex (et, Lot 4, la Lettre de défi).
- **Bandeau du haut, toujours visible** : difficulté (étoiles + niveau choisi + une phrase), joueurs conseillés, durée estimée, équipement conseillé + mods requis ✓/✗, record du joueur (Statistiques).
- **Dessous** : principe en 2 phrases, **frise du déroulement** avec icônes (Horde, Kingdom, Faille, Conquête, Invasion), ce qu'on y gagne, **3 conseils**.
- **Aucun texte figé par horde** : tout est calculé depuis la config (livrée, créée dans l'éditeur ou importée) :
  1. **Calculé** : vagues, vagues de boss, événements du chaos, phases, mods requis, étoiles, `playerScaling`, durée estimée (vagues × durée moyenne, corrigée par les vraies durées des Statistiques), équipement conseillé (seuils fer / diamant / netherite d'après PV / dégâts / armure des monstres et boss).
  2. **Conseils générés** par règles (chacune avec une importance) : type de monstre / drapeau (Profanateurs, volants, explosifs, sapeurs, soigneurs, invocateurs), **compétence** de boss ou de monstre (un conseil prêt par type des 19 compétences, nom du boss inséré), événement du chaos, mutateur, difficulté, dégâts élémentaires, mode. On garde les **3 plus importants** (importance × nombre de monstres concernés), sans doublon.
  3. **Bloc facultatif `info`** dans `HordeConfigMultiData` : `summary`, `recommendedPlayers`, `recommendedGear`, `durationMinutes`, `tips[]`, chaque champ **auto** ou **manuel**, `tipsMode` = `replace` / `append`. Dans l'éditeur : panneau « Le mode » + bouton **« Générer depuis la config »** qui remplit les champs avec le texte automatique.
  4. Conseils automatiques traduits (FR / EN) ; texte manuel affiché tel quel ou via une clé de langue.
  5. Le bloc `info` voyage avec l'export / `/ws import`.
  6. Horde vide ou incomplète → conseils génériques du mode.
- **Rien de nouveau pour guider le Kingdom** (son tutoriel et ses quêtes suffisent) : le Kingdom a juste sa fiche comme les autres modes.

---

## Lot 3 — Socle commun : trésor, catalogue de bâtiments, défenses par propriétaire

Ce lot ne change **rien de visible** au Kingdom ; il prépare les Foyers.

### 3.1 Trésor en instance
- Aujourd'hui `KingdomTreasury` garde un tableau statique (`AMT`). Extraire une classe **`Treasury`** (EnumMap `Res → int`, plafond par ressource optionnel, `add / spend / canAfford(List<Cost>) / toNbt / fromNbt`).
- Le Kingdom garde **une** instance globale (comportement identique, gains et bonus actuels inchangés : `RiftIslets.prosper`, présages…).
- Chaque foyer établi aura **sa** `Treasury` (sa **réserve**), sauvegardée avec lui, avec un **plafond** (Lot 6 : Entrepôt).
- `KingdomCosts.Cost` reste le format de coût partout.

### 3.2 Catalogue de bâtiments en données : `config/wavesurvivor/buildings.json`
Une entrée par bâtiment :
```json
{
  "id": "ballista",
  "kind": "BALLISTA",
  "category": "defense",            // defense | walls | support | economy | utility
  "modes": ["kingdom", "hearth"],   // où il est proposé
  "requires": { "hearthLevel": 1, "townHallLevel": 1 },
  "max": { "hearth": 4, "kingdom": 4 },
  "levels": [
    { "cost": {"money": 60, "logs": 30, "iron": 8},  "stats": {"damage": 18, "range": 40, "cooldown": 60, "pierce": 3, "hp": 300} },
    { "cost": {"money": 48, "logs": 20},             "stats": {"damage": 24, "range": 44, "cooldown": 50, "pierce": 4, "hp": 420} },
    { "cost": {"money": 64, "iron": 12, "essence": 2}, "stats": {"damage": 32, "range": 48, "cooldown": 40, "pierce": 6, "hp": 600} }
  ],
  "variants": ["fire", "chain"],
  "enabled": true
}
```
- Les **bâtiments existants** du Kingdom y sont migrés **avec leurs valeurs actuelles** (`KingdomDefenses.BUY`, `UPGRADE`, `KingdomCosts.variants`, brasier, remparts, portes, pièges, collecteur, glaneur, atelier) : le Kingdom lit désormais ses prix ici, mêmes nombres.
- Multiplicateurs globaux : `kingdomCostMultiplier` (1,0), **`hearthCostMultiplier` (1,0 : mêmes prix qu'au Kingdom)**.
- Le serveur envoie le catalogue au client (paquet de synchronisation à la connexion et après `/ws reload`).
- Les stats affichées dans l'écran viennent de ce fichier ; le code des défenses lit ses stats ici (plus de constantes en dur pour les nouveaux bâtiments).

### 3.3 Défenses rattachées à un propriétaire
- Aujourd'hui `KingdomDefenses` garde tout en statique (`DEFS`, un seul `level`, `DEFS.clear()` en fin de partie). Ajouter à chaque `Def` un **propriétaire** : `KINGDOM` (session en cours) ou `HEARTH:<uuid>`.
- Défenses du Kingdom : inchangées (créées et vidées avec la partie).
- Défenses d'un foyer : **persistantes** (sauvegardées dans les données du foyer, rechargées quand le chunk se charge), avec leur niveau, variante, PV, ressources dépensées.
- **Tick** : défenses de foyer actives **seulement si leur chunk est chargé**. Hors assaut, les tours tirent sur les monstres hostiles normaux dans la zone (comme aujourd'hui `TrapBlock.isHostile`) — réglable (`hearth.defensesOutsideAssault`: true).
- Le **niveau** utilisé (`level` statique) devient celui du propriétaire.

---

## Lot 4 — Menace, rumeurs et invasions 2 (`DESIGN_INVASIONS_2.md`)

### 4.1 Service de menace commun (`ThreatService` + `ThreatData extends SavedData`)
Une entrée par **lieu suivi** : `village` (cloche), `hearth_light` (point de réapparition d'un joueur), `hearth` (Cœur du foyer) — `{id, type, dimension, pos, owner/team, threat, rumorDay, windowEnd, pendingAssault, cooldownUntil, history[]}`.
- **Villages connus** : un joueur reste **30 s à ≤ 48 blocs** d'une cloche → village suivi (villages de mods : seulement s'ils ont une cloche).
- **Calcul une fois par jour de jeu** (au changement de jour) + événements ponctuels.
- **Monte** : +4 %/jour ; × (1 + 10 % par rang de Renaissance du joueur le plus haut) ; +1 %/niveau de zone et par jour (option modpack, ex. Auto Leveling) ; patrouille de pillards apparue à ≤ 128 blocs +5 % ; représailles (4.2).
- **Baisse** : capitaine de patrouille tué près du lieu −20 % ; avant-poste nettoyé à ≤ 256 blocs −40 % ; invasion / assaut repoussé → 0 % ; perdu → 25 %.
- **Foyers** : défenses actives −1 %/défense/jour (plafond −3 %) ; bâtiments d'économie +0,5 %/bâtiment/jour (Lot 6) ; foyer léger : gains × 0,5.
- **75 % → rumeur** : « Des éclaireurs ont été vus près de <lieu>. Une attaque est probable dans 1 à 3 jours. » Message aux joueurs concernés, son, ligne dans l'écran du Cœur / le Carnet, marque sur la carte si un mod de carte est là. Fenêtre tirée au hasard (1-3 jours).
- **100 % ou fin de la fenêtre → assaut / invasion** à la **prochaine tombée de la nuit** (réglable : toute heure) **si un joueur concerné est à ≤ 64 blocs** ; sinon **reporté** (`pendingAssault`) jusqu'à la première nuit où il revient. Option `maxPostponeDays` (0 = sans limite ; sinon la menace redescend à 75 % sans assaut).
- **Barre « Menace de <village> : 62 % »** quelques secondes en entrant dans un village connu (en continu au-dessus de 75 %).

### 4.2 Représailles (bonds de menace sur le lieu connu le plus proche, ≤ 256 blocs)
| Événement | Bond | Détection proposée |
|---|---|---|
| Avant-poste de pillards rasé | +60 % | joueur dans une structure `minecraft:pillager_outpost` (et structures taguées « outpost » des mods) : bannière d'illager ramassée, ou plus aucun pillard vivant dans la structure après qu'un joueur en a tué au moins 3 |
| Horde ou Kingdom perdu à ≤ 256 blocs | +40 % | fin de partie en défaite |
| Rituel de l'Autel souillé accompli / autel profané | +50 % | `TaintedAltarWave` |
Message : « Les pillards jurent de se venger de <village> », etc.

### 4.3 Lettre de défi
- Objet **Lettre de défi** (recette : papier + plume + émeraude + bannière d'illager ; aussi chez le Colporteur).
- Clic droit sur la **cloche** d'un village (ou sur un **Cœur du foyer**) → fiche « Le mode » de l'invasion choisie (biome, difficulté, durée, récompenses) → confirmer → invasion / assaut à la prochaine tombée de la nuit (ou tout de suite, réglable).
- Délai par lieu : 1 jour de jeu. Mêmes récompenses.

### 4.4 Choix selon le biome
- Chaque invasion déclare `biomes` (tags) et `weight` (éditeur : champ « Biomes »). Razzia des Sables → déserts / badlands ; Meute des Neiges → enneigés ; Invasion de Pillards → les autres.
- Toutes les sources (Mauvais présage, menace, représailles, Lettre) tirent **parmi les invasions compatibles avec le biome du lieu** ; aucune compatible → toutes.

### 4.5 Mauvais présage
Reste un déclencheur (roulette actuelle d'`InvasionEvents`), branché sur le même choix par biome et les mêmes garde-fous.

### 4.6 Carnet
Liste **« Villages »** : nom, distance, menace, invasions repoussées / perdues. (Lot 5 : liste « Foyers ».)

### 4.7 Config (`invasions.json`, ajouts)
```json
{
  "threat": { "enabled": true, "perDay": 4, "rankBonusPct": 10, "zoneLevelPerDay": 1, "patrolNearby": 5,
              "captainKill": -20, "outpostCleared": -40, "warnAt": 75, "triggerAt": 100, "afterLossReset": 25,
              "playerRadius": 64, "knownVillageSeconds": 30, "knownVillageRadius": 48, "maxPostponeDays": 0,
              "nightOnly": true },
  "retaliation": { "enabled": true, "radius": 256, "outpostRazed": 60, "hordeLost": 40, "taintedAltar": 50 },
  "challengeLetter": { "enabled": true, "villageCooldownDays": 1, "startImmediately": false },
  "biomeSelection": true,
  "frequencyMultiplier": 1.0
}
```

---

## Lot 5 — Les Foyers (`DESIGN_FOYERS.md` §0-6)

### 5.1 Trois sortes de lieux
| Lieu | Naît | Menace | Assaut | Gestion |
|---|---|---|---|---|
| **Foyer léger** | point de réapparition (lit) d'un joueur | ×0,5 | **petit** : 5 à 12 monstres, 1 vague | aucune |
| **Foyer établi** | **Cœur du foyer** posé | normale | **3 à 6 vagues** selon le niveau (niv. 1-2 : 3, niv. 3 : 4, niv. 4 : 5, niv. 5 : 6) | écran du Cœur |
| **Village protégé** | Cœur posé à ≤ 32 blocs de la cloche | normale (+ échanges) | invasion du village **avec** les défenses du foyer | écran du Cœur |
- Foyer léger : jamais dans les **5 min** après la connexion, jamais pendant que le joueur dort ; il suit le lit (changer de lit = déplacer le foyer léger, menace gardée à 50 %).
- Un foyer établi **remplace** le foyer léger s'il est à ≤ 64 blocs du lit.

### 5.2 Le Cœur du foyer (`HearthCoreBlock` + bloc-entité)
- **Recette** (proposée) : bloc de fer + lit + cloche + émeraude (forme à choisir par CC, lisible).
- **Un seul Cœur par zone** (pas de chevauchement de zones) ; **3 foyers établis max par équipe** (`maxPerTeam`).
- **PV** : 500 + 100 par niveau. Incassable par les monstres hors assaut. Le casser soi-même = le récupérer : le foyer redevient léger, la réserve est rendue en objets (table de conversion inverse), les bâtiments sont démontés et remboursés comme au Kingdom.
- **Propriété** : à l'**équipe** — compat **FTB Teams** facultative (classe de compat chargée seulement si le mod est là) ; sinon le poseur + une **liste d'invités** (onglet Réglages). Seuls les membres ouvrent l'écran, construisent, déposent.
- **Zone** : rayon par niveau 24 / 32 / 40 / 48 / 64, affichable (contour de particules, bouton dans Réglages).

### 5.3 Écran du Cœur (`HearthScreen`)
Maquette `2_coeur_vue_ensemble.png`. Même cadre et même barre de ressources (Kingdom) que l'écran Construire. Onglets à gauche :
1. **Vue d'ensemble** : **plan vu de dessus** (zone, Cœur, bâtiments avec leurs cercles de portée, murs, entrées probables des assauts) ; **menace** (barre, gain par jour avec le détail), **rumeur** et fenêtre d'attaque ; **production par jour** + plafond de la réserve ; **derniers assauts** (issue, invasion, vagues, récompense ou perte) ; **niveau et XP** du foyer avec ce que débloque le niveau suivant ; équipe ; boutons **Trêve**, **Lettre de défi** (si l'objet est dans l'inventaire), **Tout réparer**.
2. **Construire** : l'écran du Lot 6 (catalogue du foyer).
3. **Réserve** : déposer des objets → ressources (table `hearths.json` → `deposit`) : émeraude → 1 Monnaie ; pierre / pierre taillée / roches de base → 1 Pierre ; bûche → 1 Bois (planches : 1 pour 4) ; lingot de fer → 1 Fer (bloc : 9) ; éclat d'améthyste / Éclat de brèche → 1 Essence. Glisser une pile ou « tout déposer » depuis l'inventaire. Retirer est possible (même table, sens inverse, −20 %). Village protégé : une part des échanges avec ses villageois (déf. 10 % des émeraudes dépensées) alimente la réserve en Monnaie.
4. **Garnison** : soldats des casernes du foyer, ordres (tenir le Cœur, patrouiller, suivre) — reprend les ordres de la caserne du Kingdom.
5. **Améliorations** : niveaux du foyer 1 → 5.
   | Niveau | XP requise | Coût | Rayon | Emplacements de défense | Garnison | Débloque |
   |---|---|---|---|---|---|---|
   | 1 | — | (Cœur posé) | 24 | 2 | 0 | défenses de base |
   | 2 | 500 | 80 Monnaie, 60 Bois, 60 Pierre | 32 | 4 | 2 | caserne, économie |
   | 3 | 1 500 | 150 Monnaie, 120 Pierre, 20 Fer | 40 | 6 | 4 | spécialisations niv. 3, unités de siège dans les assauts |
   | 4 | 3 000 | 250 Monnaie, 40 Fer, 6 Essence | 48 | 8 | 6 | Tour arcanique |
   | 5 | 6 000 | 400 Monnaie, 80 Fer, 16 Essence | 64 | 10 | 8 | tout |
   Les bâtiments d'**économie** et d'**utilitaires** ne prennent pas d'emplacement de défense (ils ont leur propre maximum).
6. **Réglages** : attaques seulement si un membre est connecté (oui), heure (nuit / toute heure), **Trêve** (aucune menace pendant 3 jours, recharge 7 jours), difficulté du foyer (multiplicateur de la composition), afficher la zone, invités, nom du foyer.

### 5.4 Assaut d'un foyer (`HearthAssault`)
- **Alerte** : cloche, son de cor, barre d'assaut (BossEvent) → **30 s de préparation** → vagues.
- **Apparition en bordure de zone**, aux **points d'entrée** calculés (comme les portails du Kingdom : 2 ou 3 points sur le bord, accessibles à pied, loin des murs du joueur si possible), puis **marche vers le Cœur** (réutiliser la marche / le pathfinding vers une cible du Kingdom), en attaquant joueurs et défenses en chemin.
- **Composition** : moteur des invasions (`Composition`), choisie **selon le biome** du foyer (4.4), mise à l'échelle par le nombre de joueurs, la difficulté et le niveau du foyer. À partir du **niveau 3** : unités de siège du Kingdom (béliers, sapeurs, grimpeurs, `KingdomSiege`).
- Les monstres d'assaut portent un tag (`ws_hearth`) : ciblés en priorité par les défenses, jamais despawn, retirés proprement en fin d'assaut.
- **Victoire** : menace à 0 ; **8 PR par vague × (1 + 0,1 × niveau)** pour chaque membre présent ; butin des assaillants ; **100 XP du foyer par vague** ; **10 Monnaie par vague** dans la réserve ; succès (premier assaut repoussé, 10 assauts, sans dégât au Cœur…).
- **Défaite** (Cœur à 0 PV) : foyer **pillé** : −25 % de chaque ressource de la réserve, défenses à 50 % de PV, menace à 25 %, **production arrêtée jusqu'au prochain « Tout réparer »**. Le foyer n'est **jamais supprimé**.
- Joueurs tous partis en cours d'assaut (> 64 blocs ou déconnectés pendant 60 s) : l'assaut est **suspendu** (monstres retirés, menace gardée à 100 %, reporté).
- Branché sur le **garde-fou de phase** (Lot 1).
- Foyer **léger** : une seule vague de 5 à 12 monstres autour du lit, sans marche vers une cible (ils cherchent les joueurs), récompenses réduites (2 PR par monstre… à équilibrer), pas de dégâts aux constructions (voir 5.5).

### 5.5 Constructions abîmées pendant, restaurées après (`HearthRestore`)
- Pendant un assaut de foyer établi, **seuls les monstres d'assaut** peuvent casser des blocs, **seulement dans la zone**, **jamais des blocs naturels** (pour ça : réutiliser `PlacedBlocks` / la logique du Kingdom qui distingue les blocs posés ; à défaut, enregistrer à l'avance les blocs posés par les joueurs dans les zones de foyer).
- Chaque bloc cassé (sapeur, bélier, explosion d'assaut) est **enregistré dans un journal** (position, état, NBT du bloc-entité **avec le contenu des coffres**) ; **aucun objet ne tombe** (les coffres ne se vident jamais).
- Explosions : les dégâts aux blocs hors zone ou naturels sont **annulés**.
- **Fin de l'assaut** (victoire ou défaite) : **restauration progressive** (quelques blocs par tick, particules), dans l'ordre inverse.
- Le journal est **sauvegardé** : si le serveur s'arrête en plein assaut, la restauration se fait au redémarrage.
- Option serveur `damageMode` : `restore` (déf.), `none` (les assaillants ne cassent rien, seuls le Cœur et les défenses prennent des dégâts), `real` (dégâts définitifs).

### 5.6 Données et config
- `HearthData extends SavedData` (stockée avec l'Overworld, chaque foyer garde sa dimension) : foyers, réserves, bâtiments (via 3.3), niveaux, XP, historique, journal de restauration, trêve, invités.
- `config/wavesurvivor/hearths.json` : activé par sorte de lieu, rayons et niveaux, PV du Cœur, `maxPerTeam`, table de dépôt, plafond de réserve, tailles d'assaut, préparation, récompenses, pillage, `damageMode`, `hearthCostMultiplier`, `defensesOutsideAssault`, trêve, `frequencyMultiplier`. Les valeurs de menace sont partagées avec `invasions.json` → bloc `threat` (+ surcharges `hearth.threat`).
- **Carnet** : liste « Foyers » (nom, niveau, menace, dernier assaut). **Codex** : pages Foyer, Cœur du foyer, assauts, chaque bâtiment.
- `/ws hearth list | info <nom> | threat <nom> <valeur> | assault <nom>` (op) pour tester.

---

## Lot 6 — Écran « Construire » et nouveaux bâtiments (`DESIGN_FOYERS.md` §8)

### 6.1 Nouvel écran Construire (`BuildScreen`)
Maquette `1_construire.png`. **Remplace l'onglet Défenses de la boutique du Monolithe au Kingdom** (le reste de la boutique — Améliorations, Mairie, Rôles — ne bouge pas) et sert d'onglet Construire au Cœur du foyer.
- **En-tête** : titre + barre des **5 ressources du Kingdom** (icônes et couleurs du §0.1) + fermer.
- **Colonne gauche** : catégories **Défense · Murs & pièges · Soutien · Économie · Utilitaires** avec le nombre de bâtiments disponibles ; en bas : niveau du foyer (ou de la Mairie), défenses posées / maximum, garnison, légende « nouveau ».
- **Grille de cartes** (2 colonnes, défilement) : icône dans un cadre, nom, rôle en 3-4 mots, **ligne de coût** (icônes de ressources), nombre déjà posé (« ×2 » sur l'icône), pastille verte « nouveau » tant que le joueur n'a jamais ouvert sa fiche, carte **grisée avec la condition** en rouge si verrouillée (« niveau 4 requis », « maximum atteint »). Coût en rouge si on ne peut pas payer.
- **Panneau de détail** (droite) : grande icône, description, **tableau des niveaux** (stats du catalogue 3.2, niv. 1 / 2 / 3), **spécialisations** du niveau 3, bouton **« Construire → placer »** (grisé avec la raison si impossible).
- **Placement** : l'écran se ferme, **hologramme** du bâtiment suivant le regard, **cercle de portée** au sol, vert / rouge selon `foundationProblem` (fondations, accès), la zone et les chevauchements ; molette = rotation ; clic = poser (paiement à ce moment) ; Échap / clic droit = annuler. Au Kingdom, mêmes règles qu'aujourd'hui (claim de la Mairie).
- **« Déjà construits »** sous la grille : icône, nom, niveau, **barre de PV**, Réparer (coût affiché), **Tout réparer** (devis puis confirmation, comme `REPAIR_CONFIRM`). Cliquer une ligne = la fiche de la défense existante (`DefenseSheetScreen` : améliorer, spécialiser, déplacer, démonter).
- **Déplacer** un bâtiment posé : le récupère avec son niveau et sa variante, puis placement comme ci-dessus.
- Paquets : synchronisation du catalogue et de l'état (S→C), construire / placer / déplacer / réparer / tout réparer / spécialiser (C→S) ; **toute vérification côté serveur** (coût, emplacements, zone, fondations).
- Fond et cadre : même style que les écrans récents du mod (Renaissance, Conquête), tailles GUI 1 à 4 lisibles.

### 6.2 Nouveaux bâtiments
Stats et coûts par défaut (à mettre dans `buildings.json`). « K » = proposé au Kingdom, « F » = au foyer. Modèles 3D : style des défenses existantes (`DefenseRenderer`), textures selon `GUIDE_TEXTURES_WAVE_SURVIVOR.md` ; réutiliser quand c'est possible les engins de la Faille (baliste céleste, catapulte de siège).

**Défense**
| Bâtiment | Où | Coût niv. 1 | Effet niv. 1 → 3 | Spécialisations niv. 3 |
|---|---|---|---|---|
| **Baliste** (`BALLISTA`, 2×2) | K F | 60 Monnaie, 30 Bois, 8 Fer | carreau lourd qui **traverse** 3 / 4 / 6 ennemis en ligne ; dégâts 18 / 24 / 32 ; portée 40 / 44 / 48 ; un tir toutes les 3 / 2,5 / 2 s ; PV 300 / 420 / 600 ; vise en priorité béliers, sapeurs et la colonne la plus longue | **Carreaux enflammés** (feu 4 s) · **Carreaux à chaîne** (rebond sur 3 cibles à 8 blocs, 60 % des dégâts) |
| **Mortier** (`MORTAR`, 2×2) | K F | 70 Monnaie, 60 Pierre, 12 Fer | tir **en cloche**, dégâts de **zone** 14 / 20 / 28 (rayon 3 / 3,5 / 4) ; portée **12 à 36** (rien en dessous de 12) ; un tir toutes les 6 / 5 / 4 s ; **marque au sol 1 s avant l'impact** ; ne casse **aucun bloc** | **Incendiaire** (feu au sol 4 s, sans destruction) · **Mitraille** (+ Lenteur II 3 s) |
| **Tour de flammes** (`FLAME`, 2×2) | K F | 55 Monnaie, 30 Pierre, 2 Essence | **cône** de feu de 60°, portée 8 / 9 / 10 ; 3 dégâts toutes les 0,5 s + feu ; PV 350 / 480 / 650 | **Flamme bleue** (dégâts magiques, touche les immunisés au feu à 50 %) · **Fumée** (Cécité 3 s) |
| **Tour de guet** (`WATCHTOWER`, 2×2, max 1) | K F | 24 Monnaie, 40 Bois | ne tire pas. Foyer : **rumeur un jour plus tôt** (seuil de rumeur 65 % au lieu de 75 %), **composition de l'assaut révélée** dans la Vue d'ensemble ; tours à ≤ 16 blocs : portée +10 / +15 / +20 % ; niv. 2 : assaillants à ≤ 32 blocs en **surbrillance** ; niv. 3 : **entrées exactes** affichées sur le plan. Kingdom : composition de l'Assaut suivant + bonus de portée + surbrillance | — |
| **Tour arcanique** (`ARCANE`, 2×2) | K F (foyer niv. 4 / Mairie niv. 4) | 90 Monnaie, 8 Essence | lance un **sort d'Iron's Spells** choisi à la construction dans une liste (config : boule de feu, éclair, lance de glace…), niveau du sort 3 / 5 / 7 ; portée 28 ; un sort toutes les 4 / 3,5 / 3 s. **Sans Iron's** : projectile magique du mod, 16 / 22 / 30 dégâts | changer de sort (coût 2 Essence) |

**Murs & pièges**
| Bâtiment | Où | Coût | Effet |
|---|---|---|---|
| **Herse** (`PORTCULLIS`) | K F | 30 Monnaie, 20 Fer | porte de rempart qui **se ferme seule à l'alerte** et **s'ouvre à la fin** ; les membres l'ouvrent / la ferment d'un clic ; PV comme la porte de rempart × 1,5 |
| **Pieux** (`STAKES`, zone 3×3) | K F | 10 Monnaie, 20 Bois | zone permanente : Lenteur I + 1 dégât/s aux monstres hostiles, jamais aux joueurs ni aux soldats ; s'use (100 contacts) puis se répare |
| **Pièges réarmables** (règle, pas un bâtiment) | F | — | dans un foyer, les pièges déclenchés restent posés **désarmés** ; bouton **Réarmer tout** (25 % de leur prix, en Pierre / Fer) ou réarmement automatique (réglage) |

**Soutien**
| Bâtiment | Où | Coût | Effet niv. 1 → 3 |
|---|---|---|---|
| **Infirmerie** (`INFIRMARY`, max 1) | F | 50 Monnaie, 30 Bois, 30 Pierre | les membres morts dans la zone **réapparaissent à l'infirmerie** ; Régénération I à ≤ 6 blocs ; niv. 2 : Régénération II ; niv. 3 : réapparition avec 4 cœurs d'absorption. (Pas au Kingdom : il a ses vies.) |
| **Cloche d'alarme** (`ALARM_BELL`, max 1) | K F | 20 Monnaie, 10 Fer | à l'alerte : garnison **au Cœur / au Monolithe**, villageois **à l'abri** (village protégé), Célérité I 30 s aux membres dans la zone ; clic = rappeler la garnison à la cloche (recharge 60 s) |
| **Bannière de garnison** (`GARRISON_BANNER`, max 2) | K F | 40 Monnaie, 20 Bois, 4 Essence | aura 12 blocs aux soldats et aux joueurs : +2 / +3 / +4 armure, +10 / +15 / +20 % dégâts ; niv. 3 : Résistance I aux soldats |
| Sanctuaire, caserne, atelier | K F | existants | inchangés ; au foyer le sanctuaire soigne le **Cœur** |

**Économie** (foyer seulement ; production **une fois par jour de jeu**, arrêtée pendant un assaut et tant que le foyer est pillé ; chaque bâtiment d'économie **augmente la menace de +0,5 %/jour**)
| Bâtiment | Coût | Production niv. 1 / 2 / 3 |
|---|---|---|
| **Scierie** (`SAWMILL`) | 40 Monnaie, 20 Pierre | +40 / 60 / 90 Bois |
| **Carrière** (`QUARRY`) | 40 Monnaie, 20 Bois | +60 / 80 / 120 Pierre |
| **Mine** (`MINE`) | 60 Monnaie, 40 Bois, 20 Pierre | +8 / 12 / 18 Fer ; spé. niv. 3 « Filon » : +1 Essence/jour |
| **Entrepôt** (`WAREHOUSE`) | 30 Monnaie, 60 Bois | plafond de la réserve : sans entrepôt **300 par ressource (+100 par niveau du foyer)** ; +400 par niveau d'entrepôt |
| **Marché** (`MARKET`, max 1) | 50 Monnaie, 30 Bois | échange entre ressources à 3 : 1 / 5 : 2 / 2 : 1 ; dans un village protégé : +12 / 18 / 25 Monnaie par jour |
| Collecteur, glaneur | existants | inchangés (le collecteur reste le bâtiment d'économie du Kingdom) |
La production s'accumule même si personne n'est là (calculée au retour, d'après les jours passés), plafonnée par la réserve.

**Utilitaires**
| Bâtiment | Où | Coût | Effet |
|---|---|---|---|
| Brasero des offrandes | K F | existant | inchangé |
| **Phare de rappel** (`RECALL_BEACON`, max 1) | F | 60 Monnaie, 20 Fer, 4 Essence | donne une **Pierre de rappel** liée au foyer ; s'en servir (5 s sans prendre de coup) **téléporte au phare**, coûte **2 Essence** de la réserve, recharge 10 min ; interdit pendant une horde, une Faille, une Conquête, une invasion |
| **Autel de bénédiction** (`BLESSING_ALTAR`, max 1) | F | 80 Monnaie, 10 Essence | on choisit **une bénédiction** du système de bénédictions existant ; active pour les membres dans la zone **pendant les assauts du foyer** ; en changer coûte 2 Essence |

### 6.3 Pourquoi construire (rappel pour l'équilibrage)
Production quotidienne plafonnée par l'Entrepôt ; plus de production = plus de menace, freinée par les défenses ; progression visible par niveaux ; bâtiments permanents, réparés avec la réserve, **sans entretien quotidien**.

---

## 7. Valeurs prises par défaut (à confirmer par Yoann pendant les tests)
- Prix des défenses du foyer = **prix du Kingdom** (`hearthCostMultiplier` 1,0).
- **Pas d'entretien** quotidien des bâtiments.
- Le **Kingdom passe aussi sur le nouvel écran Construire** et reçoit les nouvelles défenses (sauf économie, infirmerie, phare, autel).
- Recette du Cœur : bloc de fer + lit + cloche + émeraude ; 3 foyers établis max par équipe.
- Fréquence visée sans rien faire : environ **un assaut tous les 5 à 7 jours de jeu** par foyer (à régler via `perDay` / `frequencyMultiplier` après les tests).
- Récompenses : 8 PR par vague × (1 + 0,1 × niveau), 100 XP du foyer et 10 Monnaie par vague.

## 8. Ordre de livraison
1. Lot 1 Stabilité (garde-fou + Encerclement de la Faille, `/ws doctor`, tests de fumée).
2. Lot 2 Onglet « Le mode ».
3. Lot 3 Socle commun (invisible ; non-régression Kingdom).
4. Lot 4 Menace, rumeurs, invasions 2.
5. Lot 5 Foyers.
6. Lot 6 Écran Construire + nouveaux bâtiments (l'écran peut arriver au Kingdom dès qu'il est prêt, avant les foyers, si c'est plus simple).
Version du mod : à décider avec Yoann à la fin (les lots peuvent sortir ensemble ou en deux versions).
