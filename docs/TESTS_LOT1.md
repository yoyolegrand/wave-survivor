# Tests — Lot 1 : Stabilité (garde-fou de phase, /ws doctor, tests de fumée)

Réglages : `config/wavesurvivor/watchdog.json` (vide = valeurs livrées, visibles dans `watchdog.defaults.json`). `/ws reload` les relit.
Chaque intervention écrit `[WS-Watchdog] mode / phase / cause / action` dans le log ; `/ws watchdog` les liste.

## Garde-fou — Kingdom et Siège de la Faille
- [ ] Kingdom normal : les unités marchent comme avant, aucune ligne `[WS-Watchdog]` sans raison.
- [ ] Unité bloquée (enfermée dans un trou loin des joueurs) : 20 s → téléportée au point suivant du couloir (particules) ; encore bloquée → remplacée par une copie (mêmes PV / équipement) ; encore → retirée. Log à chaque fois.
- [ ] Boss d'assaut bloqué : téléporté deux fois, puis amené à ~10 blocs du Monolithe ; jamais remplacé ni retiré.
- [ ] Unité qui avance bien entre deux obstacles : pas retirée (ses avertissements s'effacent).
- [ ] Unité au contact d'un joueur : jamais téléportée.
- [ ] Siège de « The Infernal Rift » (4 assauts, irons_spellbooks:fire_boss à la vague 4) : le boss vient (ou est téléporté), l'assaut se termine, puis Contre-offensive et Titan. Jamais « Assaut 5 ».
- [ ] Sauvegarde / reprise pendant le Siège au dernier Calme : Contre-offensive, pas d'Assaut en plus (log `extra_assault … counter_offensive`).
- [ ] Assaut trop long ET figé (ex. `expectedPhaseSeconds` à 30 dans watchdog.json, ne rien tuer) : message « Phase bloquée… », passage au Calme.
- [ ] Assaut long mais où l'on tue des monstres : jamais sauté.
- [ ] Boss loin de tous les joueurs (s'éloigner de plus de la distance d'affichage) : son chunk reste chargé, il continue d'avancer et ne disparaît pas.
- [ ] Boss tué normalement : aucune réapparition (log sans `boss_lost`).
- [ ] (Si l'occasion se présente) boss disparu sans mourir : réapparition à sa Porte au bout de 10 s (log `boss_lost … respawned`), jamais deux boss.

## Garde-fou — Faille, Invasions, Conquête
- [ ] Faille : intermède normal (quelques secondes) → aucune intervention ; intermède bloqué (> 5 min sans rien) → abrégé, log `rift / interlude>…`.
- [ ] Invasion : envahisseurs bloqués hors du village → poussés vers lui (puis remplacés, puis retirés) ; vague figée trop longue → passée (`invasion / wave … / skipped`).
- [ ] Invasion : jamais de vague au-delà du total.
- [ ] Invasion avec boss : boss suivi (chunk chargé), réapparition s'il est perdu.
- [ ] Conquête : gardien qui disparaît sans mourir → sommet validé quand même + ligne `conquest / summit … / validated`.
- [ ] Personne de connecté : aucune intervention, les phases ne « vieillissent » pas.

## Réglages
- [ ] `watchdog.json` : `"enabled": false` puis `/ws reload` → plus aucune intervention.
- [ ] `modes.kingdom.removeUnits: false` → une unité bloquée n'est jamais retirée.
- [ ] `watchdog.defaults.json` réécrit à chaque lancement avec les valeurs livrées.

## /ws doctor
- [ ] Op niveau 2 seulement.
- [ ] Rapport dans le chat (sections Mods, Fichiers, Identifiants, Contenus livrés, Parties, Garde-fou) + fichier `logs/wavesurvivor-doctor-<date>.txt`.
- [ ] Horde avec une entité d'un mod absent → « Mod … absent, utilisé par : … ».
- [ ] Faute de frappe dans un champ de `custom_hordes.json` → « champ inconnu ».
- [ ] `totalWaves: 0` → valeur hors bornes.
- [ ] Entité ou objet inexistant (`minecraft:zombiee`) → identifiant inconnu.
- [ ] JSON cassé dans config/wavesurvivor → erreur de lecture avec le fichier.
- [ ] Ancienne copie d'une salle livrée dans `config/wavesurvivor/conquest_rooms/` → « masque la version livrée ».
- [ ] Partie sauvegardée en attente → ligne d'info avec la commande de reprise.
- [ ] Après des interventions du garde-fou : compteur par mode + les 10 dernières.
- [ ] `/ws watchdog` : même liste, seule.

## Tests de fumée
- [ ] `docs/TESTS_FUMEE.md` relu : les vérifications correspondent au jeu actuel.

## Non-régression Kingdom
- [ ] Une partie de Kingdom complète comme avant (prix, bâtiments, Assauts, Calmes, rapport) : rien de changé à part les lignes du garde-fou si une unité se bloque.

## Correctifs avant la 2.3.0
- [ ] Config neuve : `/ws doctor` ne signale plus `wavesurvivor:acid_vial` ni `wavesurvivor:ink_by_tier` (aucune erreur sur « La Conquête »).
- [ ] Assaut de foyer (`/ws hearth assault`, `/time set 13000`) : une unité coincée sous terre près du Cœur est déplacée à côté du Cœur, puis remplacée, puis retirée en ~40 s ; 3 lignes `[WS-Watchdog] hearth …` dans le log et dans `/ws watchdog`.
- [ ] Même test en restant en créatif à côté du Cœur : le garde-fou agit quand même.
- [ ] En survie, une unité qui te cible ou que tu viens de toucher n'est PAS téléportée pendant le combat.
- [ ] Une unité qui frappe le Cœur ou casse une défense n'est jamais téléportée (les murs gardent leur intérêt).
- [ ] Invasion de village (Lettre de défi sur une cloche) : un envahisseur coincé dans une grotte sous le village est débloqué.
- [ ] Kingdom : les unités marchent comme avant (pas de téléportation intempestive quand un joueur en créatif est proche… et elles restent débloquées s'il n'y a pas de vrai combat).
