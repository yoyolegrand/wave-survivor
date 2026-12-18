# Tests — Lot 4 : menace des villages, représailles, Lettre de défi, biomes

Réglages : `config/wavesurvivor/invasions.json` (nouveaux blocs ajoutés à ton fichier au 1er lancement ; valeurs livrées dans `invasions.defaults.json`).
Outils op : `/ws threat list`, `/ws threat set <0-100>` (village connu le plus proche), `/ws threat day` (un jour simulé), `/ws threat launch` (invasion due tout de suite).

## Fichiers
- [ ] `invasions.json` garde tes anciennes valeurs et gagne `threat`, `retaliation`, `challengeLetter`, `biomeSelection`, `frequencyMultiplier`, `omenLevel`.
- [ ] `invasions.defaults.json` créé.

## Villages connus et barre
- [ ] Rester ~30 s près d'une cloche → « Village connu : <nom> », barre « Menace de <nom> : 0 % » quelques secondes.
- [ ] Ressortir puis revenir → la barre revient quelques secondes.
- [ ] `/ws threat set 80` → la barre reste affichée en continu (au-dessus de 75 %), mention « Rumeur d'attaque ».
- [ ] Deux villages différents → deux noms différents ; `/ws threat list` les liste.

## Jauge, rumeur, invasion
- [ ] `/ws threat set 70` puis `/ws threat day` → passe ~74 % (+4 %, plus avec un rang de Renaissance).
- [ ] `/ws threat set 76` → message de rumeur (« attaque probable d'ici N jour(s) ») + cor ; Carnet › Villages : « attaque d'ici N j ».
- [ ] `/ws threat set 100` → « Attaque imminente » ; de JOUR rien ne part ; à la tombée de la nuit, près du village → invasion du bon biome + message « Les envahisseurs marchent sur <nom> ».
- [ ] Même chose mais en étant loin (> 64 blocs) à la nuit → rien ; en revenant de nuit → l'invasion part.
- [ ] Invasion repoussée → menace 0 %, Carnet « repoussées 1 ». Perdue → 25 %, « perdues 1 ».
- [ ] Pendant une horde / Kingdom / Faille / Conquête : rien ne part (reprend après). Paisible : rien.
- [ ] `/ws threat launch` → l'invasion part tout de suite (jour ou nuit).

## Représailles et baisses
- [ ] Tuer un capitaine de patrouille (bannière sur la tête) près d'un village connu → « Capitaine abattu… » −20 %.
- [ ] Avant-poste : tuer au moins 3 pillards jusqu'au dernier (ou ramasser la bannière d'illager dedans) → « Avant-poste nettoyé », le village le plus proche (≤ 256 blocs) : « Les pillards jurent de se venger de <nom> » +60 % ; les autres villages proches −40 %. Une seule fois par avant-poste.
- [ ] Perdre une horde ou un Kingdom près d'un village connu → +40 % « Ta défaite a attiré l'attention… ».
- [ ] Finir le rituel d'un Autel souillé près d'un village connu → +50 %.

## Lettre de défi
- [ ] Recette : papier + plume + émeraude + **bannière d'illager** → Lettre ; avec une bannière blanche normale → rien.
- [ ] Marchand ambulant : la Lettre apparaît parfois (échange rare, 12 émeraudes).
- [ ] Clic droit sur une cloche → la cloche ne sonne pas, la fiche « Le mode » de l'invasion (selon le biome) s'ouvre avec **Lancer le défi** / Annuler.
- [ ] Confirmer → Lettre consommée, message « attaquera à la tombée de la nuit » ; l'invasion part la nuit si tu es là.
- [ ] Deuxième Lettre le même jour sur le même village → refusée (« reviens demain »).
- [ ] `"startImmediately": true` + `/ws reload` → l'invasion part tout de suite.

## Biomes
- [ ] Village du désert : Razzia des Sables ; village enneigé : Meute des Neiges ; plaine : Invasion de Pillards (aussi par le Mauvais présage).
- [ ] Éditeur › Invasion : champ **Biomes** pré-rempli (Razzia : `#forge:is_desert, #minecraft:is_badlands`) ; le vider = partout.

## Carnet
- [ ] Onglet **Villages** (cloche) : nom, distance (ou « autre dimension »), jauge, rumeur / attaque imminente, repoussées / perdues. Les 5 onglets tiennent dans la largeur.
- [ ] Sans village connu : texte d'explication.

## Réglages
- [ ] `"threat": {"enabled": false}` → plus de barre ni de rumeur ; le Mauvais présage marche toujours.
- [ ] `"frequencyMultiplier": 2` → `/ws threat day` donne +8 %.
- [ ] `"maxPostponeDays": 1` : invasion due, rester loin 2 jours → la menace redescend à 75 %.

## Non-régression
- [ ] Mauvais présage dans un village : roulette comme avant (avec le choix selon le biome).
- [ ] Kingdom : prix et partie normale (Lot 3) toujours OK.
