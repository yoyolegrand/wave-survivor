# Tests — Lot 2 : onglet « Le mode »

La fiche est calculée par le client depuis la config de la horde ; seul le record vient du serveur.
Réglages des estimations : `config/wavesurvivor/mode_info.json` (vide = valeurs livrées, visibles dans `mode_info.defaults.json`).

## Écran de l'autel
- [ ] Onglets **Lancer** / **Le mode** en haut ; l'onglet choisi est gardé d'une ouverture à l'autre.
- [ ] Onglet Lancer : identique à avant (variantes, difficulté, mutateurs, rôle, Boss Rush, Sans fin, Défi du jour, Lancer).
- [ ] Onglet Le mode : titre de la horde + type de mode + variante.
- [ ] Bandeau : Difficulté (étoiles, niveau choisi, phrase d'équipement), Joueurs (conseillés, adaptation au groupe), Durée (estimation, vagues / boss ou Assauts, reprise possible), Équipement (armure, arc si volants, mods requis ✔ / ✘), Ton record.
- [ ] Changer la difficulté (bouton du bas) met à jour la case Difficulté et l'équipement conseillé.
- [ ] Le bouton Lancer, la difficulté et les mutateurs restent utilisables depuis l'onglet Le mode.
- [ ] Horde à plusieurs variantes : la fiche suit la variante choisie (passer par l'onglet Lancer pour changer).
- [ ] Lisible à l'échelle d'interface Auto (l'écran s'ouvre à l'échelle 2).

## Contenu de la fiche (une horde de chaque mode)
- [ ] **Horde** : principe (N vagues), frise avec une pastille par vague, boss en doré, pauses, losanges du chaos ; légende ; gains (PR victoire / par vague, première victoire, butin des boss, déblocages).
- [ ] **Kingdom** : Calme → Assaut 1 → Calme → … → Assaut N → Porte du Roi ; Calme de X s.
- [ ] **Faille** : Horde (vagues) → Encerclement (assauts) → Contre-offensive → Titan.
- [ ] **Conquête** (Îlot enchaîné, même écran) : Étendard → Île → Forteresse → Gardien → Seigneur → Encaisser ; durée 30-90 min.
- [ ] **Invasion** : Alerte → Préparation (s) → Vagues → Victoire.
- [ ] Conseils : 3, pertinents (Profanateurs, volants, explosifs, compétences des boss avec leur nom, chaos…), sans doublon.

## Records
- [ ] Horde jamais jouée : « pas encore joué ».
- [ ] Après une victoire : Victoire ×1, meilleur temps, vague max ; la durée devient « ~X min (tes parties) ».
- [ ] Après une défaite : durée moyenne et vague max mises à jour, pas de victoire.
- [ ] `/ws stop` : ne compte pas.
- [ ] Kingdom : « Assaut max » ; Conquête : « forteresse max » (encaisser = victoire) ; Invasion : « vague max » ; Faille : victoire et durée.

## Ailleurs
- [ ] Codex › Modes › **Fiches des modes** : toutes les hordes (livrées et créées), classées par mode ; clic = la fiche ; ✕ revient au Codex.
- [ ] Début d'une invasion : ligne « Une invasion commence : [📖 Le mode] » dans le chat ; clic = la fiche.
- [ ] `/ws modeinfo <horde>` ouvre la fiche.

## Éditeur
- [ ] Onglet Général : bouton **📖 Le mode…** (à droite de la description).
- [ ] Champs vides = automatique ; « Générer depuis la config » remplit tous les champs avec le texte automatique.
- [ ] Modifier le principe / les joueurs / l'équipement / la durée / un conseil → visible dans la fiche à l'autel après sauvegarde de la horde.
- [ ] Conseils : « remplacent » (seulement les miens) ou « s'ajoutent » (les miens puis les automatiques).
- [ ] « Tout effacer (auto) » : la fiche redevient entièrement automatique.
- [ ] Export / `/ws import` : le bloc `info` est conservé.

## Réglages
- [ ] `mode_info.json` : `"waveSeconds": 200` → durée estimée plus longue (fiche rouverte).
- [ ] `players` : `{"waves": "2-5"}` → affiché dans la case Joueurs.

## Non-régression
- [ ] Lancer une horde, un Kingdom, une Conquête depuis l'onglet Le mode comme depuis l'onglet Lancer.
