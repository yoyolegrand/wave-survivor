# Tests — Lot 6d : retours de test 6a / 6b / 6c

## Corrections
- [ ] Pose : **clic droit** pose le bâtiment, **clic gauche** ou Échap annule (le clic gauche ne détruit plus rien). Texte d'aide à jour.
- [ ] Construire › bouton **← Retour** : ramène au Cœur du foyer (ou à la boutique du Monolithe) ; ✕ ferme tout.
- [ ] Tableau des niveaux (Cloche, Autel, Marché…) : plus de texte qui se chevauche, ✔ pour « oui / à l'alerte ».
- [ ] Bâtiments 2×2 (Mortier, Arcane, Tour de guet, Infirmerie, Mine, Carrière, Scierie, Entrepôt, Marché, Baliste, Flammes) : socle plein, plus de trou en dessous.
- [ ] Herse : se tourne face au joueur ; collée à une autre, prend le même sens ; empilée, seul le bloc du haut a la poutre ; ouverte, la grille remonte.
- [ ] Plan du Cœur : seulement les cercles du Sanctuaire, de la Tour de guet, de l'Infirmerie et de la Bannière ; zoom molette ou + / −.
- [ ] Dans la zone de son foyer : panneau des ressources en haut à droite (pas dans le Kingdom).
- [ ] Entrepôt dans **Utilitaires** ; il n'augmente plus la menace.
- [ ] Réserve : **300 + 200 par niveau du foyer** + 400 par niveau d'Entrepôt (niveau 1 : 500).

## Marché
- [ ] Fiche du Marché › « Ouvrir le marché » → écran d'échange ; Cœur › Réserve › « Marché… » → même écran, avec ← Retour vers la Réserve.
- [ ] Choisir ce qu'on donne / reçoit (icônes + quantités), quantité −10 / − / + / +10 / Max (molette aussi, Maj = ×10), aperçu « tu donnes X → tu reçois Y », taux affiché.
- [ ] Échanger : la réserve change à l'écran tout de suite ; refus si pas assez ou réserve pleine (message en rouge, bouton grisé).

