# Tests — Lot 5b : assauts des foyers

Outils op : `/ws hearth assault` (assaut dû tout de suite, jour ou nuit), `/ws hearth threat <%>`, `/ws hearth xp <n>`, `/ws threat list`, `/ws invasion skip` (passe la vague), `/ws invasion stop`.
Réglages : `hearths.json` (assaultWaves, difficultyMult, prPerWave, xpPerWave, moneyPerWave, pillage…), `watchdog.json` (mode `hearth`).

## Départ
- [ ] `/ws hearth threat 100` le jour → « attaque imminente », rien ne part ; à la tombée de la nuit, près du foyer → assaut.
- [ ] Réglage « la nuit seulement » coupé → l'assaut part dès qu'un membre est là.
- [ ] Loin du foyer (au-delà de la zone + 64 blocs) → rien ; en revenant → l'assaut part.
- [ ] Lettre de défi sur le Cœur (ou bouton « Lettre de défi » de la Vue d'ensemble si tu l'as sur toi) → fiche + Confirmer → assaut à la nuit.
- [ ] Pendant une horde / Kingdom / Faille / Conquête / invasion : rien ne part.

## Déroulement
- [ ] Alerte : message, cor, cloche ; barre « <invasion> — Cœur X/Y PV — préparation 30 s ».
- [ ] Les monstres arrivent par 2 ou 3 entrées sur le bord de la zone (sur le sol, pas dans l'eau) et marchent vers le Cœur.
- [ ] Nombre de vagues : 3 (niv. 1-2), 4, 5, 6 ; Difficile = plus de monstres.
- [ ] Les tours du foyer tirent ; un monstre au contact du Cœur fait baisser ses PV (barre) ; un monstre qui frôle une tour l'abîme (fiche : PV).
- [ ] Tour à 0 PV : fumée, ne tire plus (✖ sur le plan) ; fiche › Réparer (+25 %, payé avec la réserve).
- [ ] Les portes s'ouvrent mais ne cassent pas ; une explosion (creeper…) dans la zone ne casse aucun bloc.
- [ ] Partir loin / se déconnecter une minute → « assaut reporté », monstres retirés, menace à 100 %, l'assaut revient.

## Fin
- [ ] Victoire → « Assaut repoussé » : PR (8 × vagues × (1 + 0,1 × niveau), × difficulté), XP du foyer (+100 / vague), Monnaie (+10 / vague) ; menace 0 % ; historique « Repoussé ».
- [ ] Défaite (laisser le Cœur tomber) → « pillé » : −25 % de chaque ressource, défenses à 50 %, Cœur à 50 %, menace 25 %, « Pillé » dans l'écran et l'historique.
- [ ] « Tout réparer » : coûte (4 Monnaie par tranche de 25 %) ; refusé si la réserve ne suffit pas ou pendant l'assaut ; enlève « Pillé ».
- [ ] Le Cœur n'est jamais détruit par l'assaut.

## Foyer léger (lit)
- [ ] `/ws threat list` : « Lit de <toi> » ; `/ws threat set 100` près du lit… (ou attendre) → la nuit, 5 à 12 maraudeurs à 20-28 blocs, qui te cherchent.
- [ ] Jamais dans les 5 min après la connexion ni pendant que tu dors.
- [ ] Tous tués → PR (2 par monstre, 20 max) ; vague pas finie à temps → « dispersés », menace 25 %.

## Village protégé
- [ ] Invasion du village protégé → les défenses du foyer tirent sur les envahisseurs (même avec `defensesOutsideAssault` à false).

## Non-régression
- [ ] Invasion de village normale (Mauvais présage, menace, Lettre sur une cloche) : comme au Lot 4.
- [ ] Kingdom : partie normale.
