# Textures à refaire avec PixelLab — Foyers (2.3)

Pour Claude Chat. Toutes les textures actuelles listées ici sont **provisoires** (dessinées vite par Claude Code, ou reprises d'objets vanilla).
Style : celui des reliques et objets du mod déjà faits avec PixelLab (contours nets, ombrage doux, palette sobre), lisible en 16×16.
Les fichiers vont dans `src/main/resources/assets/wavesurvivor/textures/` ; il suffit ensuite de pointer le modèle JSON indiqué vers la nouvelle texture (Claude Code s'en charge).

## 1. Blocs (16×16, opaques sauf mention)

| Fichier | Sujet | Notes pour le prompt |
|---|---|---|
| `block/hearth_core_side.png` | Cœur du foyer, côté | Bloc de fer forgé riveté, bandes dorées horizontales, petite fenêtre ronde avec une braise orange vif au centre. Chaud, accueillant. |
| `block/hearth_core_top.png` | Cœur du foyer, dessus | Même fer, cercle doré, braise / flamme stylisée vue de dessus au centre. |
| `block/hearth_core_bottom.png` | Cœur du foyer, dessous | Fer sombre riveté, simple. |
| `block/portcullis_bars.png` | Herse, grille | Grille de fer forgé à barreaux épais (verticaux + 2 traverses), **fond transparent**, doit se raccorder parfaitement en haut et en bas (texture qui se répète verticalement). |
| `block/portcullis_frame.png` | Herse, traverse du haut | Poutre de bois sombre cerclée de fer, vue de face. |
| `block/stakes.png` | Pieux | Pieu de bois taillé en pointe (écorce claire, pointe noircie), **fond transparent** — utilisé sur de fines colonnes inclinées. |

## 2. Objets (16×16, fond transparent)

| Fichier | Sujet | Notes pour le prompt |
|---|---|---|
| `item/challenge_letter.png` | Lettre de défi | Parchemin roulé, ruban rouge, sceau de cire rouge à motif de tête d'illager. |
| `item/recall_stone.png` | Pierre de rappel | Galet poli bleu-gris gravé d'une rune de maison / de foyer, faible lueur cyan. |

## 3. Icônes des bâtiments (16×16, fond transparent)

Ces icônes s'affichent dans l'écran Construire, la liste « Déjà construits », le plan du Cœur et l'inventaire. Un petit **pictogramme du bâtiment vu de trois-quarts**, pas une texture de bloc.

| Fichier | Bâtiment | Idée |
|---|---|---|
| `item/kingdom_ballista.png` | Baliste | Grande arbalète montée sur un affût de bois, carreau en place. |
| `item/kingdom_mortar.png` | Mortier | Fût de fonte trapu incliné sur un socle de pierre, petite fumée. |
| `item/kingdom_flame_tower.png` | Tour de flammes | Colonne de pierre noire coiffée d'un brasero d'où sort un jet de feu. |
| `item/kingdom_watchtower.png` | Tour de guet | Tour de bois sur pilotis, toit pointu, longue-vue qui dépasse. |
| `item/kingdom_arcane_tower.png` | Tour arcanique | Pilier violet, cristal d'améthyste en lévitation, petits éclats autour. |
| `item/kingdom_portcullis.png` | Herse | Grille de fer sous une traverse de bois (icône, pas la texture de bloc). |
| `item/kingdom_stakes.png` | Pieux | Trois pieux taillés plantés en éventail. |
| `item/kingdom_infirmary.png` | Infirmerie | Tente blanche à croix rouge. |
| `item/kingdom_alarm_bell.png` | Cloche d'alarme | Cloche dorée sous une potence de bois. |
| `item/kingdom_garrison_banner.png` | Bannière de garnison | Bannière rouge à liseré doré sur un mât, emblème d'épée. |
| `item/kingdom_sawmill.png` | Scierie | Lame circulaire + rondins empilés. |
| `item/kingdom_quarry.png` | Carrière | Blocs de pierre taillés + pioche. |
| `item/kingdom_mine.png` | Mine | Entrée de galerie boisée + wagonnet de minerai. |
| `item/kingdom_warehouse.png` | Entrepôt | Petite grange à double porte + tonneaux. |
| `item/kingdom_market.png` | Marché | Étal à auvent rayé rouge et blanc, émeraude. |
| `item/kingdom_recall_beacon.png` | Phare de rappel | Petite tour de prismarine avec un foyer lumineux cyan au sommet. |
| `item/kingdom_blessing_altar.png` | Autel de bénédiction | Autel de quartz, livre ouvert, éclats dorés qui flottent. |

## 4. Textures pour les rendus 3D des bâtiments (16×16)

Les bâtiments sont dessinés en 3D avec des blocs vanilla mis à l'échelle. Ces textures dédiées les rendraient plus propres ; Claude Code remplacera le bloc vanilla correspondant dans `DefenseRenderer` (un modèle `cube_all` par texture, dans `textures/block/build/`).

| Fichier | Utilisé par | Notes pour le prompt |
|---|---|---|
| `block/build/awning_stripes.png` | Marché (auvent) | Toile rayée rouge et blanc (rayures verticales de 4 px), légers plis ; doit se répéter sans couture. Variante `awning_stripes_gold.png` rouge et or (niveau 3). |
| `block/build/red_cross_sign.png` | Infirmerie (façade) | Panneau blanc cassé à grande croix rouge, cadre de bois clair. |
| `block/build/infirmary_wall.png` | Infirmerie (murs) | Enduit blanc légèrement sali, colombages de bouleau sur les bords. |
| `block/build/roof_tiles_red.png` | Infirmerie (toit) | Tuiles rouges en écailles, ombre en bas de chaque rang. |
| `block/build/bronze_bell.png` | Cloche d'alarme (niv. 1) | Bronze patiné, reflets verts, une bande gravée. Variante `gold_bell.png` (niv. 2-3). |
| `block/build/sandbag.png` | Mortier (niv. 2) | Toile de jute beige, coutures, sacs empilés en quinconce. |
| `block/build/bronze_barrel.png` | Mortier (niv. 3) | Bronze martelé, rivets, une cerclure dorée. |
| `block/build/ballista_wood.png` | Baliste (arbrier, affût) | Bois sombre ferré, plaques de fer rivetées aux extrémités. |
| `block/build/garrison_cloth.png` | Bannière de garnison | Tissu rouge à liseré doré et emblème d'épée et bouclier au centre (16×32 si possible, pour la grande bannière). Variantes de couleur : bleu (Bastion), noir (Furie), vert (Étendard de soin). |
| `block/build/rune_stone.png` | Tour arcanique (pierres en orbite) | Obsidienne avec une rune violette lumineuse (prévoir une version `_e` émissive). |
| `block/build/canvas_white.png` | Porche de l'infirmerie, lits de camp | Toile blanche épaisse, coutures. |
| `block/build/crate.png` | Entrepôt, Marché | Caisse de bois clair avec planches en X et coins ferrés. |

## 5. Plus tard (facultatif)
- Un vrai **modèle 3D** du Cœur du foyer (comme les tours), à la place du cube texturé.
- Des textures de bloc dédiées pour les socles des nouveaux bâtiments (aujourd'hui des blocs vanilla : pierre, purpur, chêne…).
