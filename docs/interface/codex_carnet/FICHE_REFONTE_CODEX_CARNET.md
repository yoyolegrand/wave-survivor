# Refonte visuelle — Codex (style B « Atlas sombre ») et Carnet du Survivant (style A « Carnet »)

Validé par Yoann le 24/11/2026. Seul l'habillage change : les textes (wslang `codex.*` et `carnet.*`) et la logique (objectifs, recherche, liens) restent les mêmes.

Maquettes de référence (écran 1920 × 1080, échelle d'interface 3), toutes dans ce dossier :
- `avant_codex.png` : l'écran actuel, reconstitué d'après le code ;
- `B_codex.png` : le nouveau Codex ;
- `A_carnet_demarrage.png`, `A_carnet_objectifs.png`, `A_carnet_ressources.png` : le nouveau Carnet.

Le code Python des maquettes est dans `reference/`. Il donne toutes les cotes, mesurées en pixels d'interface (GUI).

---

## Partie 1 — Codex, style B

### 1.1 Cadre

- **Panneau** : `min(568, width-16)` × `min(332, height-16)`, centré.
- **Cadre** :
  - fond `0xF50E111C` ;
  - bord extérieur `0xFF06070C` ;
  - bord or `0xFFE9C25A` à 1 px ;
  - deuxième bord or atténué à 3 px (or × 0,45) ;
  - un petit losange clair `0xFFFFE696` à chaque coin.
  C'est le style des écrans de la Conquête : on peut réutiliser `gui/conquest/ui/panel_*`.
- **En-tête** (hauteur 24, fond `0xFF161A2A`, ligne or foncé `0xFF967028` en dessous), de gauche à droite :
  - l'objet `minecraft:book` ;
  - « CODEX » en Cinzel (`wavesurvivor:cinzel`), en or ;
  - le **champ de recherche** (190 px) ;
  - les boutons ◀ / ▶ (page précédente / suivante) ;
  - le bouton ✕ en rouge sombre.
- Plus aucun émoji nulle part : tout passe par `renderItem` (§1.3).

### 1.2 Sommaire par chapitres (colonne de 150 px)

Les 42 pages sont regroupées en 7 chapitres, dans cet ordre :

| Chapitre (clé `codex.ch.<id>`) | Icône | Pages |
|---|---|---|
| `basics` — Les bases / The basics | minecraft:book | start, blessings, difficulty, daily, interface, stats |
| `modes` — Les modes / Game modes | minecraft:iron_sword | classic, frost, desert, breaches, boss, bossrush, endless, invasion |
| `rift` — La Faille / The Rift | wavesurvivor:rift_shard | rift, rift_creatures, rift_islets |
| `conquest` — La Conquête / The Conquest | wavesurvivor:conquest_seal | conquest, conquest_banners, conquest_doctrine, conquest_secrets, conquest_items |
| `kingdom` — Le Royaume / The Kingdom | minecraft:golden_helmet | kingdom, objectives, treasury, monolith, defenses, workshop, tools, roles, vocations, alchemy, omens |
| `items` — Objets & héritage / Items & legacy | wavesurvivor:grace_fragment | relics, pouch, vestige, shrine, crafting, renaissance |
| `world` — Le monde / The world | minecraft:filled_map | arenas, ruins, editor |

**Lignes de chapitre** (hauteur 16) :
- contenu : l'icône en 16 px, le nom en Cinzel, puis à droite le nombre de pages et ▸ ou ▾ ;
- **ouvert** : fond `0xFF282212` et une barre or de 2 px à gauche ;
- **fermé** : fond `0xFF141826`.

**Pages du chapitre ouvert** : en retrait de 10 px, sur des lignes de 14.
- Chaque page a son icône réduite à 12 px (via `pose().scale(0.75)`), puis son nom court (clé optionnelle `codex.<id>.short`, sinon le titre sans « de la Conquête »).
- Page courante : fond or à 24 %, contour or à 55 %, texte blanc.

**Comportement** :
- Le chapitre de la page courante s'ouvre tout seul, et un clic sur un autre chapitre l'ouvre à son tour.
- Le sommaire défile s'il déborde.
- ↑ / ↓ (comme aujourd'hui) et ← / → changent de page, et passent d'un chapitre au suivant en continu.

**Icône de chaque page.** `renderItem` accepte tout objet, y compris les blocs. Vérifie les identifiants du mod.

| Page | Icône | Page | Icône | Page | Icône |
|---|---|---|---|---|---|
| start | minecraft:book | classic | minecraft:iron_sword | frost | minecraft:snowball |
| desert | minecraft:sand | breaches | wavesurvivor:eclat_breche | blessings | wavesurvivor:grace_shard |
| difficulty | minecraft:skeleton_skull | daily | minecraft:clock | boss | minecraft:wither_skeleton_skull |
| bossrush | minecraft:dragon_head | endless | minecraft:ender_pearl | invasion | minecraft:bell |
| rift | wavesurvivor:rift_shard | rift_creatures | minecraft:phantom_membrane | rift_islets | minecraft:end_stone |
| conquest | wavesurvivor:conquest_seal | conquest_banners | wavesurvivor:conquest_rally_banner | conquest_doctrine | minecraft:nether_star |
| conquest_secrets | wavesurvivor:conquest_guardian_key | conquest_items | wavesurvivor:acid_grenade | kingdom | minecraft:golden_helmet |
| objectives | minecraft:writable_book | treasury | minecraft:emerald | monolith | minecraft:lodestone |
| defenses | minecraft:shield | workshop | minecraft:smithing_table | tools | minecraft:iron_pickaxe |
| roles | minecraft:armor_stand | vocations | minecraft:enchanted_book | alchemy | minecraft:brewing_stand |
| omens | minecraft:ender_eye | relics | wavesurvivor:anneau_ancrage | pouch | wavesurvivor:key_pouch |
| vestige | wavesurvivor:vestige_compass | shrine | wavesurvivor:seraph_shrine | crafting | minecraft:crafting_table |
| arenas | minecraft:target | ruins | minecraft:cracked_stone_bricks | renaissance | minecraft:experience_bottle |
| stats | minecraft:spyglass | interface | minecraft:compass | editor | minecraft:feather |

### 1.3 Zone de contenu (à droite du sommaire, scissor + défilement comme aujourd'hui)

**En-tête de page**, dans cet ordre :
1. Le fil d'Ariane `§8<Chapitre>  ›  §7n / N`.
2. Le titre en Cinzel (~17 px affichés), en or.
3. Un séparateur : ligne or foncé, avec un losange or au centre.

Ensuite viennent les **blocs**, lus depuis le texte wslang de la page ligne par ligne. Les textes actuels s'affichent déjà mieux sans rien changer : les sous-titres et les puces sont reconnus automatiquement.

| Syntaxe dans `codex.<id>.body` | Rendu |
|---|---|
| ligne qui commence par `§6§l` (existant) | sous-titre en Cinzel or (~12,5 px), avec 6 px d'espace au-dessus |
| ligne qui commence par `§7• ` (existant) | puce : petit losange or + retrait suspendu de 8 px |
| `[tip]texte` | encadré « Astuce » : fond `0xFF0E2828`, bord `0xFF288C82`, barre turquoise à gauche, titre §b |
| `[warn]texte` | encadré « Attention » : même forme, en rouge (`0xFF2A1212` / `0xFF8C3A2E`) |
| `[key:V]` (dans une ligne) | touche dessinée : 10 × 10, fond `0xFF3C4050`, bord clair, lettre blanche |
| `[cmd:/ws banner]` ou un mot qui commence par `§e/` (existant) | pastille de commande : fond sombre, texte §e |
| `[item:minecraft:emerald]` (dans une ligne) | icône d'objet en 9 px, alignée sur le texte |
| `[img:wavesurvivor:textures/gui/codex/xxx.png]` | bandeau illustré sur toute la largeur (hauteur lue dans la texture) |
| `[row]Gauche\|Droite` (lignes consécutives) | tableau rayé en 2 colonnes : texte à gauche, valeur alignée à droite |
| `[widget:banners]` | les 8 étendards rendus avec `BannerArt` (design du joueur s'il en a un), noms en Cinzel dessous |
| `[widget:levels]` | frise des niveaux 1 à 10 de l'étendard (voir la maquette) |

- **Couleurs de la frise** (`[widget:levels]`) : trait = turquoise, passif = vert, kit = ambre, argent = gris argent, maîtrise = or.
- **Page `conquest_banners` d'exemple** (`B_codex.png`) : `[widget:banners]`, l'intro avec `[key:V]`, « Déblocage » en `[row]`, `[widget:levels]` puis un `[tip]`. Réécris son texte FR et EN avec ces balises.
- **Barre de défilement** : 3 px, piste `0xFF282C3C`, curseur or foncé.

### 1.4 Recherche

La recherche du Carnet (`index()`, `normalize()`, `runSearch()`) passe dans une classe partagée, `CodexSearch`.
- Le champ de recherche du Codex affiche les résultats dans la zone de contenu, à la place de la page : titre de la page et extrait, au même format que l'onglet Codex actuel du Carnet. Un clic ouvre la page ; Échap ou un champ vide rendent la page.
- Le 4e onglet du Carnet (« Codex ») ouvre directement le Codex, avec le curseur dans le champ de recherche.

---

## Partie 2 — Carnet du Survivant, style A

### 2.1 Cadre

- **Couverture** : `min(456, width-16)` × `min(320, height-40)`, centrée, abaissée de 12 px pour laisser la place aux onglets.
  - cuir : texture `gui/carnet/leather.png` répétée (32 × 32), bord `0xFF3A1E14` ;
  - **élastique** : bande verticale de 6 px `0xFF28160E`, à 12 px du bord droit.
- **Page** : texture `gui/carnet/paper.png` répétée (128 × 128), en retrait de 8 / 7 / 24 / 7 px.
  - Ajoute un léger assombrissement sur les 6 px du bord : 4 fills dégradés, alpha ~10 %.
- **Onglets en haut** = 4 rubans, à 24 px du bord gauche, espacés de 104, larges de 96.
  - Ordre et couleurs : Démarrage rouge `0x962828`, Objectifs bleu `0x3C5A96`, Ressources violet `0x6E3C96`, Codex or `0xB48C28`.
  - Hauteur : 17 px si l'onglet est actif, 14 sinon. Chaque ruban a son icône en 12 px et son texte en blanc.
- **Bouton « Cycle du Royaume »** : il quitte l'en-tête et devient un lien à l'encre rouge sur la page Démarrage « Le mode Kingdom », sous le lien vers le Codex.
- **Fermer** : avec Échap.

### 2.2 L'encre (le texte sur le papier ne prend jamais d'ombre)

Les codes § du texte prennent une couleur d'encre :

| § | Couleur | Usage |
|---|---|---|
| §7 | `0x4A3524` | texte courant |
| §f | `0x1E120A` | mots mis en avant |
| §6 | `0x8A2E12` | sous-titres |
| §e | `0x7A4A00` | commandes |
| §8 | `0x8A7658` | texte secondaire |
| §a | `0x2E6A1E` | réussi / coché |
| §c | `0x9A2418` | liens / encre rouge |
| §b | `0x1F5F66` | — |

Solution simple : une méthode `ink(String)` qui remplace les codes §x par des `Style.withColor(TextColor)`, puis `drawString(..., false)`.
- Titres : Cinzel couleur encre `0x1E120A`.
- Sous-titres : Cinzel `0x8A2E12`.

### 2.3 Onglet Démarrage (`A_carnet_demarrage.png`)

La page est coupée en deux par une ligne pointillée verticale (1 point sur 3, `0xFFAA8C64`).

- **À gauche, sur 118 px** : « Sommaire » en Cinzel rouge, puis les 7 étapes numérotées avec leur icône en 12 px.
  - Icônes : altar = ender_eye, blessings = grace_shard, renaissance = experience_bottle, shrine = seraph_shrine, kingdom = golden_helmet, conquest = conquest_seal, rift = rift_shard.
  - Étape courante : soulignée à l'encre rouge, avec un petit triangle rouge dans la marge.
- **À droite** :
  - l'icône en 16 px et le titre en Cinzel, avec un trait sous le titre ;
  - les paragraphes, chacun avec une puce carrée rouge de 3 × 3 ;
  - en bas, « » Voir dans le Codex » souligné à l'encre rouge, puis `◀ n / 7 ▶` pour passer d'une étape à l'autre.

### 2.4 Onglet Objectifs (`A_carnet_objectifs.png`)

- **Fond de page lignée** :
  - une ligne `0xFFC8B896` tous les 12 px ;
  - une marge rouge `0xFFD28C82` à 34 px du bord gauche de la page.
- **En haut** : « Objectifs » en Cinzel et le compteur `n / N` en §8, à droite.
- **Un objectif = 36 px** :
  - case de 9 × 9 dans la marge, dessinée à l'encre ;
  - coche verte à main levée (2 traits de 2 px) si l'objectif est fait ;
  - icône de l'objectif en 12 px, puis son nom. Fait : en §8 et barré d'un trait. Pas fait : en §f.
  - la description en §8 sur la ligne d'en dessous, coupée avec « … » ;
  - **récompenses à droite** : « n PR » en §6 (§8 si fait), puis les objets en icônes de 12 px avec leur quantité.
  - **progression**, seulement si le seuil est supérieur à 1 : barre de 56 × 4, contour encre, remplissage rouge `0x9A2418`.
- **Icône de chaque objectif** : ajoute un champ `icon` dans `CarnetConfig` / `CarnetObjectives`, avec ces valeurs par défaut :
  - link_altar = ender_eye, waves_5 = iron_sword, blessing = wavesurvivor:grace_shard, spend_pr = experience_bottle ;
  - relic = wavesurvivor:anneau_ancrage, win_horde = totem_of_undying, offering = wavesurvivor:votive_candle, kingdom = golden_helmet ;
  - conquest_fortress = wavesurvivor:conquest_seal, conquest_cashout = wavesurvivor:loot_compass, conquest_warlord = wither_skeleton_skull.

### 2.5 Onglet Ressources (`A_carnet_ressources.png`)

- **À gauche** : la même liste que le Démarrage, avec les 12 ressources et leurs icônes actuelles. Remplace `brewing_stand` par `blaze_powder` pour les réactifs.
- **À droite** :
  - l'icône en 16 px et le nom en Cinzel ;
  - les sous-titres en Cinzel rouge « Où le gagner » et « À quoi ça sert » ;
  - le texte à l'encre.

### 2.6 Textures fournies (posées)

- `assets/wavesurvivor/textures/gui/carnet/paper.png` (128 × 128, se répète sans raccord).
- `assets/wavesurvivor/textures/gui/carnet/leather.png` (32 × 32, se répète sans raccord).

Le Codex n'a besoin d'aucune nouvelle texture : son cadre se dessine en fills, et Cinzel et `BannerArt` existent déjà.

## Textes à ajouter (EN / FR)

- `codex.ch.basics|modes|rift|conquest|kingdom|items|world` :
  - EN : The basics / Game modes / The Rift / The Conquest / The Kingdom / Items & legacy / The world
  - FR : Les bases / Les modes / La Faille / La Conquête / Le Royaume / Objets & héritage / Le monde
- `codex.search.hint` : Search the Codex… / Rechercher dans le Codex…
- `codex.tip` : Tip / Astuce
- `codex.warn` : Careful / Attention
- `carnet.summary` : Contents / Sommaire
- `carnet.kingdom_cycle_link` : See the Kingdom cycle / Voir le cycle du Royaume

## Plus tard

Un bandeau illustré `[img:…]` en tête de chaque chapitre. Les visuels seront faits à part et posés dans `textures/gui/codex/`.
