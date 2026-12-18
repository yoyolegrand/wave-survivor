# Tests — Lot 3 : socle commun (trésor, catalogue des bâtiments, propriétaire des défenses)

Rien ne doit changer en jeu avec les fichiers livrés : ce lot prépare les Foyers.
Nouveau fichier : `config/wavesurvivor/buildings.json` (créé vide ; valeurs livrées dans `buildings.defaults.json`).

## Fichiers
- [ ] Au premier lancement : `buildings.json` contient `{ }`, `buildings.defaults.json` contient tous les prix.
- [ ] Log : `[Catalogue] 20 bâtiments chargés (×1.0 Kingdom, ×1.0 Foyers).`
- [ ] `/ws doctor` : aucun souci sur `buildings.json`.

## Non-régression Kingdom (prix livrés, rien de changé)
Boutique du Monolithe, comparer avec la 2.2.1 :
- [ ] Défenses : Archers 32, Mage 40, Sanctuaire 48, Baraquement 56, Glaneur 36, Atelier 44.
- [ ] Remparts 10 (×8), Porte 30, Brasier 40 + 20 Bois + 20 Pierre, Charge 20 (Bâtisseur), Boussole 64.
- [ ] Pièges : Pics 10, Feu 12, Givre 14, Explosif 16, Collet 12.
- [ ] Faille (Siège) : Catapulte 90, Baliste 70.
- [ ] Mairie niv. 2 → 5 : mêmes coûts qu'avant (24/64 Bois/64 Pierre ; 40/96/128/24 Fer ; 56/128 Bois/48 Fer/20 Essence ; 80/192 Pierre/48 Fer/40 Essence).
- [ ] Fiche d'une tour : niveau 2 (ex. Archers 48 ◆ + 24 Bois + 8 Fer), niveau 3 = 64 ◆ + 32 Pierre + 10 Essence pour chaque spécialisation.
- [ ] Réparation (Maj + clic droit) 4 ◆ ; « Tout réparer » : devis identique ; Renfort de rempart 4 ◆.
- [ ] Démontage : remboursement identique (50 % de l'achat + améliorations).
- [ ] Remises inchangées : Bâtisseur (−20 %, Architecte), Seigneur 2, Pierre de Fondation…
- [ ] Une partie complète : achats, améliorations, spécialisation, Assauts, fin de partie → toutes les défenses, pièges, portes et ruines retirées comme avant.
- [ ] **Sauvegarde / reprise Kingdom** : quitter en pleine partie, reprendre → défenses reposées avec niveau, spécialisation, ordre et PV ; trésor identique.
- [ ] Reprise d'une sauvegarde faite **avant** ce lot (si tu en as une) : les défenses reviennent.
- [ ] Siège de la Faille : ruines réparables comme avant.

## Réglages
- [ ] `buildings.json` : `{"buildings": {"archer_tower": {"cost": {"money": 50}}}}` puis `/ws reload` → boutique : Archers 50, achat débite 50.
- [ ] `{"kingdomCostMultiplier": 2}` + `/ws reload` → tous les prix doublés (boutique, fiche des tours, Mairie).
- [ ] Spécialisation à prix propre : `{"buildings": {"archer_tower": {"variantCosts": {"fire": {"essence": 20}}}}}` → Feu 64 ◆ + 32 Pierre + 20 Essence, Givre/Explosive inchangées.
- [ ] Valeur invalide (`"money": -5` ou `"money": "abc"`) → prix livré gardé + ligne `[Catalogue] … invalide` dans le log.
- [ ] Remettre `buildings.json` à `{ }` + `/ws reload` → prix d'origine.
- [ ] (Serveur dédié si possible) un client connecté voit les prix du serveur dans la boutique.
