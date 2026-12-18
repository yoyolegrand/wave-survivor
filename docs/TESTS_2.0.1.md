# Tests 2.0.1

## Faille du ciel « fente et tourbillon »
- [x] `/ws rift sky horde`, `siege`, `contre`, `titan`, `victoire` : la fente et le tourbillon changent à chaque phase (fondu de 5 s sur les deux calques)
- [x] Le tourbillon tourne lentement dans le sens inverse des aiguilles d'une montre (1 tour en 4 min) et respire légèrement
- [x] La fente pulse à peine ; les coins carrés du tourbillon ne se voient jamais
- [x] Les aurores passent DEVANT la Faille
- [x] `client_options.json` › `"riftSky": false` : fond Horde seul, sans Faille

## Cassure organique de l'île (charge du Titan, `/ws rift skill charge`)
- [x] Pendant l'annonce : particules orange le long des futures fissures + éclats sur le futur bord
- [x] À l'impact : plus de bord droit, morsure avec lobes et pointes, plus étroite sur les côtés
- [x] Bande effritée : trous, surface abîmée (briques fissurées, pierre de deepslate, gravier, roche noire), marches, dessous déchiqueté
- [x] 3 à 5 fissures de magma vers le centre, rien à moins de 12 blocs du centre, bâtiments et Monolithe intacts
- [x] 4 à 6 petits rochers flottants au-delà du nouveau bord
- [x] Un secteur ne casse qu'une fois ; les bâtiments du bord prennent des dégâts
- [x] `titanBreakOrganic: false` : ancien découpage

## Epic Fight
- [x] Faux de souillure rangée sur le dos : bien placée
