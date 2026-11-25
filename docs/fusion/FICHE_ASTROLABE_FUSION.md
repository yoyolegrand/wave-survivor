# Astrolabe de fusion — fiche d'intégration (pour Claude Code)

Bloc à part qui fusionne deux reliques Curios de **n'importe quel mod** (hors reliques Wave Survivor) : la relique 1 donne la **forme**, la relique 2 donne les **couleurs**, la relique fusionnée cumule **les effets des deux**. Visuels, animation et interface validés par Yoann (concept B « Astrolabe »).

Tous les assets sont déjà posés dans `src/main/resources/assets/wavesurvivor/`. Aperçus et scripts : `docs/fusion/`.

---

## 1. Règles (décidées par Yoann)

1. Fusion seulement entre deux reliques qui vont dans **un même slot Curios** (intersection non vide des slots de `CuriosApi.getItemStackSlots(stack)` ; ignorer le slot générique `curio` s'il est le seul en commun).
2. **Deux reliques identiques interdites** (même id de registre).
3. Une relique ne se fusionne **qu'une fois** : une relique fusionnée ne peut pas entrer dans une fusion.
4. **Séparation** possible : rend les deux reliques d'origine, NBT intacts.
5. Exclues : tout le namespace `wavesurvivor` + une liste noire configurable (`fusion.blacklist`, ids ou tags) pour les reliques à comportement spécial (slot unique, effets liés au slot exact…).
6. **Coût fusion : 40 PR + 1 Catalyseur de fusion (consommé)**. **Coût séparation : 20 PR, sans catalyseur.** Valeurs dans la config (`fusion.cost_fuse_pr`, `fusion.cost_separate_pr`, `fusion.catalyst_required`).

## 2. Fonctionnement proposé

**Objet résultat** : `wavesurvivor:fused_relic`, avec en NBT `WSFusion: { shape: <ItemStack>, colours: <ItemStack>, slot: "<identifiant du slot commun>" }`.

- **Équipement** : prédicat Curios personnalisé (`CuriosApi.registerCurioPredicate`) qui n'accepte la relique fusionnée que dans le slot enregistré (`slot`).
- **Effets — slots fantômes** : un type de slot caché `wavesurvivor:fusion` (datapack `data/wavesurvivor/curios/slots/fusion.json`, `visible: false`, taille gérée par le code).
  - Quand une relique fusionnée est équipée, ses deux composantes sont copiées dans ce slot caché. Curios fait alors tourner leurs effets et attributs normalement.
  - `CurioCanUnequipEvent` verrouille ces copies.
  - Quand la relique fusionnée est retirée (ou que le joueur meurt ou se déconnecte), on vide le slot fantôme.
- **Visuel — recoloration à l'exécution** (côté client, cache par paire) : on prend la forme et le contour de la relique 1, et on remappe sa palette sur celle de la relique 2.
  - Algorithme validé : k-means k=4 sur les pixels du corps (luminance ≥ 40) des deux sprites. On classe les clusters par surface × saturation et on les associe rang à rang.
  - Formule : `nouveau = cible × (lum(px)+8) / (lum(cluster)+8)`. Le contour reste inchangé.
  - Script de référence : `docs/fusion/recolor.py`.
  - Rendu par `BlockEntityWithoutLevelRenderer` sur `fused_relic`, avec une `DynamicTexture` par paire.
- **Infobulle** : `Shape relic + Colour relic`, la ligne `Fused relic · <slot>`, les effets de chaque composante (turquoise pour la forme, violet pour les couleurs), puis les lignes « Unique fusion: cannot be fused again » et « Can be separated at a Fusion Astrolabe ».
- **Curios** : aujourd'hui le mod y accède par réflexion (`RelicEffects`). Pour l'astrolabe, mieux vaut une dépendance `compileOnly`. Le bloc reste enregistré, mais l'écran affiche « Requires Curios » si `ModList.isLoaded("curios")` est faux.

## 3. Bloc `wavesurvivor:fusion_astrolabe`

| Fichier | Rôle |
|---|---|
| `blockstates/fusion_astrolabe.json` | propriété `active` (false/true) |
| `models/block/fusion_astrolabe.json` | socle statique : marbre, bande de runes émissive, pied et couronne en laiton, griffes, gemmes de coin |
| `models/block/fusion_astrolabe_active.json` | idem, runes actives (turquoise/violet qui alternent, rapides) |
| `models/block/fusion_astrolabe_ring_outer.json` | anneau extérieur (plan XY, r = 6,5, gemmes turquoise) — **rendu par le BER** |
| `models/block/fusion_astrolabe_ring_inner.json` | anneau intérieur (plan ZY, r = 5, gemmes violettes) — **rendu par le BER** |
| `models/block/fusion_astrolabe_core.json` | cœur de cristal animé — **rendu par le BER** |
| `models/block/fusion_astrolabe_full.json` + `models/item/fusion_astrolabe.json` | modèle complet figé pour l'objet (display réglé) |
| `textures/block/fusion_astrolabe_*.png` | 32×32 ; `runes`, `runes_active` et `core` animées (`.mcmeta`) |

- Les éléments émissifs portent `forge_data {block_light:15, sky_light:15}`.
- Les modèles des anneaux et du cœur s'enregistrent avec `ModelEvent.RegisterAdditional` et se rendent avec `renderModel(...)` dans le BER.
- Collision : socle `0..16 × 0..8 × 0..16`. Le modèle monte jusqu'à y ≈ 21,5 : mettre `noOcclusion()`.
- **Pivot commun du BER : (8, 14, 8) px**, soit `(0.5, 0.875, 0.5)` en bloc.
  - Anneau extérieur : `translate(pivot) · rotY(rot) · rotX(0.5 rad) · translate(-pivot)`.
  - Anneau intérieur : `translate(pivot) · rotY(-1.35·rot) · rotZ(-0.5 rad) · translate(-pivot)`.
  - Cœur : `rotY(2·rot)`, avec une échelle variable.
- **Vitesse de base** : `rot += 0.6 rad/s` (interpolée avec `partialTick`).

### Animation de fusion (BER, ≈ 2,6 s, synchronisée par un paquet serveur → client)

Idée de Yoann : les deux reliques tournent **en sens opposé**, **de plus en plus vite**, et **se collent**. La nouvelle relique apparaît alors au milieu.

1. **Au repos** : anneaux lents, cœur visible, runes calmes (`active=false`).
2. **Reliques posées** :
   - les objets posés dans l'interface flottent sur le bloc, de part et d'autre, à 7,5 px du pivot, sur le plan horizontal y = 14 ;
   - ils oscillent doucement (±0,4 px) et restent face au joueur, avec un léger balancement.
3. **Fusion** (1,6 s, `active=true`) :
   - chaque relique suit une spirale. Relique 1 : `θ(t)`. Relique 2 : `π − θ(t)`, donc sens opposé.
   - Vitesse angulaire : de 0,35 à 2,5 tours/s, avec `ω ∝ 0,35 + 2,2·t^1,6`.
   - Rayon : `r = 7,5·(1 − t^1,4)` jusqu'à 0.
   - Les anneaux accélèrent jusqu'à ×8, le cœur grossit jusqu'à ×1,5.
   - Particules `END_ROD` et `WITCH` de plus en plus nombreuses.
4. **Contact** (t = 1) :
   - flash : le cœur disparaît ;
   - onde au sol : cercle de particules sur le socle, rayon de 9 à 15 px ;
   - sons vanilla : `AMETHYST_BLOCK_CHIME`, puis `BEACON_POWER_SELECT`.
5. **Résultat** :
   - la relique fusionnée apparaît au pivot et grandit de ×0,4 à ×1,1 en 0,5 s ;
   - elle flotte face au joueur ;
   - les anneaux ralentissent jusqu'à la vitesse de base et `active` repasse à false.
   - Pendant ce temps le cœur reste caché ; il revient quand on retire le résultat.

Pour la **séparation**, même animation à l'envers : la relique fusionnée se fend et les deux reliques partent en spirale vers l'extérieur.

Aperçu : `docs/fusion/anim_astrolabe.gif` (rendu des vrais fichiers JSON).

## 4. Catalyseur `wavesurvivor:fusion_catalyst`

- Texture : `textures/item/fusion_catalyst.png` (32×32, comme les items Conquest). Modèle : `models/item/fusion_catalyst.json`.
- Stack de 16, rareté `UNCOMMON`, consommé à chaque fusion.
- Tooltip EN : « Consumed when fusing two relics at a Fusion Astrolabe. » — FR : « Consommé lors de la fusion de deux reliques sur un Astrolabe de fusion. »
- Obtention proposée, ajustable en config/recette :
  - craft : 1 diamant au centre, 2 éclats d'améthyste, 2 cristaux de prismarine, 2 lingots d'or, 2 poudres de glowstone ;
  - en vente chez l'Intendant.
- Craft proposé pour l'astrolabe : 4 lingots d'or, 2 blocs d'améthyste, 1 catalyseur, 2 blocs de quartz lisse.

## 5. Interface

- Fonds 1:1 (256×256, contenu 176×186) :
  - `textures/gui/fusion_astrolabe_fuse.png` (onglet Fuse actif) ;
  - `textures/gui/fusion_astrolabe_separate.png` (onglet Separate actif).
- Sprites : `textures/gui/fusion_astrolabe_widgets.png`.
  - Boutons Fuse et Separate, chacun en trois états : normal, survol, désactivé.
  - Gemmes de contrôle : ok, ko, en attente.
  - Halo de serti, fantôme du catalyseur (à dessiner dans le slot vide), halo de l'astrolabe (à faire pulser pendant la fusion).
- **Toutes les coordonnées** (slots, sertis, libellés, contrôles, coût, bouton, onglets, couleurs, polices) sont dans `docs/fusion/layout_fusion_astrolabe.json`.
- **Slots** : les deux onglets n'ont pas les mêmes positions. Il faut deux jeux de slots dans le menu, et `Slot.isActive()` renvoie `tab == FUSE` ou `tab == SEPARATE`.
  - Fuse : forme (19,33), couleurs (19,67), catalyseur (83,24), résultat (83,52).
  - Separate : fusionnée (25,49), sorties (87,31) et (87,67).
  - Dans le grand serti, le résultat peut être dessiné ×1,5 (24 px).
- **Texte** dessiné par le code, en anglais avec la clé FR dans le fichier de langue :
  - `wavesurvivor:cinzel_hud` pour les onglets, les boutons et le titre « Fusion Astrolabe » ;
  - `inter_hud` / `inter_hud_bold` pour le reste.
- **Contrôles** (gemme verte ou rouge) : Same slot / Different relics / Never fused / Catalyst.
  - Le bouton passe en état désactivé si un contrôle est ko ou si les PR manquent. Dans ce cas le coût s'affiche en rouge `#F05A5A`.
- Aperçu complet avec texte et objets : `docs/fusion/gui_final_preview.png`.

## 6. Langue

```
en_us:
 "block.wavesurvivor.fusion_astrolabe": "Fusion Astrolabe",
 "item.wavesurvivor.fusion_catalyst": "Fusion Catalyst",
 "item.wavesurvivor.fused_relic": "Fused Relic",
 "gui.wavesurvivor.fusion.tab_fuse": "Fuse", "gui.wavesurvivor.fusion.tab_separate": "Separate",
 "gui.wavesurvivor.fusion.shape": "Shape", "gui.wavesurvivor.fusion.colours": "Colours", "gui.wavesurvivor.fusion.result": "Fused relic",
 "gui.wavesurvivor.fusion.same_slot": "Same slot", "gui.wavesurvivor.fusion.different": "Different relics",
 "gui.wavesurvivor.fusion.never_fused": "Never fused", "gui.wavesurvivor.fusion.catalyst": "Catalyst",
 "gui.wavesurvivor.fusion.cost": "Cost", "gui.wavesurvivor.fusion.gives_back": "Gives back both original relics"
fr_fr:
 "block.wavesurvivor.fusion_astrolabe": "Astrolabe de fusion",
 "item.wavesurvivor.fusion_catalyst": "Catalyseur de fusion",
 "item.wavesurvivor.fused_relic": "Relique fusionnée",
 onglets "Fusionner" / "Séparer", "Forme", "Couleurs", "Relique fusionnée", "Même slot", "Reliques différentes",
 "Jamais fusionnée", "Catalyseur", "Coût", "Rend les deux reliques d'origine"
```
