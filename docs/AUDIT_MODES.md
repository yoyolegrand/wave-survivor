# Wave Survivor — Audit des modes de jeu (1er déc. 2026, v2)

> Modes audités : **Horde classique** (avec ses variantes Sans fin, Boss Rush, Défi du jour), **Kingdom**, **Invasions de village**, **Faille (Rift)**, **Conquête**.
> Partie A = méthode d'audit. Partie B = premier passage « sur dossier » (code, fiches, configs, retours connus), à confirmer en jeu. Partie C = pistes d'amélioration par mode. Rien n'est validé : c'est une base de discussion.

## 0. Décisions de Yoann (1er déc. 2026)
- **Garde-fou de phase** : oui. **`/ws doctor`** : oui.
- **Tests** : tout a été testé et validé, Yoann ne cochait simplement pas → toutes les fiches `TESTS_*.md` ont été cochées (sauvegarde : `blocs_anciens_claude_code\tests_avant_cochage_2026-12-01\`). Le constat 2 est levé.
- **Onglet d'information du mode à l'autel lié** : oui, avec la difficulté et les recommandations au premier plan (§E).
- **Kingdom d'initiation** : non — le tutoriel du Kingdom et les quêtes jouent déjà ce rôle.
- **2e forme de Faille et 3e Kingdom** : oui, plus tard (avec la profondeur de la Conquête, déjà validée).
- **Invasions** : à approfondir (§G).
- **Vies / monnaies / écrans** : chercher comment en faire un atout (§F).
- **Questions pour les testeurs** : `docs/QUESTIONNAIRE_TESTEURS.md`.

---

## A. Méthode : comment auditer les 5 modes
### A.1 Passage sur dossier (fait ci-dessous)
Lecture du code (taille, systèmes), des fiches de design et de test, des configs livrées et des retours déjà connus (amis, Yoann, bugs récents).

### A.2 Passage en jeu : une même grille pour chaque mode
Pour chaque mode, **2 parties** : une en **solo « nouveau joueur »** (sans lire le Codex), une à **2-3 joueurs**. On note :
| Critère | Question | Mesure |
|---|---|---|
| **Clarté** | Au bout de 5 minutes, sait-on quoi faire et pourquoi ? | moments de « je fais quoi ? » |
| **Rythme** | Y a-t-il des temps morts ou des pics ingérables ? | durée de la partie, temps entre deux actions intéressantes |
| **Plaisir** | Quel moment a été le meilleur ? le pire ? | 1 phrase chacun |
| **Rejouabilité** | Envie de relancer ? Qu'est-ce qui change d'une partie à l'autre ? | oui / non + pourquoi |
| **Récompense** | Ce qu'on gagne vaut-il le temps passé ? Est-ce propre à ce mode ? | butin, PR, succès |
| **Stabilité** | Bugs, blocages, IA perdues | liste |
| **Performance** | FPS / TPS au pire moment | `/spark profiler` pendant le pic |
Chaque critère noté **1 à 5** → une **matrice mode × critère** qui montre où agir en premier.

### A.3 Retours des amis : 5 questions courtes (après une partie)
1. Qu'as-tu compris du but en moins de 5 minutes ?
2. À quel moment t'es-tu ennuyé ou perdu ?
3. Le meilleur moment ?
4. Tu y rejouerais ? Pourquoi ?
5. Une seule chose à changer ?

### A.4 Données déjà dans le mod
L'écran **Statistiques** et les **succès** donnent : parties lancées / gagnées par mode, durée, morts. Les relever chez Yoann et chez les amis donne le taux de victoire et les modes réellement joués.

---

## B. Constats sur dossier
### B.1 Vue d'ensemble
| Mode | Code (lignes) | Contenu livré | Systèmes propres |
|---|---|---|---|
| Horde classique (+ cœur partagé) | ~4 000 + boss 2 700, chaos 1 350 | 10 hordes classiques | boss, chaos, mutateurs, difficultés, étoiles, déblocage |
| ↳ Sans fin / Boss Rush / Défi du jour | 570 / 380 / 210 | toutes les hordes | classement, paliers, séries |
| **Kingdom** | **~14 900** | 2 hordes, 2 champs de bataille | trésor, une quinzaine de bâtiments, soldats, 9 rôles, 10 présages, objectifs de Calme, carte, rapport, vies |
| **Invasions** | **~1 150** | plusieurs invasions (Pillards, Raid des sables, Meute des neiges…) | roulette du Mauvais présage, villageois à protéger |
| **Faille** | ~11 000 | 1 forme de forteresse, 1 Titan | îlots, Marchand, engins, Contre-offensive, Titan, traits |
| **Conquête** | **~19 300** | 6 thèmes de forteresse, 8 étendards | étendards, carte, Némésis, pactes, chambres fortes, arènes de boss, Chronique |

**Constat 1 — déséquilibre systèmes / contenu.** Le Kingdom et la Conquête ont des systèmes très riches mais peu de contenu « prêt à jouer » à parcourir (2 Kingdoms, 1 forme de Faille). Les Invasions sont l'inverse : peu de code, mais c'est le seul mode qui vit **dans le monde normal**.

**Constat 2 — ~~les tests ne disent pas ce qui est vérifié~~ (levé : tout était testé, fiches cochées le 1er déc.).** Fiches de test : 1.9 → 327 cases non cochées, 2.0 → 405, 2.2 → **740 non cochées / 16 cochées** ; seule la 2.1 est entièrement cochée (183). Soit les tests sont faits sans être cochés, soit une grosse partie n'a jamais été vérifiée. Dans les deux cas, on ne sait pas où sont les trous.

**Constat 3 — chaque mode a ses propres vies, monnaies et écrans.** Vies du Kingdom, vies de la Conquête (stèles), vies partagées du Sans fin ; trésor du Kingdom, Sceaux de la Conquête, améthyste de la Faille, émeraudes de la horde. Riche, mais beaucoup à apprendre d'un mode à l'autre.

**Constat 4 — IA des monstres d'autres mods.** Problème récurrent : boss qui ignorent le chemin (Echo of Tyros dans l'Encerclement / Siège de la Faille infernale, boucle d'assauts), cubes de magma qui ne suivent pas les couloirs. Touche le Kingdom, la Faille et la Conquête dès qu'on y met des monstres de mods.

### B.2 Par mode
**Horde classique**
- ✅ Le plus abouti et le plus accessible ; énormément de réglages (mutateurs, difficultés, étoiles, Prêt, consolation, reprise).
- ⚠ Le cœur de la boucle (tenir l'arène autour du Monolithe) varie peu d'une horde à l'autre une fois les boss connus ; l'intérêt repose sur les boss et le chaos.
- ⚠ Sans fin, Boss Rush et Défi du jour sont de bonnes couches mais **peu visibles** (on ne les découvre que si on cherche).

**Kingdom**
- ✅ Le mode le plus original ; tutoriel et HUD « que faire maintenant » déjà faits.
- ⚠ Retour d'amis : difficile à saisir (Calme / Assaut). Beaucoup de systèmes à la fois dès la 1re partie (bâtiments, rôles, présages, objectifs).
- ⚠ Seulement 2 Kingdoms livrés pour un mode aussi lourd : peu de raisons de recommencer.
- ⚠ Parties longues ; IA de boss de mods sur les couloirs.

**Invasions**
- ✅ Le seul mode qui rend Wave Survivor **utile dans l'Overworld** (répond à ta réflexion de novembre).
- ⚠ Déclenchement uniquement par le Mauvais présage : beaucoup de joueurs ne le verront jamais.
- ⚠ Peu d'interaction de préparation (pas de défenses, pas de ressources) ; récompenses modestes ; pas de suite (le village sauvé n'en retire rien).

**Faille**
- ✅ Le plus spectaculaire (îlots, ponts, engins, Titan).
- ⚠ Bugs de transition de phase (assaut 5 sur 4 prévus, boss qui ne vient pas) : signe qu'il manque un **garde-fou** quand une phase ne se termine pas comme prévu.
- ⚠ Une seule forme de forteresse et un seul Titan livrés ; session très longue (horde + encerclement + contre-offensive + Titan).

**Conquête**
- ✅ Le plus rejouable (génération, étendards, carte, Némésis) ; une feuille de route déjà validée (`A_FAIRE_PLUS_TARD.md`).
- ⚠ Le plus gros code et la fiche de test la moins cochée ; fichiers livrés en entier (salles `.nbt`) qui peuvent masquer les mises à jour (point 1.1 de la fiche).
- ⚠ Dépend de 3 mods (Iron's, Dungeons & Combat, Cataclysm) : à vérifier au lancement (`/ws doctor`).

---

## C. Pistes d'amélioration
### C.1 Transverses (valent pour tous les modes)
1. **Test de fumée par mode** : 15 à 20 vérifications essentielles par mode (au lieu de centaines), refaites à chaque version ; + tests de génération automatiques (Conquête, Faille) ; + **`/ws doctor`**.
2. **Garde-fou de phase** commun : si une phase dépasse ce qui était prévu (assauts en trop, boss introuvable ou bloqué X s, unité hors chemin), le mod la fait avancer, téléporte ou remplace l'unité, et l'écrit dans le log.
3. **IA des monstres de mods** : un « mode docile » pour les monstres de horde (désactiver les objectifs d'IA qui les détournent : errance, vol, fuite) + liste noire / blanche par mode dans l'éditeur.
4. **Écran de choix de mode à l'autel** : pour chaque mode, durée moyenne, nombre de joueurs conseillé, difficulté, ce qu'on y gagne, et un **ordre de découverte conseillé** (Horde → Invasion → Kingdom → Faille → Conquête).
5. **Bilan de fin de partie commun** (comme le rapport d'Assaut du Kingdom) : temps, kills, morts, butin, PR, meilleur moment, record battu — pour tous les modes.
6. **Vocabulaire et HUD harmonisés** : mêmes icônes et mots pour vies, monnaie de partie, objectif, phase.

### C.2 Horde classique
- **Objectifs de vague** optionnels (comme les objectifs du Calme du Kingdom) : défendre un point, abattre un porte-étendard, escorter, pour casser la répétition.
- Mettre en avant **Sans fin / Boss Rush / Défi du jour** dans l'écran de l'autel (onglets visibles, record affiché).
- 2-3 hordes « courtes » (5 vagues) pour les sessions rapides.

### C.3 Kingdom
- ~~Kingdom d'initiation~~ : écarté (tutoriel + quêtes existants).
- **Plus de contenu** : 3e Kingdom (le Givre, déjà envisagé), puis variantes de champs de bataille.
- **Durée réglable** (nombre d'Assauts) visible à l'autel.

### C.4 Invasions
- **Déclencheurs en plus** du Mauvais présage : invasion aléatoire rare la nuit près d'un village où un joueur a dormi / commercé, ou annoncée par un présage (« dans 2 jours ») — réglable, désactivable.
- **Préparation** : la cloche donne 60 s et un petit budget pour poser 1-2 défenses du Kingdom (palissade, tour d'archers) autour du village.
- **Suite** : un village sauvé devient **allié** (réductions chez ses villageois, garde de golems renforcée, quête de Renaissance), un village tombé devient une **ruine** à reprendre plus tard.
- C'est la meilleure porte d'entrée pour un nouveau joueur dans un modpack : à mettre en avant.

### C.5 Faille
- **Corriger et sécuriser l'Encerclement** (boss qui ne vient pas, boucle d'assauts, cubes de magma) avec le garde-fou de phase (C.1.2).
- **Points de reprise plus visibles** et option « Faille courte » (sans horde d'ouverture, ou Titan seul) pour raccourcir la session.
- **Plus de formes** : 2e forme de forteresse et 2e Titan.

### C.6 Conquête
- Suivre l'ordre de `A_FAIRE_PLUS_TARD.md` : contenus livrés / configs (1.1) + `/ws doctor` (1.2), tests de génération (1.3), puis **traits de forteresse et Ascension** (2.1), **Expédition hebdomadaire** (2.2).
- Tutoriel léger (bulles à la première partie) — déjà dans la fiche.

---

## D. Ordre proposé
1. **Stabilité** : garde-fou de phase + correctif de l'Encerclement de la Faille + `/ws doctor` + tests de fumée par mode.
2. **Lisibilité** : onglet d'information du mode (§E) + tronc commun vies / monnaies / bilan (§F).
3. **Contenu là où il manque** : Invasions approfondies (§G).
4. **Profondeur** : Conquête (traits, Ascension, Expédition), puis 2e forme de Faille, 3e Kingdom.
En parallèle : les **parties d'audit en jeu** (A.2) avec la grille, pour confirmer ou corriger ces constats.

---

## E. Onglet « Le mode » à l'autel lié (proposition)
Quand l'autel est lié, l'écran de lancement (`AltarConfirmScreen`) gagne un onglet **📖 Le mode** à côté du lancement. Même principe pour le lanceur de la Conquête (Îlot enchaîné) ; pour les Invasions, la même fiche s'ouvre depuis la barre d'alerte et le Codex.
**En premier plan (bandeau en haut, toujours visible)** :
- **Difficulté** : étoiles de la horde + niveau choisi (Facile → Cauchemar), avec une phrase (« pour joueurs équipés en diamant »).
- **Joueurs conseillés** : ex. « 1-2 » / « 2-4 », avec l'ajustement automatique au nombre de joueurs rappelé.
- **Durée estimée** : calculée (vagues × durée moyenne, nombre d'Assauts, phases) ou réglée dans l'éditeur.
- **Équipement conseillé** : fer / diamant / netherite, ou valeur d'armure ; mods requis (✓ / ✗).
- **Ton record** : meilleure vague / meilleur temps / victoires (depuis les Statistiques).
**En dessous** :
- **Le principe** en 2 phrases (but, défaite).
- **Le déroulement** en frise d'étapes avec icônes : Horde = vagues + boss (vagues X, Y) ; Kingdom = Calme ↔ Assaut × N + Porte du Roi ; Faille = Horde → Encerclement → Contre-offensive → Titan ; Conquête = Étendard → îles → forteresses → Seigneur ; Invasion = alerte → préparation → vagues.
- **Ce que tu y gagnes** : PR, coffres, reliques, succès propres à ce mode.
- **3 conseils** (générés depuis la config de la horde, modifiables : voir E.1).
**Données** : tout ce qui peut être calculé l'est depuis la config (vagues, boss, phases, mutateurs, étoiles) ; un bloc facultatif `info` par horde dans l'éditeur complète : `summary`, `recommendedPlayers`, `recommendedGear`, `durationMinutes`, `tips[]`. Textes FR / EN dans wslang.

### E.1 Hordes du joueur : des infos et des conseils qui suivent SA config (validé le principe, 1er déc.)
L'onglet ne contient **aucun texte figé pour une horde précise** : tout est produit à partir de la config de la horde, qu'elle soit livrée, créée dans l'éditeur ou importée (`/ws import`).
1. **Calculé automatiquement** (toujours juste, même après une modification) : nombre de vagues, vagues de boss, événements du chaos, phases (Kingdom, Faille), mods requis, étoiles, ajustement au nombre de joueurs (`playerScaling`), **durée estimée** (vagues × durée moyenne, corrigée par les vraies durées des parties dans les Statistiques), **équipement conseillé** (déduit des PV / dégâts / armure des monstres et des boss de la horde : seuils fer / diamant / netherite).
2. **Conseils générés** par des règles qui lisent la config, chacune avec une importance :
   - par **type de monstre / drapeau** : Profanateurs → « ils foncent sur le Monolithe : vise-les » ; volants → « prends un arc » ; explosifs / sapeurs → « protège tes murs » ; soigneurs, invocateurs → « tue-les en premier » ;
   - par **compétence** de boss ou de monstre (les 19 types de compétences du mod) : renvoi de projectiles, bouclier, invocation, charge, zone de feu, poison, téléportation… → un conseil prêt par type, avec le nom du boss inséré ;
   - par **événement du chaos**, **mutateur** actif, **difficulté**, **dégâts élémentaires** (feu, givre, poison) ;
   - par **mode** (Kingdom : « le Calme sert à construire » ; Faille : « pas de reprise au Titan »…).
   L'onglet garde les **3 conseils les plus importants** (importance × nombre de monstres concernés), sans doublon.
3. **Le créateur peut tout reprendre** dans l'éditeur (bloc facultatif `info`) : résumé, conseils, joueurs, équipement, durée. Un bouton **« Générer depuis la config »** remplit les champs avec le texte automatique, que l'on corrige ; chaque champ est **auto** (suit la config) ou **manuel** (texte du créateur, gardé tel quel). Les conseils manuels peuvent **remplacer** ou **s'ajouter** aux automatiques.
4. **Langues** : les conseils automatiques sont traduits (wslang FR / EN) ; un texte manuel est affiché tel qu'écrit, ou via une clé de langue si le créateur en met une.
5. **Partage** : le bloc `info` voyage avec la horde exportée (bouton « Exporter » de l'éditeur, `/ws import`).
6. **Repli** : horde vide ou incomplète → conseils génériques du mode.

---

## F. Vies, monnaies et écrans : en faire un atout
### Le constat
| | Vies | Monnaie de partie | Ce qu'il en reste à la fin |
|---|---|---|---|
| Horde | mort normale de Minecraft (pas de compteur) | émeraudes (boutique du Monolithe) | PR, butin |
| Kingdom | vies (solo : mort = défaite ; multi : spectateur) | trésor : Monnaie, Pierre, Bois, Fer, Essence | rapport d'Assaut, PR |
| Faille | mort annulée, inventaire intact : spectateur puis réapparition au Monolithe | améthyste (Marchand du Néant) + trésor du siège | PR, coffres |
| Conquête | vies + stèle + Plume du Phénix | Sceaux | butin converti en PR, Chronique |
| Sans fin | vies partagées | émeraudes | classement, PR |
| Invasion | — | — | Héros du village, butin, PR |

### Trois options
**Option A — Tronc commun, identités gardées (recommandée)**
On garde les monnaies et règles propres à chaque mode, mais **le cadre devient le même partout** :
1. **Un seul système de vies paramétrable** (`LivesService`) : chaque mode déclare *par joueur / partagées*, *nombre*, *ce qui se passe à la mort* (stèle, spectateur, réapparition à un point), *objet de relève* (Plume du Phénix). Même widget de vies dans le HUD, même écran de mort, même message.
2. **Un registre des monnaies de partie** : chaque mode y inscrit ses monnaies (icône, « où on la gagne », « à quoi elle sert », ce qu'elle devient à la fin). Un **panneau unique** à droite de l'écran (celui du trésor du Kingdom, généralisé) et l'onglet Ressources du Carnet qui se remplit tout seul.
3. **Un bilan de fin de partie commun** : temps, kills, morts, objectifs, monnaie restante **convertie en PR sous les yeux du joueur**, records battus, succès débloqués.
4. **Une grammaire d'écran** : en haut la phase et l'objectif, à droite les ressources, à gauche les vies et l'équipe, au centre les alertes. Chaque mode remplit les mêmes zones.

**Option B — Fusion totale** : une seule monnaie de partie et un seul système de vies pour tous les modes. Plus simple à apprendre, mais on perd la saveur (Sceaux, améthyste, trésor du royaume) et c'est une très grosse refonte risquée.

**Option C — Statu quo + pédagogie** : tout garder, mieux l'expliquer (onglet « Le mode », Carnet). Peu coûteux, mais la dette reste et le Siège ajouterait une 6e variante.

### Pourquoi l'option A aide
- **Les joueurs apprennent une fois** : en passant de la Horde au Kingdom puis à la Conquête, ils retrouvent les mêmes repères ; seul le contenu change. C'est exactement le retour des amis sur le Kingdom (« difficile à saisir »).
- **Moins de bugs, corrigés une seule fois** : aujourd'hui une mort mal gérée doit être corrigée dans 4 systèmes ; demain dans un seul.
- **Le Siège (et les prochains modes) se branchent directement** dessus au lieu de recréer vies, trésor et bilan.
- **L'éditeur devient plus simple** : un même panneau « Vies » et « Monnaie » pour tous les modes ; les créateurs de hordes et de modpacks règlent tout de la même façon.
- **La progression devient lisible** : le bilan montre toujours ce que la partie rapporte en PR, ce qui relie tous les modes à la Renaissance.
- **Les modpacks en profitent** : un seul format de statistiques et de fin de partie à brancher (quêtes FTB, succès).
Ordre conseillé : bilan commun → panneau des monnaies → système de vies (le plus délicat, à faire mode par mode).

---

## G. Invasions : pistes pour approfondir
1. **Déclencheurs** (réglables, désactivables) : le Mauvais présage (actuel) ; une **invasion annoncée** (« des pillards approchent, dans 2 jours ») dans un village où le joueur a dormi ou commercé ; une **escalade** selon le rang de Renaissance ou le niveau de la zone (modpack).
2. **Préparation (60-90 s)** : la cloche sonne, une **Réserve du village** (alimentée par les échanges passés avec ce village) paie quelques défenses du Kingdom : palissade, tour d'archers, piège, réparation des portes.
3. **Villageois acteurs** : selon leur métier, ceux qu'on protège aident (forgeron répare l'équipement, prêtre soigne, fermier nourrit, bibliothécaire donne une bénédiction) ; les perdre, c'est perdre ces aides.
4. **Objectifs pendant les vagues** : sauver un villageois capturé, défendre la cloche, abattre le porte-étendard des envahisseurs (qui renforce les autres).
5. **Après l'invasion** : village **sauvé** → village **allié** (remises, golem renforcé, quête de Renaissance, titre « Gardien de <village> ») ; village **tombé** → **ruine occupée** à reprendre plus tard (petite version du futur mode Siège).
6. **Contenu** : plus d'invasions à thème (une par biome), un chef d'invasion à la dernière vague pour chacune.
