# Tests — Lot 6c : soutien, économie, utilitaires

Écran Construire : catégories Soutien, Économie, Utilitaires. Au Kingdom, seules la Cloche d'alarme et la Bannière de garnison apparaissent (les autres : foyers seulement). Réglages dans `hearths.json` (production, plafond, Pierre de rappel, Autel) et `buildings.json` (prix, stats).

## Soutien
- [ ] **Infirmerie** (une) : mourir dans la zone → on réapparaît à l'infirmerie (message) ; Régénération I autour (II au niveau 2) ; niveau 3 : 4 cœurs d'absorption à la réapparition. Mourir hors de la zone → réapparition normale.
- [ ] **Cloche d'alarme** (une) : au début d'un assaut (ou d'un Assaut du Kingdom) → son de cloche, soldats vers le Cœur / Monolithe, Célérité 30 s, villageois proches cachés. Fiche › « Rappeler la garnison » → soldats à la cloche ; recharge 60 s.
- [ ] **Bannière de garnison** (deux) : à 12 blocs, armure +2 / +3 / +4 et dégâts +10 / +15 / +20 % (joueurs et soldats) ; s'en éloigner retire le bonus ; niveau 3 : Résistance I aux soldats.
- [ ] Ces bâtiments ne prennent pas d'emplacement de défense (maximum propre).

## Économie (foyers)
- [ ] Scierie / Carrière / Mine : au changement de jour, message « production du jour +40 Bois… » et la réserve augmente ; Vue d'ensemble › Production par jour (ressource + bâtiment).
- [ ] Absent plusieurs jours → la production des jours manqués arrive au retour (30 jours au plus), dans la limite du plafond.
- [ ] Pas de production pendant un assaut ni quand le foyer est pillé (« Arrêtée : le foyer est pillé »).
- [ ] Mine › spécialisation Filon : +1 Essence par jour.
- [ ] Entrepôt : plafond = 300 + 100 × niveau du foyer + 400 × niveaux d'Entrepôt (affiché dans la Réserve).
- [ ] Marché (un) : Réserve › ligne Marché, choisir la ressource donnée / reçue, +1 / +10 (3:1, puis 5:2 et 2:1 aux niveaux 2 / 3) ; village protégé : Monnaie par jour.
- [ ] Menace : +0,5 % par jour et par bâtiment d'économie (Vue d'ensemble › gain par jour).
- [ ] Deux au plus de chaque (Marché : un).

## Utilitaires (foyers)
- [ ] **Phare de rappel** : fiche › « Recevoir une Pierre de rappel ». La tenir 5 s → téléporté au phare (même depuis une autre dimension), −2 Essence, recharge 10 min. Un coup reçu interrompt. Refusée pendant une horde / Faille / Conquête / invasion, sans Essence, sans phare.
- [ ] **Autel de bénédiction** : fiche › choisir la bénédiction (1re gratuite, puis 2 Essence par changement). Au début d'un assaut, les membres dans la zone la reçoivent ; elle disparaît à la fin.

## Sanctuaire au foyer
- [ ] Hors assaut, il remonte les PV du Cœur ; pendant un assaut aussi (la barre remonte).

## Non-régression
- [ ] Kingdom : Cloche et Bannière posables ; un objet Scierie posé à la main dans le claim est refusé (« foyers seulement »).
- [ ] Défenses existantes et 6b inchangées.
