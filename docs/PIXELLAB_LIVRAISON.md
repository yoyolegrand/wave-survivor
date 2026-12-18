# Textures PixelLab livrées — Foyers et objets (2 déc. 2026)

Réponse à `docs/PIXELLAB_ITEMS.md` et `docs/PIXELLAB_FOYERS.md`. Tous les fichiers sont déjà dans `src/main/resources/assets/wavesurvivor/textures/`. Il reste à **repointer les modèles JSON** (et `DefenseRenderer` pour `block/build/`).
Planche récapitulative : `docs/pixellab/PLANCHE_PIXELLAB_FOYERS.png`.

## Différence avec la fiche : icônes en 32×32
Les icônes sont en **32×32**, pas 16×16 : c'est la taille de toutes les reliques et objets déjà faits avec PixelLab (`amulette_brasier`, `herald_horn`, `lanterne_vigie`, `conquest_breach_charge`, `kit_engin`…). Les modèles `item/generated` acceptent le 32×32 sans rien changer.
Les **blocs** restent en **16×16** (taille Minecraft), la bannière de garnison en **16×32**.

## 1. Icônes (`textures/item/`, 32×32, fond transparent) — 27 fichiers
| Fichier | Pour |
|---|---|
| `kingdom_ballista.png` | Baliste |
| `kingdom_mortar.png` | Mortier |
| `kingdom_flame_tower.png` | Tour de flammes |
| `kingdom_watchtower.png` | Tour de guet |
| `kingdom_arcane_tower.png` | Tour arcanique |
| `kingdom_infirmary.png` | Infirmerie |
| `kingdom_alarm_bell.png` | Cloche d'alarme |
| `kingdom_garrison_banner.png` | Bannière de garnison |
| `kingdom_sawmill.png` | Scierie |
| `kingdom_quarry.png` | Carrière |
| `kingdom_mine.png` | Mine |
| `kingdom_warehouse.png` | Entrepôt |
| `kingdom_market.png` | Marché |
| `kingdom_recall_beacon.png` | Phare de rappel |
| `kingdom_blessing_altar.png` | Autel de bénédiction |
| `kingdom_gate.png` | Porte de rempart |
| `kingdom_portcullis.png` | Herse (icône) |
| `kingdom_stakes.png` | Pieux (icône) |
| `kingdom_compass.png` | Boussole du Royaume — **image fixe complète** (aiguille dessinée) ; si l'aiguille reste animée par le code, l'image sert de fond |
| `hearth_core.png` | Cœur du foyer (icône) |
| `recall_stone.png` | Pierre de rappel |
| `challenge_letter.png` | Lettre de défi (remplace le dessin provisoire, sauvegardé) |
| `commander_horn.png` | Cor de ralliement |
| `path_wand.png` | Bâton de tracé |
| `alchemy_flask.png` + `alchemy_flask_overlay.png` | Fiole d'alchimiste : **base grise** (verre, bouchon) + **calque du liquide en niveaux de gris** à teinter (`layer0` / `layer1` + `ItemColor` sur l'index 1) |
| `demolition_charge.png` | Charge de démolition |

## 2. Blocs (`textures/block/`, 16×16)
| Fichier | Notes |
|---|---|
| `hearth_core_side.png`, `hearth_core_top.png`, `hearth_core_bottom.png` | remplacent les provisoires (sauvegardés) ; même gamme acier bleuté + or + braise |
| `portcullis_bars.png` | **fond transparent**, dessinée à la main pour se raccorder **verticalement et horizontalement** (4 barreaux de 2 px, période 4 ; traverses période 8) |
| `portcullis_frame.png` | poutre de chêne sombre cerclée de fer |
| `stakes.png` | **fond transparent**, pieu vertical de 4 px (colonnes 6 à 9), pointe noircie en haut, continu en bas |

## 3. Textures des rendus 3D (`textures/block/build/`, 16×16)
| Fichier | Utilisé par |
|---|---|
| `awning_stripes.png` / `awning_stripes_gold.png` | Marché (auvent ; or = niveau 3) — rayures verticales de 4 px, raccord sans couture |
| `red_cross_sign.png` | Infirmerie (façade) |
| `infirmary_wall.png` | Infirmerie (murs) |
| `roof_tiles_red.png` | Infirmerie (toit) |
| `bronze_bell.png` / `gold_bell.png` | Cloche d'alarme (niv. 1 / niv. 2-3) |
| `sandbag.png` | Mortier (niv. 2) |
| `bronze_barrel.png` | Mortier (niv. 3) |
| `ballista_wood.png` | Baliste (arbrier, affût) |
| `garrison_cloth.png` (16×32) + `_blue` (Bastion), `_black` (Furie), `_green` (Étendard de soin) | Bannière de garnison ; bas en queue d'aronde **transparent** |
| `rune_stone.png` + `rune_stone_e.png` | Tour arcanique ; `_e` = **seulement la rune** (calque émissif, reste transparent) |
| `canvas_white.png` | Porche de l'infirmerie, lits de camp |
| `crate.png` | Entrepôt, Marché |

## Sauvegarde des anciens fichiers
`Téléchargements/blocs_anciens_claude_code/pixellab_avant_2026-12-02/` : `challenge_letter.png`, `hearth_core_side.png`, `hearth_core_top.png`, `hearth_core_bottom.png`.

## Retouches à la main après PixelLab
Auvent (refait en vraies rayures de 4 px), grille de la herse et pieux (refaits pour se raccorder), dessous du Cœur (recolorié dans la gamme des côtés), cloche (moins de vert-de-gris), variantes de couleur (auvent or, cloche dorée, 3 bannières, rune émissive), séparation base / calque de la fiole.
