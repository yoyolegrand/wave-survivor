# Tests 2.2 — La Conquête

## Étape 1 : socle (18/11)
Préparer : une horde en mode « ⚑ Conquête » (éditeur › Général › bouton du mode) liée à un autel. Remplir l'inventaire du testeur : armure enchantée, main secondaire, objets dans les 36 cases, reliques dans Curios, sac Sophisticated au dos ET un autre dans l'inventaire (avec du contenu), un peu d'expérience, un effet de potion.

- [x] Clic droit sur l'autel : un portail (cadre d'obsidienne pleureuse, surface violette) s'ouvre 4 blocs devant ; message dans le fil d'événements
- [x] Traverser le portail : arrivée sur une plateforme en pierre dans un ciel bleu vide ; inventaire, armure, main secondaire et Curios VIDES, 0 XP, pas d'effets, vie et faim pleines, mode Survie
- [x] Kit du Guerrier reçu : épée en pierre, 4 pains, bouclier en main secondaire
- [x] Fichier `<monde>/wavesurvivor/conquest/stash/<uuid>.dat` créé
- [x] Barre d'action : « La Conquête commence dans 30 s · 1 joueur » ; à 0 : « La Conquête commence ! » et cor
- [x] Multijoueur : un 2e joueur qui passe le portail pendant les 30 s rejoint l'équipe ; après le début, il arrive en spectateur (« tu rejoindras l'équipe à la forteresse suivante »)
- [x] `/ws conquest stop` : chacun revient devant l'autel avec EXACTEMENT son inventaire (armure, enchantements, main secondaire, reliques Curios, les deux sacs Sophisticated avec leur contenu, XP, effets) ; kit retiré ; le portail disparaît et le terrain d'origine revient ; le fichier devient `.restored.dat`
- [x] Mort dans la Conquête (`/kill`) : rien ne tombe au sol ; à la réapparition, inventaire d'origine rendu et retour au point de départ
- [x] Déconnexion pendant la Conquête, puis reconnexion : de retour au point de départ avec son inventaire
- [x] Crash simulé : entrer dans la Conquête, puis fermer Minecraft brutalement (tuer le processus) ; au relancement, inventaire d'origine rendu et retour au point de départ (message « la partie a été interrompue »)
- [x] Mort, puis déconnexion sur l'écran de mort, puis reconnexion et réapparition : inventaire rendu (rien de perdu)
- [x] Objet tenu sur le curseur / dans la grille d'artisanat en entrant : retrouvé à la sortie
- [x] Coffre de l'Ender posé dans la dimension : impossible à ouvrir ; aucun autre moyen de sortir (portail du Nether, commande d'un autre mod) que la fin de partie
- [x] Plus personne dans la Conquête : elle se referme toute seule ; portail ouvert sans personne pendant 5 min : il se referme
- [x] `/ws conquest start` (soi-même) et `/ws conquest start <joueurs>` : entrée directe sans portail ; `/ws conquest status` : état, équipe, sauvegardes en attente
- [x] Une Conquête ouverte bloque l'autel (« Une Conquête est déjà ouverte ») ; impossible d'ouvrir une Conquête pendant une horde ou une Faille
- [x] Arrêt du serveur pendant une Conquête (solo : quitter le monde) : inventaire rendu avant l'arrêt

## Étape 2 : générateur de forteresses (18/11)
- [x] À l'ouverture (autel ou `/ws conquest start`) : la forteresse 1 se construit en quelques secondes au bout de la plateforme d'attente, sans gel du serveur ; la Conquête ne commence que quand elle est posée
- [x] Forteresse 1 : île flottante (herbe, terre, pierre, ardoise des profondeurs) avec arbres et rochers, chemin pavé puis pont de planches à rambardes au-dessus du vide jusqu'à la plateforme
- [x] Porte : passage voûté de 5, herse à moitié levée, contreforts, torches, bannières, 2 tours de garde crénelées
- [x] Extérieur : pilastres, meurtrières, bandeau, créneaux, terrasses à chaque étage (recul d'une colonne ou d'une rangée), 4 tours d'angle à toit conique avec fanion, 4 tourelles au dernier étage
- [x] Intérieur : salles 9 / 13 / 17 et galeries 9 × 21, couloirs 3 × 4, torches (jamais devant une porte), bannières, grandes salles à 4 piliers, tapis, mezzanine, tonneaux et caisses, gravats, toiles, chaînes
- [x] Salles spéciales : entrée avec 2 braseros ; escalier (8 marches, rambarde) qui débouche dans l'entrée de l'étage du dessus ; salle du coffre (estrade, coffre, or) ; salle secrète derrière un mur fissuré (coffre) ; autel (estrade, rune, 4 braseros) ; prisonnier (cage) ; élite (cercle, 4 piliers à braises, rune rouge) ; salle piégée (fosses de lave, dalles fissurées, lanceurs, plaques, pilier effondré)
- [x] Sommet : arène ronde, parapet crénelé, 8 braseros, anneau doré, dalle de runes 3 × 3 au centre ; on y monte par l'escalier du dernier étage
- [x] 6 thèmes (`/ws conquest next stone|nether|frost|desert|rift|ruins`) : palettes reconnaissables, torches / feux de camp des âmes pour givre et Faille, toit de feuillage pour les ruines (les feuilles ne disparaissent pas)
- [x] Taille selon le numéro : 2 étages et grille 3 × 3 à la forteresse 1 ; plus grande ensuite (`/ws conquest next` plusieurs fois : 3 étages à la 4, 4 × 4 à la 7, 5 × 5 et 6 étages à la 13)
- [x] `/ws conquest next` : la forteresse suivante se pose derrière, son pont arrive sur l'arrière de l'île précédente ; l'équipe est envoyée sur son pont ; les joueurs en attente rejoignent l'équipe (mode Survie)
- [x] Quand toute l'équipe est sur la nouvelle forteresse, l'ancienne (blocs, objets au sol, entités) et la plateforme s'effacent ; le pont de la nouvelle reste intact
- [x] `/ws conquest stop` : toutes les forteresses s'effacent ; une nouvelle Conquête part d'un endroit neuf (pas de restes d'une partie interrompue)
- [x] Palettes réglables : `config/wavesurvivor/conquest_themes.json` créé au premier lancement ; changer un bloc (ex. `"wall": "minecraft:bricks"`) s'applique à la forteresse suivante ; `"enabled": false` retire un thème, `"weight"` change sa fréquence
- [x] Coffres et barils vides pour l'instant (le butin vient à l'étape 3) ; casser la forteresse : possible pour l'instant (protection à l'étape 3)

## Étape 3 : partie jouable (18/11)
Préparer : une horde « ⚑ Conquête » avec quelques monstres (onglet Mobs) et au moins un boss (onglet Boss) ; puis une 2e partie avec `/ws conquest start` (sans horde : monstres vanilla par défaut, boss « promu »). Commandes de test : `/ws conquest skip` (passe l'objectif de l'étage ou le boss), `/ws conquest life` (+1 vie), `/ws conquest cashout`.

**Étages et objectifs**
- [x] Barre en haut de l'écran : « ⚑ 1 · Porte — Entrez dans la forteresse · ❤ 2 · Butin 0 PR » ; elle suit l'étage, l'objectif, les vies et la valeur du butin
- [x] En entrant dans une salle de l'étage 1 : titre « Étage 1/2 » + objectif, monstres répartis dans les salles (jamais dans l'entrée, le coffre ni la salle secrète)
- [x] L'escalier est fermé par une grille en barreaux (impossible de passer, de casser ou de contourner) ; elle disparaît quand l'objectif est rempli (son de porte)
- [x] Fin d'étage : menu de bénédiction pour chaque joueur de l'équipe ; les bénédictions restent jusqu'à la sortie, puis disparaissent
- [x] **Nettoyer** : tuer tous les monstres de l'étage ; les 3 derniers brillent à travers les murs
- [x] **Course contre la montre** : chrono dans la barre ; fini à temps → coffre bonus dans la salle de l'escalier ; trop lent → message, il faut quand même nettoyer
- [x] **Chasse à l'élite** : « ☠ … marqué » au centre de la salle à cercle rouge, contour lumineux ; le tuer suffit
- [x] **Tenir l'autel** : entrer dans la salle de l'autel lance 3 mini-vagues aux 4 coins (barre : vague 1/3…) ; la dernière tuée → objectif rempli
- [x] **Libérer le prisonnier** : villageois « Captif » dans la cage ; tant qu'il reste des gardes dans la salle : « Les gardes sont encore dans la salle » ; sinon la cage s'ouvre, bénédiction OU objet, puis il disparaît
- [x] **Salle piégée** : flèches tirées par les lanceurs sur les joueurs dans la salle ; les dalles fissurées cèdent sous les pieds (lave dessous) ; atteindre le centre lumineux remplit l'objectif
- [x] Monstres de plus en plus nombreux / costauds avec N (`/ws conquest next` plusieurs fois) ; élites « ★ » (nom doré) à partir de la forteresse 3 ; à deux joueurs, nettement plus de monstres qu'en solo

**Sommet**
- [x] Monter au sommet : titre « Sommet », le boss apparaît au centre après 3 s (boss de la horde ; sans horde : « ☠ Gardien … », gros, barre rouge)
- [x] Boss tué : Clé du gardien au sol (+ parfois une Fiole de vie, + des Sceaux), titre « Forteresse conquise ! », Monolithe (cristal) au centre et coffre du gardien à côté
- [x] Coffre du gardien verrouillé sans la clé ; avec la clé en main : il s'ouvre (clé consommée), meilleur butin (souvent Plume du Phénix / Fiole)
- [x] Monolithe : clic droit → forteresse suivante (pont, nouvelle forteresse, l'ancienne s'efface) ; accroupi + clic droit → encaisser et sortir

**Vies et mort**
- [x] Mort avec des vies : rien ne tombe, spectateur 5 s, retour à l'entrée de l'étage en cours (ou à la Bannière de ralliement), « vie perdue (1 restante) »
- [x] Mort sans vie : spectateur jusqu'à la forteresse suivante, sa tête (stèle) posée au sol ; les coéquipiers sont prévenus ; à la forteresse suivante il revient en Survie
- [x] Plume du Phénix sur la stèle : le joueur tombé revient sur place (stèle retirée)
- [x] Fiole de vie : clic droit = +1 vie pour soi ; clic droit sur un coéquipier = +1 vie pour lui
- [x] Bannière de ralliement : refusée sur un étage pas terminé ; posée sur un étage terminé → point de réapparition de l'équipe jusqu'à la fin de la forteresse
- [x] Game over : tous les joueurs tombés sans vie → titre « Défaite », 5 s plus tard tout le monde ressort avec 50 % du butin en PR
- [x] Mort dans la salle d'attente (avant le début) : retour sur la plateforme, rien de perdu

**Butin et sortie**
- [x] Coffres des salles remplis selon le palier (bois/pierre/cuir à la forteresse 1, fer à la 4, diamant enchanté à la 9, netherite à la 16) ; salle secrète et coffre bonus : palier au-dessus
- [x] Monstres : Sceaux de conquête de temps en temps (toujours sur les élites)
- [x] Charge de brèche sur le mur fissuré d'une salle secrète : le mur saute, la salle s'ouvre ; ailleurs : « À utiliser sur un mur fissuré »
- [x] Murs de la forteresse incassables (creeper compris) ; un bloc posé par un joueur se casse normalement ; en Créatif tout se casse
- [x] Pierre de rappel : vers l'entrée de l'étage en cours, ou à côté du Monolithe s'il est apparu
- [x] Encaisser : message « Butin sacrifié : X objet(s), valeur Y PR × 100 % = +Y PR », PR bien ajoutés (autel de Renaissance), inventaire d'origine rendu ; le kit d'étendard ne compte pas
- [x] Déconnexion en pleine partie : 50 % du butin en PR, inventaire rendu ; `/ws conquest stop` : 100 %
- [x] Reliques trouvées dedans (Reliquaire scellé) : comptées dans le butin (20 PR, 60 pour une légendaire) puis retirées ; sans Curios, les reliques équipées dehors ne viennent pas dans la Conquête et sont rendues à la sortie
- [x] `config/wavesurvivor/conquest_loot.json` créé au premier lancement ; changer un objet ou une valeur s'applique dans les 10 s
- [x] Objets dans l'onglet créatif avec leur texture (32×32 PixelLab) : Plume du Phénix, Fiole de vie, Bannière de ralliement, Sceau, Charge de brèche, Clé du gardien

## Étape 4 : carte, types de forteresses, étapes sans combat, vote (18/11)
Raccourci de test : `/ws conquest skip` pour passer étages et boss jusqu'au Monolithe.

