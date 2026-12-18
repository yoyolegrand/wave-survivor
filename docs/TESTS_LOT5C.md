# Tests — Lot 5c : garnison, unités de siège, dégâts et restauration, FTB Teams, succès

Outils : `/ws hearth xp <n>` (monter de niveau), `/ws hearth assault`, `/ws invasion skip`.
Réglages `hearths.json` : `damageMode` (restore / none / real), `restorePerTick`, `siegeFromLevel`.

## Garnison
- [ ] Niveau 1 : Caserne grisée (« foyer niveau 2 requis ») ; onglet Garnison : « s'ouvre au niveau 2 ».
- [ ] Niveau 2 : acheter et poser une caserne (prend un emplacement de défense) → soldats (2 au total au niveau 2, 4 / 6 / 8 ensuite), qui attaquent les monstres.
- [ ] Onglet Garnison : liste des casernes, soldats, ordres Tenir / Le Cœur / Patrouille / Me suivre (l'ordre actif en jaune) ; fiche de la caserne : mêmes ordres.
- [ ] Démonter / casser la caserne → ses soldats disparaissent.
- [ ] Quitter / relancer le monde → les soldats reviennent (recréés en quelques secondes).

## Unités de siège (foyer niveau 3+)
- [ ] Assaut au niveau 3 : 1 unité de siège par vague (bélier, sapeur ou grimpeur), 2 au niveau 4, 3 au niveau 5.
- [ ] Bélier : charge un mur posé, une défense ou le Cœur et frappe (fissures, puis le bloc saute ; défense : PV ; Cœur : PV).
- [ ] Sapeur : mèche, explosion : blocs posés dans un rayon de 2 cassés, défenses et Cœur abîmés ; terrain intact.
- [ ] Grimpeur : escalade les murs posés.

## Dégâts et restauration (damageMode restore)
- [ ] Seuls les blocs posés APRÈS la fondation du foyer peuvent sauter ; le terrain naturel et les blocs d'avant jamais.
- [ ] Rien ne tombe (pas d'objets au sol) ; un coffre cassé garde son contenu.
- [ ] Les torches / échelles accrochées ne tombent pas.
- [ ] Fin de l'assaut (victoire ou défaite) → restauration progressive (particules), coffre restauré avec son contenu ; message « constructions restaurées ».
- [ ] Vue d'ensemble : « Restauration : N bloc(s) » pendant qu'elle tourne.
- [ ] Quitter le monde en plein assaut, revenir → la restauration se fait.
- [ ] Creeper de l'assaut près d'un mur : mêmes règles (bloc posé journalisé, terrain intact).
- [ ] `"damageMode": "none"` → rien n'est cassé ; `"real"` → dégâts définitifs (objets lâchés), pas de restauration.

## FTB Teams (si installé)
- [ ] Un coéquipier FTB du propriétaire ouvre l'écran, dépose, construit, sans être invité ; mention « Équipe FTB du propriétaire comprise ».
- [ ] Sans FTB Teams : rien ne change (invités seulement).

## Succès (touche L)
- [ ] « Un toit à défendre » en posant un Cœur ; « Pas chez moi ! » au premier assaut repoussé ; « Intouchable » sans perte de PV du Cœur ; « Forteresse familiale » à 10.

## Non-régression
- [ ] Kingdom : caserne, soldats, ordres, unités de siège du Kingdom — comme avant.
