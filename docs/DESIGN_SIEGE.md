# Wave Survivor — Mode Siège (design v2.1, 1er déc. 2026)

> Idée de Yoann : un mode où **les joueurs attaquent** une forteresse tenue par les monstres — un **Kingdom inversé** (dans l'esprit de la Contre-offensive de la Faille). Tout reste **personnalisable** dans l'éditeur, comme le Kingdom. Les points **[à décider]** restent à valider avant le code.

## 0. Décisions validées
**30 nov. 2026**
- **Nom** : le mode s'appelle **Siège**. La phase « Siège » de la Faille sera renommée (proposition : **Encerclement**).
- **Brèche** : **objectif + vagues** — la muraille a des PV, les joueurs la cassent ; les vagues donnent le rythme ; la brèche s'ouvre quand le pan de mur tombe.
- **Vies par joueur** ; défaite quand tous les joueurs sont à zéro.

**1er déc. 2026**
- **Zone devant la muraille** : de **vraies flèches** tirées par les unités de rempart.
- **Unités définissables, comme le Kingdom** (pas de « chevaliers » imposés) : chaque monstre reçoit un **rôle de siège** — voir §3.
- **Prise d'un segment** : **objectif tiré au hasard parmi plusieurs**, la liste et les poids sont configurables (voir §5.3).
- **Segments perdus** : si l'ennemi reprend un segment, on **perd le point de réapparition** qui y était. **Tenir des segments donne des avantages** qui facilitent l'assaut (voir §5.4).
- **Équipement** : chacun **garde le sien**.
- **Ressources dans l'arène, comme le Kingdom** : tout ce qu'il faut pour l'atelier de siège se gagne **sur place** (pas besoin de repartir farmer pendant l'investissement).
- **Vagues** : environ **10** par défaut.
- **Brèche qui tarde** : les **sorties durcissent** (plus nombreuses, plus fortes) ; la porte ne cède jamais seule.
- **Monter sur les murs** : **tours de siège mobiles** ; échelles peut-être en plus (à voir en test).
- **Prisonniers libérés** : deviennent des **alliés temporaires**, en reprenant les **soldats de la caserne du Kingdom**.
- **Thèmes** : on se concentre d'abord sur la **première forteresse** (manoir de Pillards fortifié) ; les autres thèmes plus tard.
- **Visuel de référence** : `docs/siege/siege_forteresse_1.png` (vue 3D, vue de dessus, légende).
- **Lieu** : la **première forteresse peut apparaître naturellement dans le monde** (structure générée, à découvrir, comme les arènes et ruines) ; les autres se jouent dans une **dimension dédiée** (plus simple à gérer). Plus besoin de bâtir la forteresse sur un terrain en pente : c'est la génération du monde qui la pose.

## 1. Lancement
- Bloc **Tente de commandement** : posée devant une forteresse (structure naturelle) ou utilisée pour ouvrir le portail vers la dimension de siège. Écran : forteresse, difficulté (étoiles), mutateurs, lancement.
- La tente devient le **camp** : réapparition, coffre de ravitaillement, **atelier de siège**.
- Structure naturelle : une **place forte endormie** (portes fermées, quelques gardes) avec un **emplacement de camp** balisé à 40-60 blocs ; une fois prise, elle ne se relance pas (comme les arènes, coffre de première victoire).