**Écran de carte**
- [x] Clic droit sur le Monolithe : écran « CONQUÊTE » en 3D (îles flottantes en blocs sur fond de brume, ponts de planches, anneaux de points : turquoise = conquise / actuelle, doré = au choix, gris = le reste)
- [x] À gauche l'île actuelle (drapeau), puis 2 ou 3 îles au choix, puis les rangées suivantes ; une rangée « Seigneur de guerre » (Boss) toutes les 5 rangées, toujours visible
- [x] Types visibles sur les 2 rangées suivantes, « Inconnue » (sombre) au-delà
- [x] Maquette propre à chaque type : Combat (donjon à 4 tours), Sanctuaire (temple quartz et or), Trésor (dôme doré + coffre), Marchand (tentes rayées, lanternes), Maudite (tours d'obsidienne tordues, cristaux), Boss (citadelle noire, fenêtres orange), Campement, Autel du pacte, Rencontre
- [x] Survol : fiche à droite (type, numéro, thème, étages, menace, palier de butin, description + bonus) ; l'île au choix survolée flotte et son pont devient doré
- [x] Panneau de gauche : trophées (types conquis), PR de fin ×…, remise, vies, valeur du butin
- [x] Clic sur une île au choix puis « Lancer l'assaut » (ou double-clic) : l'écran se ferme, la forteresse du type choisi se construit, l'équipe y est envoyée ; le numéro affiché sur la carte est le bon
- [x] « Encaisser et sortir » demande une confirmation (2e clic), puis tout le monde sort avec 100 % (+ bonus de fin)
- [x] Échap ferme l'écran ; un nouveau clic sur le Monolithe le rouvre (même vote)

**Types de forteresses**
- [x] Sanctuaire : bénédictions de meilleure rareté en fin d'étage ; conquise → +1 relance pour chacun
- [x] Trésor : coffres du palier au-dessus ; conquise → +10 % de PR de fin
- [x] Marchand : peu de monstres, « Marchand de la Conquête » immobile dans l'entrée (échanges vanilla contre des Sceaux : objets du palier au-dessus, Plume du Phénix 15, Charge 5, Bannière 6, potion 3, pomme dorée 8) ; conquise → remise de 15 % chez les marchands suivants (prix réduits)
- [x] Maudite : message « Forteresse maudite : <mutateur> », monstres plus nombreux et plus coriaces ; le mutateur s'arrête à la mort du boss ; conquise → +25 % de PR de fin
- [x] Seigneur de guerre (Boss) : un seul étage, boss plus costaud ; conquise → +1 vie pour chacun
- [x] Combat : conquise → +3 % de PR de fin
- [x] À l'encaissement : ligne « Bonus de fin : PR ×… » avant le total

**Étapes sans combat** (au sommet, devant le Monolithe ; la carte revient ensuite, la forteresse suivante garde son numéro)
- [x] Campement : soin complet et tout l'équipement réparé, la carte revient tout de suite
- [x] Autel du pacte : « Sceller le pacte » → chaque joueur avec au moins 1 vie en perd 1 et reçoit un menu de bénédiction rare ; grisé si personne n'a de vie
- [x] Rencontre : un des 12 événements (jamais deux fois de suite le même), texte + choix ; option impayable grisée (survol : « Vous ne pouvez pas payer ce choix »)
- [x] Colporteur (30 sceaux : relique 1 fois sur 2 / le voler : 2 élites, gros butin au Monolithe après le combat) · Autel corrompu (bénédiction légendaire + 2 forteresses maudites / +15 % PR mais −4 cœurs jusqu'à la conquête suivante) · Soldat blessé (nourriture → golem allié « Soldat blessé » pendant la forteresse suivante / fouille) · Joueur de dés (25 % du butin quitte ou double / 10 sceaux → 3 relances) · Source claire (soin / 2 potions de soin / +10 % de dégâts) · Forge (un enchantement de plus / tout réparer / fondre l'objet en main en sceaux) · Reliquaire scellé (relique + −50 % PV max / relique contre une Charge de brèche) · Oracle (révèle 2 rangées de plus / échange une bénédiction / prophétie ×1,25 ou ×0,9) · Campement déserté (repos : 1 chance sur 2 de +1 vie, 40 % d'embuscade / un coffre) · Fontaine des âmes (multijoueur : transfert de vie / sacrifice commun) · Mercenaire (40 / 80 sceaux → allié 2 forteresses) · Pont qui grince (−15 % de menace / mini-boss sous le pont)
- [x] Récompenses d'équipe au pied du Monolithe ; pendant un combat d'événement, le Monolithe refuse (« Venez d'abord à bout des ennemis ») ; la carte s'ouvre seule à la fin du combat
- [x] Alliés : golems nommés qui arrivent avec l'équipe et la suivent d'étage en étage, attaquent les monstres, jamais les joueurs ; partis après leur nombre de forteresses
- [x] Effets « jusqu'à la forteresse suivante » (−4 cœurs, −50 % PV, +10 % dégâts) retirés à la conquête suivante et à la sortie

**Multijoueur**
- [x] Le vote s'ouvre pour toute l'équipe ; pastilles de couleur sous les îles et dans la fiche ; ligne « Votes 1/2 · 25 s » + choix de chacun
- [x] Tout le monde a voté → résultat immédiat ; sinon à la fin du chrono (30 s) : majorité, égalité tirée au sort ; personne n'a voté → île au hasard (jamais « encaisser »)
- [x] Réglage `voteRule: "host"` (bloc `conquest` de la horde) : le premier joueur entré décide dès qu'il vote
- [x] Joueur en attente (arrivé en cours de partie) : ne vote pas, la carte ne s'ouvre pas chez lui

## Étape 5 : étendards (18/11)
Commandes de test : `/ws conquest xp <n>` (expérience pour l'étendard choisi), `/ws conquest unlock` (débloque les 4 étendards à condition). La touche d'étendard se règle dans Contrôles › Wave Survivor (V par défaut).

**Écran et choix**
- [x] En entrant dans la Conquête : écran « Étendards de la Conquête » ; V le rouvre dans la salle d'attente
- [x] 7 bannières (Guerrier rouge, Archer vert, Mage bleu nuit, Pillard noir et orange, Croisé blanc et or, Alchimiste violet, Vétéran gris) avec emblème, pointe fendue, niveau, barre d'expérience (survol : « Expérience x / y »)
- [x] Broderie : simple, puis argent au niveau 7, or au niveau 10 (`/ws conquest xp 2400`)
- [x] Pillard, Croisé, Alchimiste, Vétéran verrouillés au départ avec leur condition ; Mage verrouillé sans Iron's (« nécessite Iron's Spells »)
- [x] Panneau du bas : bonus passif (valeur selon le palier : niv. 1, 4, 8), kit en icônes (infobulles), prochain palier, traits (3 lignes de 2, grisés avant les niveaux 3 / 6 / 9, infobulle de description), maîtrise
- [x] « Porter cet étendard » dans la salle d'attente : inventaire vidé et kit du nouvel étendard ; le choix est retenu pour la prochaine fois
- [x] Pendant la partie : « Garder pour la prochaine partie » (rien ne change maintenant)
- [x] Kits : niv. 1, niv. 2 (+1 objet utile), niv. 5 (kit amélioré) pour chaque étendard ; objets du kit sans valeur en PR à la sortie

**Mage (avec Iron's)**
- [x] Livre de sorts d'apprenti posé directement dans l'emplacement Curios du livre, avec le sort de l'école choisie inscrit et verrouillé (Feu : Trait de feu, Glace : Glaçon, Foudre : Électrocution, Ender : Projectile magique, Sacré : Feu follet, Sang : Aiguilles de sang, Nature : Flèche empoisonnée, Évocation : Crocs)
- [x] 2 potions de mana ; niv. 2 : parchemin de Soin ; niv. 5 : 2e école (même école deux fois = sort de base niveau 2)
- [x] Mana max +50 / +75 / +100 et régénération +15 / +25 / +35 % pendant la partie, retirés à la sortie ; livre retiré à la sortie

**Expérience et déblocages**
- [x] Forteresse conquise : « +X d'expérience » (10 + 2 × N, +25 pour un Seigneur de guerre) ; étape sans combat : +5 ; gardée en défaite
- [x] Montée de niveau annoncée avec ce qu'elle débloque
- [x] Atteindre la forteresse 5 → Pillard ; 1er Seigneur de guerre conquis → Croisé ; 1re Maudite conquise → Alchimiste ; forteresse 15 → Vétéran (message « Nouvel étendard débloqué »)

**Passifs, traits et maîtrises** (forcer avec `/ws conquest xp`, puis choisir les traits)
- [x] Guerrier : +2/3/4 d'armure · Rempart / Brute · Second souffle (une fois par étage sous 20 %) / Provocation · Briseur / Inébranlable · Dernier rempart (une fois par forteresse, reste à 1 cœur)
- [x] Archer : +10/15/20 % à distance · Carquois inépuisable / Économe · Volée (3 flèches en éventail) / Perforantes · Récupération / Tireur d'élite · V : Pluie de flèches (une fois par étage, là où on vise)
- [x] Mage : Canalisation / Surcharge · Siphon / Bouclier arcanique · Écho / Élémentaliste · V : Arcanes libres (provisoires)
- [x] Pillard : +20/30/40 % de sceaux ramassés · Flair (colonnes lumineuses sur les coffres et murs fissurés, vues par lui seul, 30 s) / Larcin · Fracas / Brise-bouclier · Marchandage (−25 % au marchand et aux événements) / Butin gras · Razzia (coffre du gardien doublé, Charge de brèche par boss)
- [x] Croisé : +10/15/20 % de résistance près d'un allié ou de sa Bannière · Aura de soin / Ferveur · Relève (vies de relève affichées dans la barre « (+1 relève) » ; accroupi + clic droit main vide sur un coéquipier → +1 vie pour lui ; sur sa stèle → ranimé) / Étendard renforcé · Garde / Jugement · V : Cri de ralliement (une fois par forteresse)
- [x] Alchimiste : potions et élixirs +50/75/100 % de durée · Distillation / Économe · Mixture explosive / Panacée · Récolte d'essences / Transmutation · V : Grand œuvre (prochaine potion partagée, durée doublée)
- [x] Vétéran : +2/3/4 cœurs · Endurci / Vieux briscard · Cicatrices / Réparations de fortune · Tacticien (4 cartes) / Survivant (une fois par partie) · Ancien de la Conquête (3 vies)
- [x] V sans maîtrise : « se débloque au niveau 10 » ; maîtrise passive : « est passive » ; déjà utilisée : message
- [x] Tous les bonus d'étendard disparaissent à la sortie (armure, cœurs, mana revenus à la normale)

## Étape 6 : bonus et trophées, classement, succès, onglet Conquête de l'éditeur (18/11)

**Fin de partie**
- [x] En sortant (encaisser, game over, `/ws conquest stop`) : « Récapitulatif : X forteresse(s) conquise(s) · trophées : Combat ×2, Trésor ×1… », puis le butin sacrifié et les bonus de fin (PR ×…)
- [x] Bonus de fin en objets, donnés APRÈS le retour de l'inventaire d'origine : 1 Reliquaire scellé par Seigneur de guerre conquis, 1 Éclat de Faille par Maudite, 1 Clé de coffre par Trésor ; au game over, la moitié (arrondie au hasard)
- [x] « Conquête terminée : forteresse N atteinte, X conquise(s), en mm:ss » ; « Nouveau record » ou « Xe place »
- [x] `/ws conquesttop` (sans être opérateur) : 10 meilleures parties (forteresse, conquises, durée, encaissée / tombés, joueurs) et « Ton record »

**Succès** (touche L, onglet Wave Survivor ; ils débloquent aussi les étendards)
- [x] Première forteresse · Dans les brumes (F5 → Pillard) · Seigneur des sièges (F10) · Vieux briscard (F15 → Vétéran) · Conquête sans fin (F25) · Tueur de seigneurs (Seigneur de guerre → Croisé) · Défier la malédiction (Maudite → Alchimiste) · Sage retraite (encaisser) · Maître d'étendard (un étendard au niveau 10)

**Éditeur** (horde en mode Conquête : l'onglet des pauses devient « ⚑ Conquête », 9 sous-onglets ; chaque réglage changé compte à la Conquête suivante)
- [x] Partie : vies, réapparition, durée et règle du vote (majorité / l'hôte décide), Seigneur de guerre toutes les X rangées, % encaissement / game over, taille du classement, bonus de fin en objets
- [x] Menace : budget de base, hausses, multiplicateurs d'équipe, monstres max par étage, PV / dégâts par forteresse, sceaux, élites, PV des boss
- [x] Objectifs : poids des 6 objectifs (0 = jamais), mini-vagues de l'autel, chrono, cible de la chasse
- [x] Carte : poids des 8 types d'îles, menace Marchand / Maudite, PV Maudite, valeurs des bonus de conquête
- [x] Événements : chacun activable, poids, forteresse minimum, coût en sceaux (colporteur, dés, mercenaire et mercenaire d'élite)
- [x] Étendards : expérience (par forteresse, × N, Seigneur, étape), vies de relève du Croisé, chaque étendard activable avec sa condition de déblocage (dès le départ, forteresse 5 / 10 / 15 / 25, Seigneur, Maudite) et des objets en plus dans le kit (`minecraft:torch*8, minecraft:apple*2`), sort de départ de chaque école du Mage ; l'écran des étendards affiche la bonne condition
- [x] Monstres : pour chaque monstre de l'onglet Mobs, coût dans le budget (0 = automatique, valeur grise) et thèmes où il apparaît (boutons verts) ; idem pour les boss ; un thème sans boss de la horde prend tous les boss
- [x] Thèmes : activer / désactiver un thème, son poids, et ses 15 blocs (vide = bloc du fichier, affiché en gris) ; un thème désactivé n'apparaît plus ; un bloc changé apparaît dans la forteresse suivante
- [x] Butin : « Tables de butin propres à cette horde » (copie des valeurs par défaut), paliers avec leur forteresse de départ, objets (sélecteur), min, max, poids, valeur en PR, enchantement, ajout / suppression, pages ; « Revenir aux tables communes »

## Étape 7 : reprise après un redémarrage (18/11)
Préparer : une Conquête en cours (au moins une forteresse conquise, quelques objets ramassés, des bénédictions, un étendard de niveau 3+ avec un trait ; à deux si possible).

**Arrêt propre** (solo : quitter le monde ; serveur : `/stop`)
- [x] Pendant une forteresse : à l'arrêt, chacun récupère son inventaire d'origine, AUCUN PR versé, aucun classement enregistré
- [x] Au retour : « Une Conquête interrompue attend (X forteresse(s) conquise(s), reprise au début de la forteresse N) » + [Reprendre] / [Abandonner] (visibles pour les joueurs de la partie et les opérateurs)
- [x] Reprendre : inventaire d'origine de nouveau mis de côté, chacun retrouve EXACTEMENT son équipement de Conquête (Curios et livre du Mage compris), ses vies, ses bénédictions, son étendard ; salle d'attente 10 s (pas d'écran d'étendard, kit impossible à changer), puis la même forteresse (même plan, même type, même malédiction) recommence au début
- [x] Carte, trophées, PR ×…, remise du Marchand, effets en cours et alliés identiques à avant l'arrêt ; forteresses conquises et durée conservées (classement)
- [x] Arrêt au sommet d'une forteresse déjà conquise : reprise « au sommet », l'équipe arrive à côté du Monolithe, la carte s'ouvre au clic (pas de nouveau boss)
- [x] Arrêt pendant la pose de la forteresse suivante : reprise sur la nouvelle forteresse
- [x] Vies de relève du Croisé et Survivant déjà utilisé conservés ; pas de 3e vie en plus pour l'Ancien de la Conquête
- [x] Un joueur de la partie qui se connecte après la reprise : il rejoint l'équipe à l'entrée de l'étage en cours, avec son équipement
- [x] Partie reprise terminée sans un des joueurs : il reçoit les PR de son butin (taux du game over) à sa prochaine connexion
- [x] Abandonner : le butin de chacun est converti en PR au taux du game over (tout de suite pour les présents, à la connexion pour les absents) ; plus de message ensuite
- [x] Un joueur qui n'est pas de la partie (et pas opérateur) : « Seul un joueur de cette Conquête… »

**Plantage** (tuer le processus Minecraft en pleine Conquête)
- [x] Au relancement : « Le serveur s'est arrêté pendant ta Conquête : ton équipement est sauvegardé… », inventaire d'origine rendu, puis les boutons Reprendre / Abandonner
- [x] Reprendre : l'équipement de Conquête est celui du moment du plantage (pas celui d'il y a 30 s) ; la partie reprend au dernier point de reprise (30 s au plus)

**Sans effet sur le reste**
- [x] Une Conquête finie normalement (encaisser, game over, `/ws conquest stop`) : plus rien à reprendre
- [x] Ouvrir une nouvelle Conquête puis la fermer dans la salle d'attente : la Conquête sauvegardée attend toujours

## Corrections après le 1er test

**Autel**
- [x] Lier l'autel : nouvel onglet « ⚑ Conquête » (toujours visible), avec la horde « La Conquête » (1 diamant + 8 lingots de fer)
- [x] Lier puis clic sur l'autel : le portail de la Conquête s'ouvre
- [x] Les autres onglets (Hordes, Kingdoms, La Faille) n'ont pas bougé

**Escaliers**
- [x] Objectif rempli, grille levée : on monte jusqu'à l'étage suivant sans buter contre le plafond, à chaque étage
- [x] En haut : ouverture de l'escalier entourée d'un garde-corps, le palier reste libre

**Fiole d'alchimie** (coffres, coffre du gardien)
- [x] Elle a un vrai nom (Fiole de givre, Fiole incendiaire…, niveau 1) et fonctionne quand on la lance

**Carte de la Conquête (kit d'images pré-rendues, à comparer avec docs/conquete/kit_carte/apercu_dyn.png)**
- [x] Ciel du kit en plein écran, nuages qui défilent lentement, vignette sur les bords
- [x] Îles pré-rendues aux bonnes positions (rangée précédente à gauche, boss à droite), triées de la plus lointaine à la plus proche
- [x] Anneaux : turquoise = actuelle, turquoise pâle = visitée, blanc cassé = accessible, doré = survolée / choisie / en tête du vote, gris = hors d'atteinte (île assombrie), rouge braise = boss
- [x] Ponts de corde entre rangées voisines, bien raccordés aux îles ; runes dorées qui pulsent sur le chemin parcouru et vers l'île choisie (ou en tête du vote)
- [x] Halo sous l'île survolée ou choisie
- [x] Plaques de nom sous les îles (icône + nom en Cinzel), pas de plaque sur l'île déjà visitée
- [x] Titre « CONQUÊTE » en Cinzel doré, trophées (bordure turquoise), fiche à droite (icône, nom, lignes, description, pastilles de vote en multi)
- [x] Boutons du kit « Lancer l'assaut » (turquoise) et « Encaisser et sortir » (or), halo au survol, grisés quand on ne peut pas voter
- [x] Polices Cinzel / Inter bien affichées (accents compris : « Conquête », « Étages »)
- [x] Survol : la zone autour de chaque île (ellipse) et sa plaque ; clic / double-clic / vote comme avant
- [x] Échelles d'interface 2, 3, auto et fenêtre non 16:9 : tout tient, rien n'est flou ni crénelé
- [x] Fiche d'une forteresse : lignes « Bénédictions » (plus rares pour le Sanctuaire, normales sinon) et « Bonus de conquête » (+3 % de PR de fin, +1 relance, −15 % chez les marchands, +1 vie… selon le type et les réglages de la horde)
- [x] Trophées : bonus cumulé à droite de chaque trophée (ex. Combat ×2 → +6 % de PR de fin ; Marchand → remise réelle)
- [x] Vies restantes « vies / max » : le max monte avec les vies gagnées (boss, événements, étendard) et ne baisse pas quand on en perd

### Salles plus remplies (décor + monstres)
- [x] Salles : sol usé (dalles variées), lanternes suspendues dans les salles de 13 et plus, coins meublés contre les murs (armurerie, bibliothèque, réserve, alchimie, ossements, gravats).
- [x] Thème Gel : un peu de neige au sol ; thème Ruines : mousse au sol.
- [x] Aucun meuble devant une porte ni au milieu d'un mur ; l'escalier et son arrivée à l'étage du dessus restent dégagés.
- [x] Plus de monstres par étage (budget de base 14 → 20, plafond 40 → 55) : la difficulté reste jouable en solo comme à plusieurs.

### Symbole « Plume du Phénix » (ex-Ankh)
- [x] Éditeur de coffres : symbole et tête de clé « Plume du Phénix » (dessin de plume), plus de nom brut pour Scarabée / Scorpion.
- [x] Un coffre ou une clé déjà créés avec l'ancien symbole ankh affichent maintenant la plume (id interne inchangé).

### Escaliers, salles de passage, tonneaux, compétences
- [x] L'escalier ne bouche plus jamais un couloir : il est contre un mur sans porte (ni en bas ni dans la salle d'arrivée du dessus) ; sinon décollé du mur, on passe derrière.
- [x] Salle d'arrivée en haut : on sort du palier sans enjamber de barrière ; le trou de l'escalier a son garde-corps.
- [x] Plus de gravats ni de torche devant une porte ou sur une marche.
- [x] Salle du trésor : bougies sur le socle, tapis autour, jarres / lanternes sur pilier / tonneaux dans les coins.
- [x] Salle d'escalier et salle d'arrivée : rosace de tapis au centre, braseros, coins meublés, bannières.
- [x] Tonneaux : environ 4 sur 10 contiennent 1 ou 2 vivres / consommables (pain, viande, flèches, potions…), rarement une arme ou une armure du palier (sans enchantement).
- [x] Élites (★) : 1 compétence (2 dès la forteresse 8) parmi Charge, Fracas, Pas de l'ombre, Cri de guerre ; la cible de Chasse à l'élite en a 2 (3 dès la forteresse 8).
- [x] Gardien du sommet : 2 compétences (3 dès la forteresse 4, 4 dès la 10) parmi Séisme, Éruption, Orbes, Puits, Rugissement, Charge, Dernier souffle ; messages en FR et EN.
- [x] Carte : texte de « Lancer l'assaut » et « Encaisser et partir » centré dans le bouton (horizontal et vertical).
- [x] Prisonnier : aucun garde n'apparaît dans la cage ; clic droit sur les barreaux = parler au captif ; s'il reste des gardes, message « X garde(s) » et ils brillent 5 s.

### Monstres par thème (horde « La Conquête » par défaut)
- [x] Forteresse infernale : piglins zombifiés, piglins, cubes de magma, blazes, squelettes wither, puis hoglins, brutes piglins (+ Cataclysm : Berserker / Revenant embrasés) ; piglins et hoglins ne se zombifient pas et attaquent.
- [x] Bastion de la Faille : Endermen (agressifs, ne volent pas de blocs), endermites, squelettes, puis shulkers (+ Cataclysm : Endermaptera, Golem de l'End en fin de partie).
- [x] Citadelle de givre : vagabonds, zombies, ours polaires, Sorciers des neiges, Golems de givre (+ Cataclysm : Draugr).
- [x] Temple des sables : momies (husks), squelettes, araignées, Djinn (+ Cataclysm : Koboleton).
- [x] Bastion de pierre / Ruines : zombies, squelettes, araignées, villageois zombies, vindicateurs, pillards, sorcières, évocateurs.
- [x] Sans Cataclysm : ses monstres sont simplement ignorés (aucun « trou » dans le budget).
- [x] Gardien promu au sommet : le monstre le plus fort du thème (ex. Golem de givre, Golem de l'End).

### Seigneur de guerre (forteresse Boss)
- [x] Arène du sommet bien plus grande (rayon 16 au lieu de 9), murs de 6, 2 anneaux, 12 braseros, 4 piliers de couverture avec bannières, dessous en entonnoir (le disque ne flotte pas) ; sortie d'escalier dégagée.
- [x] Boss : « Seigneur de guerre … » (violet, taille ×2,2, barre violette), PV × 2,5 (au lieu de 1,5), insensible au feu, peu repoussé.
- [x] Compétences : Bannières de guerre (à détruire), Marque du Seigneur, Dernier souffle + 4 compétences de gardien au hasard ; messages FR/EN.
- [x] Phases : 75 % renforts d'élites du thème ; 50 % rage (vitesse, force, résistance) ; 25 % nouveaux renforts + fureur (force et vitesse II) ; sous-titre à chaque phase.
- [x] Boss de horde personnalisée en forteresse Boss : reçoit aussi les compétences du Seigneur de guerre et les phases.

### Grilles entre les salles
- [x] Chaque couloir entre deux salles est fermé par une grille de barreaux (3 × 4) ; la salle secrète reste derrière son mur fissuré.
- [x] Clic droit : s'ouvre si la salle de mon côté n'a plus de monstre (salle d'entrée, coffre : tout de suite) ; sinon message « X monstre(s) restant(s) » et ils brillent 5 s.
- [x] Exemple : hall → A, B, C ouvrables ; dans A, les portes vers D et E restent fermées tant que A n'est pas vidée ; retour au hall → B s'ouvre.
- [x] Étage « Contre la montre » : toutes les grilles s'ouvrent sans condition.
- [x] Objectif de l'étage rempli : toutes les grilles de l'étage s'ouvrent d'un coup.
- [x] Les monstres restent derrière les grilles fermées ; les alliés attendent.
- [x] Citadelle de givre : + Ravageur de givre (dès la forteresse 4).
- [x] Temple des sables : + Scarabées, Chacals maudits (dès le début), Scorpions (forteresse 2), Gardes royaux momifiés (3), Colosse de grès (6).
- [x] Bastion de la Faille (corrompus) : + Rootlings, Éclats du Néant (dès le début), Néantides (2), Géodons (3), Ancreurs (4), Brutes de pierre (6) ; pas de Bolide.
- [x] Reliquaire scellé dans les coffres : 3 % coffre ordinaire / salle du trésor, 5 % forteresse Trésor, 10 % salle secrète, 13 % coffre du gardien.

### Bénédictions dans la Conquête (bug corrigé)
- [x] Fin d'étage : la bénédiction choisie est bien appliquée (plus de message « aucune horde en cours ») et apparaît dans « Mes bénédictions ».
- [x] Vitesse d'attaque : `/attribute @s minecraft:generic.attack_speed get` monte après chaque bénédiction de vitesse d'attaque.
- [x] Déconnexion / reconnexion en pleine Conquête : les bénédictions restent.

### Reliques dans la Conquête (correctifs de l'audit)
- [x] Langue d'argent : −25 % chez les marchands de la Conquête (même sur les petits prix : au moins 1 Sceau de remise) ; Fortune 2 : −10 %.
- [x] Bourse du Colporteur : réassort d'une offre épuisée ; +15 % de Sceaux lâchés.
- [x] Clé du Gardien : clés de reliquaire sur les monstres de la Conquête.
- [x] Talisman du Dernier Souffle : une fois par étage (deux avec Inébranlable 4).
- [x] Croc de l'Alpha, Chasse 3, Faille 3, Trophée du Titan : le gardien promu et le Seigneur de guerre comptent comme boss.
- [x] Fortune 3 (+10 %) et Trophée du Titan (PR par forteresse conquise) appliqués au paiement de sortie.
- [x] Faille 4 : bouclier à chaque début d'étage.

### Marchands de la Conquête
- [x] Forteresse Marchand : 3 villageois dans l'entrée — Intendant (boucher : vivres, potions, flèches, lapis), Armurier (armes/armures du palier), Mystique (clerc : objets de Conquête, reliquaire, fragments).
- [x] Remises par joueur à l'ouverture (Langue d'argent, Fortune 2, Pillard) en plus de celle des trophées.

### Fragments, statuette, Forge de guerre, salles utilitaires
- [x] Coffres : éclats de grâce/souillure (30 % ordinaire, 50 % secret/Trésor, 80 % gardien), fragments plus rares, cœurs très rares (gardien) ; tonneaux : 8 % d'éclat.
- [x] 0 ou 1 salle utilitaire par étage (environ 6 sur 10), sans monstres (grilles ouvertes librement).
- [x] Chapelle bénie / corrompue : statuette du Séraphin réduite (texture pure / corrompue), menu avec seulement Fusion et Forge, n'accepte que les fragments de son camp.
- [x] Salle d'enchantement : table + 26 bibliothèques (niveau 30), lutrins, enclume, tonneau de lapis (12 à 24).
- [x] Forge de guerre : 40 Sceaux, +5 à chaque fois sur le même objet ; mêlée (+1 dégât / +8 % vitesse d'attaque / +0,5 portée) visibles dans les chiffres de l'arme ; armure (+2 PV / +1 armure / +1 robustesse / +0,05 recul) ; arc (+10 % flèches en info-bulle / +5 % vitesse en main).
- [x] Une arme bénie au Séraphin peut aussi être forgée (les deux bonus se cumulent).

### Îles d'événement, campement de départ, parchemins d'Iron's
- [x] Plateforme de départ = petit campement (15 × 15, feu de camp, lanternes) avec une rangée d'établis : craft, four, enclume, table de forgeron, meule + (Iron's installé) table d'inscription, forge à parchemins, enclume arcanique. Elle s'efface quand l'équipe part (établis compris).
- [x] Étape Campement / Autel du pacte / événement : l'équipe est téléportée sur une île (disque d'herbe, éperon de pierre) à côté de la forteresse, Monolithe au centre.
- [x] Décors : camp de repos (tentes, feu, établis), camp déserté (tentes trouées, toiles), autel du pacte (obsidienne pleureuse, feux d'âme), colporteur (carriole + marchand), soldat (tente, porte-armure), dés (table de jeu), source / fontaine (bassin), forge abandonnée, reliquaire (mur fissuré), oracle (améthyste, lutrin), mercenaires (porte-armures, bannières), pont (vrai pont au-dessus d'un gouffre, choix de l'autre côté).
- [x] Poteaux de choix avec panneau (texte de l'option) : clic droit = vote ; option indisponible : message. L'écran de vote reste possible ; fermé avec Échap, il ne se rouvre plus tout seul (clic sur le Monolithe pour le rouvrir).
- [x] Après l'événement (ou le combat) : récompenses au pied du Monolithe de l'île, message « clic droit sur le Monolithe » → carte. Campement : la carte attend aussi le Monolithe.
- [x] Combat d'événement : les monstres apparaissent sur l'île ; réapparition (vie perdue) sur l'île.
- [x] Forteresse suivante choisie : l'île s'efface ; fin de partie : tout s'efface.
- [x] Parchemins d'Iron's (si installé) : 3 chez le Mystique (prix selon la rareté), 0 à 2 dans le tonneau de la salle d'enchantement ; communs fréquents, légendaires très rares.
- [x] Grille : on ne peut plus ouvrir une porte d'une salle pas encore nettoyée, même vers une petite salle vide (coffre, utilitaire) ; le côté est celui où on se tient.
- [x] Grille qui s'ouvre : petite explosion (son, fumée, éclats de fer, sans dégâts).
- [x] Une salle utilitaire par étage (sauf les tout petits étages sans salle de combat de reste).

### Encart de la Conquête, reliquaire
- [x] Plus de barre en haut de l'écran pendant la Conquête (sauf la barre de vie des boss) : un encart en haut à gauche — « ⚑ Forteresse N · Étage x/y » (Porte, Sommet, Île), l'objectif et sa jauge (jaune / vert rempli / rouge boss), « ❤ Vies : 3 / 3 » (+ relève), « ◆ Butin : N PR ».
- [x] Le fil d'événements s'affiche sous l'encart (aucun chevauchement) ; l'encart disparaît en sortant de la Conquête.
- [x] Reliquaire scellé : le DERNIER d'une pile donne bien sa relique (elle arrive dans la main) ; avec une pile de plusieurs, la relique va dans l'inventaire.
- [x] Armurier : panoplie complète du palier (casque, plastron, JAMBIÈRES, bottes) + épée, hache, arc, arbalète, bouclier.
- [x] Camp des survivants à l'arrivée de chaque forteresse à partir de la 2e : plateforme d'herbe à l'ouest du pont (passerelle, garde-corps ouvert), tente, feu de camp, réserves, établis autour du feu (craft, four, enclume, forgeron, meule + Iron's : table d'inscription, forge à parchemins, enclume arcanique). Effacé avec la forteresse.
- [x] Salle d'enchantement : + table d'inscription, forge à parchemins et enclume arcanique (si Iron's est installé), hors des allées.

### Lumière, Nether, arène, onglet Bénédictions
- [x] Salles mieux éclairées : torches sur presque tous les emplacements muraux, blocs lumineux du thème incrustés au plafond (tous les 4 blocs) ; salle secrète toujours sombre.
- [x] Couloirs : une lumière au plafond tous les 3 blocs.
- [x] Forteresse infernale : feux éternels sur netherrack dans des coins de salles, niches de lave derrière des barreaux dans les murs (jamais au pied d'un escalier, la lave ne coule pas).
- [x] Arène du sommet plus grande (rayon 13 au lieu de 9,5), soutenue par-dessous ; Seigneur de guerre inchangé (16,5).
- [x] Carte de Conquête : bouton « Bénédictions (N) » en bas à gauche → panneau doré (bonus cumulés / liste), molette pour défiler ; panneau ouvert = pas de clic sur les îles.

### Commandes de test de la Conquête (/ws conquest …, op)
- [x] `floor <n>` : téléporte l'équipe à l'étage n (verrous et grilles des étages d'avant ouverts, sans bénédiction) ; l'étage démarre normalement.
- [x] `summit` : directement au sommet (le boss arrive). `skip` (déjà là) : valide l'objectif / tue le boss.
- [x] `tp <salle>` : au centre d'une salle (entrance, stairs, chest, secret, prisoner, altar, elite, trap, enchant, warforge, chapel_grace, chapel_taint…).
- [x] `kill` : retire les monstres de l'étage sans valider l'objectif ; `gates` : ouvre toutes les grilles de l'étage.
- [x] `event <id>` : ouvre tout de suite une île d'événement (camp, pact, bridge, peddler, oracle…).
- [x] `next <thème> <type>` : forteresse suivante d'un thème et d'un type (combat, sanctuary, treasure, merchant, cursed, boss).
- [x] `seals <n>`, `lives <n>`, `bless` (menu de bénédiction), `life`, `cashout`, `xp`, `unlock`, `status`, `stop`.

### Orbes, coffre du camp, encre/papier, bandages, difficulté, lave
- [x] Orbes traqueurs (toutes hordes) : plus de lévitation ; à l'impact, 4 dégâts + lenteur, rien sur les monstres (le boss ne s'envole plus).
- [x] Coffre du camp (coffre de l'Ender dans les camps : départ, survivants, campement) : réserve personnelle de 27 cases pour la partie, retrouvée au camp suivant ; à la sortie, son contenu compte dans le butin en PR puis il est vidé (rien ne sort de la Conquête par là).
- [x] Tonneaux : 1 sur 4 contient du papier + de l'encre (Iron's : encre commune → épique selon le palier ; sinon poche d'encre).
- [x] Bandage : 2 papiers + 1 ficelle → 2 bandages ; maintenir 1,5 s : +3 ♥ et Régénération I 4 s ; vendu par l'Intendant (avec du papier). Texture PixelLab (rouleau de lin noué, 32×32).
- [x] Difficulté de la Conquête (bouton de l'écran de l'autel) : Normal / Difficile / Cauchemar → PV et dégâts des monstres, bénédictions plus fortes, PR de fin × récompense ; gardée à la reprise.
- [x] Cauchemar : pas de régénération naturelle par la faim dans la Conquête (potions, bandages, sorts, Croisé, bénédictions marchent).
- [x] Salle piégée : la lave des fosses ne coule plus dans la salle de l'étage du dessous (fond en magma) ; contrôle du générateur : aucune lave à côté d'une case vide.
- [x] Salle secrète : 1 à 3 petites bougies allumées dans les coins (faible lueur).

### Forge de guerre animée (visuel de Claude Chat)
- [x] Nouveau modèle (forge-enclume, déborde du bloc), braises et runes animées et lumineuses ; menu avec la texture (bandeau, case à cadre de braise, plaque du prix, socle du bouton).
- [x] Poser une arme : elle flotte au-dessus de l'enclume (balancement, rotation lente) ; la retirer : elle disparaît.
- [x] Forger : 30 ticks, braises chauffées à blanc, 3 coups (enclume, lave, étincelles), arme posée sur l'enclume qui tremble ; case bloquée, bouton désactivé.
- [x] Fin : bonus avec rareté (Commun 60 % ×1, Rare 28 % ×1,5, Épique 10 % ×2, Légendaire 2 % ×3), son, anneau de particules de la couleur de la rareté, l'arme remonte en tournant puis redescend ; message « ÉPIQUE · +2 de dégâts ». Sceaux payés à la fin seulement.
- [x] Fermer le menu pendant la forge : forge annulée, rien payé, l'arme revient dans l'inventaire.
- [x] Au repos : flammèches et fumée devant la gueule, étincelles de lave de temps en temps.
- [x] Écran d'événement plus large, options sur plusieurs lignes (texte complet, rien de coupé).
- [x] Autel corrompu « Accepter » : toutes les cartes du menu sont légendaires (pas de malédiction), même après une relance.
- [x] Autel du pacte et Fontaine (sacrifice) : toutes les cartes au moins rares, comme promis.

### Carte de l'étage (HUD), îles d'événement
- [x] Carte à gauche, sous le fil d'événements (glisse doucement quand le fil change) : « Étage x/y », salles découvertes (entrée au départ, salle où l'on se tient, salle derrière une grille ouverte), voisines inconnues en carré sombre « ? », couloirs gris (plus clairs une fois ouverts), point blanc = moi, turquoise = coéquipiers.
- [x] Icônes : trésor (contour doré + coffre), chapelle bénie (plume), corrompue (éclat de souillure), enchantement, Forge de guerre (enclume), escalier (échelle), élite (crâne, contour rouge), prisonnier (barreaux), autel, piège (TNT), entrée (porte) ; salle nettoyée = fond vert sombre.
- [x] Salle secrète invisible tant qu'on n'y est pas entré ; carte retirée au sommet, sur une île et à la porte.
- [x] Îles d'événement sans poteaux à panneaux (choix au menu, rouvert par le Monolithe) ; grandes constructions : grotte d'améthyste (Oracle), pyramide noire (Autel corrompu), cercle rituel (Pacte), caravane (Colporteur), barricade (Soldat), tripot couvert (Dés), bassin rocheux (Source), fontaine à étages (Fontaine), forge en ruine (Forge), mausolée (Reliquaire), camp déserté, camp de guerre à palissade (Mercenaires).

### Refonte visuelle du HUD de la Conquête (encart + carte)
- [x] Comparer à docs/conquete/hud/hud_mockup.png (échelle d'interface 2) : panneaux encre + liseré turquoise + barre d'accent + losanges dorés aux coins.
- [x] Encart : bannière + « FORTERESSE 1 · ÉTAGE 1/2 » en Cinzel doré, séparateur, cible (or en cours / vert fait / rouge boss ou élite), objectif en Inter gras (jusqu'à 3 lignes, l'encart grandit), jauge 10 segments + compteur « x / y » (tués / total, vagues d'autel, 0/1 sinon).
- [x] Vies en cœurs (pleins rouges / vides gris ; au-delà de 6 : 1 cœur + nombre), « à terre » si tombé, relève « +N » ; butin : sceau doré « N PR » + « butin ».
- [x] Carte : escalier + « ÉTAGE x/y », « N » + boussole à droite ; fond quadrillé ; tuiles ≥ 15 px avec icônes pixel nettes (pas floues) : actuelle turquoise + halo, nettoyée vert d'eau, vue grise, trésor or, élite rouge + halo, inconnue en pointillés + « ? ».
- [x] Couloirs ouverts pleins, inexplorés en pointillés ; flèche du joueur tournée selon le regard (nord en haut), qui suit en continu ; alliés en points turquoise.
- [x] Cadres et halos lisses (filtrage linéaire), sans bavure sur les bords.

### Correctifs : étendard au 1er lancement, potion du Mage, PvP
- [x] Première Conquête (profil neuf) : choisir le Mage en prenant son temps (> 30 s) → la partie attend (« En attente du choix d'étendard… »), puis démarre avec le kit et les bonus du Mage.
- [x] Fermer l'écran sans valider → garde l'étendard actuel et ne bloque plus le départ ; au pire la partie part 90 s après la fin du décompte.
- [x] Reprise d'une partie sauvegardée : pas d'attente (étendard déjà fixé).
- [x] Kit du Mage : « Potion of Mana » (plus de « Uncraftable Potion »).
- [x] À deux joueurs : impossible de se blesser (épée, flèche, sort, explosion) ; les monstres restent touchables, ses propres dégâts (chute, explosion) aussi.
- [x] Encart : titre plus grand et centré sur la bannière, objectif centré sur la cible, « 2 / 2 vies » et « 0 PR butin » centrés sur leurs icônes.
- [x] Après le boss : fermer la carte (Échap) et attendre > 30 s → aucun chemin tiré au hasard ; le compteur reste plein tant que personne n'a voté, la carte se rouvre (ou clic droit sur le Monolithe) ; à plusieurs, le décompte part au premier vote. Pareil pour les menus d'événement.
- [x] Carte de la Conquête : aucune île présélectionnée à l'ouverture (bouton de vote grisé, message « Clique sur une île… » en haut à droite) ; un clic choisit, le choix reste quand la carte se met à jour.

### Éditeur de la Conquête — 1. Kits d'étendards par niveau
- [x] Éditeur › horde Conquête › ⚑ Conquête › Étendards : bouton « Kit ▶ » sur chaque étendard (vert s'il a des fiches).
- [x] Niveaux 1–10 en haut ; niveau sans fiche → « utilise celle du niveau N » / « kit d'origine » ; « Créer une fiche » copie la fiche héritée (ou le kit d'origine) ; « Supprimer » ; « Charger les kits d'origine » remplit les niveaux 1, 2, 5.
- [x] Cases Casque/Plastron/Jambières/Bottes/Main gauche : clic → objet de l'inventaire (enchantements, NBT gardés, ex. armure de mage d'Iron's) ; clic droit vide. Livre de sorts : aucun / 1re école / deux écoles.
- [x] Objets : + Objet (depuis l'inventaire, quantité modifiable), ✖ ; attributs : identifiant + valeur + opération (+ valeur / × base / × total), 16 au plus.
- [x] Exemple Mage : niveau 1 = robe de mage, niveau 2 = robe améliorée → Mage niveau 1 reçoit la robe, niveau 2+ la robe améliorée ; l'écran des étendards montre le bon kit ; les attributs s'appliquent en partie et disparaissent à la sortie.
- [x] Sans fiche : kit d'origine inchangé ; « Kit + » toujours ajouté.

### Éditeur de la Conquête — 2. Butin et boutiques
- [x] ⚑ Conquête › Butin : 4 sous-onglets « Coffres (paliers) » (comme avant), « Tonneaux », « Bonus des coffres », « Boutiques ».
- [x] Tonneaux : « Personnaliser » charge les tables d'origine (4 paliers) ; objets min/max/poids, + / ✖, % 2e objet, % éclat, % papier + encre, % équipement ; « ↺ » revient à l'origine. En jeu : les tonneaux suivent la table (ex. mettre 100 % d'un objet test).
- [x] Bonus des coffres : tableau normal / bonus / secret / gardien × reliquaire, éclats (+ max), fragment, cœur, Plume du Phénix, Fiole de vie (valeurs d'origine affichées) ; en jeu les chances changent (ex. reliquaire 100 % dans les coffres normaux).
- [x] Boutiques : Intendant / Armurier / Mystique ; « Personnaliser » charge les articles d'origine (prix, paliers) ; objet, qté, prix, dès palier, jusqu'au palier (0 = toujours) ; Armurier : panoplie du palier oui/non + multiplicateur de prix ; Mystique : nombre de parchemins d'Iron's. En jeu : le marchand vend la liste, remise comprise.
- [x] Sans personnalisation : tonneaux, coffres et marchands identiques à avant.

### Éditeur de la Conquête — 3. Monstres par défaut importables
- [x] ⚑ Conquête › Monstres › Unités : bouton « + Importer les monstres par défaut » → message « N monstre(s) ajouté(s) » ; seuls les mods installés (Cataclysm absent = ignoré) ; un 2e clic n'ajoute rien (pas de doublon).
- [x] Les monstres importés ont leurs thèmes (boutons verts) et « V≥ » (vague virtuelle min) ; modifier V≥ → le monstre n'apparaît qu'à partir de là.
- [x] Onglet Mobs : les monstres importés y sont, avec PV / dégâts / vitesse d'origine ; changer les PV d'un monstre → en Conquête il a ces PV ; ajouter une compétence → il l'utilise.
- [x] Attention : dès qu'un monstre est dans la horde, la liste par défaut n'est plus utilisée (seuls ceux de la horde apparaissent).

### Éditeur de la Conquête — 4. Variants de salles
- [x] Dans un monde créatif plat : `/ws conquest room edit combat 13` → salle de combat 13×13 posée devant soi (murs, portes sur 4 côtés, décor du thème), message avec la marche à suivre. Autres types : entrance, stairs, gallery (21×9), chest, secret, altar, prisoner, elite, trap, chapel_grace, chapel_taint, enchant, warforge ; thème en 3e argument (nether, frost…).
- [x] Modifier la salle (blocs de n'importe quel mod), `/ws conquest room save mon_combat` → « Variant enregistré » ; fichier dans config/wavesurvivor/conquest_rooms/combat/mon_combat.nbt.
- [x] `/ws conquest room list`, `/ws conquest room load combat mon_combat` (repose le variant pour le retoucher, puis save du même nom = écrase), `/ws conquest room delete combat mon_combat`.
- [x] Éditeur › ⚑ Conquête › Salles : ◀ type ▶ (taille 9/13/17 pour le combat), « + Construire un variant » (horde enregistrée → l'éditeur se ferme et la salle est posée ; sinon message « Enregistre d'abord »), « ↻ Actualiser ».
- [x] Poids du décor généré + poids de chaque variant avec % ; Rotation oui/non ; thèmes ; « Poser » ; ✖ supprime le fichier.
- [x] En partie (ex. poids généré 0, variant 100) : toutes les salles de ce type et de cette taille ont le décor du variant (tourné au hasard si Rotation), les coffres du variant sont remplis de butin, ses tonneaux aussi.
- [x] Toujours gardés : passages des portes, escalier + verrou, grilles, statuettes / Forge / établis, cage du prisonnier, sol de la salle piégée, coffre du trésor. Un variant qui bouche le passage entre deux portes n'est pas utilisé (décor généré à la place).
- [x] Galerie : un variant 21×9 sert aussi aux galeries 9×21 (tourné).

### Éditeur de la Conquête — 5. Plan des étages et monstres par salle
- [x] ⚑ Conquête › Salles : boutons « Variants » / « Plan des étages ».
- [x] Plan : % salle du trésor, % salle secrète, % salle utilitaire, salles utilitaires max (0–4) ; poids enchantement / chapelle bénie / chapelle corrompue / Forge ; part de monstres par type de salle (combat, galerie, escalier = 1, les autres = 0) ; « ↺ » remet tout d'origine.
- [x] Exemple : trésor 0 %, secrète 0 %, 3 salles utilitaires, Forge seule → plus de trésor ni de salle secrète, jusqu'à 3 Forges par étage (carte d'étage pour vérifier).
- [x] Monstres : mettre « Entrée » à 1 et « Combat » à 0 → les monstres apparaissent dans l'entrée et plus dans les salles de combat ; galerie à 3 → beaucoup plus de monstres en galerie.
- [x] Sans réglage : plans et répartition identiques à avant.

### Éditeur de la Conquête — 6. Élites, gardiens, Seigneur de guerre
- [x] ⚑ Conquête › Monstres : 3e bouton « Élites & Seigneur » → sous-onglets Élites / Gardiens du sommet / Seigneur de guerre.
- [x] Élites : PV ×, dégâts × (2,5 / 1,4), compétences 1 puis 2 dès la forteresse 8 ; liste de compétences (puces, ✖, « + Compétence » ouvre le catalogue, ↺ = d'origine). En partie : les ★ ont ces stats et compétences ; la cible de Chasse en a une de plus.
- [x] Gardiens : compétences 2, +1 dès la forteresse 4, +1 dès la 10 ; liste modifiable → le gardien du sommet tire dans cette liste.
- [x] Seigneur de guerre : compétences permanentes modifiables tout de suite ; « Personnaliser » → taille, résistance au recul, compétences de gardien en plus, PV/dégâts des renforts, phases (seuil %, renforts + par joueur, effets « speed:0, strength:1 », compétences gagnées « conq_g_seisme, … »), + Phase (5 max), ✖, ↺.
- [x] En partie (forteresse Boss, `/ws conquest next <thème> boss`) : les phases se déclenchent à leurs seuils (titre « phase N »), renforts, effets et compétences de phase appliqués ; sans réglage, combat identique à avant.

### Éditeur de la Conquête — 7. Bénédictions
- [x] ⚑ Conquête › Bénédictions (11e sous-onglet).
- [x] Pendant la partie : bénédiction de fin d'étage oui/non, bonus de rareté (+ vagues), % bénédiction du prisonnier (50), % carte maudite (−1 = réglage général des bénédictions).
- [x] Événements : Autel corrompu (cartes légendaires d'origine, cycle toutes / rare+ / épique+ / légendaires) + nombre de forteresses maudites (2) ; Pacte (rare+) ; Fontaine (rare+).
- [x] Liste de toutes les bénédictions (vert = possible, violet = malédiction, rouge ✖ = interdite) : clic pour interdire / autoriser, pages ◀ ▶ ; en Conquête, une bénédiction interdite n'est jamais proposée (menus, relances, autel, malédictions) ; hors Conquête, rien ne change.
- [x] « ↺ » remet tout d'origine ; sans réglage, comportement identique à avant.

### Ciel de la Conquête
- [x] Comparer à docs/conquete/ciel/apercus/planche_finale.jpg : ciel en cube sans couture, mer de nuages sous les îles (défile lentement, s'efface au loin, pas de bord visible même à 2 chunks de distance de rendu), anneau d'îles lointaines qui tourne très lentement, plus de nuages vanilla.
- [x] Ambiances : île de combat / salle d'attente = conquete ; Sanctuaire = sanctuaire (particules blanc doré) ; Maudite = maudite (particules violettes) ; Trésor / Marchand = tresor ; Camp / Événement = campement ; Pacte = pacte (particules violettes) ; dernier étage et sommet de n'importe quelle forteresse = orage (pluie, éclairs) ; rangée juste avant le Boss et île du Boss = warlord (cendres, braises, éclairs). Tester vite : /ws conquest next <thème> <type>, /ws conquest floor <n>, /ws conquest event <id>.
- [x] Changement d'île ou d'étage : fondu de 5 s (ciel, mer, teinte des îles, brouillard) ; arrivée dans la dimension : sans fondu.
- [x] Éclairs (warlord, orage) : toutes les 8 à 20 s, éclair dans le ciel + flash bref, tonnerre lointain 1 à 2 s après ; aucun vrai éclair, aucun feu. Brouillard un peu plus proche.
- [x] config/wavesurvivor/client_options.json › {"conquestSky": false} → ambiance conquete fixe, sans éclairs ni particules (relu au changement de monde).

### Transition entre îles (écran de chargement) et jardin annexe
- [x] Après le vote d'une forteresse : écran « PRÉPARATION DE L'ÎLE » (style du HUD), jauge, « Traversée dans 5 s… » puis « Dernières pierres… » si la pose n'est pas finie, une astuce en bas ; Échap ne le ferme pas.
- [x] À la fermeture : déjà sur le pont de la nouvelle forteresse, camp des survivants posé, ancienne forteresse et plateforme effacées ; plus de lag en entrant dans la forteresse (avant : l'ancienne s'effaçait pendant qu'on jouait). Sécurité : l'écran se ferme au plus tard après 60 s.
- [x] À plusieurs : l'écran s'ouvre et se ferme pour tout le monde en même temps.
- [x] Jardin à l'est de chaque forteresse (faire le tour depuis le pont) : haie avec une entrée côté forteresse, allées en croix, bassin avec lanterne (glace au Givre, champignon géant au Nether), fleurs du thème, arbres (palmiers au Désert, cristaux à la Faille), kiosque avec tonneaux (butin de tonneau).
- [x] 3 fois sur 4 un coffre caché (butin de salle secrète) : enterré sous un carré de terre (fleurs autour), dans la haie au fond, ou sous le tapis rouge du kiosque. L'eau du bassin ne coule pas.

### Événements du jardin
- [x] Test rapide : `/ws conquest garden spirit|ambush|fountain` pendant une forteresse, puis entrer dans le jardin. Réglage : ⚑ Conquête › Salles › Plan › « % événement du jardin » (70).
- [x] Esprit égaré : esprit lumineux immobile près du bassin, message en entrant ; clic droit → toute l'équipe soignée (+ régénération) et menu de bénédiction ; l'esprit disparaît. Invulnérable.
- [x] Gardiens du jardin : en entrant, 3 à 6 monstres du thème surgissent autour du bassin (dont un élite ★), message rouge ; tous vaincus → 2 objets du palier au-dessus + 3 à 6 Sceaux près du bassin, message. Ils ne bloquent ni les grilles ni l'objectif de l'étage.
- [x] Fontaine aux vœux : message en entrant ; clic droit sur la colonne du bassin avec 5 Sceaux → soins / objet / bénédiction / Sceaux doublés / rien ; sans Sceaux : « Un vœu coûte 5 Sceaux » ; 3 vœux max puis « La fontaine a exaucé tous ses vœux ».
- [x] Pas plus d'un événement par forteresse ; le coffre caché reste indépendant.

### Ciel (relais) et jardin à la française
- [x] Ciel de la Conquête visible (dégradé, soleil, mer de nuages, îles lointaines) ; dans logs/latest.log une ligne « [Conquête] Ciel dessiné par : renderSky » ou « AFTER_SKY (relais) » (dire laquelle).
- [x] Jardin : enclos rectangulaire (haie basse + piliers à lanterne), portail à 2 piliers et linteau face à la forteresse, allée de ceinture, allées en croix, place centrale avec fontaine (margelle en dalles, colonne + lanterne) et 4 réverbères, 3 parterres bordés aux fleurs en rangs avec un buis taillé, kiosque sur une plateforme dans le 4e, obélisque au fond avec 2 bancs, bosquets autour ; aucune encoche de vide entre l'île et le jardin.
- [x] Coffres cachés : sous un parterre (terre grossière près du buis), sous l'estrade de l'obélisque (casser un coin), sous le tapis du kiosque.

### Îles façonnées, camps refaits, coffres du jardin cassables
- [x] Île de la forteresse : plus large (13 blocs autour, 15 à l'avant), contour irrégulier, dessous en cône organique (strates d'andésite / tuf, cœur d'ardoise, dessous moussu près du bord, stalactites avec spéléothème, racines pendantes) ; jonction épaisse et large vers le jardin (pas de creux dessous).
- [x] Île de départ : plus grande et organique ; sentier + arrivée, place du feu de camp (bancs), atelier couvert au sud avec les établis regroupés en U, appentis à l'ouest (coffre de l'Ender, coffre, tonneaux, foin), 2 tentes au nord, coin du bûcheron à l'est, lanternes, bannière, rochers moussus. Effacée en entier au départ de la forteresse 1 (rien ne reste en l'air).
- [x] Camp intermédiaire (forteresse 2 et suivantes) : même style, île volante à l'ouest du pont avec passerelle, atelier en U, feu de camp, réserves + coffre de l'Ender, abri de toile, sapin ; intact après l'effacement de l'ancienne forteresse, effacé avec la sienne.
- [x] Jardin : les blocs qui cachent un coffre (terre grossière du parterre, coin de l'estrade de l'obélisque, tapis du kiosque) se cassent ; les autres blocs restent protégés.

### Éditeur de la Conquête — ergonomie
- [x] Sous-onglets de la Conquête : sur deux rangées si les noms ne tiennent pas (plus de « Obje… »).
- [x] Kit d'étendard : statut du niveau sur sa ligne, boutons « Créer / Supprimer » et « Charger les kits d'origine » dessous (plus de chevauchement) ; cases d'équipement réparties sur la largeur, noms entiers ; « Livre de sorts » sur sa propre ligne ; aide qui reste dans le panneau.
- [x] Monstres : en-têtes (Monstre · Coût · Dès vague · thèmes Pie Nét Giv Dés Fai Rui) ; chaque ligne = œuf + vrai nom du monstre + ♥ PV ⚔ dégâts ; info-bulles sur les champs et les thèmes.
- [x] Thèmes : 3 colonnes dans le panneau, icône du bloc devant chaque champ, valeur par défaut abrégée (complète en info-bulle).
- [x] Butin (coffres, tonneaux, boutiques) : icône + nom de l'objet, en-têtes au-dessus des champs (Qté min – max, Poids · chance, Valeur PR, Ench. / Prix + sceau, Paliers de → à), % de chance calculé, info-bulles.

### Forge de guerre (refonte), îles du thème, éditeur Conquête dédié
- [x] Forge : textes alignés (sorte à gauche, « forgé N× » à droite, état centré), rien ne dépasse ; panneau « Bonus de forge » à droite : total des bonus + historique des forges (couleur de la rareté, plus récente en haut).
- [x] Forger : Sceaux payés, l'écran se ferme, l'animation (3 coups de marteau, couleur de la rareté) se joue sur l'enclume ; message « rouvre la forge pour reprendre ton objet » ; on rouvre : objet amélioré dans la case. Pendant la forge, la forge ne s'ouvre pas.
- [x] L'objet reste sur l'enclume si on ferme le menu ; un autre joueur ne peut pas le prendre ; forteresse quittée avec un objet oublié sur la forge : il est rendu au joueur.
- [x] Île de la forteresse selon le thème : neige (Givre), nylium + netherrack + roche noire (Nether), sable + grès (Désert), pierre de l'End + obsidienne (Faille), herbe (Pierre, Ruines) ; arbres du thème autour.
- [x] Éditeur, horde de Conquête : fiche agrandie ; barre principale = Partie, Menace, Objectifs, Carte, Événements, Étendards, Monstres, Thèmes, Butin, Salles, Bénédictions + « ⚙ Horde ▸ » ; « ⚙ Horde » → « ◂ ⚑ Conquête », Général, Mobs, Boss, Autel, Aperçu ; à l'ouverture on arrive sur les sections de la Conquête ; plus de rangée de sous-onglets en double.

### Variants de salles : murs et plafond
- [x] `/ws conquest room edit …`, remplacer des lumières du plafond par des blocs pleins, creuser une niche ou poser une bougie dans un mur, puis `save` → message « + N bloc(s) de mur / plafond … gardés ». En partie : la salle garde ces modifications (plus de lumière qui revient).
- [x] Murs non touchés : ils suivent le thème de la forteresse (pas de briques de pierre au Nether).
- [x] Toujours protégés : passages des portes, escalier et trémie, lanceurs de la salle piégée, niches de lave du Nether (barreaux gardés, jamais de lave qui coule).
- [x] Anciens variants (enregistrés avant) : toujours valides, seul leur intérieur s'applique.

### Éditeur › Monstres et gardiens
- [x] Monstres : colonnes Coût / Dès vague juste après le nom ; ✖ retire un monstre ; « + Ajouter un monstre » ouvre la liste des créatures ; clic sur un nom → onglet Mobs sur ce monstre (stats, équipement, butin, compétences) ; « ◂ ⚑ Conquête » ramène au tableau.
- [x] Gardiens (boss) : même tableau ; Rôle (Les deux / Gardien / Seigneur), Poids, Forteresses de → à, thèmes, ✖ ; « + Ajouter un gardien » ; clic sur un nom → onglet Boss sur ce gardien (type, stats, équipement, butin, phases).
- [x] En partie : le gardien du sommet est tiré au poids parmi ceux du bon rôle, des bonnes forteresses et du thème (ex. 2 gardiens poids 1 et 3 sur le même thème : le 2e sort ~3 fois sur 4) ; forteresse Boss : seulement « Seigneur » ou « Les deux ».

### Butin (mise en page) et encre selon le palier
- [x] Coffres / tonneaux / boutiques : en-têtes courts (Qté · Poids · % · PR · Ench. / Prix · Paliers) sans chevauchement ; la dernière ligne ne passe plus sous « + Ajouter » et ◀ ▶ (les flèches de page cliquables).
- [x] Tonneaux d'origine (« Personnaliser » ou sans réglage) : chaque palier a une ligne Papier et une ligne « Encre d'Iron's (rareté selon le palier) » (info-bulle : chances par palier) ; bouton « + Encre » pour en rajouter une.
- [x] En jeu : encres de tonneau commune/peu commune/rare/épique/légendaire selon le palier (palier 1 : 65/25/8/2/0 %, palier 4 : 20/28/28/16/8 %) ; poche d'encre sans Iron's Spells.
- [x] Variant : lumières du plafond retirées près d'une porte (galerie) → plus remises après `save` puis `load` / en partie.

### Variants par thème
- [x] Salles : bouton « Thème : … » (cycle) → « + Construire un variant » pose la salle d'origine DANS ce thème ; le chat propose « [ Enregistrer… ] » (cliquable : prépare la commande).
- [x] Ligne d'un variant : Poids · % · Rotation · Version de base (Partout / Ses thèmes) · 6 pastilles de thème (dorée = version existante) · Modifier · ✖.
- [x] Pastille grise (ex. Nét) : pose la salle d'ORIGINE du Nether de la même taille ; chat « [ Enregistrer sous « test12.nether » ] » (un clic enregistre) ; ↻ → pastille dorée. Pastille dorée : recharge cette version (dans son thème) pour la retoucher.
- [x] « Modifier » : recharge la version de base + bouton d'enregistrement cliquable au même nom.
- [x] En partie : forteresse du Nether → la version « .nether » si elle existe (plus de mélange avec les blocs de la version Pierre) ; sinon la version de base (si « Partout »), ou rien (« Ses thèmes »).
- [x] ✖ supprime le variant et toutes ses versions.

### Élixirs de résistance et de force
- [x] Un élixir = 3 charges (1 par case) : on le boit 3 fois ; barre sous l'icône qui baisse à chaque gorgée ; vide → disparaît. Info-bulle : « Se boit : Résistance I, 2 min. », « Charges : 3 / 3 », astuce de fusion.
- [x] Établi : 2 élixirs identiques, même niveau, pleins → « Élixir de résistance II » (Résistance II, 4 min, 3 charges) ; II + II → III (Résistance III, 6 min) ; pas au-delà ; refusé si l'un n'est pas plein ou si les niveaux diffèrent. Pareil pour la force.

### Éditeur : filtre par thème, compétences propres des gardiens ; salle piégée refaite
- [x] Monstres / Gardiens : « Afficher : Tous · Bastion de pierre · … » ; un thème affiche les monstres de ce thème, ceux à plusieurs thèmes et ceux « partout » ; pages et ✖ suivent le filtre.
- [x] Gardiens : bouton « Compét. (N) » → liste de compétences propres (+ / ✖ / ↺) ; en partie, ce gardien a exactement ces compétences (plus de tirage dans les listes générales) ; vide = comme avant.
- [x] Salle piégée : plus aucun lanceur dans un passage de porte (quelle que soit l'orientation) ; au centre, estrade surélevée entourée d'une douve de lave ; 4 pierres de gué à sauter (elles cèdent puis se reforment 5 s après) ; tenir l'estrade 3 s (« Tiens l'estrade… 3 s », remise à zéro si on la quitte) ; tirs deux fois plus rapides pendant le maintien.

### Éditeur › Monstres : pools de gardiens et de Seigneurs
- [x] Sous-onglets : Monstres · Gardiens du sommet · Seigneurs de guerre · Élites.
- [x] Gardiens du sommet / Seigneurs de guerre : liste de boss (rôle correspondant ou « Les deux ») ; « + Ajouter un gardien / un Seigneur » ; Poids, Forteresses de → à, thèmes, « Compét. (N) », ✖ ; clic sur le nom → fiche Boss complète (entité, stats, équipement, butin, phases) ; « ◂ ⚑ Conquête » ramène à la liste.
- [x] Boutons « ⚙ Compétences par défaut » (gardiens) et « ⚙ Combat du Seigneur (phases…) » → réglages généraux, avec « ◀ Liste des … » pour revenir.
- [x] En partie : forteresse ordinaire → un gardien tiré au poids dans sa liste ; forteresse Boss → un Seigneur tiré au poids dans la sienne (forteresses et thème respectés) ; ses compétences propres s'il en a.

### Boss par défaut de la Conquête
- [x] Gardiens du sommet : 6 gardiens livrés, un par thème (Gorr = pierre, Ignar = Nether, Hrimvald = glace, Sekhmar = désert, Veilleur du Néant = Faille, Roi Moussu = ruines) ; filtre par thème → un seul par thème.
- [x] Seigneurs de guerre : 3 Seigneurs livrés (Morvhal en netherite, Ysgrim golem de glace, Vaelor évocateur), tous thèmes, poids 1.
- [x] En partie : le sommet d'une forteresse de pierre fait apparaître Gorr, etc. ; une forteresse Boss tire un des 3 Seigneurs ; chacun a ses compétences propres et son butin.

### Éditeur de salles : la salle disparaît après
- [x] `/ws conquest room edit …` : chat « ⚑ [ Enregistrer sous « … » ]   [ Annuler ] ».
- [x] Enregistrer : variant sauvegardé, puis la salle disparaît et le terrain d'origine revient (herbe, arbres, coffres avec leur contenu) ; aucun objet par terre.
- [x] Annuler : rien n'est enregistré, la salle disparaît pareil.
- [x] Poser une 2e salle alors que la 1re est encore là : la 1re disparaît d'abord.

### Animations (grilles, verrou, boss, Seigneur, bénédictions, forge, reliquaire)
- [x] Grille de couloir : en s'ouvrant, les barreaux se tordent puis basculent et tombent à plat au sol (d'un même côté), des éclats de pierre volent, l'écran tremble près de la grille ; tout disparaît en ~3 s, aucun bloc réel posé, rien ne bloque le passage.
- [x] Objectif rempli : un cor sonne ; les barreaux du verrou de l'escalier remontent dans le plafond colonne par colonne (son à chaque colonne) ; plus de toast « défi ».
- [x] Sommet : cinématique (bandes noires, caméra tournée vers le centre, joueurs figés et protégés, brouillard brun / pourpre pour un Seigneur), flammes qui convergent, battements de cœur + petites secousses ; à ~3 s le boss surgit (explosion, grande secousse), son nom en grand titre + « Gardien du sommet » / « Seigneur de guerre » ; il reste figé jusqu'à la fin (~5,5 s) ; Maj maintenue 1 s = passer (texte en anglais si jeu en anglais).
- [x] Faille : la cinématique du Titan marche toujours (brouillard violet).
- [x] Phase du Seigneur : flash rouge + secousse, onde de choc (dalles du sol qui se soulèvent en anneaux), ses renforts sortent du sol (immobiles et invulnérables ~1 s, puis attaquent normalement).
- [x] Bénédictions : les cartes arrivent de dos et se retournent une à une (son de page) ; boutons d'une carte visibles seulement une fois retournée ; rare : contour qui s'élargit ; épique : pulsation + carillon ; légendaire : reflet doré qui balaie la carte + son. Cartes gardées lors d'une relance : déjà visibles. Retour depuis « Mes bonus » : pas de nouveau retournement.
- [x] Forge de guerre : après les coups de marteau, anneaux de couleur palier par palier (blanc, bleu, violet, or) sur une note qui monte, jusqu'à la rareté obtenue ; épique : spirale violette + grand titre « ✦ ÉPIQUE ✦ » ; légendaire : colonne dorée, gerbes, fanfare, titre « ✦ JACKPOT ✦ » ; le message du bonus arrive à la révélation.
- [x] Reliquaire scellé : clic droit → il apparaît devant toi, tremble de plus en plus, le couvercle saute (verre brisé), la relique tourne avec des étincelles de sa couleur, puis file vers toi ; le message arrive à l'ouverture ; la relique est bien dans l'inventaire (même en ouvrant toute une pile vite).
- [x] Après un arrêt du serveur en pleine animation : aucun bloc / objet fantôme ne reste au rechargement.

### Feu de camp des campements, tonneaux, cartes
- [x] Camp de départ et camps entre les forteresses : à 5 blocs du feu de camp → Régénération I 10 s (cœurs au premier effet), renouvelée tant qu'on reste près ; rien près des feux de camp des îles d'événement ni des forteresses.
- [x] Après un redémarrage du serveur : le feu du camp de départ soigne de nouveau une fois le camp reconstruit (camps intermédiaires : à partir du camp suivant).
- [x] Tonneaux : nettement plus de nourriture (2e objet 50 %, et 70 % de chance d'ajouter un vivre si le tonneau n'en a pas) ; éditeur › Butin › Tonneaux : nouveau champ « % vivres si aucun ».
- [x] Cartes de bénédiction : plus rien ne déborde de la carte (éclat qui rentre vers le centre, pulsation et reflet à l'intérieur du liseré, plus de soulèvement pendant le retournement).

### Étendards : passifs réglables, bonus affichés, fiches de kit qui s'additionnent
- [x] Éditeur › Étendards › Kit : ligne « Passif : … Niv. 1-3 / 4-7 / 8-10 » (Mage : 2 lignes, régénération de mana et mana max), « ↺ Défaut ». Guerrier à 5 d'armure → en partie +5 armure, et l'écran des étendards affiche « Passif : +5 armure ». Pareil Archer, Croisé, Pillard, Alchimiste, Vétéran (cœurs).
- [x] Écran des étendards : sous le passif, une ligne « Bonus : +2 Max Health » par bonus d'attribut du kit du niveau du joueur (pourcentages pour les multiplications) ; le bonus est bien appliqué en partie.
- [x] Fiches qui s'additionnent : plastron au niveau 1, fiche niveau 2 avec juste un objet → au niveau 3 le plastron est toujours là. Plastron de fer au niveau 5 → remplace celui en cuir. Épée de fer au niveau 5 → remplace l'épée de pierre (même famille d'arme) ; même objet → la quantité du niveau le plus haut.
- [x] Éditeur : un niveau montre en gris ce qu'il hérite (« (niv. 1) ») : équipement, objets, bonus ; ✖ gris = retiré à partir de ce niveau (ligne barrée « (retiré) », ↺ pour annuler) ; « Définir » sur un niveau au-dessus d'une fiche crée une fiche vide (tout est hérité).
- [x] Bonus d'attribut au niveau 1 (ex. +2 PV du Croisé) : toujours actif au niveau 3 même s'il y a une fiche au niveau 2.

### Plume du Phénix en solo, jonction du jardin
- [x] Solo (ou tous les coéquipiers tombés) : dernière vie perdue avec une Plume du Phénix dans l'inventaire → relevé sur place (ou à l'entrée de l'étage s'il est tombé dans le vide), plume consommée, message ; sans plume → tombé comme avant. En coop avec un coéquipier debout : la plume n'est pas utilisée automatiquement.
- [x] Jonction île / jardin : plus de bande rectangulaire ni de falaise droite ; largeur qui passe en douceur de l'île au jardin, bord qui ondule, dessous qui s'amincit vers les bords ; dessous du jardin dans la roche du thème (pierre de l'End / obsidienne à la Faille, netherrack au Nether, grès au Désert…).

### Butin par joueur (coffres), style du nom des boss
- [x] Coop : deux joueurs ouvrent le même coffre de salle → chacun voit le butin complet (« Coffre (ta part) »), ce que l'un prend ne disparaît pas chez l'autre ; ce qu'on y laisse reste dans sa part ; le couvercle s'ouvre et se referme.
- [x] Pareil pour : salle secrète, coffre bonus (course gagnée), coffres cachés du jardin, coffre du gardien (la clé l'ouvre pour toute l'équipe, puis chacun a sa part ; doublé par la Razzia du Pillard).
- [x] Tonneaux : toujours partagés.
- [x] Pillard (Butin gras) : un objet en plus dans SA part seulement.
- [x] Après un redémarrage du serveur en pleine forteresse : les coffres pas encore ouverts redeviennent des coffres normaux (pleins), rien n'est perdu.
- [x] Éditeur › Boss (et fiches des gardiens / Seigneurs) : à côté du nom, ■ couleur (clic = couleur suivante, puis aucune), B gras, I italique, ? brouillé ; le nom change dans le champ ; en jeu le nom au-dessus du boss et dans sa barre suit le style.
- [x] Couleur du nom des boss : le bouton ■ ouvre une palette (16 couleurs, survol = aperçu « Nom du boss », couleur actuelle encadrée en jaune, « Aucune », « Annuler ») ; clic = couleur appliquée, retour à la fiche.
- [x] Étendards › Kit : plus de bouton « Charger les kits d'origine » ; un étendard sans fiche montre directement son kit actuel (niveaux 1, 2 et 5 créés tout seuls), rien ne peut plus être écrasé.
- [x] Bonus d'attributs du kit : « + Attribut » ouvre la liste de tous les attributs (vanilla + mods, recherche) ; le bouton de chaque ligne affiche le nom traduit (identifiant en info-bulle) et rouvre la liste pour le changer.

### Animations, 2e lot
- [x] Écran de chargement : au-dessus de la jauge, une île en pixels se construit avec la progression (dessous rocheux de la pointe vers le haut, herbe de gauche à droite, forteresse rangée par rangée, drapeau qui ondule à la fin) ; elle flotte, des nuages passent.
- [x] Prisonnier libéré : les 4 côtés de la cage tombent comme des grilles, ses fers sautent (bouts de chaîne qui volent), il court vers une porte de la salle puis disparaît dans un nuage (~4 s).
- [x] Jardin : la nuit, lucioles vert-jaune ; le jour, petits papillons colorés et pétales qui tombent ; 2-3 poissons tropicaux dans le bassin (pas au Nether) ; l'esprit égaré flotte de haut en bas en tournant, avec une traînée de lumière.
- [x] Pièges : la dalle tremble de plus en plus (poussière dessous) puis tombe dans le vide en tournoyant ; un lanceur rougeoit une demi-seconde (lueur rouge + clic) avant de tirer, la flèche part vers ta position à ce moment-là.
- [x] Mort sans vie : la stèle (ta tête) sort du sol en tournant, puis le vrai bloc est posé ; ranimer pendant ce temps marche.
- [x] Plume du Phénix (sur une stèle, ou en solo) : colonne de flammes en spirale et ailes de feu qui battent dans le dos du joueur relevé.
- [x] Fiole de vie : un cœur grossit au centre de l'écran puis file en arc vers la ligne des vies du HUD et y éclate en anneau.
- [x] Charge de brèche : clic sur le mur fissuré → la charge (tonnelet sanglé, sceau rouge, mèche) se colle sur la face tournée vers toi, la mèche grésille 2 s, elle clignote, puis explose : le mur part en éclats vers toi et retombe, secousse ; une 2e charge pendant la mèche est refusée (« Une charge grésille déjà ici »).
- [x] Coffres par joueur : petit scintillement doré au-dessus des coffres que TU n'as pas encore ouverts (les autres ne voient que les leurs).
- [x] Fin de partie : panneau en haut de l'écran avec l'étendard qui flotte, sa barre d'XP se remplit (« +N XP ») ; à chaque niveau franchi : éclair doré, bannière qui brille, son, « NIVEAU N ! » et la récompense (kit, trait, passif, broderie, maîtrise).
- [x] Salle de l'autel : le cristal pulse (anneau violet, étincelles, son grave), de plus en plus vite et fort à chaque vague ; onde de lumière à chaque nouvelle vague ; les monstres sortent du sol.

### Onglets créatifs
- [x] 4 onglets à la suite : « Wave Survivor » (autels, objets, consommables, équipement et armures, objets de Conquête, clés et coffres roulette), « Wave Survivor — Monstres » (19 œufs), « Wave Survivor — Reliques » (toutes les reliques, légendaires, Faille, Reliquaire scellé), « Wave Survivor — Construction & Kingdom » (tours, Baraquement, remparts, porte, pièges, engins de siège, brasier, sanctuaire du Séraphin, blocs décoratifs et utilitaires).
- [x] Aucun objet ne manque (comparer avec l'ancien onglet unique) ; titres en français et en anglais.

### Astrolabe de fusion (reliques Curios d'autres mods)
- [x] Build : `libs/curios-forge-5.14.1-deobf.jar` présent (ignoré par git) → build hors ligne OK ; sans Curios dans l'instance, le jeu démarre, le bloc existe, l'écran affiche « Requires Curios ».
- [x] Recettes : Catalyseur (glowstone, améthyste, prismarine, diamant, or) ; Astrolabe (or, quartz lisse, blocs d'améthyste, catalyseur). Catalyseur en vente chez l'Intendant du camp de Conquête (18 Sceaux). Onglets : Astrolabe dans Construction, Catalyseur dans Reliques.
- [x] Bloc : socle 16 × 8 × 16, anneaux qui tournent (extérieur / intérieur en sens opposés), cœur lumineux qui tourne, se casse à la pioche et se ramasse ; les objets posés tombent si on le casse.
- [x] Interface : onglets Fuse / Separate (cases qui changent selon l'onglet), titre, gemmes Same slot / Different relics / Never fused / Catalyst (vert, rouge, gris en attente), fantôme du catalyseur, coût 40 PR (rouge s'il manque), bouton à 3 états ; textes FR et EN.
- [x] Refus : deux reliques identiques, une relique de Wave Survivor, une relique fusionnée, slots différents, pas de catalyseur, PR insuffisants → message ; liste noire dans config/wavesurvivor/fusion.json (ids ou #tags), coûts et catalyseur réglables.
- [x] Fusion : les deux reliques flottent sur le bloc, puis tournent en spirales opposées de plus en plus vite et se rapprochent, anneaux ×8, cœur qui grossit, particules ; contact : flash, onde au sol, sons ; la relique fusionnée apparaît au centre et grandit ; 40 PR et 1 catalyseur consommés ; résultat dans le grand serti (dessiné ×1,5).
- [x] Relique fusionnée : nom « Relique 1 + Relique 2 », icône = forme de la 1re aux couleurs de la 2e (recoloration ; repli : la 1re relique), infobulle (slot, effets de chaque composante en turquoise / violet, fusion unique, séparable).
- [x] Équipée : seulement dans son slot d'origine ; les effets et attributs des DEUX reliques s'appliquent ; retirée → ils disparaissent ; mort → rien n'est dupliqué (pas de copie lâchée) ; reconnexion → effets toujours là.
- [x] Séparation (20 PR) : la relique fusionnée tremble, se fend, les deux reliques partent en spirale et se posent dans les cases de sortie, NBT intacts (enchantements, charges…).
- [x] (correctif) Textes de l'écran de l'astrolabe nettement plus grands et lisibles (onglets, contrôles en vert / rouge, coût, bouton).
- [x] (correctif) Relique fusionnée « Ring » : refusée dans tous les autres slots Curios (pieds, collier, charme…), acceptée seulement en anneau ; l'infobulle de Curios dit « Slot: Ring » (plus la liste de tous les slots).
- [x] (correctif) Bonus : la fusion Anneau de récupération + Anneau de mana donne bien les attributs des DEUX anneaux (mana max, régénération…), visibles dans « When worn as ring: » et dans l'écran des attributs ; rien de compté deux fois.
- [x] (correctif) Infobulle : sous chaque relique d'origine (turquoise / violet), ses effets (« +100 Max Mana »…), puis ses lignes d'info habituelles.
- [x] Le journal (latest.log) contient « [Fusion] Intégration Curios active ».
- [x] (correctif animation) Fusion complète : les reliques partent de leurs places (forme à gauche, couleurs à droite), spirale sans saut, anneaux qui ralentissent sans revenir en arrière à la fin ; la relique fusionnée ne disparaît pas entre le contact et l'arrivée du serveur ; cœur caché tant qu'elle est au centre.
- [x] (correctif animation) Séparation complète : les deux reliques finissent pile à leurs places, le cœur repousse doucement (~0,5 s) ; balancement des reliques fluide.
- [x] (correctif) Écran de l'astrolabe zoomé ×2 (réduit tout seul si la fenêtre est trop petite) : cases, objets, textes, infobulles et clics (prendre / poser / maj-clic / glisser) tombent juste.
- [x] (correctif) Bonus identiques additionnés : Hydrocharge + Cryostorm → « When worn as bracelet: +50% Elemental Permeability » (une seule ligne) et +50 % réels dans les attributs.
- [x] (correctif) Infobulle de la fusion : sous chaque bracelet, son bonus puis sa description complète (« Enables Elemental Interaction… », texte du passif), sans le nom du mod, l'identifiant ni les lignes Curios en double.
- [x] (correctif) Infobulle : les effets non chiffrés de la section Curios d'une relique d'origine s'affichent (Poisonward Ring → « Grants poison immunity ») ; l'immunité marche bien avec la relique fusionnée portée.
- [x] (correctif) Conquête : les Fioles d'alchimiste trouvées dans les coffres ont un nom (« Fiole de gel Niv. 1 »…), une couleur et un effet ; une ancienne fiole vide devient une vraie fiole dès qu'on la prend dans l'inventaire ; plus de « item.wavesurvivor.alchemy_flask.effect.empty ».

### Musique de la Conquête
- [x] Camp de départ / camps / îles : musique calme ; entrer dans le bâtiment de la forteresse → musique du thème (fondu 2 s) ; jardin, salle piégée, salle de l'autel (pendant la défense) : leur musique ; combat du gardien : boss ; forteresse du Seigneur : ambiance « warlord » puis combat « warlord_boss » ; sortie de la Conquête : retour à la musique normale.
- [x] Sans fichiers .ogg : musiques vanilla proches (Pics gelés, désert, Nether, End, Dragon…) ; avec un fichier dans assets/wavesurvivor/sounds/music/conquest/<nom>.ogg : il est joué à la place (variantes _2…_4 au hasard).
- [x] Éditeur › Partie : « Musique : oui / non » et « Musique du plus avancé / par joueur » ; en mode « plus avancé », un joueur dans la forteresse fait entendre la musique de la forteresse à ceux restés au camp ; en « par joueur », chacun la sienne.
- [x] Le curseur « Musique » des options règle le volume ; pas de musique vanilla par-dessus.
- [x] (correctif) Écran de l'astrolabe à la taille d'une interface vanilla en échelle 2 (quelle que soit l'échelle choisie ; réduit si la fenêtre est petite).
- [x] (correctif) Plus de liste de contrôles : au survol du bouton Fuse / Separate refusé, la (les) raison(s) en rouge (« Pas le même slot », « Catalyseur manquant », « Pas assez de PR »…). Aperçu du nom fusionné en turquoise en haut à droite.
- [x] (correctif) « Shape », « Colours », « Fused relic » dans la police des onglets (Cinzel), descendus sous leurs sertis.
- [x] Noms fusionnés : Ring Of Salted Depths + Guided Currents Ring → « Ring Of Salted Currents » ; Hydrocharge + Cryostorm Bracelet → « Hydrostorm Bracelet » ; Pocket Black Hole + Elytra-Jetpack Component → « Jetpack Black Hole » ; Bottled Fairy Dust + Champion Belt → « Champion Fairy Dust » ; Sigil of the Spider Sorcerer + Conjurer's Talisman → « Sigil of the Spider Conjurer » ; Ring of Recovery + Ring of Mana → « Ring of Recovery and Mana ». Les deux reliques d'origine restent listées dans l'infobulle ; renommer à l'enclume reste possible.
- [x] Conquête : les jarres (salle du trésor, îles d'événement) se cassent à la main : bruit de poterie, éclats, pas de jarre ni de tessons ; 25 % de chance (réglable : éditeur › « % Sceaux jarres ») de lâcher 1-2 Sceaux (+1 toutes les 6 forteresses). Le reste de la forteresse reste incassable.
- [x] (correctif) Coffres par joueur : chacun tire SON butin dans la table du coffre (même sorte, même palier) → deux joueurs n'ont pas le même contenu ; coffre du gardien doublé par la Razzia : doublé pour chacun.
- [x] (correctif) Îles des forteresses : plus de face verticale ni de morceau tranché (côtés ouest / nord : l'île dépassait la grille du générateur et était coupée net) ; contour organique tout autour ; jonction avec le jardin qui reste dans la silhouette et s'amincit sur les bords. Vérifier aussi que la forteresse, le pont, le camp et l'éditeur de salles (/ws conquest room edit) sont bien placés (marge de la grille passée de 14 à 26).
- [x] Musiques livrées (14 .ogg) : chaque lieu joue son morceau (camp, 6 thèmes dont désert avec sa variante fortress_desert_2 tirée au hasard, jardin, piège, autel, boss, Seigneur, combat du Seigneur) ; pas de musique vanilla par-dessus.
- [x] Forge de guerre : un livre de sorts (Iron's) s'y pose (« Livre de sorts ») ; chaque forge tire au hasard parmi +25 mana max, +4 % réduction de recharge, +4 % réduction d'incantation, +6 % régénération de mana, +3 % puissance des sorts (× rareté : ×1,5 / ×2 / ×3) ; cumul sans limite ; bonus visibles dans « When in spellbook slot » et appliqués quand le livre est équipé ; récapitulatif de la forge à jour.
- [x] Boss : plus jamais l'affixe « Vampirique » ni « Régénérant » au tirage (hordes, Kingdom, Conquête…) ; seul un boss réglé en mode « fixe » avec ces affixes cochés les garde.
- [x] Mage (Conquête) : les sorts de départ du livre ne sont plus verrouillés (on peut les retirer à la table d'inscription et les améliorer) ; texte du passif à jour (FR / EN).

### Savoir-faire des étendards, Étendard du Croisé, nouveaux butins, chaudron
- [x] Écran des étendards : section « Savoir-faire » en bas à gauche : niveau, objet, « = » ingrédients ; grisé + 🔒 tant que le niveau n'est pas atteint ; infobulles sur les objets.
- [x] En Conquête avec l'étendard au bon niveau : la recette marche à l'établi (et dans la grille 2 × 2 si elle tient) ; avec un autre étendard ou un niveau trop bas : rien ; hors Conquête : rien ; les recettes normales des objets marchent toujours.
- [x] Recettes : Guerrier (pain béni 3, bandages 6, pomme sanctifiée 9) · Archer (flèches bénies 2, lanterne de vigie 5, flèches souillées 8) · Mage (tissu magique 3, lanterne 5, relance 7, plume du Phénix 9 — Iron's requis) · Pillard (charge de brèche 2, relance 6, 2 lanternes 9) · Croisé (bandages 2, bannière de ralliement 5, totem de grâce 8) · Alchimiste (bandages 3, fiole du Néant 5, élixirs résistance / force 7, fiole de vie 10) · Vétéran (pain béni 3, relance 6, plume du Phénix 9).
- [x] Étendard du Croisé : donné au Croisé en entrant (objet rouge) ; clic droit au sol → bannière rouge plantée (son, particules), l'ancienne disparaît ; recharge 30 s ; le passif (+résistance) et « Étendard renforcé » (Régénération) agissent autour ; refusé aux autres étendards ; retiré en sortie ; indépendant de la Bannière de ralliement (qui garde sa règle des étages nettoyés).
- [x] Butins : sorcières, blazes, évocateurs, sorciers des neiges, Djinns, cubes de magma, endermen, néantides → poudre de glowstone ; squelettes, vagabonds, momies, zombies, pillards, piglins, koboletons, scarabées, draugrs → poudre à canon ; sorcières, villageois zombies, évocateurs… → fioles vides. Visibles et modifiables dans l'éditeur (fiche de chaque monstre › butin) ; « Importer » les monstres par défaut les reprend.
- [x] Chaudron d'alchimiste d'Iron's : dans la salle d'enchantement, au camp de départ et aux camps intermédiaires, sans panneau ; utilisable normalement.
- [x] Carte de Conquête : chaque île de combat révélée montre l'image de son thème (Pierre, Nether, Givre, Désert, Faille, Ruines moussues), cohérente avec le nom du thème au clic ; île non révélée et thème perso : image « combat » habituelle ; survol / clic calés sur la nouvelle image.
- [x] (correctif) Boss du sommet (gardien ou Seigneur) : à son apparition, les joueurs trop proches du centre sont repoussés ; il reste figé et invincible (aura qui pulse) pendant la fin de la cinématique PUIS 2 s (« Le gardien s'éveille… »), sans compétences ni affixes ; rugissement à l'éveil, puis il attaque.
- [x] (correctif) Jardin : une allée (chemin) part de l'avant de la forteresse, contourne la tour d'angle sud-est et mène au portail du jardin ; terrain garanti dessous, rien ne bloque le passage ; pas de nouvelle falaise sous l'île.

### Forteresse de la Faille : façades A1 / A2, tours fracturées
- [x] `/ws conquest fortress rift A1` puis `A2` : la forteresse Faille suivante prend ce style ; sans la commande, le style est tiré (50/50) et reste le même pour la même graine (reprise de partie).
- [x] A1 « Ogives élancées » : soubassement obsidienne + frise ciselée, contreforts fins avec lanterne d'âme sous chaîne, ogives (verre teinté, filet violet, clé d'améthyste), corniche prismarine + froglight, end rods, créneaux coiffés de purpur sur chaque terrasse.
- [x] A2 « Rempart de guerre » : contreforts massifs cerclés de dalles, meurtrières à barreaux au rez-de-chaussée, ogives aux étages, bandeau prismarine, mâchicoulis + créneaux au dernier étage.
- [x] Aucune fenêtre renfoncée ne perce une salle (de l'intérieur : pas de trou dans les murs, le verre reste au ras quand une salle est derrière) ; pas de créneau collé contre l'étage du dessus.
- [x] Porte principale : encadrement (briques en A1, blackstone poli en A2), clé (améthyste / deepslate ciselé), une lanterne de chaque côté ; toujours une seule porte, herse et passage inchangés.
- [x] Tours d'angle et tourelles du sommet : cassure à mi-hauteur avec cœur d'améthyste + froglight, tronçon du haut qui flotte (filet de verre violet), flèche en tuiles de deepslate + end rod, débris en orbite ; pas de trou où se coincer dans la cassure ; aucun chemin de ronde coupé.
- [x] Belles de loin, pas de chute de FPS ; les autres thèmes n'ont pas changé.

### Forteresses : façades, tours et porte des 5 autres thèmes
- [x] `/ws conquest fortress <stone|nether|frost|desert|ruins>` (sans style) : la forteresse suivante prend ce thème ; même graine = même rendu à la reprise ; un thème perso (`conquest_themes.json`) garde l'ancien extérieur.
- [x] Pierre : pied en pierre brute / andésite, contreforts, meurtrières en croix au rez-de-chaussée, fenêtres géminées à volets aux étages, étendards rouge et or, mâchicoulis au dernier étage ; tours à couronne, cône en tuiles de deepslate et fanion.
- [x] Nether : assises rouges, soubassement blackstone dorée, contreforts coiffés d'or ; **lave derrière des barreaux au rez-de-chaussée, qui ne coule jamais** (y compris au chargement de la forteresse), magma au pied ; verre orange sous clé d'or aux étages ; tours à bandes + brasier (feu permanent).
- [x] Givre : piliers de quartz à cœur de glace, fenêtres bleu clair, corniche enneigée et glaçons (glace compacte, **ils ne fondent pas**, la neige près des lanternes marines non plus) ; tours à flèche de glace et cristal.
- [x] Désert : talus en gradins, colonnes, fentes sous clé d'or, frise émaillée orange / cyan, merlons à degrés ; porte en pylône + 2 obélisques (décalés à côté des tours de garde) ; tours effilées à coupole bulbe.
- [x] Ruines : pierre moussue, contreforts tronqués avec azalées, baies éventrées avec froglight verdoyante, lierre, créneaux éboulés ; tours au sommet effondré avec un arbre dedans ; **aucun arbre ni feuillage ne gêne un passage**, les tourelles du sommet restent plus hautes que l'arène (pas de brèche).
- [x] Partout : aucune fenêtre qui perce une salle (de l'intérieur, murs intacts), une seule porte (passage, herse et tours de garde inchangés), lanternes de la porte sous le linteau ; rendu de loin correct, pas de chute de FPS.

### Némésis
- [x] `/ws conquest nemesis` dans une forteresse : il sort du sol au prochain étage « Nettoyer » / « Contre la montre », dans la plus grande salle ; titre avec son nom (« Vrask l'Écorcheur »…) et une réplique, barre de boss rouge avec ses affixes et son rang, contour lumineux, fil d'événements.
- [x] Sous 30 % de PV : il se fige (invulnérable), réplique adressée au dernier joueur qui l'a touché (titre pour lui, fil pour tous), fumée, il disparaît et laisse un **Lambeau de \<nom\>** ; l'étage se termine normalement (il compte comme abattu).
- [x] Carte : un **crâne rouge** sur une île de forteresse 2 rangées plus loin (jamais la suivante), visible même si l'île n'est pas révélée ; ligne « ☠ Némésis : rôde ici » dans la fiche ; crâne rouge vif (`nemesis_final`) quand le prochain combat est le final.
- [x] Choisir l'île au crâne : il revient (rang 2) avec un affixe de plus, lié à ce qui l'a le plus blessé (flèches → Réflecteur, corps à corps → Blindé, feu → Infernal, sorts → Clignotant, explosions → Volatil, glace → Glacial) et un nouveau surnom ; sa réplique vise le dernier joueur qui l'a touché ; il s'acharne sur lui.
- [x] Éviter l'île au crâne : il se déplace une rangée plus loin ; à la 2e esquive, toutes les forteresses de la rangée suivante portent le crâne.
- [x] Rang 3 (`/ws conquest nemesis 3` pour tester) : il ne fuit plus ; abattu → titre « Némésis abattu ! », +PR pour l'équipe, et en fin de run (encaisser ou game over) chaque joueur reçoit un **Trophée de \<nom\>** (rang, forteresse, affixes vaincus dans l'infobulle), jamais converti en PR.
- [x] Reprise de partie (redémarrage du serveur) : le Némésis, son rang, ses affixes et son repaire sont conservés.
- [x] Éditeur › Conquête › Objectifs › Némésis : dès la forteresse, chance (0 = jamais), PV ×, dégâts ×, PR à sa mort, PR d'un lambeau.

### Équilibrage : PR du butin
- [x] En sortie de Conquête, le butin rapporte 3 fois moins de PR qu'avant (message de conversion) ; l'estimation du butin sur la carte / le HUD et le pari du joueur de dés suivent le même taux ; réglable dans l'éditeur (Conquête › Partie › « Part du butin en PR »).

### Prisonnier libéré : 4 rôles
- [x] Libérer un prisonnier : la récompense habituelle (bénédiction ou objet) est toujours donnée, **et** un rôle est tiré (25 % chacun) : titre « Le prisonnier est … ! », réplique qui nomme le joueur, fil d'événements ; carte : ligne « Prisonnier : … » tant que le rôle attend.
- [x] **Marchand** : à la prochaine forteresse (pas une étape, pas une île Marchand), un marchand « (ancien prisonnier) » dans l'entrée, boutique en sceaux au palier de la forteresse.
- [x] **Éclaireur** : pendant toute la prochaine forteresse, à chaque étage, coffres et murs fissurés signalés (colonnes de particules 30 s) pour toute l'équipe, avec un message.
- [x] **Instructeur** : XP d'étendard tout de suite pour chacun ; sur la prochaine île, les recettes de savoir-faire du niveau suivant marchent à l'établi (l'écran des étendards peut encore les montrer grisées).
- [x] **Rebouteux** : à l'arrivée sur la prochaine île (forteresse ou étape), +1 vie pour chaque joueur (même sans en avoir perdu), son de totem.
- [x] Reprise de partie : rôle en attente et effets de l'île en cours conservés (le marchand revient).
- [x] Éditeur › Conquête › Objectifs › « Prisonnier libéré » : poids des 4 rôles, XP de l'Instructeur.

### Pactes au camp
- [x] Île **Camp** de la carte (pas le camp devant les forteresses) : message d'invitation ; une **Pierre des serments** (magnétite qui luit) près du sentier ; clic droit dessus **ou** sur le Monolithe → vote « Pierre des serments » avec 3 pactes tirés au hasard (malus → récompense) + « Aucun pacte » ; après le vote, la carte s'ouvre tout de suite. Personne ne vote : « Aucun pacte ».
- [x] Pacte scellé : fil d'événements, ligne « Pacte » sur la carte ; il ne s'applique qu'à la **forteresse suivante** (message en y arrivant).
- [x] Malus : Garnison (plus de monstres), Frénésie / Blindés / Venimeux / Volatils / Brutes / Chair fragile / Nuit éternelle / Gardien enragé (mutateur correspondant, cumulable avec une île Maudite), Sans répit (pas de bénédiction de fin d'étage), Élites partout (beaucoup plus d'élites).
- [x] Récompense quand le boss du sommet tombe : au pied du Monolithe (objets du palier supérieur, Reliquaire scellé, clé + sceaux) ou PR pour chacun (Chair fragile, Sans répit) ; fil « Pacte honoré ! ». Encaisser ou tomber avant : rien.
- [x] Reprise de partie pendant la forteresse du pacte : malus et récompense conservés.
- [x] Éditeur › Conquête › Objectifs › « Pactes au camp » : nombre de pactes proposés, PR de Chair fragile et de Sans répit.

### Chronique de fin de run
- [x] Encaisser (ou game over) : ~3 s après le retour dans son monde, l'écran « Chronique de la Conquête » s'ouvre : date, issue (« Butin encaissé » en or / « L'équipe est tombée » en rouge), forteresses conquises, plus haute, durée, difficulté, PR gagnés (butin + Némésis + pactes), équipe avec étendards.
- [x] Frise « Le voyage » : une case par île traversée (icône du type, liseré à la couleur du thème, numéro de forteresse) ; survol : type, thème, boss vaincu ; molette sur la frise si elle déborde.
- [x] « Faits marquants » (molette) : chutes des joueurs (forteresse, étage), boss et Seigneur de guerre vaincus, Némésis (né, enfui face à…, revenu, combat final, abattu par…), prisonniers libérés (rôle), pactes scellés / honorés, avec l'heure.
- [x] « Distinctions » : en solo, ses chiffres (monstres, élites, chutes, sceaux) ; en équipe, le plus de monstres / de chutes / de sceaux ; « Coup fatal au Némésis » s'il a été abattu.
- [x] `/ws chronicle` (et `/ws chronicle 2..5`) et le bouton « Chroniques » de l'écran des Statistiques rouvrent les chroniques ; flèches ◀ ▶ pour passer de l'une à l'autre ; 5 gardées par joueur, après redémarrage aussi.
- [x] Reprise de partie : le journal (îles, faits, chiffres) continue là où il en était.

### Étendards : retouches
- [x] (Croisé) Aura de soin : le Croisé est soigné lui aussi (+1 cœur toutes les 6 s), et l'aura s'applique aussi à 6 blocs autour de son Étendard du Croisé planté (cœurs au-dessus de l'étendard) ; un joueur proche des deux n'est soigné qu'une fois.
- [x] (Étendards) La nourriture et les flèches du kit s'empilent avec celles trouvées en route (coffres, butins, camps) et avec les flèches du Carquois inépuisable (Archer).

### Colporteur des ombres (recoin caché)
- [x] Chaque forteresse a un recoin caché sur un étage, derrière le mur d'une salle de combat, galerie ou salle au coffre : 2 blocs ciselés du thème dans le mur (« légèrement différents »). Le Flair du Pillard et l'Éclaireur le signalent.
- [x] Clic droit sur le mur discret : il s'ouvre (son de piston, fumée), alcôve 3 × 3 éclairée par une lanterne d'âme ; le passage n'ouvre sur aucune salle ni sur l'extérieur.
- [x] 70 % du temps : le **Colporteur des ombres** (marchand ambulant immobile, invulnérable). Sinon : un tonneau garni (butin de salle secrète).
- [x] Clic droit sur le Colporteur : coffre « Offrandes » avec la jauge ; à la fermeture, tout est sacrifié (1 objet = 1 point) ; objets du mod et du kit rendus.
- [x] Jauge pleine (128 au niveau 1, 96 au niveau 2, 64 au niveau 3) = un tirage : surtout des sceaux, parfois Plume du Phénix / Fiole de vie / Relance de bénédiction, très rarement un Reliquaire scellé (annonce à toute l'équipe) ; plusieurs tirages d'un coup si on dépose beaucoup.
- [x] Niveau 2 à 512 objets sacrifiés, niveau 3 à 1536 (message, son) ; progression personnelle, remise à zéro à chaque partie, conservée à la reprise.
- [x] Éditeur › Conquête › Objectifs › « Colporteur des ombres » : chance qu'il soit là, seuils des niveaux 2 et 3. Chronique : « X a trouvé le Colporteur des ombres ».

### Îlot enchaîné (bloc de lancement de la Conquête)
- [x] Bloc « Îlot enchaîné » (onglet créatif, recette : chaînes aux coins, or en haut et en bas, briques de blackstone polie sur les côtés, œil de l'Ender au centre) ; infobulle ; se casse à la pioche au repos, pas pendant le lancement.
- [x] Repos : îlot qui flotte (±0,8 px) et tourne lentement au-dessus du dais, 2 anneaux inclinés qui tournent en sens opposés **sans saut**, 4 chaînes des bornes jusqu'au dessous de l'îlot (légère courbe) ; collision : dais + bornes.
- [x] Clic droit : **écran de lancement comme l'autel**, avec **toutes les Conquêtes de la config** (on choisit laquelle), la difficulté et le bouton « Lancer » ; l'animation ne démarre qu'au clic sur « Lancer ».
- [x] Clic droit : runes actives, cercle de particules de 6 blocs (« approchez-vous »), chaînes qui se chargent (turquoise) puis cassent une à une avec étincelles, îlot qui s'arrache en accélérant, faisceau, onde au sol, flash ; à ~3,9 s **tous les joueurs à 6 blocs entrent dans la Conquête** ; l'îlot redescend, les chaînes repoussent, retour au repos (~6,5 s). Sons de la fiche.
- [x] Mêmes conditions que l'autel (horde de Conquête débloquée, pas de horde / Faille en cours). Conquête déjà en cours : le clic affiche l'état. L'autel + portail marche toujours.
- [x] `/ws conquest nook` : le Colporteur apparaît dans le recoin de la forteresse en cours (tonneau retiré, mur ouvert) ; message avec l'étage et les coordonnées du passage.

### Retouches (bénédictions, salles utilitaires, écran du Colporteur)
- [x] Choix de bénédiction fermé par Échap ou « Fermer » (Conquête comme hordes) : message « Choix de bénédiction mis de côté. [Rouvrir le choix] » ; clic sur le lien = même choix, mêmes cartes ; après avoir choisi, plus de lien. Relancer ou ouvrir « Mes bénédictions » ne poste pas le lien.
- [x] Salles utilitaires : dans une même forteresse, chacune au plus une fois (Forge de guerre, salle d'enchantement, chapelle bénie, chapelle corrompue) ; une Forge au 1er étage = pas de 2e Forge au-dessus.
- [x] Colporteur : nouvel écran (titre « Colporteur des ombres » qui tient dans le cadre, niveau et objets avant le niveau suivant, jauge X / taille avec aperçu pâle de ce qu'on dépose, « N objet(s) : M récompense(s) à la fermeture ! », rappel des objets refusés, survol de la jauge = récompenses possibles) ; dépôt sacrifié à la fermeture, comme avant.
- [x] Arène du sommet pendant le combat : un boss / gardien qui en sort (saut, recul, téléportation) y revient (particules, son) ; un joueur projeté hors de l'arène (hors de la forteresse, sur une terrasse plus bas ou dans le vide) y revient avec « Une force te ramène dans l'arène ! » ; descendre par l'escalier n'est pas bloqué ; plus rien après la mort du boss.
- [x] (Colporteur) Forteresses du Nether : plus jamais de lave dans le recoin ni devant (le recoin évite les niches de lave des salles et les douves).
- [x] (Boss) Un boss de base vanilla (ex. Avatar d'Ignis sur Wither Squelette) tient bien l'arme moddée choisie dans l'éditeur (épée d'Ignis), plus l'arme d'origine du monstre ; un squelette boss avec une épée se bat au corps à corps.
- [x] (Némésis) Fin de partie (encaisser ou game over) avec un Némésis encore en vie : il est gardé pour les joueurs de l'équipe. Partie suivante avec l'un d'eux : « X ne vous a pas oubliés… vers la forteresse N » ; même nom, rang et affixes ; crâne sur la carte deux forteresses avant ; il reparaît vers la forteresse où il aurait dû reparaître (ex. enfui une fois → 2e rencontre). Abattu : il ne revient plus. Plusieurs Némésis gardés : un seul revient, tiré au hasard.
- [x] Salle d'enchantement avec un variant (ex. « enchant ») : seuls les blocs du variant (chaudron, forge arcanique, table d'inscription posés à la main) ; plus d'établis d'Iron's ni de tonneau de lapis ajoutés en plus. Avec le décor généré : établis d'Iron's toujours là.
- [x] Salle d'enchantement livrée avec le mod (« enchant », 13 × 13) : utilisée par défaut (décor généré à 0 tant qu'on n'y touche pas dans l'éditeur), visible dans la liste des variants ; un variant « enchant » du joueur dans config/ passe avant. Ses tonneaux sont des tonneaux de lapis (12 à 24 lapis, 60 % de chance d'un parchemin d'Iron's, parfois 2).
- [x] Salle d'enchantement livrée : une version par thème (pierre = base, Nether, Givre, Désert, Faille, Ruines) avec les blocs du thème (murs, sols, piliers, marches, lanternes d'âme en Givre et Faille), même disposition ; plus d'eau dans les marches.

### Refonte des étendards + Héraut
- [x] Sans Iron's Spells, Dungeons & Combat ou L_Ender's Cataclysm : l'autel, l'Îlot enchaîné et `/ws conquest start` refusent avec « La Conquête nécessite : … » ; l'éditeur (Conquête › Partie) l'affiche en rouge.
- [x] Kits par défaut livrés : Mage et Croisé (tes fiches), Guerrier (niveaux 1 à 10), Héraut (1 à 10) ; Vétéran allégé (casque fer + cotte de mailles + épée en pierre + bouclier + pains ; niv. 2 steaks + bottes en fer ; niv. 5 fer complet + épée en fer, sans Protection).
- [x] Pillard : Larcin lâche au plus 2 objets par étage.
- [x] Mage : plus de « (provisoire) » dans les textes.
- [x] Alchimiste : potions lancées = 3 dégâts d'acide aux monstres touchés ; Distillation toutes les 45 s, 5 au plus, stock rempli au camp ; kit niv. 1 = épée en pierre + 2 Fioles d'acide.
- [x] Guerrier : passif +1/2/3 d'armure et +5/8/12 % de dégâts en mêlée ; Riposte (bloquer = 50 % renvoyés + frappe suivante +30 %) ; Carnage (1 cœur par monstre tué en mêlée, 1/s) ; recette niv. 6 = élixir de force.
- [x] Vétéran : Aguerri (+1 d'armure par forteresse conquise, plafond 3/4/5) ; Sursis (une fois par partie, 1 cœur + 3 s d'invulnérabilité, pas de vie rendue) ; Vétéran des campagnes (+1 cœur max par forteresse conquise sans perdre de vie, 5 au plus, remis à 0 à la perte d'une vie, gardé à la reprise) ; recette niv. 9 = 2 relances.
- [x] Héraut (débloqué en atteignant la forteresse 10) : Cor du Héraut (clic droit = sonner, accroupi = changer ; Charge / Rempart, Élan au niv. 4 ; 8 s pour lui et l'équipe dans le rayon ; recharge 24 s − passif, affichée sur l'objet) ; 6 traits ; maîtrise Ralliement héroïque (touche d'étendard, 1×/forteresse : 3 sonneries 12 s à 16 blocs, moitié des PV, allié tombé ranimé) ; 4 recettes (bandages, élixir de résistance, relance, lanternes vigie).

### Étendard personnalisé + mini-étendards des votes
- [x] Écran des étendards : la rangée est dessinée avec les nouvelles textures (étoffe, bande, pointe, hampe, contour blanc / argent niv. 7 / or niv. 10, emblème) ; sans personnalisation, rendu identique à l'ancien (bande haute, pointe fendue, hampe simple).
- [x] Onglet « Personnaliser » : 7 zones à gauche (motif + pastille de couleur), aperçu animé au centre (la zone survolée clignote), grille des motifs (vignettes, cadenas + « Niv. N », ★ signature), palette (teintures niv. 3, métaux niv. 9, irisé / braise niv. 10, masquée pour une pointe sans frange), case « Éclat » (niv. 10).
- [x] Avant le niveau 3 : tout verrouillé, « Niveau 3 ». Déblocages par étendard (un Guerrier niv. 10 ne débloque rien pour le Mage).
- [x] Sauvegarder (« Modifications non sauvegardées » tant qu'on n'a pas sauvegardé, bouton marqué ✦), Aléatoire (seulement le débloqué), Réinitialiser, Copier / Coller un code (WSB1-…) ; code invalide → message ; code avec des décors verrouillés → ils sont retirés + message. Le design reste après déconnexion / redémarrage.
- [x] Carte de la Conquête : à côté de chaque île votée, le mini-étendard + la tête de chaque votant (décalés au-delà de 3) ; panneau de détail : étendards de toute l'équipe, pleins pour cette île, à 35 % avec « → île » pour ceux qui votent ailleurs ; infobulle (pseudo, étendard, niveau). Écran d'événement : mini-étendards dans chaque option votée.
- [x] `/ws banner` (tous les joueurs, partout) : ouvre l'écran des étendards ; onglets « Choisir » / « ✎ Personnaliser » bien visibles en haut à gauche (l'onglet ouvert est grisé) ; hors partie, le choix vaut pour la prochaine Conquête ; la personnalisation se sauvegarde aussi.
- [x] (Colporteur) Son nom ne se voit plus à travers le mur du recoin ; il s'affiche seulement en le visant de près.
- [x] Salle d'enchantement livrée (tous les thèmes) : 2 tables d'enchantement (bas et haut niveau), plus de tonneau à la place de la 2e.

### Étendards plantés + éclats des tonneaux
- [x] Étendard du Croisé : la bannière plantée est l'étendard personnalisé du joueur (étoffe, décors, couleurs animées, contour selon le niveau, emblème au centre, hampe en chêne noir), visible des deux côtés, léger balancement, tournée face au joueur ; pas de collision, cassable, ne lâche rien.
- [x] En replanter un ailleurs : l'ancien disparaît (nuage) ; l'aura de soin marche toujours autour.
- [x] Bannière de ralliement : même rendu (étendard du joueur qui la plante) ; la replanter retire l'ancienne ; la réapparition au ralliement marche toujours.
- [x] Charges de brèche : environ 2× plus fréquentes dans les coffres ; 5 % de chance dans chaque tonneau qui contient du butin (réglage « % Charge de brèche » dans Conquête › Butin › Tonneaux). Éclats du Séraphin restés à 8 %.
- [x] Écran du Colporteur : « Niveau N » à gauche, « niveau suivant dans X objets » à droite sans chevauchement ; compteur « X / Y » centré dans la jauge ; textes entiers (réduits s'ils sont trop longs, plus coupés).
- [x] Fin de partie : le panneau d'XP d'étendard (en haut) affiche l'étendard personnalisé du joueur (décors, couleurs, contour selon le niveau), qui flotte et brille au passage de niveau.

### Doctrine des étendards (Renommée, défis, voies, titres) — Croisé d'abord
- [x] Onglet « ★ Doctrine » (en haut à droite) : Renommée (5 étoiles, barre vers la suivante, infobulle des récompenses), points (dispo / total), 3 défis du Croisé avec barres de progression et infobulles ; autres étendards : « arrivent bientôt ».
- [x] Défi « Lumière bienfaisante » : l'Aura de soin compte les PV réellement rendus (toi + alliés) ; « Rempart vivant » : dégâts encaissés ; « Croisade » : monstres tués. Réussite : message, son, +XP, motif débloqué (Croix / Écus / Couronne dans Personnaliser), +1 point.
- [x] Voies : cliquer un palier l'achète (coût cumulé 1 / 3 / 6), recliquer le retire ; une seule voie active ; renfort du passif (2 × 1 point) ; refus si pas assez de points ; boutons grisés pendant une partie (« se change hors partie »).
- [x] Lumière I : aura à 9 blocs ; II : retire un effet négatif ; III : +1 charge de Relève au départ et au max, le relevé a 10 s de Résistance I + Régénération II.
- [x] Bastion I : passif de résistance actif seul ; II : 20 % des dégâts de mêlée renvoyés ; III : sous 30 % PV, Absorption III 6 s (1 fois par étage, message + son d'enclume).
- [x] Zèle I : Ferveur / Jugement seul ou près de l'étendard (Jugement aussi contre ceux qui t'attaquent) ; II : +1 cœur par kill ; III : Cri de ralliement à chaque étage.
- [x] Renfort du passif : résistance du Croisé ×1,5 / ×2 (plafond 60 %).
- [x] Cri de ralliement : rugissement + cor + cloche bien audibles, chaque joueur touché entend le cor, particules.
- [x] Étoiles (tester avec de l'XP via config ou longue partie) : annonce dans le chat, ★ brodées au-dessus de la hampe (écran, votes, étendard planté, fin de partie), ★2 halo « Renommée », ★3 particules autour de l'étendard planté, ★5 couleur Aurore + hampe dorée ; « Niv. 10 ★★ » dans les infobulles des votes.
- [x] Fin de partie après le niveau 10 : la barre remplit l'étoile suivante, éclair + son au passage d'une étoile.
- [x] Titres : bouton « Titre : … ▼ » → menu déroulant : Automatique (Renaissance + Faille, comme avant), Aucun, puis tous les titres débloqués (Renaissance 1-5, Faille, Maître …, … illustre), colorés, ✔ sur le choix ; clic ailleurs = ferme. Affiché devant le pseudo dans le chat et le Tab, partout.
- [x] Commandes de test : `/ws conquest doctrine points <n>` (points bonus pour l'étendard choisi), `/ws conquest doctrine challenge <1-3>` (défi réussi : message, XP, motif, point) et `… challenge <1-3> reset`.
- [x] Île de départ : atelier avec la nouvelle disposition (3 fumoirs à l'est ; au fond : 2 hauts fourneaux, établi, 2 fours, enclume, table de forgeron, meule, enclume arcanique, chaudron d'alchimiste ; à l'ouest : table d'inscription sur 2 cases et forge à parchemins), tout orienté vers l'intérieur ; sans Iron's : seulement les blocs vanilla.
- [x] Onglet Choisir (Croisé avec Doctrine) : passif avec la valeur renforcée et « (Doctrine : +50/100 - [x] Onglet Choisir (Croisé avec Doctrine) : passif avec la valeur renforcée et « (Doctrine : +50/100 %) » ; avec Bastion I, « en permanence » ; sous le passif : « ✦ Doctrine : Bastion III » + un résumé vert de chaque palier ; infobulles des traits modifiés (Aura, Relève, Ferveur, Jugement) et texte de la maîtrise (Zèle III) avec une ligne « ✦ … ».

### Doctrine des 7 autres étendards (`/ws conquest unlock` débloque tous les étendards, Héraut compris ; `/ws conquest doctrine points 8`)
- [x] Guerrier — Rempart : bouclier +½ cœur / Second souffle 6 cœurs + Résistance I / Dernier rempart ×2 ; Fureur : Brute sans malus d'armure / +5 % par kill en mêlée (5) / Briseur +30 % ; Gladiateur : 20 % Lenteur II / Riposte 75 % / coup chargé 50 % autour. Défis : 200 blocages, 15 000 dégâts en mêlée, 50 élites.
- [x] Archer — Chasseur : Tireur d'élite +45 % / tir chargé = surbrillance 6 s / +20 % contre une cible qui brille (avec les reliques Traque : les deux bonus s'ajoutent) ; Mitrailleur : Volée 5 flèches / Carquois 1 flèche / 2 s (64) / Pluie de flèches 8 s ; Rôdeur : +15 % vitesse sans monstre à 6 blocs / tir chargé gros recul / kill à distance +1 cœur. Défis : 1 000 touches, 30 élites à distance, 300 kills à distance.
- [x] Mage — Archimage : Canalisation +25 % / +5 % puissance par kill (3) / Arcanes libres +100 % ; Tisseur : Surcharge +25 % / Écho +20 % / Arcanes libres remet les recharges à zéro ; Gardien : Bouclier arcanique 20 s / Élémentaliste +20 % / sous 30 % PV 50 mana → 3 cœurs. Défis : 15 000 dégâts de sorts, 300 kills, 10 forteresses.
- [x] Pillard — Pilleur : Butin gras +2 / Larcin 10 % (4) / Razzia triplée ; Berserker : Fracas 75 % / hache +20 % sous 50 % PV / kill = Force I 4 s ; Contrebandier : Marchandage −40 % / Flair 60 s / +1 Charge de brèche par forteresse. Défis : 100 coffres ou tonneaux, 2 000 Sceaux, 300 kills à la hache.
- [x] Alchimiste — Distillateur : fiole toutes les 30 s (7) / 25 % de fioles niv. 2 / Grand œuvre ×2 ; Grenadier : Mixture +100 % rayon / acide 6 / Lenteur II 3 s ; Herboriste : Panacée 4 cœurs / Économe 45 % / potion bue = +2 cœurs aux alliés. Défis : 200 potions, 3 000 dégâts d'acide, 100 fioles.
- [x] Vétéran — Briscard : Vieux briscard +20 % / Aguerri +3 / +2 % vitesse d'attaque par kill (10, remis à 0 par étage) ; Survivant : Sursis ×2 / Endurci −25 % / vie perdue = −2 cœurs de campagne seulement ; Stratège : Tacticien +2 cartes / Réparations 2 % / Relance de bénédiction par forteresse. Défis : 15 forteresses, 5 000 dégâts encaissés, 300 kills.
- [x] Héraut — Ménestrel : Fanfare 3 cœurs / Contre-chant 2 effets / Ralliement héroïque tous les PV ; Clairon : Son perçant 6 blocs Lenteur III / Marque +30 % / 15 % d'étourdir ; Chef de guerre : Hymne +3 solo / Double cor recharges −25 % / Charge +25 %. Défis : 150 sonneries, 500 joueurs touchés, 300 kills.
- [x] Pour chaque étendard : renforts du passif (valeur ×1,5 / ×2), onglet Choisir qui montre la voie, infobulles des traits/maîtrise avec « ✦ … », lignes vertes sous le passif.

### Choix de la première forteresse (3 chemins)
- [x] Salle d'attente : une fois les étendards choisis et le compte à rebours fini, la carte s'ouvre : le camp en bas, 3 forteresses Combat de thèmes différents, chacune avec sa suite ; pas de bouton « Encaisser » ; sous-titre « Choisis ton chemin… ».
- [x] Barre d'action : « Votez pour la première forteresse… » ; écran fermé par Échap → il se rouvre toutes les 10 s pour qui n'a pas voté.
- [x] Après le vote : écran de chargement, la forteresse du thème choisi se pose au bout de la plateforme, puis la partie démarre (« La forteresse se dresse… » en attendant).
- [x] La suite de la carte part bien de l'île choisie ; numéros des forteresses corrects (la première = 1) ; Seigneur de guerre toujours au bon rythme.
- [x] Reprise d'une partie sauvegardée : inchangée (repart de la forteresse en cours).

### Salle d'attente sans compte à rebours
- [x] Solo : rien ne part tant que l'étendard n'est pas validé (on peut regarder la Doctrine tranquillement) ; barre « Choisis ton étendard · 0/1 prêt(s) » ; dès la validation (ou la fermeture de l'écran) → vote de la première forteresse.
- [x] À plusieurs : moins de la moitié prête → on attend sans limite ; dès que la moitié a choisi → « Départ forcé dans 60 s · x/y prêt(s) », puis départ ; tout le monde prêt avant → départ immédiat.
- [x] Reprise d'une partie sauvegardée : ancien délai (10 s pour revenir) inchangé.
- [x] Héraut : sonnerie Charge → effet « Charge du héraut » (icône de cor, durée restante, niveau II avec Chef de guerre III) + message ; portées doublées (sonneries 16/20/24, Son perçant 8, Marque 24, Ralliement héroïque 32).

### Consommables de la Conquête (savoir-faire ; textures provisoires vanilla en attendant PixelLab)
- [x] Guerrier niv. 4 — Pierre à aiguiser (silex + pierre + pépite de fer) : effet « Lame affûtée » 90 s, +20 % en mêlée.
- [x] Archer niv. 3 — Flèches spectrales ×4 (4 flèches + poudre lumineuse) ; niv. 6 — Flèches explosives ×4 (4 flèches + poudre à canon + ficelle) : explosion de 2 blocs, 6 dégâts, aucun bloc cassé, joueurs épargnés.
- [x] Mage niv. 4 — Cristal de mana (+150 mana) ; niv. 8 — Encre runique (toutes les recharges à zéro). Sans Iron's : message, pas consommé.
- [x] Pillard niv. 3 — Bombe fumigène : monstres à 6 blocs perdent leur cible (et ne la reprennent pas 4 s), aveuglés + ralentis ; invisibilité 4 s.
- [x] Alchimiste niv. 3 — Grenade d'acide (fiole + œil d'araignée + poudre) : 8 dégâts (11 avec Grenadier II) + Lenteur II, profite de Mixture/Économe ; 20 % des fioles de Distillation sont des grenades ; niv. 7 — Fiole de transfusion : clic droit sur un allié, jusqu'à 4 cœurs donnés (on garde 1 cœur).
- [x] Vétéran niv. 3 — Ration de campagne ×2 (6 de faim, Résistance I 10 s) ; niv. 6 — Kit de réparation (25 % de chaque pièce d'armure).
- [x] Croisé niv. 4 — Huile bénite (fiole + rayon de miel + éclat de grâce) : effet « Arme bénie » 2 min, +30 % en mêlée contre les morts-vivants.
- [x] Héraut niv. 8 — Partition de guerre : prochaine sonnerie 16 s, sans recharge ; refus hors Héraut ou si une partition attend déjà.
- [x] Boussole de butin : boutique du mystique (6 sceaux ; ta config a ses propres boutiques → l'ajouter dans l'éditeur) ; traînée de cire vers le coffre/tonneau non ouvert le plus proche, 60 s, s'arrête à l'ouverture.

### Salle forte (crochetage)
- [x] `/ws conquest vault` : étage et position de la porte (ou « pas de salle forte » : environ 1 forteresse sur 3).
- [x] Porte de fer dans le mur d'une salle ; derrière : chambre 3×3, coffre-fort (butin du gardien) entre deux blocs d'or, lanterne. Flair du Pillard / Éclaireur : la porte est signalée.
- [x] Clic droit sur la porte → écran de crochetage : 3 goupilles, aiguille qui va et vient, clic ou Espace dans la zone verte ; la zone rétrécit et l'aiguille accélère ; Échap = abandon sans alarme.
- [x] Réussite : la porte disparaît, son + message à tous, ligne dans la chronique. Raté : cloche + cor, 2 gardes d'élite (3 dès la forteresse 10) devant la porte ; tant qu'ils vivent, « Les gardes sont encore là ».
- [x] Crochet du cambrioleur (Pillard niv. 8 : crochet de fil + 2 pépites de fer + ficelle) dans l'inventaire : zones 2,4× plus larges, aiguille plus lente ; consommé à la réussite.

### Codex et Carnet du Survivant
- [x] Codex (/ws codex) : 5 nouvelles pages après la Faille — La Conquête, Étendards de la Conquête, Doctrine et Renommée, Secrets de la Conquête, Objets de la Conquête ; textes lisibles en FR et EN, icônes du sommaire affichées.
- [x] Carnet (/ws carnet) › Démarrage : nouvelles pages « La Conquête » et « La Faille », bouton « Voir dans le Codex » qui ouvre la bonne page.
- [x] Carnet › Ressources : « Sceaux de conquête » et « Expérience d'étendard ». Carnet › Objectifs : Conquérir une forteresse (10 PR), Encaisser une Conquête (10 PR), Vaincre un Seigneur de guerre (15 PR).
- [x] Recherche du Carnet : « crochet », « Doctrine », « Némésis » trouvent les nouvelles pages.

### Conquête : lancement et éditeur
- [x] Autel : les Conquêtes n'apparaissent plus dans la liste de liaison (onglet Conquête : « elle se lance avec l'Îlot enchaîné ») ; un autel déjà lié à une Conquête refuse de la lancer (message).
- [x] Îlot enchaîné : avec plusieurs Conquêtes dans la config, l'écran de lancement les propose toutes (choix + difficulté).
- [x] Éditeur (/ws editor) : 5e onglet « Conquête (n) » dans la liste, à côté de Hordes / Kingdom / Invasions / Faille ; une Conquête enregistrée revient dans cet onglet.
- [x] Nouvelle horde : modèle « ⚑ La Conquête » (mode Conquête, onglet ⚑ Conquête de la fiche).

### Refontes visuelles : Codex, Carnet, Autel de Renaissance
- [x] Codex : cadre doré, « CODEX » en Cinzel, recherche dans l'en-tête (résultats à la place de la page, clic = page, Échap vide la recherche), ◀ ▶ et ✕ ; sommaire en 7 chapitres repliables avec icônes d'objets (aucun émoji), chapitre de la page courante ouvert, défilement ; ← → ↑ ↓ changent de page.
- [x] Codex › Étendards : bandeau des 8 étendards (ton design si l'écran des étendards a été ouvert), touche [V], tableau Déblocage en 2 colonnes, frise des niveaux 1-10, encadré Astuce ; sous-titres en Cinzel or, puces en losange, pastilles de commande.
- [x] Codex › page Royaume : boutons « Cycle du Royaume » et « Revoir le tuto » toujours là.
- [x] Carnet : couverture en cuir + élastique, page en papier, 4 rubans (le Codex s'ouvre directement, curseur dans la recherche) ; texte à l'encre sans ombre ; Démarrage et Ressources coupés en deux (sommaire numéroté avec icônes, étape soulignée en rouge), « » Voir dans le Codex », ◀ n / 7 ▶ (et ← →) ; page Kingdom : lien « Voir le cycle du Royaume ».
- [x] Carnet › Objectifs : page lignée + marge rouge, cases cochées à l'encre verte, nom barré si fait, icône par objectif, récompenses en icônes, barre de progression (seuil > 1).
- [x] Autel : panneau violet étoilé, navigation à gauche (6 onglets avec icônes), médaillon de rang (anneau de progression, chiffre romain, titre, investi/seuil), pastille PR, ✕ ; bouton OP « Configuration » toujours hors du panneau.
- [x] Sacrifice : cases de 24 (contour de rareté, sélection violette, voile sur les non sacrifiables), légende ; panneau Offrande (lignes par rareté, total, Tout/Vider, Sacrifier en 2 clics → rouge « Confirmer »).
- [x] Boutique : carte Point de compétence (×1 / ×5), reliques en cartes 3 colonnes (achetées n/max, vert quand acquise), molette ; mode édition OP : ✎ ✖ et carte « + Ajouter ». Plus de stats permanentes ici.
- [x] Forge : sélecteur segmenté, pastille Poussières → Éclat, cartes Améliorer (niveaux I-IV, copies, bouton or), Fusionner (A + B → R, ✔/✘), Armure de la Faille (coûts vert/rouge), Équipement sans Curios.
- [x] Héritage : bouton Renaître en haut à droite (gris + raison / or, 2 clics), 3 constellations de 9 nœuds avec noms courts, clic sur le prochain nœud = achat, colonne Corps (crans + bouton +), encadré de détail (survol ou prochain nœud) avec bouton Débloquer.
- [x] Faille : 3 pastilles de chiffres, Panthéon en 3 cartes (obtenu = étoilé), Héritage de la Faille en constellation horizontale, encadré avec « Débloquer · n Marques », rappel des Marques.
- [x] Vocations : 9 cartes (anneau de maîtrise, badge ★ n, barre, ultime), clic = arbre dans le même panneau (constellations, crans de rang, infobulles), ultimes en 2 cartes, réinitialisation en 2 clics, ◀ Retour.

### Îlot enchaîné : liaison d'une Conquête ; Astrolabe ; Codex Reliques
- [x] Autel runique : plus d'onglet Conquête dans l'écran de liaison.
- [x] Îlot enchaîné non lié : clic droit → écran de liaison avec seulement l'onglet Conquête (sans bouton Custom) ; « Lier » (ingrédients de la recette s'il y en a une, sinon gratuit) → message + écran de lancement de cette Conquête ; l'Îlot reste lié après un redémarrage.
- [x] Îlot lié : clic droit → lancement de la Conquête liée (difficulté) ; accroupi + clic droit → « encore une fois pour délier » ; 2e fois dans les 5 s → déliée (son de chaîne), le clic suivant rouvre l'écran de liaison.
- [x] Astrolabe de fusion : textes (onglets, Forme, Couleurs, Relique fusionnée, titre, coût, bouton) 10 % plus grands, sans déborder.
- [x] Codex › Reliques : niveaux I-IV (×1 / ×1,5 / ×2 / ×2,5), coûts II 15 / III 30 / IV 50 PR + 1 Éclat de Faille, Poussières → Éclat, légendaires améliorables (IV : 75 PR + 2 Éclats), astuce Marchand 7. Carnet › Renaissance mis à jour.

### Boussole de butin, sons, flèche explosive, audit du Codex
- [x] Boussole de butin : clic droit → une boussole active (brillante) se sépare de la pile ; l'aiguille pointe le coffre non ouvert le plus proche ; sans cible, l'aiguille tourne.
- [x] Boussole active : disparaît (« La boussole s'éteint. ») au bout de 60 s ou quand on ouvre le coffre visé ; clic droit dessus → redonne la distance.
- [x] Cristal de mana et Encre runique : nouveaux sons plus marqués + particules.
- [x] Flèche explosive : tirée à l'arc ET à l'arbalète (reconnue comme flèche).
- [x] Codex › Renaissance : 6 onglets (dont Faille), Marques du Titan, bonus de PR (Faille 5, Survivant 6), +1 choix de bénédiction au rang III ; liste des 9 nœuds par branche.
- [x] Codex › Bénédictions (jusqu'à 6 choix), Alchimie (2/3/4 fioles), Atelier (Creuset, spécialisations Forge / Armurerie / Enchantement), Monolithe (sous-onglets Défense, Brasier des Offrandes), Éditeur (7 modèles), Arènes (liste complète), Interface (nouvelles commandes), Statistiques (invasions gagnées).
- [x] Carnet : 7 familles de reliques, usages des PR (Forge, Vocations), réactifs, Éclats de souillure (Autel souillé, Corrompus).

### Monolithe runique (remplace le visuel de l'Autel Runique)
- [x] Poser l'autel : 3 blocs de haut, rune tournée vers le joueur ; refus s'il n'y a pas 2 blocs libres au-dessus.
- [x] Clic droit en bas, au milieu et en haut → mêmes écrans ; liaison, lancement, déliage (Shift ×2), réparation, boutique de Défense, colorant, menu Custom ; `/ws altar bind` en visant le haut.
- [x] 3 états : libre (cristaux sombres, lumière 3) / relié (cristaux clairs pleine lumière, anneau + spirale, lumière 7) / horde lancée (fissures + rune lumineuses qui pulsent, éclats qui montent, lumière 12) ; retour à relié en fin de horde, puis libre après déliage.
- [x] Couleur (colorant + menu Custom) : cristaux, fissures, rune et particules suivent ; 16 couleurs ; nouveaux autels violets.
- [x] Préréglages Glyphes / Orbes / Éclats (EN : Glyphs / Orbs / Shards) + un ancien préréglage (anneau à ~1,3 de haut, colonne depuis le sommet) + Aucune.
- [x] Casser le haut ou le milieu → tout part, 1 drop (pioche) ; rien en Créatif ; autel d'arène verrouillé incassable sur les 3 blocs (pioche, TNT, piston).
- [x] Ancien monde avec un autel posé en 2.1 : parties ajoutées (si l'air le permet), liaison, couleur et particules conservées.
- [x] Arène, îlot de la Faille, Défense du Monolithe (PV, réparation, boutique, Chute du Monolithe) ; Kingdom (cristal de la Mairie au-dessus).
- [x] Nuit, sans shaders : cristaux reliés lisibles, rien de noir ni de z-fighting sur les coques.
- [x] Item : inventaire, en main, au sol, dans un cadre (transformations à ajuster si besoin).
- [x] Monolithe : sommet fermé, sans jaune ; fissures et rune visibles dans les 3 états (faibles libre, moyennes relié, vives + pulsation actif).

### Îlot enchaîné HD
- [x] Repos jour / nuit : l'îlot tourne et flotte, anneaux en sens opposés (centrés plus haut), veines et cristal lumineux, dais qui pulse lentement ; pas de z-fighting.
- [x] Chaînes en maillons (un sur deux tourné), continues, collées aux chapeaux des bornes et au dessous de l'îlot.
- [x] Lancement complet : charge (turquoise), cassure une à une (étincelles sur les bornes), arrachement, faisceau depuis le haut du cristal, descente, repousse maillon par maillon ; dais qui pulse vite ; aucun saut de rotation.
- [x] Collision : on ne traverse pas les bornes (plus hautes), on marche sur le dais.
- [x] Objet : inventaire, main, sol, cadre (feuilles en cutout).
- [x] Distance de vue 96 et hors écran : l'îlot ne disparaît pas.

### Lave dans les escaliers et les dalles (mixins)
- [x] Le jeu démarre (log : mixins wavesurvivor appliqués, aucune erreur « InvalidInjectionException »).
- [x] Seau de lave sur un escalier / une dalle simple : la lave remplit le bloc et coule par la rainure comme l'eau ; le seau redevient vide.
- [x] Seau vide sur ce bloc : on récupère la lave (son de lave) ; idem avec l'eau (inchangé).
- [x] Dalle double : refuse la lave ; poser une 2e dalle sur une dalle remplie de lave fait disparaître la lave.
- [x] Lave + eau dans le même bloc impossible ; eau versée à côté d'un escalier rempli de lave : la lave s'éteint (grésillement).
- [x] Entités dans le bloc : brûlent ; le bloc éclaire (niveau 15).
- [x] Escaliers / dalles déjà posés dans un ancien monde : intacts (sans lave) ; escaliers d'autres mods : aussi compatibles.
- [x] Poser un escalier dans une source de lave : il la garde.

### Kits des étendards (niveaux 1 à 10, Dungeons & Combat / Iron's)
- [x] Écran des étendards : l'aperçu du kit change à chaque niveau (`/ws` commande de niveau de bannière pour tester 1, 5, 10).
- [x] Guerrier 10 : acier complet (17), épée en acier Tranchant I, bouclier en fer.
- [x] Vétéran 10 : Chevalier oublié complet (13), épée d'acier du déserteur Tranchant I, bouclier en fer ; Aguerri ajoute jusqu'à +5.
- [x] Archer 10 : rogue complet (10), arc Puissance II, dague en fer, Arbalète automatique (Iron's), flèches.
- [x] Pillard 10 : capuche rogue + chasseur de primes (14), hache en fer D&C Tranchant II, 3 Charges de brèche.
- [x] Alchimiste : fioles d'acide nommées et fioles d'alchimie données (3 → 4 → 5) ; niveau 10 : masque de la peste, tunique du conseiller, dague cérémonielle.
- [x] Héraut 10 : cuivre (14), bouclier en cuivre, épée en argent Tranchant I.
- [x] Mage et Croisé : kits inchangés.

### Salles par défaut « newdefault » (entrée, escalier, forge de guerre)
- [x] Dans chaque thème (pierre, Nether, givre, désert, Faille, ruines) : l'entrée, l'escalier et la forge de guerre sont les salles « newdefault » aux blocs du thème (murs, sols, escaliers, tapis, bannières, lanternes / feux de camp des âmes en givre et Faille).
- [x] Aucun passage bloqué ; les escaliers de la salle d'escalier mènent bien à l'étage.
- [x] Éditeur › Conquête › Salles : décor généré à 0 par défaut pour ces 3 types ; `/ws conquest room list` montre les variants livrés.
- [x] Une version dans config/conquest_rooms (même nom) passe avant celle du mod.

### Compat PMMO (Grimoire of Arcana : PMMO 1.7.43 + PMMO × Spellbooks 1.0.8)
- [x] 1. Compétences au niveau 0, Guerrier niveau 10 : armure en fer portée sans Faiblesse ni Lenteur, épée utilisable ; message « Dans la Conquête, tes compétences… » à l'entrée.
- [x] 2. Mage : le sort du livre du kit se lance (pas de « Requires magic level… »).
- [x] 3. Consommables de la Conquête (pierre à aiguiser, fioles…) et Cor du Héraut utilisables.
- [x] 4. A en Conquête, B dans l'Overworld : B garde ses prérequis PMMO.
- [x] 5. Encaisser, perdre, /ws stop, se déconnecter dedans → exemption retirée ; se reconnecter et reprendre → remise.
- [x] 6. /reload pendant une Conquête → l'exemption revient en moins de 5 s.
- [x] 7. Joueur exempté par un admin (/pmmo admin <joueur> ignoreReqs) avant d'entrer → toujours exempté après sa Conquête.
- [x] 8. Sans PMMO installé (Script Base44) : aucun crash, aucun message.
- [x] 9. Éditeur › Conquête › Général : « PMMO : prérequis appliqués » → prérequis appliqués dans la Conquête.

### Arènes de boss (Cataclysm)
- [x] 1. `/ws conquest arena test burning_arena` dans la dimension de la Conquête : arène posée, socle, coffres vides, pas de spawner, pas d'autel, pas de monstres ; message avec taille et points d'apparition.
- [x] 2. Même test pour les 8 arènes (burning_arena, soul_black_smith, ancient_factory, ruined_citadel, frosted_prison, cursed_pyramid, sunken_city_boss, acropolis_boss) ; noter les tailles et vérifier que les points d'apparition tombent bien.
- [x] 3. Conquête avec un Seigneur relié à burning_arena (Éditeur › Monstres › Seigneurs, colonne Arène) : pose sans lag notable à l'avant-dernier étage, titre « Le Seigneur de guerre t'attend » au sommet, portail au centre, compte à rebours 10 s (ou dès que toute l'équipe est là), combat (phases, musique), portail de retour, clé du gardien ramassée dans l'arène, coffre et Monolithe au sommet, suite normale.
- [x] 4. Mort pendant le combat en arène : stèle, vies, réapparition, retour par le portail du sommet.
- [x] 5. Deux parties à la suite : l'emplacement (x = 2 000 000) est réutilisé, aucun reste de l'arène précédente.
- [x] 6. Cataclysm absent (Script Base44 sans Cataclysm / autre pack) : arènes ignorées, combat au sommet, aucune erreur.
- [x] 7. Léviathan (sunken_city_boss) : salle pleine d'eau, combat jouable.
- [x] Éditeur › Conquête › Arènes : liste, ajout d'une arène (structure / gabarit), Tester, suppression.

### Arènes Cataclysm refaites (décembre 2026)
- [ ] Acropole : combat contre Scylla au vrai sommet du temple ; on y arrive face à elle ; une chute ramène dans l'arène.
- [ ] Cité engloutie : grand bassin rond sous sa coupole, murs fermés, aucune eau qui coule dans le vide ; combat jouable contre le Léviathan.
- [ ] Les 6 autres arènes : boss à la place prévue par Cataclysm, équipe face à lui, aucune dalle piégée à l'arrivée.
- [ ] Aucun gel du jeu quand l'arène se prépare (avant-dernier étage).
- [ ] Mêmes vérifications avec Grimoire of Arcana (Apothic Cataclysm, Structure Layout Optimizer, Lootr…).
- [ ] À deux joueurs : tout le monde arrive dans l'arène et en revient.

### Pack Grimoire mis à jour (Epic Fight 20.15, décembre 2026)
- [ ] Armures du Séraphin, du Séraphin déchu et de la Faille : complètes et bien placées, en mode combat Epic Fight et en mode normal.
- [ ] Même contrôle avec Epic Fight 20.14 (ancienne version) : rien n'a changé.
- [ ] Coffre mystère : nos objets ont leur vrai nom dans le tirage et le récapitulatif (jamais « talisman souffle »).
- [ ] /ws doctor : plus de mod « roulettechest » manquant.
- [ ] « The Graveyard Awakens » (Restless Spirits) : la vague se termine quelques secondes après le dernier monstre.
- [ ] /ws chaos loin du centre du monde : l'événement arrive près de l'autel, sans message « aucune position sûre ».
- [ ] La Nécropole Moddée : le Spectre apparaît (il manquait).
- [ ] Faille en anglais : « [THE RIFT] Wave 1/5 », « The Rift Lord », monstres « Rift … » ; Loup Alpha → « Alpha Wolf ».
- [ ] /ws skip pendant la Contre-offensive ou le Titan : refusé, aucun Assaut ne repart.
- [ ] /ws skip plusieurs vagues de suite, puis la dernière vague : seulement ses propres monstres, elle se termine normalement.

### Villageois du mod et mods de remplacement
- [x] Sans mod de remplacement : marchands de horde (avec durée), marchand du chaos, marchands / prisonnier / Colporteur de la Conquête, marchand du Néant (Faille), Marché noir (vocation) : ventes, immobilité, nom, disparition à l'heure (poof + « non »), comme avant.
- [x] Avec un mod de remplacement de villageois (ex. MCA / Villager replacement) : nos marchands ne sont plus remplacés.
- [x] Si l'un est quand même remplacé : log « remplacé par un autre mod … remplaçant repris » ; le remplaçant garde le nom, les ventes, l'immobilité, et disparaît à l'heure prévue.
- [x] Conquête : prisonnier libéré correctement (objectif) même s'il a été remplacé.

### Bouton « Prêt » (pause entre deux vagues)
- [x] Horde avec Défense du Monolithe : clic droit sur l'autel pendant la pause → boutique avec bouton « ⏩ Prêt (0/1) » à droite ; clic → la vague démarre (solo), bonus reçu.
- [x] En multi : « Prêt » puis « ✖ Plus prêt » (bascule) ; la barre affiche Prêts n/total.
- [x] Lien « [⏩ Prêt] » dans le chat au début de chaque pause : clic = prêt.
- [x] /ws ready (joueur non-op) : prêt ; hors pause → « Pas de pause Prêt en cours ».
- [x] Contrôles › Wave Survivor : la touche « Prêt » apparaît ; la changer si G est déjà pris (special_ability, dragon_strike, JourneyMap) et vérifier qu'elle marche.
- [x] Kingdom : bouton Prêt aussi dans la boutique du Monolithe pendant le Calme.

### Faille : thème par horde, plans de la config, coffres
- [x] La Faille de base : île, forteresse, îlots et coffres identiques à avant.
- [x] Horde Faille avec blockSwaps (Éditeur › Faille › Thème) : île + agrandissement du Siège + forteresse + pont + îlots retexturés ; escaliers / dalles / murets bien orientés ; porte de la forteresse qui s'ouvre (barreaux non remplacés).
- [x] fortress = « <nouvel id> » avec config/wavesurvivor/rift/fortress_<id>.json : forteresse posée, repères OK (porte, cœur, catalyseurs, pont, points de spawn) ; reprise de partie OK.
- [x] config/wavesurvivor/rift/fortress_citadelle.json : ignoré, avertissement dans le log ; id introuvable → plan par défaut + avertissement.
- [x] islandPlan = <nom> avec island_<nom>.json : île posée et agrandie ; nom r16/r32/r48 ou fichier absent → île du mod + avertissement.
- [x] The Infernal Rift : coffres posés = ceux de son entrée d'autel (Infernal Hoard, Nether Reliquary, Boss Reliquary, coffre mystérieux, Chaos Coffer) ; nombre = « Coffres posés » de l'onglet Autel (0 = réglage Coffres de la Faille).
- [x] Onglet Autel d'une horde classique / Kingdom : « Coffres posés » modifiable, pris en compte.

### Glaneurs : bouton Regrouper
- [x] Deux Glaneurs à portée (onglets #1, #2) avec des os et du fer dans les deux : « ⇄ Regrouper » → tous les os dans le Glaneur qui en avait le plus, idem pour le fer ; message « n objet(s) déplacé(s) ».
- [x] Glaneur filtré (ex. Ressources) : les ressources y vont en priorité.
- [x] Glaneur cible plein : le reste reste en place, rien n'est perdu.
- [x] Un seul Glaneur : pas de bouton. Rien à regrouper : « Rien à regrouper ».

### Une seule barre par boss ; champion du Titan
- [x] Boss Cataclysm (barre propre) avec un trait Glacial : sa barre seule + ligne « [❄ Glacial] » dessous ; notre barre masquée.
- [x] Boss vanilla / du mod : notre barre comme avant.
- [x] Fiche du boss : « Barre : la nôtre » → les deux barres ; « Barre : la sienne » sans barre trouvée → une ligne nom + traits, sans barre.
- [x] Reconnexion pendant un combat : pas de double barre.
- [x] Faille avec Titan = cataclysm:ignis : une seule barre (celle d'Ignis).
- [x] Faille › Champion : entité par liste ou œuf, équipement (inventaire), butin ; champion vanilla / d'un mod invoqué avec son équipement et son butin ; entité du catalogue : équipement ajouté.

### Jambières sans stats ; animations du Titan
- [x] Grimoire of Arcana : jambières du Séraphin, du Séraphin déchu et de la Faille → « When on Legs » avec armure, robustesse (+ puissance sacrée / mana) ; stats appliquées quand on les porte. Log : « Attributs de … rétablis ».
- [x] Les autres pièces inchangées (pas de doublon d'armure).
- [x] Faille avec Titan = cataclysm:ignis : météores → Ignis canalise (MAGIC_ATTACK), piétinement → EARTH_SHUDDERS, rugissement → PHASE_2… ; les effets de la compétence restent les nôtres.
- [x] Faille › Animations : « Préréglage Ignis » remplit la liste ; un nom inconnu → avertissement dans le log, rien ne plante ; nos Titans gardent leurs poses.
- [x] Epic Fight : armures du Séraphin / Séraphin déchu / Faille portées (joueur et mob, mode combat et mode vanilla) → ailes, auréole, épaulières collées au corps, rien ne flotte.
- [x] Sans Epic Fight (et avec Embeddium) : rendu des 3 armures inchangé.
- [x] Avec Apothic Curios : jambières VANILLA (fer, diamant…) et moddées → « When on Legs » avec leurs stats, appliquées une fois portées.
- [x] Relique fusionnée équipée : bonus des DEUX composantes actifs ; slot « fusion » toujours invisible dans l'interface Curios.
- [x] Log : plus de ligne « [Armure] Attributs de … rétablis » (la cause est corrigée).

### Échelle d'interface imposée
- [x] Taille de l'interface = Auto (et 3, 4) : écran de l'autel, éditeur, Codex, coffres/menus (Glaneur, Forge…) s'affichent comme à l'échelle 2.
- [x] À la fermeture : HUD et menus vanilla reviennent à l'échelle du joueur (Échap, inventaire juste après).
- [x] Redimensionner / plein écran (F11) avec un de nos écrans ouvert : reste à l'échelle 2.
- [x] Petite fenêtre : l'échelle descend à 1 au lieu de déborder. Joueur déjà à 1 : passe à 2 sur nos écrans (voulu).

### Passive Skill Tree scellé en Conquête (Grimoire)
- [x] Option désactivée (défaut) : aucun changement.
- [x] Activée sur main_tree : à l'entrée, message ; PV max, armure, puissance de sort à la base ; critiques, dégâts conditionnels, soins au tick inactifs. À la sortie : message, tout revient à l'identique, PV non soignés.
- [x] Activée sur hunter seulement : main_tree reste actif.
- [x] Déconnexion dans la Conquête, reconnexion dehors : bonus rétablis, sans doublon (PV max identique à avant).
- [x] Mort dans la Conquête : bonus rétablis à la réapparition dehors ; réapparition dedans : toujours scellés.
- [x] Compétence apprise à l'intérieur dans un arbre scellé : message, sans effet ; prend effet à la sortie. /skilltree reset à l'intérieur : rien de cassé à la sortie.
- [x] Désactiver l'option pendant qu'un joueur est dedans : ses bonus reviennent (dans les 0,5 s).
- [x] KubeJS yss_sets.js (damage_taken) : comportement inchangé.
- [x] Script Base44 (sans PST) : le mod démarre, aucune erreur de mixin.

### Salles d'escalier et d'enchantement (correctifs)
- [x] Salle d'escalier sur mesure : un seul escalier, aligné sur le décor (plusieurs forteresses, plusieurs étages, tous thèmes) ; grille et trémie en place, palier de l'étage du dessus accessible.
- [x] Bastion de pierre : salle d'enchantement = même modèle que les autres thèmes (plus l'ancien).
- [x] Éditeur › Salles › Escalier : la salle d'aperçu s'affiche comme avant.

### Unités / boss bloqués (Kingdom, Siège de la Faille)
- [x] Siège avec irons_spellbooks:fire_boss à la dernière vague : il prend le chemin du Monolithe (ou est téléporté en avant, particules), l'Assaut se termine.
- [x] Cubes de magma : ils sautent vers le Monolithe le long du chemin.
- [x] 1 à 3 ennemis coincés loin des joueurs : attirés près du Monolithe au bout de 45 s (message), Assaut clos 60 s plus tard si rien ne bouge.
- [x] Siège de 4 vagues : jamais d'« Assaut 5 », Contre-offensive puis Titan ; idem après sauvegarde / reprise pendant le Siège et après /ws skip.
- [x] Éditeur : boss d'un autre mod en Kingdom ou en Siège → avertissement orange sous le type.
- [x] Kingdom normal : les unités marchent comme avant (pas de téléportations intempestives).

### Armure de la Faille v2 (méthode Séraphin)
- [x] 5 apparences (fissurée, éveillée, ancrée, bénie, corrompue) de face et de dos : textures nettes, pas de trou ni de face inversée.
- [x] Calque lumineux dans le noir (rien au palier I ; turquoise / or / rose selon l'apparence).
- [x] 3e lame d'épaulière seulement au palier III (et bénie / corrompue).
- [x] Tabard (avant + arrière) visible à tous les paliers, ne traverse pas les jambes en marchant ni en courant.
- [x] Epic Fight en mode combat : pièces collées au corps, tabard et 3e lame compris.
- [x] Icônes des 20 objets (5 apparences × 4 pièces) dans l'inventaire.
