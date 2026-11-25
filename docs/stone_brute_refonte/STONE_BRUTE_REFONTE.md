# Stone Brute — refonte visuelle et Lancer de rocher (Claude chat, 11 nov. 2026)

Validé par Yoann (`stone_brute_refonte.png` : l'actuel à gauche, la refonte ensuite).

## Fichiers livrés (remplacent les anciens ; ne pas retoucher à la main, Claude chat régénère via `sources/`)
| Fichier | Rôle |
|---|---|
| `src/main/java/com/wavesurvivor/client/StoneBruteModel.java` | Nouveau modèle (45 boîtes, échelle 2 réduite de moitié comme avant) + animations |
| `src/main/resources/assets/wavesurvivor/textures/entity/corrupted/stone_brute.png` + `stone_brute_glow.png` | Nouvelle texture 256 × 256 et calque lumineux (mêmes chemins : `StoneBruteRenderer` ne change pas) |

## Ce qui change visuellement
- Inspiré du golem de fer : tête basse et en avant, **arcade unique**, **long nez**, grand poitrail sur une **taille étroite**, **longs bras**, lianes pendantes (pixels transparents, rendu cutout comme avant).
- Gardé : masse (épaules-rochers, poings énormes, ~3,5 blocs), corruption rose (cœur lumineux au centre du poitrail d'où partent les fissures, yeux roses).
- Ajouté : grappe de cristaux de souillure (épaule gauche), fleur fanée (épaule droite, elle oscille), mousse sur le crâne, les épaules et le haut du dos.
- Hauteur quasi identique à l'ancien modèle : la boîte de collision et l'ombre (1,1) restent valables.

## Animations
Marche lourde, respiration, tête qui suit sa cible et **Frappe écrasante** : comme avant (`getAttackAnimationTick()`).
Nouveau : **Lancer de rocher**, lu par `brute.getThrowProgress(float ageInTicks)` → **à ajouter à `StoneBrute`** (sinon le modèle ne compile pas) :
- renvoie **-1** quand il ne lance pas, sinon l'avancement **0 → 1** du lancer ;
- synchroniser le tick de départ côté client (événement d'entité ou `SynchedEntityData`), durée **30 ticks** ;
- étapes du modèle : se baisse et arrache le rocher (0 → 0,35), le soulève au-dessus de sa tête (0,35 → 0,62), **lâche le rocher à 0,7** (≈ tick 21), se redresse.

## Nouvelle compétence : 🪨 LANCER DE ROCHER (codée en interne dans `StoneBrute`)
Anti-fuite : le Stone Brute est lent, il punit ceux qui reculent.
- **Déclenchement** : cible visible entre **7 et 20 blocs** ; recharge **12 s** ; pas pendant une Frappe écrasante. Il s'arrête pendant l'animation.
- **Annonce** : l'animation (1,5 s) + particules de terre et de pierre moussue à ses pieds quand il arrache le rocher, son de pierre qui se brise.
- **Projectile** : un gros rocher de **pierre moussue** (même moteur que le rocher du Yéti, compétence `boulder`, si possible), lâché à 0,7 de l'animation vers la position de la cible, en **parabole**.
- **Impact** : **8 dégâts** dans un rayon de **2,5 blocs**, éclats de pierre + poussière rose de corruption, **Lenteur II 3 s** ; le rocher éclate (pas de bloc posé).
- Valeurs ×1 (Facile/Normal), ×1,25 (Difficile), ×1,5 (Cauchemar) comme les autres compétences, si le système de difficulté s'applique.
- Garde ses capacités actuelles : **Peau de pierre** et **Frappe écrasante**.
- Texte du Codex / de l'éditeur (FR / EN) : « Lancer de rocher : arrache un rocher et le lance sur les ennemis éloignés (dégâts de zone, Lenteur). » / « Boulder Toss: rips a boulder from the ground and hurls it at distant enemies (area damage, Slowness). »