## 2. Taille de la première forteresse (proposition)
Pensée pour 10 vagues et 1 à 4 joueurs, assez grande pour un vrai siège sans être un labyrinthe :
| Élément | Taille proposée |
|---|---|
| **Emprise totale** de la forteresse | ~ **72 × 88** blocs |
| **Muraille extérieure** (façade attaquée) | ~ 72 de large, **10-12 blocs de haut**, chemin de ronde de 3 de large, **3 pans à PV** (gauche / centre / droite) + **porte** centrale (corps de garde) |
| **Tours** de la muraille | 2 d'angle + 2 de porte, ~ 7 × 7, 16 de haut |
| **Basse-cour** | ~ 72 × 20 (caserne avancée, écuries, réserves) |
| **Enceinte intérieure** | **4 segments** (ex. corps de garde intérieur, cour d'armes, chapelle / forge, tour nord) |
| **Donjon** | ~ 18 × 18, **24-28 de haut**, salle du seigneur au sommet |
| **Champ d'investissement** (camp → muraille) | 40-60 blocs, avec obstacles et couverts (rochers, chariots, palissades) |
| **Aire totale du siège** | ~ 90 × 160 blocs (dimension : plateau de 128 × 192) |

Rythme indicatif : vagues **1-4** investissement (la brèche est attendue vers la 4-5), **5-9** infiltration (≈ 1 segment par vague), **10** donjon. Si la brèche tarde, les sorties durcissent (décidé).
- Note technique : une structure naturelle de cette taille se génère en plusieurs morceaux (format blueprint du mod, comme les arènes), pas en un seul fichier de structure vanilla.

## 3. Unités ennemies : rôles de siège (personnalisables)
Comme le Kingdom : **n'importe quelle entité**, à qui la horde attribue un **rôle**.
- **Tireurs de rempart** : postés sur le chemin de ronde et les tours ; tirent de vraies flèches / projectiles / sorts sur la zone d'investissement. Remplacés au fil des vagues tant que leur tour tient.
- **Unités d'assaut** : sortent par la porte pendant les **sorties**, chargent les joueurs au corps à corps.
- **Saboteurs** : sortent avec les unités d'assaut et ciblent en priorité **les engins des joueurs** (catapultes, tours de siège, bélier, mantelets) et les charges posées.
- **Défenseurs de segment** : tiennent les segments de l'enceinte intérieure ; **capitaines** si l'objectif du segment l'exige.
- **Contre-attaquants** : envoyés par les casernes pour reprendre les segments tenus par les joueurs.
- **Seigneur et sa garde** : boss du donjon.
Chaque vague règle la composition de chaque rôle (listes pondérées, comme les vagues de horde).

## 4. Déroulement
### 4.1 Investissement
- Les joueurs tiennent le **camp** et le champ d'investissement. Les **tireurs de rempart** les arrosent : il faut les abattre (arcs, sorts, baliste) ou avancer à couvert (**mantelets**).
- Régulièrement, **la porte s'ouvre** : **sortie** d'unités d'assaut et de saboteurs, qui visent les joueurs et leurs engins.
- Pendant ce temps, les joueurs **ébrèchent la muraille** : catapulte, baliste, **bélier** contre la porte, **charges explosives** au pied d'un pan, **tours de siège mobiles** pour monter sur le chemin de ronde (échelles peut-être en plus).
### 4.2 Brèche
- Un pan à 0 PV s'effondre (chute animée, poussière) → la **basse-cour** est ouverte. Un **étendard de ralliement** planté dans la brèche devient un point de réapparition.
- Charges de démolition aussi pour **ouvrir une ligne de repli** derrière soi.
### 4.3 Infiltration
- Les segments de l'enceinte intérieure se prennent un par un (objectifs §5.3). Chaque segment pris ouvre le suivant et donne son avantage (§5.4).
- Les **casernes ennemies** envoient des contre-attaquants ; détruire une caserne réduit le flux. Les **tours d'archers ennemies** couvrent les cours.
### 4.4 Donjon
- Le seigneur et sa garde, puis le **coffre de victoire**.

## 5. Systèmes
### 5.1 Vies et mort
- Vies par joueur (réglable). Mort = **stèle** sur place ; **Plume du Phénix** pour relever un allié ; sinon réapparition au camp ou au dernier point tenu. À zéro : spectateur. Équipement conservé (keepInventory pendant la partie, comme le Kingdom).
### 5.2 Ressources et atelier de siège (comme le Kingdom)
Tout se gagne dans l'arène :
- **butin de siège** lâché par les ennemis (selon leur rôle : les saboteurs lâchent de la poudre, les tireurs des flèches…) ;
- **chariots de ravitaillement** et **réserves** à piller dans le champ d'investissement et la basse-cour ;
- **bois et pierre** récoltables autour du camp (arbres, rochers du champ) ;
- **bonus de segment** (§5.4).
L'atelier vend : charges explosives, mantelets, échelles, bélier, catapulte, baliste, tour de siège, réparations d'engins, soins **[prix à équilibrer]**.
### 5.3 Objectifs de prise de segment (tirés au hasard, configurables)
Liste de départ (poids réglables par segment et par forteresse) :
- **Abattre le capitaine** du segment ;
- **Planter et tenir un étendard** X secondes ;
- **Détruire la caserne** du segment ;
- **Actionner le mécanisme** (herse, pont-levis) en le défendant pendant qu'il se lève ;
- **Faire sauter un dépôt de poudre** (charge à poser et protéger) ;
- **Libérer des prisonniers** : ils deviennent des alliés temporaires (soldats de la caserne du Kingdom).
### 5.4 Tenir des segments : avantages (et pertes)
- Chaque segment tenu donne **un point de réapparition** + **un avantage**, par exemple : les tours voisines se taisent (moins de tireurs) ; un coffre de ravitaillement ; −10 % de PV aux sorties ; la caserne voisine est coupée ; régénération près de l'étendard.
- **Contre-attaque réussie** (étendard abattu / ennemis majoritaires) : le segment est **perdu**, avec son point de réapparition et son avantage, jusqu'à reprise.

## 6. Récompenses
- Coffre de victoire, PR, clés de coffres roulettes, bonus selon étoiles et mutateurs ; prix de consolation selon l'enceinte atteinte.
- Succès : première place forte prise, sans mort, en moins de X minutes, sans perdre de segment, toutes les casernes détruites…

## 7. Ce qu'on réutilise
- **Kingdom** : rôles d'unités, flux avec plafond d'unités vivantes, tours d'archers et casernes (version ennemie), ressources dans l'arène, keepInventory, rôles des joueurs (Bâtisseur et ses charges…).
- **Faille** : engins de siège (catapulte, baliste), Contre-offensive, plans de forteresse, dimension dédiée, points de reprise.
- **Conquête** : vies, stèles, Plume du Phénix, étendard de ralliement, thèmes de forteresse.
- **Communs** : mutateurs, étoiles, Défi du jour, Codex, statistiques, éditeur (**onglet Siège**), structures naturelles (arènes, ruines, Boussole des Vestiges).

## 8. Configuration (onglet « Siège »)
- Plan de la forteresse, pans de muraille (PV), portes, tours, segments, casernes, emplacement du camp.
- Vagues : composition par **rôle de siège** (§3), rythme des sorties, contre-attaques.
- Objectifs de segment (liste + poids) et avantages de segment.
- Seigneur et garde ; vies par joueur ; lieu (structure naturelle / dimension) ; catalogue et prix de l'atelier ; récompenses.

## 9. Questions encore ouvertes
- Échelles en plus des tours de siège ?
- Prix de l'atelier et quantités de butin de siège (équilibrage, en test).
- Disposition exacte de la première forteresse : à valider sur le visuel (`docs/siege/siege_forteresse_1.png`).
