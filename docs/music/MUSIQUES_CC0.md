# Musiques de la Conquête — morceaux CC0 (OpenGameArt)

Licence vérifiée sur la page de chaque morceau : **CC0** (domaine public) — utilisables dans le mod publié, sans obligation de citer.
Pages : `https://opengameart.org/content/<page>`. Rien n'a été téléchargé ; durées non indiquées sur la plupart des pages.

## Où mettre les fichiers

`src/main/resources/assets/wavesurvivor/sounds/music/conquest/<nom>.ogg` — format **.ogg obligatoire** (convertir WAV / FLAC / MP3
avec Audacity : Fichier › Exporter › OGG Vorbis, qualité 5). Variantes possibles : `<nom>_2.ogg` … `<nom>_4.ogg` (tirées au hasard).
Pas de sounds.json à écrire : le mod lit les fichiers directement. Sans fichier, une musique vanilla proche est jouée.

| Fichier | Moment | Choix n° 1 | Choix n° 2 |
|---|---|---|---|
| `camp.ogg` | camps, îles d'événement | A Small Fire Will Do (Calming Loop) — Trex0n · `a-small-fire-will-do-calming-loop` (wav, boucle) | Meadow Thoughts (harpe) — Écrivain · `meadow-thoughts` (ogg, 2:29) |
| `fortress_stone.ogg` | Bastion de pierre | Dungeon Ambience — yd · `dungeon-ambience` (ogg) | Dark Cavern Ambient — Paul Wortmann · `dark-cavern-ambient` (ogg, _002 = boucle) |
| `fortress_nether.ogg` | Nether | The Fire Dragon — Umplix · `the-fire-dragon` (wav, boucle) | Hell's God Part 1 (ogg) |
| `fortress_frost.ogg` | Givre | Beyond the Frozen Veil — Synth-thetic · `beyond-the-frozen-veil` (7z, 2:40, boucle) | Icy Heights — Écrivain · `icy-heights` (ogg, boucle) |
| `fortress_desert.ogg` | Désert | Desert_mystic — PolygonDan · `desertmystic-dynastic-egyptian-theme-cc0` (zip, 3 versions) | Mystical Enigmatic Background Music — CleytonKauffman · `mystical-enigmatic-background-music` (mp3) |
| `fortress_rift.ogg` | Faille | Endless Void — Tsorthan Grove · `endless-void` (flac, boucle) | Galactic Temple — yd · `galactic-temple` (zip ogg) |
| `fortress_ruins.ogg` | Ruines moussues | Ancient Temple — Umplix · `ancient-temple-1` (wav) | Lament for a Warrior's Soul — RandomMind · `fantasy-lament-for-a-warriors-soul` (mp3) |
| `fortress.ogg` | (repli) thème sans morceau | — | — |
| `boss.ogg` | combat du gardien | Heavy Boss Battle 2 — MintoDog · `heavy-boss-battle-2` (ogg, boucle) | Boss Battle Music — Juhani Junkala · `boss-battle-music` (wav, boucle) |
| `warlord.ogg` | forteresse du Seigneur | War Theme — Spring Spring · `war-theme` (ogg) | Dark Shrine Loop — qubodup · `dark-shrine-loop` (ogg, boucle) |
| `warlord_boss.ogg` | combat du Seigneur | Epic Endgame Cinematic — cynicmusic · `epic-endgame-cinematic` (wav) | Determined Pursuit — Emma_MA · `determined-pursuit-epic-orchestra-loop` (wav, boucle) |
| `garden.ogg` | jardin (optionnel) | Northumberland — Spring Spring · `northumberland` (mp3) | Gnosia Parks and Gardens — Tozan · `gnosia-parks-and-gardens` (ogg) |
| `trap.ogg` | salle piégée (optionnel) | Horror Atmosphere — Juhani Junkala · `horror-atmosphere` (ogg, 5:23, boucle) | Darkest Hour — Indieteur · `darkest-hour` (mp3) |
| `altar.ogg` | autel en défense (optionnel) | Heavenly Loop — isaiah658 · `heavenly-loop` (ogg, boucle) | Fantasy Choir — cesisco · `fantasy-choir-3-orchestral-pieces` (zip 70 Mo) |

Réserves (CC0 vérifiées) : Final Castle, Blue Ice, Ruined City Theme, Hidden Temple (égyptien), Laments of the War, Fall of Nightmares,
Boss Battle Theme (CleytonKauffman).

## À savoir

- Plusieurs auteurs **demandent** un crédit (non obligatoire en CC0) : Cal McEachern (A Small Fire Will Do), Umplix, isaiah658,
  César da Rocha (Fantasy Choir), Cleyton Kauffman, Spring Spring, Indieteur, Tozan. Une ligne « Musique » dans la description
  CurseForge / Modrinth ou le CHANGELOG suffit.
- Evil temple Ambiance (HaelDB) est en double licence OGA-BY / CC0 : écarté au profit de Hell's God Part 1 (CC0 seul).
- Écartés : morceaux « CC0 ou CC-BY » (Spring's Pastorales, Ice Shine Bells), morceau mis en ligne par un autre que l'auteur
  (Frost in the Northern Winter), texte de licence ambigu.
- Thèmes les plus faibles : désert (pas de vraie boucle), Faille (FLAC seulement), autel (gros zip). Les MP3 bouclent mal : préférer
  ogg / wav / flac, puis convertir.
- Poids : un morceau ogg de 2-3 min ≈ 2-4 Mo ; viser < 30 Mo au total pour le jar.
