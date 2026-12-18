# Wave Survivor — Les Foyers : bases et villages défendus en permanence (design v2, 1er déc. 2026)

> Idée de Yoann : une **couche permanente** du monde, pas un mode qu'on lance. La base du joueur et les villages protégés vivent avec une **menace**, des **rumeurs** et des **assauts** de temps en temps ; un bloc, le **Cœur du foyer**, transforme l'endroit en vraie base gérée (un petit Kingdom qui ne s'arrête jamais).
> Reprend et élargit `docs/DESIGN_INVASIONS_2.md` (jauge de menace, représailles, Lettre de défi, report, biome, garde-fous). Les valeurs sont des propositions, toutes réglables.

## 0. Décisions de Yoann (1er déc. 2026)
- Nom : **Foyer**, bloc de gestion : **Cœur du foyer**.
- **Le lit seul = foyer léger** : menace + petits assauts, sans gestion. **Le Cœur du foyer = foyer établi** : zone, défenses, réserve, garnison, vrais assauts.
- Marche **pour la base du joueur et pour les villages**.
- **Rumeurs** retenues (« votre foyer risque d'être attaqué dans quelques jours »), pour les foyers et les villages.
- Déclencheurs gardés : jauge de menace, représailles, Lettre de défi, Mauvais présage. Garde-fous gardés.
- **Constructions des joueurs** : les sapeurs / béliers peuvent les abîmer pendant l'assaut, **tout est restauré à la fin**.
- **Propriété** : à l'**équipe** (FTB Teams si présent), sinon au joueur qui a posé le Cœur + ses invités.
- Personne sur place au moment de l'assaut → **reporté**.
- **v2** : le foyer est **permanent** (pas une partie courte comme le Kingdom) : il faut une **vraie interface de construction** (l'actuelle boutique du Monolithe est trop brouillonne et simplifiée), de **nouvelles tourelles et de nouveaux utilitaires**, et un **réel intérêt à construire sa base** (§8).

## 1. Les trois sortes de lieux
| Lieu | Comment il naît | Menace | Assauts | Gestion |
|---|---|---|---|---|
| **Foyer léger** | là où le joueur dort / son point de réapparition (lit) | oui (gains ×0,5) | **petits** : 5 à 12 monstres, une vague | aucune |
| **Foyer établi** | **Cœur du foyer** posé (base du joueur) | oui | **vrais assauts** : 3 à 6 vagues selon le niveau | écran du Cœur |
| **Village protégé** | Cœur du foyer posé à ≤ 32 blocs de la cloche | oui (+ échanges) | invasion du village (moteur des invasions) **avec** les défenses du foyer | écran du Cœur |
Un village **sans** Cœur reste géré comme aujourd'hui (invasions + nouveaux déclencheurs de `DESIGN_INVASIONS_2.md`).

## 2. Menace, rumeur, assaut
- **Jauge 0 → 100 %** : mêmes sources que pour les villages (jours, rang de Renaissance, niveau de zone, patrouilles laissées en vie, représailles ; baisse avec capitaines tués, avant-postes nettoyés, assaut repoussé). Un foyer établi bien défendu (tours actives, garnison) **ralentit** la montée (−1 % par défense active et par jour, plafonné).
- **75 % → rumeur** : « Des éclaireurs ont été vus près de <foyer>. Une attaque est probable **dans 1 à 3 jours**. » Message, son, marque sur la carte, ligne dans l'écran du Cœur avec la **fenêtre d'attaque**.
- **100 % (ou fin de la fenêtre) → assaut** à la tombée de la nuit (réglable : à toute heure), **si un membre de l'équipe est à moins de 64 blocs** ; sinon **reporté** jusqu'à son retour.
- **Déroulement** : alerte (cloche, son de cor, barre d'assaut) → 30 s de préparation → vagues. Les monstres apparaissent **en bordure de zone** (aux points d'entrée calculés, comme les portails du Kingdom) et **marchent vers le Cœur** (moteur de marche du Kingdom), en s'en prenant aux joueurs et aux défenses. Composition selon le **biome** et le niveau (moteur des invasions), avec les unités de siège du Kingdom (béliers, sapeurs, grimpeurs) à partir du niveau 3.
- **Victoire** : menace à 0, PR, butin des assaillants, **XP du foyer**, succès.
- **Défaite** (Cœur à 0 PV) : le foyer est **pillé** — perte de 25 % de la réserve, défenses endommagées (à réparer), menace à 25 %. **Jamais supprimé.**

## 3. Le Cœur du foyer (bloc)
- Fabrication proposée : bloc de fer + lit + cloche + émeraude (à équilibrer). **Un seul Cœur par zone** ; nombre de foyers établis par équipe limité (déf. 3).
- PV du Cœur (déf. 500, +100 par niveau) ; il ne peut pas être cassé par les monstres hors assaut ; le casser soi-même = le récupérer (le foyer redevient léger, réserve rendue).
- **Écran à onglets** (style de l'autel de Renaissance) :
  1. **Vue d'ensemble** : jauge de menace, rumeurs et fenêtre d'attaque, historique des assauts (date, vagues, issue), niveau et XP du foyer.
  2. **Défenses** : construire / améliorer les défenses du Kingdom (tour d'archers, tour de mage, sanctuaire, remparts et portes, pièges, caserne, atelier de réparation, glaneur), payées avec la réserve ; emplacements limités par le niveau.
  3. **Réserve** : on y dépose des ressources réelles converties en monnaies du trésor du Kingdom (Monnaie, Bois, Pierre, Fer, Essence) ; pour un village, une part de tes échanges l'alimente.
  4. **Garnison** : soldats de la caserne, ordres (tenir le Cœur, patrouiller, suivre).
  5. **Améliorations** : niveaux 1 à 5 (rayon de zone 24 / 32 / 40 / 48 / 64, emplacements de défense 2 / 4 / 6 / 8 / 10, garnison 0 / 2 / 4 / 6 / 8, PV du Cœur).
  6. **Réglages** : attaques seulement si un membre est connecté (déf. oui), heure (nuit / toute heure), **Trêve** (aucune menace pendant 3 jours, délai de recharge 7 jours), difficulté du foyer, affichage de la zone.

## 4. Constructions : abîmées pendant, restaurées après
- Pendant un assaut, chaque bloc **posé par un joueur** (zone du foyer) cassé par un sapeur, un bélier ou une explosion est **enregistré** (état + contenu des coffres conservé à part : les coffres ne sont jamais vidés).
- À la fin de l'assaut (victoire ou défaite), **tout est restauré** progressivement (quelques blocs par tick, avec particules). Restauration aussi au redémarrage si le serveur s'arrête en plein assaut.
- Rien n'est jamais détruit hors de la zone ; les blocs naturels ne sont pas touchés.
- Option serveur : désactiver les dégâts (les sapeurs ne font que des dégâts au Cœur) ou garder les vrais dégâts.

## 5. Garde-fous
- Activable / désactivable par sorte de lieu ; multiplicateur global de fréquence ; aucune menace en Paisible.
- Jamais d'assaut pendant une horde, une Faille, une Conquête ou une invasion ; **un seul assaut à la fois** sur le serveur ; délai par foyer.
- Chunks du foyer chargés seulement pendant l'assaut ; aucun calcul quand personne n'est connecté.
- Foyer léger : jamais si le joueur vient de se connecter (délai de grâce 5 min) ni s'il est en train de dormir.

## 6. Ce qu'on réutilise
- **Kingdom** : défenses, trésor, caserne et soldats, marche vers une cible, unités de siège, `PlacedBlocks` (blocs posés par les joueurs), fiches de défense, rapport d'Assaut.
- **Invasions** : composition des vagues, alerte (cloche), barre de progression, récompenses, roulette par biome.
- **DESIGN_INVASIONS_2** : jauge de menace, représailles, Lettre de défi (fonctionne aussi sur le Cœur), report, garde-fous.

## 8. Construire un vrai foyer (v2)
Fiche de codage : `docs/FICHE_CODAGE_FOYERS.md`. Maquettes : `docs/interface/foyers/1_construire.png` (écran Construire) et `2_coeur_vue_ensemble.png` (Cœur du foyer, plan et menace).

### 8.1 Nouvel écran « Construire » (remplace la boutique actuelle, aussi en Kingdom)
- **Catégories à gauche** : Défense · Murs & pièges · Soutien · Économie · Utilitaires (avec le nombre de bâtiments).
- **Ressources** : exactement celles du trésor du Kingdom, **mêmes icônes et couleurs** (Monnaie = émeraude, Pierre = pierre taillée, Bois = bûche de chêne, Fer = lingot de fer, Essence = éclat d'améthyste), dans cet ordre (décision de Yoann, 1er déc.).
- **Grille de cartes** : icône, nom, rôle en 3 mots, **coût en plusieurs ressources**, nombre déjà posé, pastille « nouveau », carte grisée avec la condition si verrouillée (« niveau 4 requis »).
- **Panneau de détail à droite** : grande icône, description, **tableau des niveaux** (dégâts, portée, cadence, PV… niv. 1 / 2 / 3), spécialisations du niveau 3, bouton **« Construire → placer »**.
- **Placement** : hologramme du bâtiment avec son **cercle de portée**, vert / rouge selon les fondations (règle actuelle du Kingdom) et la zone ; rotation ; annuler. **Déplacer** un bâtiment posé le récupère avec son niveau.
- **« Déjà construits »** sous la grille : niveau, barre de PV, Réparer, **Tout réparer**.
- En bas à gauche : niveau du foyer, défenses posées / maximum, garnison.
- Le **Kingdom utilise le même écran** (catalogue limité à ce que la horde autorise) : il profite aussi de la refonte et des nouveaux bâtiments.

### 8.2 Catalogue (existants + nouveaux)
| Catégorie | Bâtiment | Nouveau ? | Rôle |
|---|---|---|---|
| Défense | Tour d'archers | — | tir rapide, 24 blocs |
| Défense | Tour de mage | — | Lenteur, Faiblesse |
| Défense | **Baliste** | ✦ | carreau lourd qui **perce** 3 à 6 ennemis, 40 blocs ; spé. : carreaux enflammés ou à chaîne |
| Défense | **Mortier** | ✦ | tir en cloche, **zone**, très lent, portée min. (reprend la catapulte de la Faille) |
| Défense | **Tour de flammes** | ✦ | cône de feu à courte portée, contre les groupes |
| Défense | **Tour de guet** | ✦ | rumeur **un jour plus tôt**, révèle la composition de l'assaut, +10 % de portée aux tours voisines |
| Défense | **Tour arcanique** | ✦ (niv. 4) | lance un **sort d'Iron's** choisi (si le mod est là), sinon un projectile magique |
| Murs & pièges | Remparts, porte de rempart, 5 pièges | — | existants |
| Murs & pièges | **Herse** | ✦ | se ferme seule à l'alerte, s'ouvre à la fin |
| Murs & pièges | **Pieux** (fossé) | ✦ | zone permanente qui ralentit et blesse |
| Murs & pièges | **Pièges réarmables** | ✦ | les pièges d'un foyer se **rechargent** entre deux assauts contre Pierre / Fer |
| Soutien | Sanctuaire, caserne, atelier de réparation | — | existants |
| Soutien | **Infirmerie** | ✦ | point de **réapparition** dans le foyer + régénération |
| Soutien | **Cloche d'alarme** | ✦ | à l'alerte : garnison au Cœur, villageois à l'abri, Célérité aux défenseurs 30 s |
| Soutien | **Bannière de garnison** | ✦ | aura : +armure et +dégâts aux soldats et aux joueurs (12 blocs) |
| Économie | Collecteur, Glaneur | — | existants |
| Économie | **Scierie / Carrière / Mine** | ✦ | **production par jour** de Bois / Pierre / Fer (foyer établi seulement, arrêtée pendant un assaut et si le foyer est pillé) |
| Économie | **Entrepôt** | ✦ | augmente la capacité de la réserve |
| Économie | **Marché** | ✦ | échange de ressources ; dans un village protégé, relié aux villageois (Monnaie par jour) |
| Utilitaires | Brasero des offrandes | — | existant |
| Utilitaires | **Phare de rappel** | ✦ | téléportation vers le foyer contre de l'Essence |
| Utilitaires | **Autel de bénédiction** | ✦ | une bénédiction de horde active pendant les assauts du foyer |

### 8.3 Pourquoi construire une vraie base
- **Production** : un foyer établi rapporte chaque jour (Scierie, Carrière, Mine, Marché), plafonné par l'Entrepôt : la base devient une source de ressources pour le reste du jeu.
- **Risque / récompense** : plus le foyer est riche (bâtiments d'économie), plus la menace monte vite (+0,5 % par jour et par bâtiment d'économie) ; les défenses la ralentissent. On ne peut pas tout produire sans défendre.
- **Progression visible** : niveaux du foyer (rayon, emplacements, bâtiments débloqués : Tour arcanique au niveau 4…), XP gagnée à chaque assaut repoussé.
- **Bâtiments permanents** : ils gardent leur niveau, s'abîment pendant les assauts et se réparent avec la réserve ; **pas d'entretien quotidien** (proposition, à confirmer).
- **Configuration** : catalogue, coûts, niveaux, limites et niveau de foyer requis dans un fichier de config (`config/wavesurvivor/buildings.json`), désactivables un par un ; le Kingdom lit le même catalogue.

## 7. Questions encore ouvertes
- Recette du Cœur et nombre max de foyers établis par équipe.
- Taille exacte des petits assauts du foyer léger, et fréquence visée (ex. une attaque tous les 5-7 jours de jeu sans rien faire).
- Les défenses du foyer : mêmes prix que le Kingdom, ou plus chères (elles sont permanentes) ?
- Entretien quotidien des bâtiments : non (proposition) ?
- Les nouveaux bâtiments : lesquels garder, lesquels ajouter ?
- Récompenses d'un assaut repoussé (PR, butin, XP du foyer) : à équilibrer.
