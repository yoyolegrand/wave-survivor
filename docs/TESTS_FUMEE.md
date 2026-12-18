# Tests de fumée — à refaire à chaque version

Vérifications essentielles par mode, courtes. Une partie rapide suffit (`/ws skip` autorisé pour avancer).
Avant de commencer : `/ws doctor` → 0 erreur (ou erreurs comprises), puis `/ws watchdog` à la fin de chaque mode.

## Avant tout
- [ ] Le jeu démarre sans erreur Wave Survivor dans le log (mixins, configs, entités).
- [ ] `/ws doctor` : rapport dans le chat + fichier dans `logs/`, résumé cohérent.
- [ ] `/ws reload` sans erreur.
- [ ] Interface Auto (échelle 3-4) : nos écrans s'ouvrent à l'échelle 2.

## Horde
- [ ] Autel lié → écran de lancement, la horde démarre.
- [ ] Barre de vague (restants, numéro), fil d'événements à gauche.
- [ ] Une vague se termine, la suivante démarre (bouton / touche Prêt).
- [ ] Événement du chaos déclenché et terminé.
- [ ] Vague spéciale tirée (si activée).
- [ ] Boss : apparition, barre, compétences, mort, butin.
- [ ] Boutique du Monolithe entre deux vagues (achat débité).
- [ ] Mort d'un joueur : réapparition, la horde continue.
- [ ] Victoire : récompenses, PR, coffres roulette.
- [ ] Défaite : prix de consolation, PR des vagues.
- [ ] `/ws stop` : tout est nettoyé (monstres, barres).
- [ ] Sauvegarde / reprise : quitter en pleine horde, `/ws resume`.
- [ ] Difficulté et mutateurs choisis à l'autel appliqués.
- [ ] Bénédictions : tirage, effet actif, conservées à la mort.
- [ ] Statistiques et succès mis à jour après la partie.

## Sans fin
- [ ] Lancement en mode Sans fin, vagues au-delà du total.
- [ ] Vies partagées : une mort retire une vie, la dernière termine la partie.
- [ ] Coffres de palier : choix Continuer / Encaisser.
- [ ] Classement mis à jour (record).
- [ ] PR versés à l'encaissement.

## Boss Rush
- [ ] Bouton du mode à l'autel, les boss s'enchaînent.
- [ ] Calme entre deux boss (durée réglée).
- [ ] Vies partagées ; dernier boss vaincu = victoire.
- [ ] Classement Boss Rush mis à jour.
- [ ] Aussi en Kingdom : un Assaut = un boss.

## Défi du jour
- [ ] Bouton Défi du jour : difficulté et 3 mutateurs du jour affichés.
- [ ] Victoire : bonus de PR (première fois du jour), série +2.
- [ ] Deuxième victoire le même jour : pas de second bonus.

## Kingdom
- [ ] Lancement : Mairie, Portes, claim, trésor (5 ressources) affichés.
- [ ] Calme : minuteur, construction d'une défense (coût débité), réparation.
- [ ] Assaut : les unités suivent les couloirs vers le Monolithe (pas de téléportations bizarres).
- [ ] Boss d'assaut : il marche vers le Monolithe ; bloqué → téléporté (log `[WS-Watchdog]`).
- [ ] Fin d'Assaut : bilan, PR, objectif de Calme suivant.
- [ ] Rôles et Vocations : choix, effet actif.
- [ ] Présage tiré et appliqué.
- [ ] Soldats de la Caserne : ordres suivis.
- [ ] Porte du Roi / boss final, victoire.
- [ ] Défaite (vies épuisées) : nettoyage complet.
- [ ] Sauvegarde au Calme, reprise.
- [ ] Carte du royaume et Boussole.
- [ ] Tutoriel à la première partie.
- [ ] Glaneur : tri et bouton Regrouper.
- [ ] Tout réparer : devis puis confirmation.

## Faille
- [ ] Portail, salle d'attente, la Horde d'ouverture démarre.
- [ ] Intermède puis Encerclement (Siège) : l'île grandit, la forteresse se construit.
- [ ] Siège : jamais d'assaut au-delà du nombre prévu, Contre-offensive ensuite.
- [ ] Boss du Siège (même d'un autre mod) : arrive au Monolithe ou est téléporté.
- [ ] Îlots, ponts achetés, Marchand du Néant.
- [ ] Engins de siège posés et utilisés.
- [ ] Contre-offensive : Catalyseurs, cœur du donjon.
- [ ] Titan : apparition, compétences, mort → victoire.
- [ ] Mort en Faille : spectateur puis réapparition, inventaire intact.
- [ ] Reprise (`/ws riftresume`) au Siège.
- [ ] Récompenses et Héritage de la Faille.
- [ ] Armure de la Faille : apparence selon le palier, calque lumineux.

## Conquête
- [ ] Îlot enchaîné : menu, lancement, chaînes qui cassent, départ de l'équipe.
- [ ] Salle d'attente : étendards, vote des 3 forteresses.
- [ ] Forteresse générée : étages reliés, escalier unique, salles sur mesure du bon thème.
- [ ] Objectif d'étage, bénédiction, grille de l'escalier qui s'ouvre.
- [ ] Gardien au sommet, clé, Monolithe, carte.
- [ ] Vies, stèle, Plume du Phénix.
- [ ] Chambre forte (crochetage), Colporteur de l'ombre.
- [ ] Némésis (fuite, retour), prisonnier libéré (rôle).
- [ ] Camp : pacte de la Pierre des serments.
- [ ] Encaisser : inventaire rendu, butin converti en PR, Chronique.
- [ ] Musique de forteresse et du boss.
- [ ] Reprise (`/ws conquestresume`).

## Invasions
- [ ] Mauvais présage dans un village → roulette, invasion lancée.
- [ ] Cloche, villageois qui se cachent, préparation.
- [ ] Vagues : les envahisseurs viennent au village (bloqués → poussés vers lui).
- [ ] Jamais de vague au-delà du total.
- [ ] Défaite (villageois perdus) et victoire (récompenses, Héros du village).
- [ ] `/ws invasion stop` : nettoyage.
- [ ] Raid vanilla (si activé dans la roulette) : extras du mod.
