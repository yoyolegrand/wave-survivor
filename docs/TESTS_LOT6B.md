# Tests — Lot 6b : nouvelles défenses, Herse, Pieux

Toutes s'achètent dans l'écran Construire (catégorie Défense / Murs & pièges), au Kingdom et au foyer. Prix dans `buildings.json`.

## Achat et pose
- [ ] Défense : Baliste, Mortier, Tour de flammes, Tour de guet, Tour arcanique, avec leur coût en plusieurs ressources (rouge si insuffisant), leur tableau de niveaux et leurs spécialisations ; pastille « nouveau » au premier coup d'œil.
- [ ] Hologramme : emprise 2×2, cercle de portée (baliste 40, mortier 36, flammes 8, guet 16, arcanique 28).
- [ ] Tour arcanique : grisée tant que le foyer < niveau 4 (Mairie < 4 au Kingdom). Tour de guet : une seule (grisée ensuite).
- [ ] Au foyer, elles prennent un emplacement de défense. Au Kingdom, payées avec le trésor (Monnaie avec remise + autres ressources).
- [ ] Modèles 3D (blocs assemblés) : baliste qui pivote, mortier, colonne de feu, tour de guet avec longue-vue, cristal arcanique qui tourne ; emblème de spécialisation au niveau 3 ; barre de PV.

## Comportements
- [ ] Baliste : un carreau toutes les 3 / 2,5 / 2 s qui traverse plusieurs monstres ; Enflammés : les cibles brûlent ; Chaîne : étincelles et dégâts sur 3 voisins.
- [ ] Mortier : marque rouge au sol, impact 1 s plus tard (dégâts de zone, aucun bloc cassé) ; jamais sur un monstre à moins de 12 blocs ; Incendiaire (feu) / Mitraille (Lenteur).
- [ ] Tour de flammes : cône de flammes 2 fois par seconde vers le monstre le plus proche ; Flamme bleue (flammes bleues, touche les monstres du Nether à moitié) ; Fumée (Cécité).
- [ ] Tour de guet : tours à 16 blocs → portée +10 % (+15 / +20 % aux niveaux 2 / 3) ; niveau 2 : monstres en surbrillance à 32 blocs.
- [ ] Tour de guet au foyer : rumeur dès 65 % ; Vue d'ensemble « l'assaut annoncé sera … » ; niveau 3 (Vigie) : losanges rouges des entrées sur le plan, et l'assaut arrive bien par là.
- [ ] Tour arcanique SANS Iron's : rayon magique (feu / éclair / givre selon la spécialisation), 16 / 22 / 30 dégâts.
- [ ] Tour arcanique AVEC Iron's : le sort choisi part de la tour (boule de feu, éclair, stalactite) ; démonter la tour ne laisse rien derrière (lanceur invisible retiré).
- [ ] Toutes tirent pendant les assauts du foyer et au Kingdom ; hors service à 0 PV au foyer.

## Herse et Pieux
- [ ] Herse : achat ×3 ; posée en colonne, clic droit → toute la herse s'ouvre / se ferme ; au foyer, un non-membre ne peut pas.
- [ ] Alerte : herses fermées au début d'un assaut de foyer / d'un Assaut du Kingdom, rouvertes à la fin (Calme).
- [ ] Les monstres doivent la casser (comme un mur) ; au foyer, restaurée après l'assaut.
- [ ] Pieux : un objet = 3×3 pieux ; les monstres ralentis et blessés (1 / s), jamais les joueurs ni les soldats ; s'usent puis se réparent seuls.

## Non-régression
- [ ] Défenses d'origine (archers, mage…) : mêmes prix, mêmes tirs ; la Tour de guet augmente leur portée.
- [ ] Une partie Kingdom complète.
