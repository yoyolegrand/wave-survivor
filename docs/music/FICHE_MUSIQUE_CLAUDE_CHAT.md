# Musique de la Conquête — fiche pour Claude Chat

Le système de musique est déjà codé par Claude Code (`ConquestMusic` côté serveur, `ConquestMusicClient` côté client).
Il ne manque que les **fichiers audio**. Ta mission : récupérer les morceaux CC0 ci-dessous, les convertir et les déposer au bon
endroit sous le bon nom. **Ne touche à aucun fichier Java.**

## Règles

- **Licence : CC0 uniquement.** Vérifie la mention « License(s): CC0 » sur la page du morceau avant de l'utiliser. Si un morceau
  n'est plus en CC0 ou n'est plus en ligne, prends le choix n° 2, puis une réserve de la liste. Jamais de CC-BY, CC-BY-SA,
  « non commercial » ni de licence floue (Pixabay exclu).
- **Format : .ogg Vorbis**, stéréo, 44,1 kHz, qualité ≈ 5 (≈ 128-160 kb/s). Convertis WAV / FLAC / MP3 / zip / 7z.
- **Boucle** : si le morceau propose une version « loop », prends-la. Coupe les silences de début et de fin (≤ 0,2 s), ajoute un
  fondu de sortie de 1-2 s si la fin est abrupte. Le mod enchaîne lui-même les morceaux avec une pause de 3 à 7 s.
- **Volume** : normalise tous les morceaux au même niveau (≈ −16 LUFS intégré, crête ≤ −1 dBTP) pour qu'aucun ne soit plus fort
  qu'un autre ; les ambiances (camp, jardin) peuvent être 2-3 dB plus douces.
- **Poids total visé < 30 Mo.** Morceau trop long (> 5 min) : garde une boucle propre de 2-4 min.

## Où et sous quel nom

Dossier (déjà créé) : `src/main/resources/assets/wavesurvivor/sounds/music/conquest/`
Pas de sounds.json à écrire : le mod lit les fichiers directement. Variantes possibles : `<nom>_2.ogg`, `<nom>_3.ogg`, `<nom>_4.ogg`
(tirées au hasard) — par exemple garder le choix n° 2 en variante si les deux sont bons.

Pages : `https://opengameart.org/content/<page>`

| Fichier à créer | Ambiance | Choix n° 1 | Choix n° 2 |
|---|---|---|---|
| `camp.ogg` | camps, îles d'événement — calme, feu de camp | A Small Fire Will Do (Calming Loop) — Trex0n · `a-small-fire-will-do-calming-loop` | Meadow Thoughts — Écrivain · `meadow-thoughts` |
| `fortress_stone.ogg` | Bastion de pierre — donjon sombre | Dungeon Ambience — yd · `dungeon-ambience` | Dark Cavern Ambient — Paul Wortmann · `dark-cavern-ambient` (fichier _002 = boucle) |
| `fortress_nether.ogg` | Nether — infernal | The Fire Dragon — Umplix · `the-fire-dragon` (version loop) | Hell's God Part 1 |
| `fortress_frost.ogg` | Givre — glacé, cristallin | Beyond the Frozen Veil — Synth-thetic · `beyond-the-frozen-veil` (prendre le fichier loop du .7z) | Icy Heights — Écrivain · `icy-heights` (theme-loop.ogg, pas wind.ogg) |
| `fortress_desert.ogg` | Désert — égyptien, tension | Desert_mystic — PolygonDan · `desertmystic-dynastic-egyptian-theme-cc0` | Mystical Enigmatic Background Music — CleytonKauffman · `mystical-enigmatic-background-music` |
| `fortress_rift.ogg` | Faille — vide, étrange | Endless Void — Tsorthan Grove · `endless-void` (endless_void_loop.flac) | Galactic Temple — yd · `galactic-temple` |
| `fortress_ruins.ogg` | Ruines moussues — ancien, mélancolique | Ancient Temple — Umplix · `ancient-temple-1` | Lament for a Warrior's Soul — RandomMind · `fantasy-lament-for-a-warriors-soul` |
| `boss.ogg` | combat du gardien — intense | Heavy Boss Battle 2 — MintoDog · `heavy-boss-battle-2` | Boss Battle Music — Juhani Junkala · `boss-battle-music` |
| `warlord.ogg` | forteresse du Seigneur — menace, tambours de guerre | War Theme — Spring Spring · `war-theme` | Dark Shrine Loop — qubodup · `dark-shrine-loop` |
| `warlord_boss.ogg` | combat du Seigneur — épique, plus fort que boss | Epic Endgame Cinematic — cynicmusic · `epic-endgame-cinematic` | Determined Pursuit — Emma_MA · `determined-pursuit-epic-orchestra-loop` |
| `garden.ogg` | jardin — léger, pastoral (optionnel) | Northumberland — Spring Spring · `northumberland` | Gnosia Parks and Gardens — Tozan · `gnosia-parks-and-gardens` |
| `trap.ogg` | salle piégée — suspense (optionnel) | Horror Atmosphere — Juhani Junkala · `horror-atmosphere` | Darkest Hour — Indieteur · `darkest-hour` |
| `altar.ogg` | défense de l'autel — rituel, chœurs (optionnel) | Heavenly Loop — isaiah658 · `heavenly-loop` | Fantasy Choir — cesisco · `fantasy-choir-3-orchestral-pieces` (une seule des 3 pièces) |
| `fortress.ogg` | repli pour un thème perso sans morceau (optionnel) | au choix parmi les réserves | — |

Réserves CC0 (vérifiées) : Final Castle, Blue Ice, Ruined City Theme, Hidden Temple (égyptien — bon candidat pour le désert),
Laments of the War, Fall of Nightmares, Boss Battle Theme (CleytonKauffman).

Écartés (ne pas utiliser) : Evil temple Ambiance (double licence), Spring's Pastorales et Ice Shine Bells (CC0 + CC-BY),
Frost in the Northern Winter (mis en ligne par un autre que l'auteur), Desert calmness, The Light at the End of the Tunnel is Fire.

## À livrer en plus des fichiers

1. `docs/music/CREDITS_MUSIQUE.md` : pour chaque fichier livré → titre, auteur, page, licence (CC0), modifications faites
   (conversion, coupe, normalisation). Plusieurs auteurs demandent un crédit (non obligatoire en CC0) : Cal McEachern,
   Umplix, isaiah658, César da Rocha, Cleyton Kauffman, Spring Spring, Indieteur, Tozan — les citer.
2. Une ligne **en anglais** pour la description CurseForge / Modrinth, ex. :
   « Conquest music: CC0 tracks from OpenGameArt by Trex0n, yd, Umplix, Synth-thetic, … — see CREDITS_MUSIQUE.md. »
3. La taille totale du dossier et la durée de chaque morceau.

## Test (Yoann)

Build habituel, puis en Conquête : camp → entrer dans la forteresse → jardin / salle piégée / autel → boss → forteresse du
Seigneur. Chaque changement doit faire un fondu de 2 s vers le bon morceau ; sans fichier, une musique vanilla proche est jouée.
Éditeur › Partie : « Musique : oui / non », « Musique du plus avancé / par joueur ».
