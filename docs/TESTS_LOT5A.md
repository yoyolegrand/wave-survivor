# Tests — Lot 5a : les Foyers (sans assaut)

Réglages : `config/wavesurvivor/hearths.json` (vide ; valeurs livrées dans `hearths.defaults.json`).
Outils op : `/ws hearth list`, `/ws hearth info` (ouvre l'écran du foyer le plus proche), `/ws hearth threat <0-100>`, `/ws hearth xp <n>`.

## Cœur du foyer
- [ ] Recette : cloche (haut), émeraude – bloc de fer – émeraude, lit (bas) → Cœur du foyer (texture, lumière).
- [ ] Le poser → « Foyer fondé : Foyer de <toi> (zone de 24 blocs) » ; près d'une cloche (≤ 32 blocs) : message « protège le village voisin ».
- [ ] Deuxième Cœur trop près → refusé, objet rendu. 4e foyer → refusé (« déjà 3 foyers »).
- [ ] Un autre joueur (non invité) ne peut ni ouvrir l'écran ni casser le Cœur. Une explosion ne le détruit pas ; un piston ne le pousse pas.
- [ ] Casser le Cœur (pioche) → la réserve tombe en objets, les défenses sont démontées (moitié remboursée, rendue avec la réserve), le Cœur revient en objet.

## Écran du Cœur
- [ ] En-tête : nom, ressources de la réserve (mêmes icônes et couleurs que le Kingdom), ✕.
- [ ] **Vue d'ensemble** : plan vu de dessus (zone, Cœur, défenses avec leurs portées), menace (barre, % par jour, réduction des défenses), rumeur / attaque imminente / trêve, production (vide), derniers assauts (vide), niveau et XP, équipe, boutons Trêve et Tout réparer.
- [ ] **Construire** : 6 défenses avec leur prix (Caserne grisée : Garnison plus tard) ; « Acheter » prend dans la réserve et donne l'objet.
- [ ] **Réserve** : déposer une pile (bouton par objet) ou tout ; planches 4 pour 1 ; plafond 600 par ressource (« réserve pleine ») ; retirer −1 / −10 / −64 rend des objets avec 20 % de perte.
- [ ] **Garnison** : texte d'attente.
- [ ] **Améliorations** : niveau actuel, niveau suivant (rayon, défenses, garnison, ce que ça débloque), XP requise, coût ; `/ws hearth xp 500` puis Passer au niveau 2 → zone 32, 4 défenses.
- [ ] **Réglages** : renommer (propriétaire), interrupteurs (attaques si connecté / la nuit / zone en particules), Trêve, inviter un joueur par son nom, le retirer. Un invité peut ouvrir l'écran, déposer, acheter, mais pas renommer ni inviter.
- [ ] Afficher la zone → cercle de particules dorées au sol (pour les membres proches).

## Défenses du foyer
- [ ] Poser une tour achetée dans la zone → corps physique, elle tire sur les zombies / squelettes la nuit (sans partie lancée).
- [ ] Au-delà des emplacements (2 au niveau 1) → refusée, objet rendu. Glaneurs : 2 au plus, hors emplacements. Caserne → refusée.
- [ ] Hors de la zone (et hors Kingdom) → bloc inerte comme avant.
- [ ] Clic droit sur la tour → fiche : niveau 2 demande « Foyer niveau 2 », se paie avec la réserve ; spécialisation au niveau 3 du foyer ; démontage → moitié remboursée dans la réserve.
- [ ] Glaneur : ramasse les objets, stockage ouvrable ; Atelier : fonctionne.
- [ ] Quitter / relancer le monde → les défenses du foyer tirent toujours, avec leur niveau et leur spécialisation.
- [ ] Défense dans un chunk déchargé (loin) : ne fait rien ; revient en revenant.

## Menace
- [ ] `/ws threat list` montre le foyer (et ton lit : « Lit de <toi> ») ; Carnet › Villages : icône Cœur / lit.
- [ ] `/ws threat day` : le foyer monte moins (−1 % par défense, −3 % au plus) ; le lit monte de moitié.
- [ ] Trêve → 0 % par jour pendant 3 jours, bouton indisponible 7 jours.
- [ ] Changer de lit → le foyer léger déménage (menace divisée par 2). Lit à moins de 64 blocs du Cœur → plus de foyer léger.
- [ ] `/ws hearth threat 80` → rumeur (aux membres) ; 100 % → « attaque imminente » (les assauts arrivent au 5b : rien ne part).
- [ ] Village protégé : échanger avec ses villageois → la réserve gagne de la Monnaie (10 % des émeraudes).

## Non-régression Kingdom
- [ ] Une partie Kingdom : boutique, pose des tours dans le claim, tirs, fiches, démontage, fin de partie (tout retiré) — comme avant.
- [ ] Kingdom lancé pendant qu'un foyer existe : les défenses du foyer restent après la fin de la partie.