## Spécialisations (niveau 3) — à vérifier une par une
- [ ] **Baliste** : Enflammés (feu) · Chaîne (rebonds) · **Perce-armure** (+50 % sur boss, siège, 150 PV et plus ; étincelles).
- [ ] **Mortier** : Incendiaire · Mitraille · **Sismique** (monstres projetés en l'air puis bloqués 1 s, éclats de terre).
- [ ] **Tour de flammes** : Flamme bleue · **Napalm** (flaques de feu 3 s) · **Lance-flammes** (jet étroit, portée +4, 4,5 dégâts). L'ancienne Fumée a disparu.
- [ ] **Tour de guet** : Vigie (entrées de l'assaut sur le plan) · **Signal** (à l'alerte : Force + Célérité 30 s, feu d'artifice) · **Œil de faucon** (+30 % de portée).
- [ ] **Cloche d'alarme** : **Tocsin** (à l'alerte, +10 s, +30 s et à chaque rappel : monstres à 24 blocs ralentis + surbrillance) · **Ralliement** (soldats +8 PV max 10 min) · **Rappel rapide** (20 s, téléportation).
- [ ] **Bannière de garnison** : **Bastion** (Résistance aux joueurs aussi) · **Furie** (+30 % dégâts, sans armure) · **Étendard de soin** (Régénération I). La couleur de la bannière change.
- [ ] **Infirmerie** : **Hôpital** (12 blocs) · **Apothicaire** (Force + Célérité à la réapparition) · **Triage** (répare les défenses à 12 blocs).
- [ ] **Scierie** : Rendement (+30 %) · **Charpenterie** (réparations −25 %) · **Sève** (+1 Essence/jour). **Carrière** : Rendement · **Maçonnerie** (Cœur +100 PV) · **Géode** (+1 Essence/jour).
- [ ] **Mine** : Filon (+1 Essence) · **Galeries profondes** (+30 % Fer) · **Fonderie** (+8 Monnaie/jour).
- [ ] **Entrepôt** : **Silo** (+50 % de capacité) · **Coffre-fort** (pillage −10 %) · **Logistique** (retrait sans perte, la Réserve affiche 0 %).
- [ ] **Marché** : **Comptoir** (taux 1,5:1) · **Caravane** (+15 Monnaie/jour sans village) · **Négoce** (production au-delà du plafond vendue 4 pour 1).
- [ ] **Phare de rappel** : **Balise** (recharge 5 min) · **Portail** (sans Essence) · **Escorte** (membres à 8 blocs emmenés).
- [ ] **Autel de bénédiction** : **Ferveur** (version Épique) · **Double grâce** (2 bénédictions) · **Persistance** (reste 5 min après l'assaut, message).
- [ ] Ancienne sauvegarde avec « Maître d'œuvre » (niveau 3 sans choix) : le bâtiment reste niveau 3, sans bonus de spécialisation.

## Visuels de niveau
- [ ] Pour chaque nouveau bâtiment, comparer niveaux 1 / 2 / 3 : le niveau 2 ajoute des pièces (parapet, sacs de sable, cage, croisillons, auvent, grue, abri, lanternes, appentis, bornes, bougies…), le niveau 3 de l'or et de la lumière (braseros, couronne, roue à aubes, chevalement, lanterneau, arche…).
- [ ] Infirmerie redessinée (maison blanche, croix rouge, toit rouge ; annexe à croix lumineuse au niveau 3).
- [ ] Cloche d'alarme : vrai beffroi (4 poteaux, toit, cloche qui se balance, corde) ; la barre de PV ne la traverse plus.
- [ ] Marché redessiné (comptoir, auvent incliné rayé, marchandises ; balance dorée au niveau 3).
- [ ] Emblème de spécialisation au-dessus de chaque bâtiment de niveau 3 (bloc qui tourne sous la barre de PV).

## 2e retour (6d bis)
- [ ] Fiche du Marché › « Ouvrir le marché » : l'écran s'ouvre bien (la fiche ne le remplace plus).
- [ ] Marché › onglet **Offres du jour** : 1 / 2 / 3 offres selon le niveau (+1 avec Comptoir), tirées des échanges des villageois (essayer avec un mod qui ajoute des échanges) ; mêmes offres pour tous les membres, nouvelles le lendemain ; émeraudes prises / rendues dans la Monnaie de la réserve, autres objets dans l'inventaire ; compteur « Encore N aujourd'hui », offre épuisée grisée.
- [ ] Construire : le bouton ← Retour ne recouvre plus les ressources.
- [ ] Tous les bâtiments 2.3 posés **au sol** (un bloc plus bas) : plus rien ne flotte (Marché, Phare, porche de l'Infirmerie, Autel…) ; le bloc posé est invisible, caché dans la structure.
- [ ] **Baliste** refaite : affût sur plateau tournant, arbrier incliné, bras recourbés, corde tendue, carreau, treuil (bois / fer / or selon le niveau).
- [ ] **Infirmerie** en 3×3 (plus grande, porche couvert, clocheton au niveau 3). Une infirmerie déjà posée : la déplacer (Construire › Déplacer) pour que son emprise soit refaite.
- [ ] Cloche : corde plus courte.
- [ ] **Bannière de garnison** = point de ralliement de la garnison : aura pour les **soldats** seulement (joueurs avec Bastion), Célérité aux soldats, soldats des Baraquements à 16 blocs qui reviennent 20 / 30 / 40 % plus vite ; râtelier d'armes et boucliers au pied.
- [ ] **Tour arcanique** avec Iron's Spells : boule de feu, éclair et stalactite partent bien vers la cible (plus de foudre sur la tour).
- [ ] Fiche d'un bâtiment d'économie : « Production par jour : +27 Pierre, +1 Essence » (tout ce qu'il produit). Marché : taux et nombre d'offres. Autel : bénédiction donnée.
- [ ] **Autel** : niveau 1 = bénédiction Commune, niveaux 2-3 = Rare, Ferveur = Épique ; le message de « Choisir / changer » annonce la bonne version.
- [ ] **Pierre de rappel** : barre de progression sous le viseur pendant les 5 s, avec le temps restant.

## Textures PixelLab (2 déc.)
- [ ] Écran Construire + inventaire : les 20 icônes de bâtiments (32×32), Cœur du foyer, Pierre de rappel, Lettre de défi, Cor de ralliement, Bâton de tracé, Charge de démolition.
- [ ] Fiole d'alchimiste : verre et bouchon non teintés, liquide de la couleur de l'effet.
- [ ] Boussole du Royaume : image fixe (l'aiguille ne pointe plus la cible ; voir avec Claude Code si on veut la garder animée).
- [ ] Cœur du foyer (bloc) ; herse (grille continue en hauteur et en largeur, traverse) ; pieux.
- [ ] Rendus : auvent du Marché (rayé, or au niveau 3) et caisses ; Infirmerie (murs, tuiles, panneau à croix, toile du porche et des lits) ; cloche en bronze puis dorée ; sacs de sable et fût de bronze du Mortier ; bois de la Baliste ; bannière de garnison (rouge / bleue / noire / verte selon la spécialisation, queue d'aronde) ; pierres runiques de la Tour arcanique avec la rune lumineuse.
- [ ] Vestiges d'un bâtiment détruit : toujours dessinés (blocs vanilla abîmés).

## Cycle jour / nuit et production (correctif)
- [ ] Monde déjà bloqué : `/gamerule doDaylightCycle true` une fois (le correctif ne peut pas deviner l'ancien état).
- [ ] Le temps passe ; dormir fait passer la nuit ; quelques secondes après le réveil : message « production du jour » et réserve augmentée.
- [ ] Lancer un Kingdom, **quitter le jeu en pleine partie**, relancer le monde (sans reprendre la partie) : le temps passe de nouveau (log `[Règles] doDaylightCycle remis à true`). keepInventory revient aussi à sa valeur d'avant.
- [ ] Horde avec le mutateur Nuit éternelle, quitter en pleine partie : même chose.
