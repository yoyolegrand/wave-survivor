# Tests — Lot 6a : écran Construire (bâtiments existants)

## Ouverture
- [ ] Kingdom : boutique du Monolithe › onglet **Défense** → l'écran Construire s'ouvre (✕ revient à la boutique). Les autres onglets (Améliorations, Mairie, Rôles) ne changent pas.
- [ ] Foyer : écran du Cœur › **Construire** → l'écran Construire (titre = nom du foyer).
- [ ] En-tête : les 5 ressources (mêmes icônes et couleurs que le panneau du trésor et la fiche de défense).

## Cartes
- [ ] Catégories avec leur nombre : Défense (archers, mage ; engins de la Faille grisés hors Faille), Murs & pièges (remparts ×8, porte au Kingdom, 5 pièges), Soutien (sanctuaire, caserne, atelier), Économie (Glaneur), Utilitaires (Brasier, charge — grisée hors Bâtisseur —, boussole ; vide au foyer).
- [ ] Coût réel (remise du Bâtisseur / Seigneur 2 au Kingdom ; prix du foyer au foyer), en rouge si insuffisant ; « ×N » posés ; carte grisée avec la raison (« maximum atteint », « foyer niveau 2 requis »…).
- [ ] Pastille verte « nouveau » : aucune au premier lancement (bâtiments déjà connus).
- [ ] Détail : grande icône, description, tableau des niveaux (Dégâts, Portée, Cadence, PV…), spécialisations, bouton Construire → placer (défenses) ou Acheter (objets).
- [ ] Acheter un objet (rempart, piège, porte…) → dans l'inventaire, payé comme avant.
- [ ] Molette sur la grille et sur la liste : défilement. Lisible en échelle d'interface 2 à 4.

## Hologramme
- [ ] Construire → placer : l'écran se ferme ; contour du bâtiment (et de son corps) qui suit le regard jusqu'à 24 blocs ; cercle de portée au sol (archers 24, mage 10, sanctuaire 16, Glaneur 16).
- [ ] Vert si possible ; rouge avec la raison : place occupée, fondations instables, inaccessible, hors de la zone (claim / zone du foyer).
- [ ] Clic gauche : posé, payé à ce moment (trésor ou réserve) ; refus serveur → message, l'hologramme reste.
- [ ] Clic droit ou Échap : annulé (Échap n'ouvre pas le menu).
- [ ] Au Kingdom : limite d'archers respectée ; la tour posée a ses PV, tire, a sa fiche.

## Déjà construits
- [ ] Liste : icône, nom, niveau, barre de PV ; clic sur le nom → fiche de la défense.
- [ ] Réparer (coût) sur une défense abîmée ; Tout réparer → « Confirmer ? (coût) » puis réparation.
- [ ] ⇄ Déplacer : la défense disparaît, hologramme ; posée ailleurs avec son niveau, sa spécialisation et son ordre (caserne). Annuler → elle revient à sa place. Pas pendant un Assaut / un assaut du foyer.

## Murs & pièges au foyer
- [ ] Remparts posés dans la zone : suivis (un sapeur / bélier peut les casser, restaurés en entier ensuite).
- [ ] Piège déclenché dans la zone → disparaît, compte « à réarmer » ; Murs & pièges : bouton « Réarmer N piège(s) (X Pierre) » → reposés.
- [ ] Réglages du Cœur : « Réarmer les pièges après chaque assaut » → réarmés à la fin de l'assaut si la réserve suffit.

## Non-régression
- [ ] Kingdom : poser une tour à la main (objet) marche toujours ; boutique (Améliorations, Mairie) ; une partie complète.
