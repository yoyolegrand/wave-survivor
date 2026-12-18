# Objets à faire avec PixelLab — liste complète

Pour Claude Chat. Relevé automatique : tous les objets du mod qui affichent encore une **texture vanilla** (ou un dessin provisoire).
Style : celui des reliques déjà faites avec PixelLab (contours nets, ombrage doux, palette sobre), 16×16, **fond transparent**.
Fichiers dans `src/main/resources/assets/wavesurvivor/textures/item/` ; Claude Code repointe ensuite les modèles JSON.

## 1. Icônes des bâtiments du Kingdom et des foyers (20)

Petit pictogramme du bâtiment vu de trois-quarts (pas une texture de bloc). Affichées dans l'écran Construire, la liste « Déjà construits », le plan du Cœur et l'inventaire.

| Fichier | Objet | Aujourd'hui | Idée de prompt |
|---|---|---|---|
| `kingdom_ballista.png` | Baliste | arbalète | Grande arbalète de siège sur affût de bois, bras ferrés, carreau en place. |
| `kingdom_mortar.png` | Mortier | boule de feu | Fût de bronze trapu, incliné sur un affût de pierre, petite volute de fumée. |
| `kingdom_flame_tower.png` | Tour de flammes | poudre de blaze | Colonne de pierre noire coiffée d'un brasero, jet de feu. |
| `kingdom_watchtower.png` | Tour de guet | longue-vue | Tour de bois sur pilotis, toit pointu, longue-vue qui dépasse. |
| `kingdom_arcane_tower.png` | Tour arcanique | éclat d'améthyste | Pilier violet, cristal en lévitation, petits éclats autour. |
| `kingdom_infirmary.png` | Infirmerie | pomme dorée | Petite maison blanche à toit rouge, grande croix rouge. |
| `kingdom_alarm_bell.png` | Cloche d'alarme | cloche | Beffroi de bois à toit pointu, cloche dorée suspendue. |
| `kingdom_garrison_banner.png` | Bannière de garnison | corne de chèvre | Bannière rouge à liseré doré sur un mât, emblème épée + bouclier, épées croisées au pied. |
| `kingdom_sawmill.png` | Scierie | hache | Lame circulaire + rondins empilés. |
| `kingdom_quarry.png` | Carrière | pioche | Blocs de pierre taillés, petite grue, pioche. |
| `kingdom_mine.png` | Mine | fer brut | Entrée de galerie boisée + wagonnet de minerai. |
| `kingdom_warehouse.png` | Entrepôt | wagonnet coffre | Grange à double porte + tonneaux. |
| `kingdom_market.png` | Marché | émeraude | Étal à auvent rayé rouge et blanc, émeraude et balance. |
| `kingdom_recall_beacon.png` | Phare de rappel | cœur de la mer | Tour de prismarine, feu cyan au sommet. |
| `kingdom_blessing_altar.png` | Autel de bénédiction | livre enchanté | Autel de quartz, livre ouvert, éclats dorés qui flottent. |
| `kingdom_gate.png` | Porte de rempart | porte de chêne noir | Porte fortifiée à deux battants ferrés dans une arche de pierre. |
| `kingdom_portcullis.png` | Herse | modèle du bloc | Grille de fer sous une traverse de bois. |
| `kingdom_stakes.png` | Pieux | modèle du bloc | Trois pieux taillés plantés en éventail. |
| `kingdom_compass.png` | Boussole du Royaume | boussole vanilla | Boussole dorée à rose des vents, aiguille rouge en forme de couronne. *(Animée en vanilla : prévoir 1 image fixe, Claude Code garde l'aiguille.)* |
| `hearth_core.png` (icône) | Cœur du foyer | modèle du bloc | Bloc de fer forgé riveté, bandes dorées, braise orange au centre. |

## 2. Objets utilisables (6)

| Fichier | Objet | Aujourd'hui | Idée de prompt |
|---|---|---|---|
| `recall_stone.png` | Pierre de rappel | éclat d'écho | Galet poli bleu-gris gravé d'une rune de maison, faible lueur cyan. |
| `challenge_letter.png` | Lettre de défi | dessin provisoire | Parchemin roulé, ruban rouge, sceau de cire à tête d'illager. |
| `commander_horn.png` | Cor de ralliement (Commandant) | corne de chèvre | Cor de guerre en corne, embouchure et bagues dorées, petit fanion rouge. |
| `path_wand.png` | Bâton de tracé | bâton de blaze | Bâton d'arpenteur en bois, pointe de cuivre, petit ruban jaune. |
| `alchemy_flask.png` | Fiole d'alchimiste | potion jetable | Fiole ronde à col long, bouchon de liège ciré, liquide qui luit. *(Teinte par niveau / effet : faire une base grise + un calque `alchemy_flask_overlay.png` pour la couleur.)* |
| `demolition_charge.png` | Charge de démolition | TNT | Fagot de bâtons de poudre ficelés, mèche allumée, plaque « danger ». |

## 3. Blocs (rappel, voir `PIXELLAB_FOYERS.md`)
- Cœur du foyer : côté, dessus, dessous.
- Herse : grille (qui se répète) et traverse. Pieux.
- Textures des rendus 3D des bâtiments (auvent rayé, croix rouge, tuiles, cloche en bronze, sacs de sable…) : section 4 de `PIXELLAB_FOYERS.md`.

## Ordre conseillé
1. Les 20 icônes de bâtiments (ce qu'on voit le plus, dans l'écran Construire).
2. Pierre de rappel, Lettre de défi, Cor de ralliement.
3. Cœur du foyer (bloc), puis le reste.
