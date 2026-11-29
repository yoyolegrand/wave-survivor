# Refonte visuelle — Autel de Renaissance (style « Atlas violet étoilé »)

Validé par Yoann le 24/11/2026. C'est la même famille que le Codex (style B), en violet. La logique serveur, les paquets et les règles ne changent pas : seul l'habillage de `RenaissanceScreen` (et de `VocationsScreen` quand on l'ouvre depuis l'autel) est refait. Une seule exception : les stats du Corps quittent la Boutique (§6).

Maquettes (écran 1920 × 1080, échelle d'interface 3), toutes dans ce dossier :
- `R_avant.png` : l'onglet Héritage actuel, reconstitué d'après le code ;
- `R_final_sacrifice.png`, `R_tab_boutique.png`, `R_tab_forge.png`, `R_final_heritage.png`, `R_tab_faille.png`, `R_tab_vocations.png`, `R_tab_vocations_arbre.png`.

Le code Python des maquettes est dans `reference/` (`renais*.py`). Il donne toutes les cotes en pixels d'interface (GUI).

Les valeurs affichées dans les maquettes (prix, rangs, quantités, raretés) sont des exemples : en jeu, on garde les vraies données.

## 1. Cadre commun

- **Panneau** : `min(592, width-16)` × `min(336, height-16)`, centré.
- **Cadre** :
  - fond `0xF5100A1A` ;
  - bord clair `0xFFD2AAFF` à 1 px, deuxième bord à 3 px (× 0,45) ;
  - losanges aux coins (même fonction que le cadre du Codex, couleur violette).
- **En-tête** (hauteur 24, fond `0xFF1E122E`, ligne `0xFFA855F7` en dessous) :
  - `minecraft:nether_star` et « AUTEL DE RENAISSANCE » en Cinzel `0xFFD2AAFF` ;
  - à droite, une pastille PR (fond `0xFF2C1442`, bord violet, `experience_bottle` en 14 px, « 85 PR » en §d) et le bouton ✕.
  - Le bouton OP « Configuration » reste en dehors du panneau, comme aujourd'hui.
- **Navigation à gauche** (colonne de 100 px, fond `0xFF0C0814`) : 6 entrées de 24 px, chacune avec une icône d'objet en 16 px et son nom en Cinzel.
  - Ordre et icônes : Sacrifice = bone, Boutique = gold_ingot, Forge = iron_ingot, Héritage = wheat_seeds (ou une pousse du mod), Faille = wavesurvivor:rift_shard, Vocations = enchanted_book.
  - Entrée active : fond `0xFF3C1E5A` et barre `0xFFD2AAFF` de 2 px à gauche.
  - Les boutons vanilla d'onglets disparaissent.
- **Médaillon de rang**, toujours visible en bas de la colonne :
  - anneau de progression (rayon 22, épaisseur 3) : piste `0xFF3C2C56`, arc `0xFFD2AAFF` proportionnel à `investi / seuil du rang suivant` ;
  - disque `0xFF28143C` à contour or `0xFFE9C25A` ;
  - chiffre romain du rang en Cinzel or ;
  - en dessous, le titre (Renaissant, Ressuscité…) en Cinzel or, puis « 140/200 PR » en §7.
- **Zone de contenu** :
  - titre de l'onglet en Cinzel (~15) `0xFFD2AAFF` ;
  - une phrase d'aide en §7 ;
  - puis le contenu de l'onglet.
- **Ciel étoilé** (Héritage, Faille, arbre des Vocations) : fond `0xFF0A0614` et ~110 points fixes, tirés une fois avec une graine stable, de luminosité 80 à 200.
- **États communs** des nœuds, talents et paliers :

| État | Rendu |
|---|---|
| acquis | halo violet (deux disques, alpha 35 puis 70) + point `0xFFE8D6FF` à contour `0xFFD2AAFF` ; nom en §f |
| prochain achetable | cercle or `0xFFE9C25A` + point or ; nom en §e |
| verrouillé | petit point `0xFF2C263C` à contour `0xFF544A6C` ; nom en §8 |
| lien entre deux nœuds acquis | violet `0xFFA855F7` ; sinon `0xFF362C4C` |

- **Encadré de détail** (en bas de l'Héritage, de la Faille et de l'arbre des Vocations) : il montre le nœud survolé, ou à défaut le prochain achetable.
  - hauteur 34, fond `0xFF1E122E`, bord et barre gauche or si le nœud est achetable (violet sinon) ;
  - « Nom court · Branche » en Cinzel, la description complète en §f ;
  - le bouton d'achat à droite.
  - Il remplace les infobulles, qui restent en secours.
- **Boutons** (dessinés en fills, plus de boutons vanilla) :
  - achat en PR : fond `0xFF46226A`, bord violet clair, texte §f ;
  - achat « or » (prochain nœud, amélioration) : fond `0xFF46340E`, bord or, texte §e ;
  - inactif : fond `0xFF1E1828`, bord `0xFF463C5A`, texte §8.

## 2. Sacrifice (`R_final_sacrifice.png`)

- **Grille d'inventaire en cases de 24** : 3 rangées, puis la barre rapide décalée de 6 px.
  - contour de chaque case : couleur de la rareté ;
  - case sélectionnée : fond `0xFF461E6E`, contour extérieur `0xFFD2AAFF`, quantité sélectionnée en §d ;
  - objet non sacrifiable : voile `0x96080410` par-dessus l'objet.
- **Sous la grille** : la légende des raretés (petit carré de couleur + nom), puis « Assombri : non sacrifiable » et « Armure et main secondaire : jamais prises ».
- **Panneau « Offrande » à droite** :
  - une ligne par rareté sélectionnée : carré de couleur, « n× Rareté », « +x PR » en §d à droite ;
  - dessous, le taux (`r.rateLabel()`) et « k non utilisés » en §8 ;
  - un séparateur, puis « Total » et « +17 PR » en Cinzel ;
  - les boutons Tout / Vider ;
  - un grand bouton « Sacrifier · n PR » (fond `0xFF501E78`), et en dessous « Deuxième clic pour confirmer » en §8. Une fois armé, le bouton passe en rouge : « Confirmer ? ».

## 3. Boutique (`R_tab_boutique.png`)

- **Sous-titre « Compétences »** (Cinzel + ligne) : une carte pour le point de compétence, avec l'icône, le nom, une phrase et « Acheter · n PR ». Elle n'apparaît que si l'arbre de compétences est disponible.
- **Sous-titre « Reliques exclusives »** : grille de cartes en 3 colonnes, de 56 de haut.
  - Contenu : icône dans un cadre 24 × 24, nom, « achetées n/max » en §8, bouton « Acheter · n PR » (inactif si les PR manquent).
  - Une fois le maximum atteint, la carte passe en vert (fond `0xFF121E16`, bord `0xFF3C7846`), avec « ✔ acquise » et « Dans ta collection ».
- La grille défile à la molette.
- **Mode édition (OP)** : les boutons ✎ et ✖ viennent sur la carte, en haut à droite, et la carte « + Ajouter une relique » se place en fin de grille.

## 4. Forge (`R_tab_forge.png`)

- **Sélecteur segmenté** à la place des sous-onglets : ▲ Améliorer / ✦ Fusionner / Armure de la Faille (/ Équipement sans Curios).
- **À droite, la pastille « Poussières → Éclat n/48 »** : c'est le bouton de conversion (actif quand il y en a 48).
- **Améliorer** : une carte de 34 de haut par relique.
  - icône dans un cadre, nom ;
  - 4 cases de niveau I à IV : or si le niveau est atteint (meilleure copie), gris sinon ;
  - « copies : I×2  II×1 » en §8 / §7 ;
  - à droite, le bouton or « ▲ Niv. III · 20 PR » (« + 2 Éclats » si besoin), « Doublon requis » inactif, ou « Niveau max » en §6.
- **Fusionner** : même carte, avec A + B → résultat en 3 icônes, ✔ / ✘ sous A et B, et le bouton « Fusion · n PR ».
- **Armure de la Faille** : même carte, avec la pièce, son palier, la liste des coûts (vert si on les a, rouge sinon) et le bouton « Améliorer (III) ».

## 5. Héritage (`R_final_heritage.png`)

- **En haut** : le titre « Héritage », la phrase d'aide, et à droite le **bouton Renaître** (120 × 22, icône `blaze_powder`).
  - Pas encore possible : il est gris, avec « encore n PR » ou « gagne une horde » sur la 2e ligne.
  - Possible : il est or. Il reste sur deux clics.
  - L'infobulle actuelle « heritage.rebirth_tip » est gardée.
- **3 colonnes de branches sur ciel étoilé** : icône (Survivant = totem_of_undying, Marchand = emerald, Seigneur = golden_helmet), nom en Cinzel, « n/9 » en §8, séparées par des pointillés.
  - **9 nœuds par branche, espacés de 20 px**, en zigzag léger (un nœud sur deux décalé de 4 px), chacun avec son **nom court** à droite.
  - Les noms courts sont des clés nouvelles, voir §8.
  - Clic sur le prochain nœud = achat. Les boutons « Débloquer · n PR » sous les colonnes disparaissent : l'achat passe par l'encadré de détail ou par le clic.
- **4e colonne « Corps »** : une ligne de 23 par stat.
  - icône en 12 px, nom dans sa couleur ;
  - 10 crans (4 × 3 px, espacés de 6 ; violet clair si acquis, `0xFF282236` sinon) ;
  - un bouton « + » de 10 × 10 qui achète +1 niveau (infobulle : bonus actuel, coût, « permanent »).
- **Encadré de détail** en bas (§1).

## 6. Boutique et Corps : plus de doublon

Les stats permanentes ne s'achètent plus que dans l'Héritage (colonne Corps). La section « Stats permanentes » est retirée de la Boutique. La logique d'achat (`RenaissanceBuyPacket` « stat:… ») ne change pas.

## 7. Faille (`R_tab_faille.png`)

- **3 pastilles de chiffres** : Titans vaincus (`wavesurvivor:trophee_titan`), Podiums (gold_ingot), Marques du Titan (`wavesurvivor:sceau_titan`). Libellé en §8, valeur en §d.
- **Panthéon** : 3 cartes de titres.
  - obtenu : fond `0xFF32184F`, bord violet clair, petit ciel étoilé ; nom en Cinzel or, « Titan en X ou plus » et l'aura en §d ;
  - pas obtenu : tout en gris.
- **Héritage de la Faille** : une bande de ciel avec les 5 nœuds reliés horizontalement, les noms en dessous ou au-dessus en alternance.
  - L'encadré de détail porte le bouton « Débloquer · n Marques ».
  - Le rappel des Marques (`rift.legacy.marks_hint`) est en §8 sous l'encadré.

## 8. Vocations (`R_tab_vocations.png`, `R_tab_vocations_arbre.png`)

**Liste** : les 9 métiers en cartes (3 × 3, hauteur 80).
- icône dans un anneau de maîtrise (arc = maîtrise / 20) ;
- nom en Cinzel, « Maîtrise n/20 » ;
- badge or « ★ n » s'il reste des points ;
- barre de maîtrise, « Ultime : X » en §d (ou « non débloqué » en §8), « n point(s) dépensé(s) ».
- Clic = arbre du métier.

**Arbre** : dans le même panneau, l'onglet Vocations reste actif.
- titre = nom du métier, sous-titre = maîtrise, points et dépensés ;
- « ◀ Retour » à droite ;
- les branches en constellations verticales sur ciel étoilé : les nœuds sont les talents, avec des crans de rang sous le nom ;
- en bas, les ultimes en 2 cartes au choix (l'ultime choisi a un bord or), la règle « un seul au choix » et le bouton de réinitialisation.
- Les écrans des Vocations ouverts hors de l'autel (lecture seule, depuis la partie) peuvent garder le même rendu, sans les boutons.

## 9. Textes à ajouter (EN / FR)

`altar.renaissance.title` : RENAISSANCE ALTAR / AUTEL DE RENAISSANCE

Phrases d'aide `altar.help.<onglet>` :

| Onglet | EN | FR |
|---|---|---|
| sacrifice | Offer your items to the altar for RP. Click: all · right-click: 1. | Offre tes objets à l'autel contre des PR. Clic : tout · clic droit : 1. |
| shop | Spend your RP on skills and exclusive relics. | Dépense tes PR en compétences et en reliques exclusives. |
| forge | Upgrade your relics with a duplicate, fuse them, reinforce your armor. | Améliore tes reliques avec un doublon, fusionne-les, renforce ton armure. |
| heritage | Permanent bonuses, reset on each Rebirth. | Bonus permanents, remis à zéro à chaque Renaissance. |
| rift | Titan slayers' pantheon · legacy paid in Titan Marks. | Panthéon des tueurs de Titans · héritage payé en Marques du Titan. |
| vocations | Grow with every Kingdom trade. Click a trade to open its tree. | Progresse avec chaque métier du mode Kingdom. Clique sur un métier pour son arbre. |

Autres textes :

| Clé | EN | FR |
|---|---|---|
| `altar.offering` | Offering | Offrande |
| `altar.total` | Total | Total |
| `altar.second_click` | Click again to confirm | Deuxième clic pour confirmer |
| `altar.relics_exclusive` | Exclusive relics | Reliques exclusives |
| `altar.in_collection` | In your collection | Dans ta collection |
| `altar.bought` | bought {0} | achetées {0} |
| `altar.rebirth_need_pr` | {0} RP to go | encore {0} PR |
| `altar.rebirth_need_win` | win a horde | gagne une horde |
| `altar.dust` | Dust → Shard | Poussières → Éclat |
| `altar.unlock_marks` | Unlock · {0} Marks | Débloquer · {0} Marques |

**Noms courts des nœuds**, `heritage.<branche>.<n>.short` :

| n | survivor (EN / FR) | merchant (EN / FR) | lord (EN / FR) |
|---|---|---|---|
| 1 | Opening Shield / Bouclier d'entrée | Starting Purse / Bourse de départ | Royal Treasury / Trésor royal |
| 2 | Second Wind / Second souffle | Haggling / Marchandage | Eager Masons / Maçons zélés |
| 3 | Swift Return / Retour rapide | Free Keys / Clés offertes | King's Choice / Choix du roi |
| 4 | Reflex Guard / Garde réflexe | Good Returns / Bon rendement | Sturdy Monolith / Monolithe solide |
| 5 | Last Bastion / Dernier rempart | Lucky Key / Clé chanceuse | Quiet Start / Début paisible |
| 6 | Lucrative Rush / Rush lucratif | Ruin Shards / Éclats des ruines | Mentor / Mentor |
| 7 | Extra Life / Vie de rab | Friendly Forge / Forge amicale | Calm Harvest / Récoltes du Calme |
| 8 | Free Reroll / Relance offerte | Profitable Challenge / Défi rentable | Repairs / Réparations |
| 9 | Rare Cards / Cartes rares | Double Loot / Butin double | Living Monolith / Monolithe vivace |

Les noms courts de la Faille existent déjà (`rift.legacy.node.n`).

## 10. Ensuite

L'autel de horde sera refait dans le même style, une fois celui-ci en place.
