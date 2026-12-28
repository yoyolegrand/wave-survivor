# Changelog

## 2.4.0 — Living Islands

> ⛰ **The Conquest islands come alive.** Natural terrain, real rooftops, towers, hamlets and keeps to explore, with **Lairs, secret caves and crypts** hidden in and under the mountain, and a **Depths Compass** to find them.
>
> 🎬 The **Boss** taunts you from his balcony and drops from the sky at the summit, a **Hermit** offers quests to the whole team, and Scylla and the Leviathan finally fight in their real arenas. Plus armors that display correctly with **Epic Fight 20.15** and a fix for the Conquest map crash.

---

### ⛰ Conquest: living islands
- 🏝 **Livelier islands**: natural patches of soil, gentle bumps, groves and clearings, stepped edges with hanging vines, tapered rock spikes underneath, a small waterfall on some islands and one or two satellite islets, all in the colors of each theme.
- ⛰ **Natural terrain**: the flat ground around the fortress and the garden is now real land, with rolling mounds, sagging and crumbling shores, rocky outcrops and thicker cliffs. Paths wind, and patches of soil blend into each other.
- 🏰 **Real rooftops**: no more flat slabs on top of the fortresses. Pitched roofs of different heights with gables, dormers and smoking chimneys, corner towers, small courtyards and wall walks; domes, terraces and awnings in the desert, collapsed frames in the ruins, broken pieces adrift in the Rift. A pavilion with a balcony now overlooks the gate.
- 🎬 **The Boss taunts you**: when you reach an island, the camera leaves your character and rises to the balcony, where the Boss you will fight at the summit looks down on your team, roars, and calmly walks back inside. Hold Sneak to skip it. It can be turned off for a whole horde (editor › Threat › Bosses) or just for you (`client_options.json` › `"conquestTaunt": false`).
- 🌿 **3 new garden styles** on top of the formal one, in all 6 themes and never the same twice in a row:
  - **Cloister**: a covered arcade around a courtyard with a central fountain and four trees;
  - **Wild valley**: a winding stream, a pond with a standing stone, a wooden bridge and a very old tree;
  - **Graveyard**: crooked tombs, dead trees and candles behind an iron fence, with a mausoleum at the end of the path.
- ⛺ **Camps match the island**: the survivors' camp is built with the soil, plants and trees of the fortress theme.
- 🕯 **Livelier interiors**: corridors have arches, hanging lanterns, carpets and small points of interest. Prison and trap rooms are now furnished, and Boss fortresses get the same treatment.
- 🧱 **Interior walls match the castle**: rooms now have a darker base, a band along the top, pillars and a ceiling in the colors of the façade, in all 6 themes. The blocks can be changed in the editor (Conquest › Themes › Interior walls).
- 🛗 **Runic lift to the summit**: the last staircase is gone. Once the final floor is complete, a column of light wakes up in a rune cage: step in and it carries the whole team up to the Boss arena, then the floor closes behind you. After the victory, sneak on the runes to go back down.
- 🎬 **The Boss makes an entrance**: at the summit, the camera leaves your eyes, the Boss drops from the sky in front of it, roars and answers his first taunt. It also plays in the dedicated Boss arenas, and you can still hold Sneak to skip it.
- ⛏ **Secret caves**: about one mountain fortress in three hides a large cave behind a cracked wall on the ground floor. Feel the draft, blow the wall open with a Breach Charge, and you may find an **abandoned mine** (a real shaft to climb down under its wooden headframe, a walkway along the wall, a collapsed gallery, and ores you can really mine, in limited quantity), a **forest cave** (a giant tree holding up the vault, a waterfall and a stream feeding a healing spring, and honey, no monsters), a **forgotten forge** (a blast furnace carved into the rock, lava channels and a giant anvil; it repairs all your gear and strengthens the item you hold, once per player) or an **underground fishing lake** (a hut on stilts, a crooked jetty, and a chest in a wreck at the bottom of the water). Every cave holds a secret-room chest.
- 💀 **Lairs worth finding**: one mountain fortress in two now hides a Lair (it was one in three), with a bigger chamber. Each theme has its own den: an ogre's den in stone, a frozen den, an ember nest in the Nether, a looted tomb in the desert, a web nest in the ruins and a sculk nest in the Rift, with giant ribs or spikes, trophies and a nest. The entrance is marked by two posts, one with a skull and one with a lantern, and lanterns light the tunnel.
- 🗼 **Towers you can enter**: the towers at the foot of the mountain fortresses are now hollow, with a door on the courtyard, two to four floors, a ladder, furniture and a chest or a barrel of supplies at the top.
- 🏚 **Abandoned hamlet**: up to three furnished houses with an attic, a collapsed one and a well now stand on the slopes, built in the materials of each theme (flat roofs with an awning in the desert). You can always walk there from the courtyard.
- 🏰 **Summit keep**: it can be visited too, with the best chest at the very top. Its gate rises once the Boss is defeated, unless you climb the mountain to get there first. One to three monsters live in every tower, house and keep; they do not count towards the floor objective.
- 🏠 **Rooftops to explore**: the buildings around the summit arena are no longer empty shells. A gate opens in the arena wall once the Boss is defeated, and every building has a door, furnished rooms and sometimes an attic: a chest in the largest one, barrels scattered in the others, and a few monsters still living there. You can also climb into the pavilion the Boss was taunting you from and take his chest. This works in Boss fortresses too, where the great rooftop towers can sometimes be climbed.
- ⚰️ **Crypts**: about one mountain fortress in three now hides an optional dungeon under the island. A small mausoleum at the foot of the slopes leads down a winding staircase to a rotunda and two wings of rooms: tombs, ossuary, chapel, trapped hall, storeroom, embalmer's study. Find the two seals to open the gate, then face the Crypt Guardian in a great pillared hall whose windows look out into the void. Defeating him earns a guardian chest for each player and a blessing, epic at least, and a circle takes you back to the surface. Each of the six themes has its own decor.
- 🧭 **Depths Compass**: a new item found in chests and sold by the mystic merchant. Its needle leads to the entrance of the Lair, the secret cave or the crypt, if the fortress hides one. Sneak + right-click to switch between them. It never wears out.
- 🧙 **The Hermit of the mountain**: in one mountain fortress in two, a path marked by lanterns and stone cairns climbs from the courtyard to a hermit's camp. He offers one optional quest for the whole team: find his three hidden relics, defeat the Boss without a single death, defeat him before time runs out, or bring back an ore from the abandoned mine. The reward waits by the Monolith after the Boss: a chest for each player, Conquest Seals and a blessing (rare or better). Talking to him opens a real dialogue window, with his portrait, the quest, its progress and its rewards, and a banner tells the whole team when the quest is accepted, completed or failed.
- 🕊 **Grace and Taint rooms**: carved pillars in every corner, a ring around the statue and a large relief on the walls without a door: a winged seraph for Grace, a horned demon for Taint.
- 📚 **Library**: the low shelves by the door now have side cabinets, plants, candles, skulls and hangings above them.
- 🗼 **Better-looking summit keep**: turrets on all four corners, and windows, pilasters and ledges on every side, not just the front.
- ✨ Subtle ambient particles for each theme when you are outdoors.

### 🔧 Fixes
- 🛡 **Epic Fight 20.15**: the Seraph, Fallen Seraph and Rift armors display correctly again, in battle mode and out of it (torn helmet and invisible pieces since that Epic Fight update).
- 🎁 **Mystery chests**: the mod's own rewards show their real, translated name instead of an internal one ("talisman souffle"). The Dragonskin Spell Book reward (Iron's Spells 'n Spellbooks) now exists for real.
- ⏭ **Skipped waves**: monsters still waiting to spawn no longer pile up in the next waves (after a few `/ws skip`, the last wave could send several hundred monsters).
- 👻 **End of a wave**: monsters that vanish without dying right after they appear (Restless Spirits from Born in Chaos) no longer hold the wave open for up to a minute.
- 👤 **The Necropolis (Modded)**: its Specter had a wrong internal name and never appeared. It is back.
- 🎲 `/ws chaos` now triggers its event around the altar instead of at 0/64/0.
- 🌌 **Rift**: `/ws skip` during the Counter-offensive or the Titan no longer starts extra assaults.
- 🌍 **English texts**: the Rift horde (monsters, boss, wave messages) and a few names still showed up in French.
- 🩺 `/ws doctor` no longer reports a missing "roulettechest" mod: these are the mod's own chest keys.
- 🏟 **L_Ender's Cataclysm Boss arenas**: Scylla now waits at the real top of the Acropolis and the Leviathan in the whole domed basin of the Sunken City, instead of a random piece of each building. The other six arenas (Ignis, Netherite Monstrosity, Harbinger, Ender Guardian, Maledictus, Ancient Remnant) now place the Boss where its own mod does, with your team facing it.
- 🐙 **Leviathan**: it could appear on the roof of its arena while a zombie took its place. Bosses now always appear exactly where the arena expects them. War banners and totems no longer end up on the roof of a flooded arena, and the Warlord's reinforcements do not drown there.
- ⏱ Boss arenas are now prepared in the background, with far shorter freezes, and leave nothing behind: no leftover blocks, no water pouring into the void, no original monsters and no free loot chests.
- 🗺 **Conquest map crash**: the game no longer crashes when the map shows a Warlord island (its bridge images could not be loaded).
- 🔒 **Conquest stairs**: you could jump onto the staircase from behind and skip the locked gate; that side now has a railing.
- 🔥 **Campfires in Conquest fortresses**: standing next to a lit campfire now gives Regeneration, as it already did at the camp (except during the Boss fight). Two fires no longer appear in the same stretch of corridor, and none burns on ice or snow.
- 💬 Trying to break a block on a Conquest island now says that the place is protected by magic, instead of mentioning walls only.
- 🧹 A piece of the previous island no longer stays under the end of the bridge.
- 🪨 Small chunks of ground no longer float next to the edge of the islands.
- ⛰ The edge of the islands now thins out towards the void, with hollows and small rock tips, instead of dropping in a straight wall (garden side included).
- 🌸 **Rift**: chorus plants no longer break apart and litter the island with fruit.
- 🌋 **Nether**: lava niches opened by a neighboring room no longer leak, and neither does the lava pool at the foot of the pyramid fortresses.
- 🚶 The path to the garden is always connected to the main gate.
- ⛰ **Conquest cliff fortresses**: the scree on the sides of the façade no longer ends in a tall, hollow sheet of rock in the courtyard or at the start of the garden path; it now slopes gently down to the ground, without steep steps on the flanks.

---

## 2.3.0 — Hearths & Mountains

> 🔥 **Your base lives.** Found a **hearth** with a Core, build Kingdom defenses at home from a brand-new **Build screen**, and hold it against assaults with siege units and your own garrison.
>
> 🔔 Villages now **fear invasions** that match their biome, and every **Conquest fortress is carved into a mountain** with dressed façades, gardens and a secret **Lair**. Plus a phase watchdog, `/ws doctor` and a sheet for every mode.

---

### 🔥 Hearths: your base lives
- 🔥 **Hearth Core** (bell, 2 emeralds, iron block, bed): place it to found a hearth with its own zone (24 to 64 blocks), a **reserve** of Kingdom resources and a threat that grows over time. Up to 3 hearths per player; guests can be invited, and with FTB Teams the owner's team shares it.
- 🏰 **Kingdom defenses at home**: build towers, shrines and other buildings in the zone from the Core. Levels and specializations are paid from the reserve.
- 📦 **Reserve**: deposit emeralds, stone, logs, iron and amethyst; withdraw them as items (−20%).
- ⬆ **Hearth levels 1 to 5**: a bigger zone and more defense slots.
- 🕊 **Truce**: 3 days without threat, once a week. Your bed is tracked too as a **light hearth**, with half the threat.
- 🏘 **Protected village**: a Core near a village bell earns 10% of the emeralds spent with its villagers, and its defenses fight the village's invaders.
- ⚔ **Hearth assaults**: when the threat is full, a rumor runs out or a Challenge Letter is used on the Core, an assault comes at nightfall if a member is around. 3 to 6 waves come through 2 or 3 entrances and march on the Core, damaging the defenses they brush past.
- 🏆 **Repel them** for RP, hearth XP and Coins. If the Core falls, the hearth is **plundered** (−25% of the reserve, defenses damaged) until you repair it; it is never destroyed.
- 🐏 **Siege units** from hearth level 3: rams, sappers and climbers. They only break blocks you placed, never the terrain, and **everything is restored after the assault**, chest contents included.
- 🛡 **Garrison** (hearth level 2): 2 to 8 soldiers with orders (hold, defend the Core, patrol, follow you).
- 🛏 **Marauders**: small groups may hunt you at your bed (never right after you log in, never while you sleep).
- 🏅 **4 new achievements** for founding and defending your hearth.

### 🏗 New Build screen
- 🧱 **One Build screen for the Kingdom and your hearths**: building cards by category with their real cost, a detail panel with levels and specializations, and the list of what you built with Repair, Move and Repair all. In the Kingdom it replaces the Defense tab of the Monolith shop.
- 👻 **Place with a hologram**: the outline follows your aim with its range circle, green when it fits and red with the reason when it doesn't. Right-click to place, Esc to cancel.
- ⇄ **Move a building** and keep its level and specialization.
- 🏹 **5 new defenses**:
  - **Ballista**: heavy bolts that pierce a whole line of monsters;
  - **Mortar**: lobbed shells on the tightest group, with a ground marker before impact;
  - **Flame Tower**: a short cone of fire;
  - **Watchtower**: more range for nearby towers, highlighted monsters and earlier warnings of hearth assaults;
  - **Arcane Tower** (level 4): casts Iron's Spells spells, or a magic ray without the mod.
- 🚧 **Portcullis** that closes by itself on alarm, and **Stakes** that slow and hurt monsters, never players. Triggered traps can be rearmed.
- 🏥 **Support**: **Infirmary** (respawn point and Regeneration), **Alarm Bell** (rallies the garrison, villagers take cover) and **Garrison Banner** (a rally point that strengthens your soldiers).
- 🪵 **Economy (hearths)**: **Sawmill**, **Quarry** and **Mine** produce every game day, even while you're away; the **Warehouse** enlarges the reserve; the **Market** trades resources and has daily offers. The more you produce, the more attacks you draw.
- ✨ **Utilities (hearths)**: the **Recall Beacon** and its **Recall Stone** bring you home, and the **Blessing Altar** grants a blessing during assaults.
- ⭐ **3 specializations** for every new building at level 3, and each building **looks different at every level** (parapets, banners, cranes, water wheels…).
- 🎨 **New textures and icons** for every new building and item, a zoomable **Hearth Core map**, and your hearth's resources on screen while you're in its zone.

### 🔔 Invasions 2: village threat
- 📈 **Village threat**: spend a moment near a village bell and the village becomes known. Its threat rises every day; at 75% a **rumor** warns that an attack is coming, and at 100% the invasion comes **at nightfall** when a player is nearby (otherwise it waits for you). Repel it to bring the threat back to 0%.
- ☠ **Retaliation**: razing a pillager outpost, losing a horde or a Kingdom nearby or completing a Tainted Altar ritual makes the nearest village a target. Killing patrol captains and clearing outposts lowers the threat.
- ✉ **Challenge Letter** (crafted or bought from the Wandering Trader): use it on a village bell to call an invasion at nightfall.
- 🏜 **Invasions match the biome**: Sand Raid in deserts, Snow Pack in snowy biomes, Pillager Invasion elsewhere.
- 📒 **Notebook › Villages**: every known village with its threat and history.
- ⚙ **Your rules**: each part can be turned off in `invasions.json`. Never on Peaceful, one invasion at a time, and nothing runs when nobody is online.

### ⛰ Conquest: fortresses carved into the mountain
- 🏔 **Every fortress now sits inside a mountain**: a big peak behind, ridges on the sides, fallen scree and no sheer drops. Same seed, same rooms: only the outside and the furnishing change.
- 🏛 **3 building models**: **Tight terraces**, **Arcaded cliff** and, in frost and the Nether, the **Pyramid** with its keep and its frozen or magma waterfall.
- 🧱 **Dressed façades and towers**: plinths, buttresses, bays, arrow slits, crenellations, conical roofs and a real gatehouse, with a palette per theme and weathering everywhere (snow, ash, moss, sand, icicles).
- 🔭 **Façade galleries** with barred arrow slits: you see outside, but the lower gate stays the only way in.
- 🕯 **Living corridors and rooms with a purpose**: armory, kitchen, chapel, throne room, library, prison and more, fully furnished.
- 🌷 **Themed gardens** for all 6 themes, each hiding a **buried chest** under a flower bed.
- 🕳 **The Lair**: about one mountain fortress in three hides a secret passage to a cave and its **Lair Keeper**. Beat it for a blessing roulette for the whole team and a loot chest.
- ⚑ **Circle of standards**: every player's standard stands around the campfire of the starting island and of each survivors' camp.
- 💾 **Resuming a run**: the camp chest keeps its content, and a resumed run starts at the survivors' camp.
- 🧭 **Steady fortresses**: falling blocks stay in place, and floor monsters can no longer climb to other floors.
- ⚙ **Mountain switch** in the editor to bring back the previous look.

### 🛡 Stability
- ⏱ **Phase watchdog**: in every mode with phases, a stuck unit is moved forward, then replaced, then removed; a lost boss comes back; a frozen phase moves on, and no extra wave or assault is ever launched. Settings in `watchdog.json`, actions listed by `/ws watchdog`.
- 🩺 **`/ws doctor`** (op): checks required mods, config files, unknown entities and items, outdated Conquest rooms and stuck games, with a report in `logs/`.
- 📖 **Mode sheet**: a new "The mode" tab at the altar and the Chained Islet shows the difficulty, recommended players, duration and gear, a timeline of the game, generated tips and your **records** for each horde. Editable in the editor, listed in the Codex and shown by `/ws modeinfo`.

### 🏗 Building catalog
- 💰 **Every Kingdom building price is now in `buildings.json`**: change only what you want, or use the global `kingdomCostMultiplier`. Shipped prices stay the same.

### 🎨 Visuals
- 🛡 **Rift Armor redesign**: sharper textures, a third pauldron blade at tier III, a Rift tabard and new icons for all 20 pieces.

### 🔧 Fixes
- 🌙 **Day/night cycle**: quitting the game during a Kingdom or an Eternal Night horde could leave time frozen for good. The original game rules are now saved in the world and restored.
- 🩺 **`/ws doctor`** no longer reports false errors on the shipped Conquest horde.
- 🧭 **Stuck units**: hearth assaults and village invasions no longer freeze on a unit that can't reach its target; it is moved, then replaced, then removed within about a minute (40 seconds at a hearth).

---

## 2.2.1 — Fixes

### 🛠 Fixes
- 🪜 **Conquest staircase rooms**: the hand-built staircase room no longer ends up with two staircases mixed together. It now turns with the generated staircase and keeps the layout it was designed with.
- 📚 **Stone Bastion enchanting room**: it now uses the same hand-built model as the other themes.
- 🧭 **Kingdom and Rift Siege assaults no longer get stuck**: assault bosses now march to the Monolith too, units whose AI ignores the path (bosses from other mods, slimes, magma cubes) are steered along it and teleported forward when they stop making progress, and a last few enemies stuck far from everyone are dragged to the Monolith (then the Assault ends, reward kept). The Siege can no longer go past its number of assaults: the Counter-offensive and the Titan follow as planned. The editor warns when a boss from another mod is used in the Kingdom or the Siege.

---

## 2.2.0 — Conquest

> ⚔ **A whole new mode: the Conquest.** A rogue-lite run through endlessly generated fortresses, island after island. Enter with nothing, pick your **banner**, climb each fortress floor by floor, beat its guardian, then choose your next island on the map… or cash out before it's too late.
>
> ⚑ **8 banners** to level up (1 to 10, then Renown and Doctrine), a **Nemesis** who flees and comes back stronger, **vaults** to lockpick, a **Shadow Peddler** behind secret walls, **pacts**, **boss arenas**, music for every fortress, and a **chronicle** of every run. Plus the **Runic Monolith**, new looks for the Codex, the Notebook and the Renaissance Altar, and a lot of compatibility work.

---

### ⚔ The Conquest (new mode)
- 🧩 Requires **Iron's Spells 'n Spellbooks**, **Dungeons & Combat** and **L_Ender's Cataclysm**.
- ⛓ **Start from the Chained Islet**: a tiny floating island chained to a dais, with two spinning rings. Right-click it, pick a Conquest and its difficulty, then launch: the chains charge and snap one by one, the islet tears free in a beam of light, and everyone within 6 blocks sets off. You enter **with nothing**: your belongings are kept safe and given back when you leave.
- ⚑ **Waiting room**: everyone picks a banner (V key). The run starts when the whole team is ready, or 60 s after half the team has chosen. Then the team votes on its path: **3 combat fortresses** with different themes, each leading to its own branch of the map.
- 🏰 **Fortresses**: several floors, each with an objective (clear the floor, hold the altar, free the prisoner, hunt the marked elite, trap room, race against time). Each cleared floor gives a **blessing** and opens the stairs. At the top waits the **guardian**: beat it for the **Guardian Key** and its chest, and the **Monolith** appears. Chests are **per player**, so everyone gets a share. **Cracked walls** hide secret rooms: bring them down with a **Breach Charge**.
- 🗺 **The map** (right-click the Monolith): choose the next island between **Combat**, **Sanctuary**, **Treasure**, **Merchant**, **Cursed** (forced mutator, better loot), **Camp** (rest and pacts), **Encounter** (an event with a choice), and regularly a **Warlord**. During votes, the map shows each player's mini-banner and head next to the island they voted for. Or **Cash out** and go home with all your loot.
- ❤ **Lives**: each player has a pool of lives. Out of lives, a **stele** marks your spot: a **Phoenix Feather** on it brings you back, otherwise you return at the next fortress. **Life Vial**: +1 life. **Rally Banner**: the team respawns there until the end of the fortress. If the whole team falls, the run is lost and half the loot is saved.
- 💰 **Loot and RP**: the loot you bring back is **sacrificed for Renaissance Points** based on its value. **Conquest Seals** are the run's currency: merchants, War Forge, events and the Shadow Peddler.
- 🏰 **Six fortress themes** with their own exteriors: royal castle (stone), infernal citadel with lava falls behind bars (Nether), frost bastion with ice spires, sand temple-fortress with bulb domes, forgotten citadel with trees growing in its towers (ruins), and two Rift styles with fractured floating towers. Hand-built **entrance**, **staircase**, **War Forge** and **enchanting** rooms in every theme (bookshelves, Iron's Spells workbenches, lapis barrels with a chance of spell scrolls).
- 🎵 **Music**: calm tracks at the camps, one theme per fortress, plus the garden, the trap room, the altar, the boss fight and the Warlord, with a 2 s crossfade. The whole team hears the music of the most advanced player (or each player their own, in the editor).
- 🏟 **Boss arenas**: a Conquest boss can fight inside an arena built from a structure (ours or another mod's, loaded from the installed mod, nothing copied), placed apart and reached through a portal at the top of the fortress. The boss appears 10 s after the first player arrives, and a return portal opens after the victory. Ships with 8 ready-made **L_Ender's Cataclysm** arenas (Ignis, Netherite Monstrosity, Harbinger, Ender Guardian, Maledictus, Ancient Remnant, and the boss rooms of the Leviathan and Scylla); no boss is linked by default. Editor tab Conquest › Arenas and `/ws conquest arena test <id>`.

### ⚑ Banners
- ⚑ **8 banners**, your class for the run: a starting kit, a passive, traits and a mastery. **Warrior**, **Archer** and **Mage** from the start; **Raider** (fortress 5), **Herald** (fortress 10), **Veteran** (fortress 15), **Crusader** (a Warlord) and **Alchemist** (a Cursed fortress).
- 📈 **Levels 1 to 10**, earned at every fortress and stop, even in defeat: a trait to pick at levels 3, 6 and 9, a stronger passive at 4 and 8, silver embroidery at 7, and at 10 the mastery, a golden banner and the *Master …* title. Active masteries are cast with the banner key: Rallying Cry, Arrow Rain, Free Arcana, Great Work, Heroic Rally.
- 🎒 **Kits that grow with you**: every banner gets new gear at each level from 1 to 10, mixing Dungeons & Combat and Iron's Spells: steel for the Warrior, Forgotten Knight armor for the Veteran, rogue gear for the Archer, vagabond then bounty hunter for the Raider, a plague mask and daggers for the Alchemist, copper for the Herald.
- 🧪 **Know-how**: each banner crafts its own items at the crafting table, unlocked by level: Whetstone (Warrior), Spectral and Explosive Arrows (Archer, bows and crossbows), Mana Crystal and Runic Ink (Mage), Smoke Bomb and Burglar's Lockpick (Raider), Acid Grenade and Transfusion Vial (Alchemist), Campaign Ration and Repair Kit (Veteran), Holy Oil (Crusader), War Score (Herald), plus elixirs and bandages.
- 📯 **The Herald**: a support who sounds the **Herald's Horn**: **Charge** (+15% damage), **Bulwark** (Resistance I + absorption) or **Momentum** (Speed II + Jump I) for 8 s, for himself and every teammate in range. Six traits and the **Heroic Rally** mastery (all three calls at once, half health healed, a fallen ally revived).
- 🛡 **Special banners**: the **Crusader** plants his **Standard** (healing and resistance around it) and his **Rallying Cry** comes with a loud war cry. The Warrior hits harder with **Riposte** and **Carnage**, the Veteran grows stronger through the run (**Seasoned** armor, **Reprieve**, **Campaign Veteran**), the Alchemist's thrown potions burn with acid.
- ★ **Banner Doctrine**: after level 10, banner experience fills **5 Renown stars** (embroidered stars, a halo motif, particles around your planted standard, an *Illustrious* title, the animated Aurora color and a golden pole). Each star and each of the **3 mastery challenges** grants a **Doctrine point**, spent in the **Doctrine** tab on one of **3 paths** per banner (e.g. the Crusader's *Light*, *Bastion* and *Zeal*, or the Archer's *Hunter*, *Gunner* and *Ranger*) or on boosting the banner's passive. Free to change outside a run. Challenges also unlock new motifs (Crosses, Shields, Crown).
- 🎨 **Customize your banner**: chief, border, corners, flanks, halo (with a signature motif per banner), tail and pole, in 16 dyes, metals, or animated iridescent and ember colors, plus a Shine effect. Decorations unlock at levels 3, 6, 9 and 10, and designs can be shared with a code (`WSB1-…`). Your banner flies on the Crusader's Standard, the Rally Banner, during votes and at the end of the run.
- 👑 **Titles**: new *Master …* and *Illustrious …* titles. A dropdown lets you choose which title is shown before your name (chat and player list) among all your unlocked titles (Renaissance, Rift and Conquest), the automatic one, or none.

### 🗝 Secrets, events and tools
- ☠ **The Nemesis**: a named lieutenant can rise in a fortress. Bring him below 30% HP and he flees, taunting the last player who hit him; a skull marks his lair on the map. He comes back stronger, with a new affix that counters whatever hurt him most (arrows → Reflector, fire → Infernal, spells → Blinking…) and a new nickname. After two escapes comes the final showdown: slay him for a big RP bonus and a unique **Nemesis Trophy**. Each escape drops a **Nemesis Scrap**.
- 🔐 **Vaults**: about one fortress in three hides a vault behind an iron door, with the guardian's loot inside. Pick its lock in a 3-pin mini-game; a miss sets off the alarm and elite guards come running.
- 🕯 **The Shadow Peddler**: every fortress hides a secret nook behind a slightly different wall. Inside, a wandering peddler takes any loot off your hands (1 item = 1 point); each full gauge rolls a reward: seals, Phoenix Feather, Life Vial, Blessing Reroll, very rarely a Sealed Reliquary. The more you offer in a run, the faster his gauge fills.
- 🗝 **Freed prisoners** take on a role for the next island: **Merchant** (a shop at the next fortress entrance), **Scout** (secrets revealed on every floor of the next fortress), **Instructor** (banner XP and next-level know-how) or **Bonesetter** (+1 life for everyone on the next island).
- ⛓ **Camp pacts**: at a camp, the **Oath Stone** offers 3 random pacts: a handicap for the next fortress (more monsters, a mutator, an enraged guardian, no blessings, elites everywhere…) for a reward dropped at its Monolith (Sealed Reliquary, higher-tier items, chest key, RP).
- 📜 **Run chronicle**: at the end of a run, a **Conquest Chronicle** tells the story: outcome, fortresses, time, difficulty and RP; a timeline of every island; highlights (falls, bosses, the Nemesis, prisoners, pacts); and team honours (most kills, most falls, most seals, killing blow on the Nemesis). Your last 5 are kept: `/ws chronicle` or the **Chronicles** button on the Statistics screen.
- ⚒ **War Forge**: for Conquest Seals, randomly improves a piece of gear's stats (damage, attack speed, reach, arrow damage, health, armor, toughness…), with no upgrade limit.
- 🔭 **Fusion Astrolabe**: fuses two relics from other mods into one, which grants the bonuses of both.
- 🕊 **Seraph shrines**: miniature Seraph statues in Conquest chapels offer the Shrine's Fusion and Forge (bless or curse an item).
- 🧭 **Loot Compass** (mystic merchant): its needle points to the nearest unopened chest for 60 s.
- 💥 **Breach Charges**: found in chests (twice as common now) and barrels (5%, adjustable in the editor).
- 🧪 **Elixirs**: combine two full identical Resistance or Strength elixirs at the crafting table for level II (4 min), then III (6 min).

### 🗿 Monolith and blocks
- 🗿 **The Runic Altar becomes the Runic Monolith**: a 3-block-tall carved rock with crystals, glowing cracks and a rune that faces you when you place it. It shows its state: dim when free, lit crystals when bound, glowing cracks and rising shards while a horde, defense or Rift runs on it. Its colors follow the altar's dye (amethyst by default), with three new particle presets: **Glyphs**, **Orbs** and **Shards**. Existing altars keep their binding and color and grow their top automatically when there is room.
- ⛓ **The Chained Islet** has a full HD look: a stepped octagonal dais with gold-capped posts, a layered floating islet with glowing veins and crystals, and chains made of real links that charge, snap and regrow.
- 🌋 **Lava in stairs and slabs**: pour lava into stairs and single slabs with a bucket, just like water. It flows out, burns, glows, can be picked back up and is put out by neighbouring water. Works with modded stairs and slabs too.

### 🌀 Rift
- 🌋 **Rift themes per horde**: a Rift horde can swap blocks (`blockSwaps`, orientation kept) on its island, fortress, bridge and islets, and use extra fortress and island plans from `config/wavesurvivor/rift/`. New editor page Rift › Theme.
- 🎁 **Roulette chests follow the altar settings**: the Rift now uses its horde's altar layout (excluded chests, number of chests, placed spots). The number of chests is editable in the Altar tab.
- ⚔ **Titan's champion**: new Rift › Champion page to pick the summoned avatar (list or spawn egg) and set its equipment and loot, like any monster.
- 🔥 **Modded Titans animate**: a Titan from another mod can play its own animations when it uses a skill (Rift › Animations), with an Ignis preset (meteors → channelling, stomp → earth shudders…).

### 🏰 Kingdom
- ⇄ **Gleaner "Merge" button**: gathers identical items spread across nearby Gleaners into one.

### 📖 Interface
- 📖 **New Codex**: a dark gold atlas with 7 collapsible chapters, item icons, built-in search and illustrated blocks (tips, tables, banners, level timeline). Many pages brought up to date.
- 📓 **New Survivor's Notebook**: a leather-bound book with parchment pages, ribbon tabs and a ruled objectives page.
- ✨ **New Renaissance Altar**: a starry violet style with side navigation, a rank medallion, constellation trees for the Heritage, the Rift and the Vocations, and card layouts for the Shop and the Forge. Permanent stats are now bought only in the Heritage (Body column).
- 🖥 **Any GUI scale**: Wave Survivor screens always open at GUI scale 2 (or smaller if the window is too small), and your own setting comes back when you close them. No more overlapping menus with "Auto" or scale 3–4.
- 🩸 **One boss bar per boss**: when a boss from another mod (e.g. Cataclysm) shows its own bar, ours is hidden and its traits (Glacial…) appear in a small line under it. Per-boss setting: auto / ours / theirs. Also for a Rift Titan replaced by a modded boss.

### 🧩 Compatibility
- 🎓 **Project MMO (optional)**: inside the Conquest, PMMO skill requirements are ignored for the players taking part, so your banner kit, spells and consumables always work. Removed as soon as you leave; PMMO XP still goes up. Can be turned off in the editor (Conquest › General).
- 🌳 **Passive Skill Tree (optional)**: a Conquest setting can seal Passive Skill Tree bonuses inside the Conquest, tree by tree (`conquest.passiveSkillTree`, off by default). Nothing is unlearned: everything comes back on exit, even after a death or a disconnect.
- 🧑‍🌾 **Villager-replacement mods**: all Wave Survivor villagers and traders now spawn as "summoned", which these mods leave alone. If one is replaced anyway, the replacement takes over the trades, stays still and still disappears on time.

### 🛠 Fixes
- ⏩ **Ready button**: during a Monolith Defense, the upgrade shop hid the Ready prompt. The shop now has a **Ready** button during wave breaks, a clickable **[⏩ Ready]** link appears in the chat, and `/ws ready` works for everyone.
- 🛡 **Epic Fight**: the wings, halo and pauldrons of the Seraph, Fallen Seraph and Rift armors no longer drift away from the body.

### ⚖ Balance
- 💰 Conquest loot is converted to RP at one third of its value (adjustable in Conquest › Run).

### 🎵 Credits
- Conquest music: CC0 tracks from OpenGameArt by Trex0n (Cal McEachern), yd, Umplix, Synth-thetic, PolygonDan, Tsorthan Grove, MintoDog, Spring Spring, cynicmusic, Juhani Junkala and isaiah658. Thank you! Full list in docs/music/CREDITS_MUSIQUE.md.

---

## 2.1.0 — The Rift Expands

> 🏝 **Islets drift around the Rift island during the Siege.** Buy bridges to reach them: 🪨 a **Mining Islet** full of veins, 🔮 an **Altar Islet** to capture for a team bonus, 🌑 the **Void Merchant** and his shop paid in amethyst, and once per run ✪ a **Chest Islet** that rises from the void with a chained treasure. Watch your bridges: 🕷 **Bridgebreakers** climb from the void to gnaw them.
>
> 🛡 Forge the evolving **Rift Armor** and choose its fate: **Blessed** or **Corrupted**. 🎓 New to the Kingdom? A **tutorial** now guides you through your first game. And the Rift has a brand new **tear in the sky** and an island that **breaks for real** under the Titan's charge.

---

### 🌉 Islets and bridges
- 🏝 When the island has finished growing, **islets appear around it** (never on the fortress side or the Titan side). Each islet's side can be set in the editor.
- 🌉 **Bridges are bought at the Monolith** (Defenses › Engines) with treasury wood and stone, and **build themselves** in about 10 s: glowing ghost blocks float down and settle, with violet crystal lanterns on posts and hanging under the deck.
- 💔 A bridge has **5 sections with HP**: a section at 0 HP **collapses** into the void. Right-click with **16 stone** near the gap to rebuild it (same animation), or use a **Bridge Kit**.
- 🧱 Stuck on an islet? You can **place blocks** between the islet and the island (and break the ones you placed).
- ⌛ While an islet is active, **Calms are longer**: +60 s solo, +30 s for two players.
- 💾 Islets, bridges, sections, veins, the altar, the Merchant and the Chest Islet are all **saved and resumed**.

### 🪨 Mining Islet
- ⛏ A decorative mine at the back (mound, propped gallery, rails, loaded minecart, barrels), an amethyst geode and ores in the cliffs underneath.
- 💎 **8 permanent veins**: 4 iron, 2 emerald, an **amethyst geode** and **Essence crystals**, with a minimum pickaxe like deposits. Loot goes to the treasury.
- 🌱 Every Siege Calm, **half the depleted veins grow back** (75% with a **Miner**), and light **guards** return.
- ⚖ The main island keeps **40% of its deposits**, without emerald or amethyst. Rift monsters now also drop a little **amethyst**.

### 🔮 Altar Islet
- 🟣 A checkered platform with a glowing **capture circle**, a golden altar, a floating crystal and 4 dark pillars.
- ⏱ **Stand in the circle** to capture it (about 30 s solo, faster in a group): the pillars light up one by one. A monster in the circle **freezes** the capture.
- ✨ Once captured, a **light column** rises and the team **picks a bonus** on a **3-card screen**: 🛡 **Rampart** (the Monolith regains 1% HP every 10 s), 🏹 **Arsenal** (siege engines +20% damage) or 💰 **Prosperity** (+25% stone, wood, iron, emeralds and amethyst). Closed it too fast? Step into the circle, right-click anywhere in it, or click the link in the chat to reopen it.
- 💠 The altar's crystals are now white and animated, and light up once the altar is captured.
- ⚔ **Every Assault, monsters march on the altar**: left alone in the circle, they **retake it** and the bonus is lost. Recapture it to choose again. After the Siege, the bonus stays until the end of the Rift.

### 🌑 The Void Merchant
- 🏪 A hooded merchant arrives on his islet at the **2nd Siege Calm**: a stall under a violet awning, shelves, a counter and a huge floating amethyst crystal.
- 🛒 **His own shop**, paid in **amethyst shards**: stock refreshed every Calm, 4 of each consumable per player per Calm. Closed behind a **shield** during Assaults and during the Titan fight, open during the Counter-offensive.
- 🎁 **8 new items**: 🧪 **Void Vial** (heals 8 hearts), **Elixirs of Resistance and Strength** (2 min), 🌀 **Recall Stone** (back to the Monolith), 🔧 **Bridge Kit**, ⚙ **Engine Kit** (+50% engine HP), 🏮 **Watch Lantern** (nearby monsters glow for 30 s, even through blocks) and 🎟 **Blessing Reroll**.
- 🗝 He also sells golden apples, Titan Keys, Rift Dust and one Rift Shard per run. His shop is fully editable: add or remove items, set quantity, price and stock.

### ✪ Chest Islet
- 🏚 **Once per run**, during a random Siege Calm, a ruined island **rises from the void**, linked by a free **crystal bridge**.
- ⛓ A huge dark-wood chest with golden ornaments is **chained to 4 pillars**. Step on the island and **elite guardians** plus a **Treasure Guardian** (with a boss bar) awaken. The guardians stay on the island and fight. The Treasure Guardian and every elite have a **full monster sheet** in the editor (type, name, HP, damage, speed, size, skills, equipment, loot). Each guardian slain breaks a chain.
- 🎰 When the last chain breaks, the **Ruins Chest** roulette appears: **1 free draw per player**, no key needed (emeralds, amethyst, Rift Dust, Sealed Key, Sealed Reliquary, a small chance of a Rift Shard; Luck counts).
- 🌫 It **drifts away at the next Assault**: an unopened chest is lost, and players still on it are brought back.

### 🩸 Rift Effect
- 🟣 A new debuff: every hit from a Rift enemy (Rift creatures, and any monster inside the Rift) has a **5% chance** to apply the **Rift Effect**: **−10% healing received per level** (potions, Regeneration, natural regeneration, healing spells). It stacks up to 5 levels, and each new stack adds 5 s (max 30 s). Its tooltip shows the healing loss.

### ⚔ New Rift encounters
- 🌊 A **special wave for every act**: **Shard Tide** (Horde), **Brute Column** (Siege), **Neantide Swarm** (Counter-offensive) and **Titan's Guard** (Titan).
- 🗿 A **Siege boss**: the **Rift Colossus** rises at the last Siege assault. Stronger than the Horde's Rift Lord, it charges, slams the ground and summons Rootlings.
- 🌳 The Rift's **trees and ore deposits** are now regular Chaos events of the horde: a crystal tree, a Void rock pile, an iron vein and an amethyst geode, all editable.

### ⏱ Chaos triggers (every horde)
- 🎛 Every Chaos event now has a **trigger**: the usual random **Chaos timer**, its **own timer** (min–max seconds), **every N Calms** (or pauses between waves) or **every N Assaults** (or waves), with a **quantity** per trigger.
- ✅ Events with their own trigger are never drawn at random and work even with Chaos turned off. Works in classic hordes, Kingdom and the Rift.

### 🕷 Bridgebreaker
- 🦂 A **new Rift creature** the size of a spider: dark violet carapace plates, cyan veins, crystal spines and a glowing weak spot on its back.
- 🔊 During Assaults, a violet glow and a **scraping sound** under a bridge announce it. It **climbs from the void**, clings to the deck and **gnaws**: cracks spread, the section collapses in about 15 s, then it moves on to the next one.
- 🎯 **Hit its back** (from behind or from above) for **double damage**, and **knock it into the void** for an instant kill. The Watch Lantern makes it glow.

### 🛡 Rift Armor
- 🔷 A new **evolving armor**: craft an iron piece with **8 Rift Dust** to get the **Cracked** Rift Armor (Tier I, netherite durability).
- ⚒ Upgrade it to **Awakened** (Tier II) and **Anchored** (Tier III) at the **Forge** (Rebirth screen, new Armor button). Its crystals light up and new parts grow; enchantments and durability are kept.
- ✨ At Tier III, make a **final choice** at the Shrine (Crafting tab): **Blessed** (more armor and health, golden crown) or **Corrupted** (more damage and attack speed, horns and spines), three levels each.
- 🧩 Full set bonuses: **Rift Anchor** caps the Rift Effect and reduces damage from Rift enemies, then unlocks the **Rift Wave** (pushes and slows enemies when you drop below 35% health). **Rift Grace** (Blessed) grants immunity to the Rift Effect, more healing and a healing Wave for allies. **Rift Hunger** (Corrupted) makes the Wave hurt and wither, and adds life steal.
- 🔮 With Iron's Spells: ender spell power, plus holy or blood spell power and max mana depending on the branch.
- 🤺 Works with Epic Fight and armor stands.

### 🎓 Kingdom tutorial
- 🗺 A new **Tutorial** option per Kingdom (on by default): a player starting a Kingdom for the first time is guided through the whole game. Players who already played it see nothing new.
- 🖼 **The Kingdom Cycle** screen opens at launch (Calm → Assault → Report, how to win and how to lose), and can be reopened from the Codex and the Survivor's Journal.
- 📣 A banner and a screen tint at every phase change, so you never miss a Calm or an Assault.
- 📋 A **To-do list** under the treasury, updated live: Calm objectives with their timer, the 3 steps to open a Gate (catalyst → Guardians → Gate) with a direction arrow, repairs with their quote, coins to spend, Ready. During the Assault: Monolith HP, Gates left, enemies alive, closest threat.
- 💡 **Tips** the first time you meet each mechanic, and 1–2 pieces of **advice** in the Assault report.
- ⏳ The **first Calm has no timer**: the first Assault starts when everyone presses **Ready** (G, or the key you chose in Controls).
- 🔁 `/ws tuto reset`, a **Replay the tutorial** button in the Codex, and a client option (`kingdomTutorial: false`) to turn it off.

### 🌌 A new Rift in the sky
- 🌀 The Rift is now a **jagged tear** onto a dark, starry void, with an irregular glowing rim, surrounded by a **slowly turning dust vortex** (one turn every 4 minutes) that breathes gently.
- 🌈 The auroras now pass **in front of** the Rift instead of being cut by it, and the tear only pulses subtly.
- 🎨 Five versions, one per phase (Horde, Siege, Counter-offensive, Titan, Victory, where the tear is almost closed), with a smooth fade between them.

### 💥 The island breaks for real
- 🪨 When the Titan charges, the island edge is now **bitten off with an organic outline** (lobes and points, no more straight edges), narrowing on the sides.
- 🧱 The new edge **crumbles**: holes, cracked and fallen surface blocks, small collapses and a jagged cliff underneath, with overhangs.
- 🔥 **Glowing magma cracks** creep from the new edge towards the centre; they already show up as orange sparks while the charge is being announced.
- ☄ A few **rock fragments** stay floating in the void beyond the break.
- ⚙ The old cut is still available with `titanBreakOrganic: false` in the Rift settings.

### ✏ Editor and Codex
- 🗂 A new **Rift › Islets** tab with five pages (islets and bridges, Mining Islet, Altar Islet, Merchant with a free item list, Chest Islet and its Guardian), plus Bridgebreaker settings.
- 📖 A new **Rift Islets** Codex page.
- 🛡 **Safer horde sharing**: imported files are checked (only horde data is accepted, size limits), Rift and Invasion hordes are labelled correctly, and Rift exports now list Pehkui as required.

### 🔧 Fixes
- ⛓ **Anchorer**: its anchor now really chains the nearest player wherever you are (it did nothing far from the world centre), the chained player gets **Slowness V** and a visible chain links them to the anchor: **one hit** on the chain or the anchor breaks it.
- 🗝 **Keys dropped by monsters** now always match the roulette chests that appear during the pauses of the current game (no more Reliquary keys in the Rift with no chest to open).
- 🔥 **Offering Brazier** (Kingdom): now accepts every resource too (wood, planks, stone, iron, coins). Enchanted items, mod items and keys are still refused.
- 📋 Defense sheet: the specialization line no longer overlaps the separator.
- 🪨 **Rift Stone Brute**: more HP (130), knockback resistance and armor toughness. The **Anchorer** can't be knocked back while its anchor is raised or planted.
- 💪 Horde monsters with no knockback resistance set in the editor now keep their own (Stone Brute, Anchorer, Ravager…) instead of dropping to 0.
- 🗝 **Titan Chest**: more Rift Dust (10–14, or 20–24 on a rare roll), since monsters now drop some too.
- 🏹 **Celestial ballistae** no longer need arrows: 16 shots, a short reload, and again.
- 🌀 **Leaving the Rift** always brings you back in front of the Monolith that opened it, even after the Rift has closed (no more landing at a random spot).
- 📂 After exporting a horde, a chat link opens the export folder (singleplayer / LAN host).
- 🌀 Rift portals no longer drop you at the wrong coordinates (in the ocean) when you walk through them.
- 🙏 **Blessings** are kept when you reload a saved game (horde, Kingdom or Rift) instead of being wiped before you click "Resume", and you are no longer offered the same Calm's blessing twice.
- 🕷 The Bridgebreaker no longer gets stuck (and suffocates) inside blocks next to the island.
- ✏ Editor: Rift special-wave chance field no longer overlaps its label.
- 🏝 The Chest Islet now always shows up during the Siege (its Calm is picked among the Calms that actually exist).
- ⚖ **Rift difficulty** now really applies: the level and mutators picked at the altar were lost when the Rift opened and at every phase change (monsters had Normal stats in Nightmare). They now last the whole Rift, and the **Titan** gets the boss HP and boss damage multipliers too.
- 🗿 Titan: its charge (quake and island break) deals **half** the damage to buildings, and there are a few more seconds before its entrance cutscene.
- 🎁 **Multiplayer Rift**: every participant now gets the end rewards (PR, Rift Shards, reliquaries, Titan loot and a Titan Key), even if they were dead and waiting to come back at that moment.
- 📦 Roulette chests in the Rift now **disappear between waves** in multiplayer, instead of piling up next to each other.
- ✨ Roulette chest particles no longer show up at the **world spawn** in the Overworld while a Rift is running.
- ⚔ Kill counts (Kingdom Assault report, Rift podium) now credit kills made by your summons and pets, and kills by fire or falls right after your hit.
- 💀 Rift difficulty also scales the Mining Islet guards (number, HP, damage), the Chest Islet guardians (number) and the Counter-offensive reinforcements (number). Catalysts are unchanged.
- 🗿 Iron golems no longer attack the Town Hall crystal above the Monolith.
- 🗡 Epic Fight: the **Scythe of Taint** now sits properly on the back when it is put away.

## 2.0.0 — The Rift

> 🌀 **The final mode is here.** An altar opens **a Rift onto a floating-island dimension of eternal night**: ⚔ survive a **Horde**, 🏰 hold a **Siege** on the Kingdom engine, 🔥 storm an enemy fortress in the **Counter-offensive**, then 👁 bring down a **Titan** that rises from the abyss. New creatures, new relics, a new Legacy tab, the 🖤 **Fallen Seraph Armor**, and 🤺 **Epic Fight compatibility** for our armors and weapons. Requires the optional **Pehkui** mod for the Rift.

---

### 🌌 The Rift: a fourth kind of game
- 🔮 **Started from the altar** with its own recipe (crying obsidian + amethyst shards) and its own tab in the altar screen.
- 🔒 **Access**: you must have won a classic horde and a Kingdom first (and an invasion if the horde requires it).
- 🌀 **Opening animation** (about 6.5 s) the first time: a huge "Antre" portal tears open near the altar, with living veins, a glowing outline, suction and sparks. Later openings only replay a short reopening. Walk through it to enter.
- 🏝 **A dedicated dimension**: a floating island above the void, under a **custom sky that reacts to the run** (cube background, tinted aurora ring, a pulsing rift on the Titan's side, fog colour per phase). The sky can be turned off in the client options.
- ⏳ **About 1 hour, four acts** (5 Horde waves, 4 Kingdom Assaults, the Counter-offensive and the Titan), with save and resume. Leaving always brings you back in front of the altar that opened the Rift.
- 💚 **Every monster killed in the Rift drops emeralds** (the Kingdom currency, configurable), and Rift monsters drop **themed roulette chest keys**.

### ⚔ Act 1: The Horde
- 🌊 Waves on a small floating island, with their own monsters, specials and bosses (the Corrupted join in).
- 💀 **On death**: spectator for a few seconds, then back on the island; **your inventory stays intact**.
- 🤝 Players who arrive late join the run.

### 🏰 Act 2: The Siege
- 🎬 **Island growth cinematic**: the island expands ring by ring, then an **enemy fortress** builds itself across the void (letterbox, camera, rift tear, shield closing; hold sneak to skip).
- 👑 **Runs on the Kingdom engine**: Assaults and 3-minute Calms, the Monolith and its shop, roles, towers, ramparts, traps, one fixed gate. **The Harvester role works** here too.
- ✨ **Blessings from the Horde are kept** through the Siege, the Counter-offensive and the Titan.
- 🧱 **Repairable ruins**: a destroyed building leaves its own ruin (same kind, level and variant), repaired at the same level for a share of the resources spent.
- 🎰 **Roulette chests** appear around the island Monolith during pauses and Calms.

### 🛠 Siege engines
- 🏹 Bought in the Monolith shop, only in the Rift: the **catapult tower** (an automatic 6×6×6 tower that tracks the Titan and enemies) and the **celestial ballista**, which you **pilot** (sit behind it, hold right-click to fire, reticle, sneak to dismount).
- ⬆ **3 upgrade levels**, the third being a **choice of variant**, each with its own 3D model, fire and reload animations and glowing parts.
- 📋 **Shift + right-click** opens an engine sheet: upgrade, variant, HP, repair. Engines have **HP**: monsters and the Titan damage them, and they can be destroyed. Kingdom building bonuses (Builder, Foundation Stone, horde HP setting) apply to them.

### 🔥 Act 3: The Counter-offensive
- 🌉 Cross the bridge and enter the fortress. **Four fortress forms**: **Obsidian Citadel**, **Crystal Hive**, **Floating Bastion** and **Void Ziggurat** (chosen in the editor).
- ⛓ **6 Catalysts** held by chains. Each broken chain spawns guardians; destroy all the catalysts, then the core.
- 🔮 Rift catalysts **count as Kingdom catalysts**: Catalyst Prism and Arcanist bonuses, Arcanist XP and talents all apply.
- ⛏ You can **place and break blocks** to make your way (not the fortress walls).

### 👁 Act 4: The Titan
- 🐉 **Three Titans with their own 3D models**: **the Devourer** (default, a giant serpent of 16 segments), **the Rift Colossus** and **the Void Archon**, each with idle, walk and attack poses.
- 🎬 **Appearance cinematic** (about 12 s): silence, violet fog, the Titan rises from the abyss, roar shockwave and name title (hold sneak to skip).
- 🛡 **It takes little damage, except when exposed** (after a stomp, a roar, or when knocked down after a charge). **Weak-point crystals** on its body each take away part of its HP.
- ☄ **Its attacks are announced** and readable: **meteor showers** (classic, tracking, lava rain, giant), a stomp to jump over, a boulder to shoot down mid-air, a sweeping gaze to dodge behind a wall, a roar (push, jam, reinforcements), a fist on the Monolith, and **charges that break the island**.
- 🌀 Waves keep pouring out of a portal on the bridge; horde monsters never attack the Titan and go for the Monolith.
- 🏆 **Victory cinematic**: the Titan dissolves, the Rift casts a beam and the **Titan's Chest** descends.

### 🎁 Rewards
- 🏅 **End of the Rift** (win or lose): the RP of a horde and of a Kingdom, a bonus if the Titan falls, a **Sealed Reliquary** for every participant, and a **podium** (top 3 by kills) that gets more. Role **Mastery XP** (Vocations) is paid at the end too.
- 🗝 **The Titan's Chest**: a giant built-in roulette chest. Every player present gets **1 Titan's Key** (an unused key stays valid for a later chest). Loot: diamonds, netherite, grace and taint fragments and hearts, a Sealed Key, **Rift Dust**, a Sealed Reliquary, a **Rift Shard**, and a small chance of a **Rift relic**. Your Luck counts.
- 📈 **Rift Gauge**: every roll without a Rift relic raises your chance on the next ones; it resets when you get one.

### 💎 Rift relics, Rift Shard and level IV
- 🎲 **New relic family "Rift"**: **Rift Die** (blessing rerolls and bans), **Titan's Seal** (guaranteed Epic or Legendary blessing cards), **Titan Trophy** (damage marks and RP per boss), **Titan's Heart** (max health, empowered strike after taking a hit).
- 🧩 **Set bonus**: **+1 Luck** (2 pieces), **+15% damage against bosses and Titans** and no knockback from shockwaves (3), **Rift Shield** at the start of each wave (4).
- 👑 **Two legendaries by fusion**: **Rift Destiny** (take 2 blessing cards instead of one) and **Titan's Crown** (bigger size, longer reach, no knockback, Giant Strike).
- 💍 **Curios slots** for the Rift relics (charm, ring, back, head).
- ✨ **Rift Shard**: raises a relic **from level III to level IV** at the Forge (1 shard, 2 for a legendary, plus RP). **48 Rift Dust craft 1 Rift Shard** at the Forge.

### ✦ Rift Legacy (Rebirth altar)
- 🗿 A new **Rift tab** at the Rebirth altar.
- 🔱 **Titan Marks**: 1 per victory, +1 in Nightmare, +1 for first place on the podium. Kept through Rebirth.
- 🌳 **5 Legacy nodes**: **Heart of Steel** (engines +20% HP and damage), **Strategist's Eye** (vulnerability windows +2 s), **Rift Prospector** (+1 Rift Shard per victory), **Abyss Survivor** (faster respawn, survive one fatal blow), **Colossus Veteran** (+10% damage against bosses and the Titan, +10% RP in every mode).
- 🏛 **Pantheon**: titles and auras for defeating the Titan in higher difficulties (**Titanbreaker**, **Colossus Breaker**, **Scourge of the Abyss**).
- 🧬 Heritage bonuses also apply in the Rift.

### 👾 Rift creatures
- 💎 **Geodon** (mobile tank): curls into a ball and charges, then closes into a geode that blocks most frontal damage. Go around it.
- ⚓ **Anchorer** (control): slams down an anchor and chains the nearest player to it. Break the anchor to free them.
- ☄ **Bolide** (spectacular arrival): falls from the sky with a warning circle; molten and fast at first, then it cools down and becomes vulnerable. During the Titan's meteor shower, some meteors are Bolides.
- 🎨 Custom models and animations, in the Rift waves and in the editor's entity catalog. New **Codex page: Rift Creatures**.

### 🧰 Editor
- 🗂 **New "Rift" tab** in the horde editor, by phase: monsters, specials and bosses per act, island, fortress, Titan, engines, rewards.
- 🧠 **Titan skills**: a new Titan sub-tab in the skill catalog (**12 Titan skill types** with editable settings), a weighted skill list per Titan with unlock phases, and regular catalog skills cast from the island edge. Titan's Champion from the entity catalog.
- 🎯 Pick **any entity as the Titan** (by ID, from a searchable list or from a spawn egg).

### 🖤 Fallen Seraph Armor
- 😈 The corrupted twin of the Seraph Armor: **broken, tilted halo and drooping wings**, with its own 3D model and textures.
- ⚒ Crafted at the Shrine in the **Corrupted** alignment (netherite piece + Taint Fragments; the chestplate also needs a Taint Heart). Repaired with a Taint Fragment.
- 🩸 With Iron's Spells: **+6% Blood spell power** and **+25 max mana** per piece.
- 🧛 **Pact of the Fallen** (4 pieces): **8% lifesteal**, **Fallen Rage** below 40% health (+15% damage and blood power, red embers), but **−10% healing** from other sources. All values in `crafting_fragments.json`.
- 🌙 **Glowing details in the dark** for both Seraph armors (Fallen: pink cracks, eyes, heart and halo; Seraph: halo and gems).

### 🗿 Stone Brute rework
- 🪨 A brand-new model and textures, and a new skill: **Boulder Toss** (throws a mossy boulder in an arc: area damage and Slowness).

### 🪤 Bait Totem
- 🧟 Right-clicking it now has a **25% chance to summon a monster wave** (zombies, skeletons, spiders, wither skeletons) around the totem, outside of a game. Extra loot: a small chance of a **Taint Fragment**. Everything is configurable (chance, count, monster list with weights, distance, allowed during a game or not).

### 🤺 Epic Fight compatibility
- 👼 **Seraph and Fallen Seraph armors** now render correctly in Epic Fight's battle mode (the helmet no longer drifts off the head, halo and wings stay in place), and still render normally outside battle mode, with Embeddium and Oculus too.
- ⚔ **Weapons have their own Epic Fight move sets**: the **Dawnblade** uses the longsword, the **Scythe of Taint** the greatsword, and both sit properly in the hand.

### ⚖ Balance and changes
- 👼 **Seraph and Fallen Seraph armors** both need a **netherite** piece (the Codex said diamond).
- ☀ **Dawnblade**: killing an undead grants **Strength I** for 5 s.
- 🔮 **Arcanist**: **+50% damage to catalysts**, also in the Kingdom.
- 🛡 **Absorption reworked**: the Totem of Grace, the Kingdom's life sanctuary, Arcanist Resonance and Heritage (Survivor) now add **their own absorption layer** instead of the vanilla Absorption effect: no more overwriting each other, and each layer only removes its own remainder when it expires.

### 🐛 Fixes
- 💥 Fixed a **crash** when a horde skeleton died during its own AI update.
- 🏞 **Full-terrain arenas** (Kingdom): lake water is kept, water now covers the lower slope instead of leaving a void next to the structure, and small floating terrain clumps around the arena are removed.

### 🔧 Under the hood
- 📏 **Pehkui** (still optional) is now needed to play the Rift (giant Titans) and for the Titan's Crown size.
- ⌨ Test commands for the Rift: `/ws rift` (status, sky, fortress, catalysts, skill, chest, relics, monster…) and `/ws brute throw`.

## 1.9.0 — Vocations, Crafting & the Desert Kingdom

> 🎓 **Your Kingdom role now grows with you**: Mastery, talent points and a talent tree for each of the 9 roles. ✨ **Grace and taint fragments now craft food, blocks and gear**, 🏚 **three ruins** hide in the world, 🏜 a whole new **Desert Kingdom** (the Oasis of the Pharaohs) opens, and 🎰 **roulette chests are completely reborn**. As always, almost everything is data you can edit.

---

### 🎓 Vocations: role progression
- 📈 **Mastery for each of the 9 roles** (levels 0 to 20): play a role in a Kingdom game to earn **Mastery XP**. You get 10 XP per Assault survived, plus XP for what the role really does: closing **Catalysts**, building and repairing, brewing flasks, completing **contracts**, closing **breaches**, choosing **omens**, picking up scrap…
- 🏆 **End-of-game payout**: the XP you earned is multiplied by **×2 on victory** and **×0.5 on defeat**. A message shows the total, and level-ups appear in the **event feed**.
- ⭐ **1 talent point per level** for that role (20 at most). Progress is saved per player, like Rebirth Points and Heritage, and survives death.
- 🌳 **A talent tree per role**: 3 branches of 4 talents (many with several ranks), unlocked by tiers (**2 / 5 / 8 points** spent anywhere in the role's tree, once the previous talents of the column are taken), plus a choice of **2 ultimate talents** (15 points spent + **150 RP**, paid once per role). **Reset** a tree for **50 RP**. RP spent here count towards Rebirth.
- 🔒 Talents can only be changed **outside a game**, and only apply in Kingdom games, to the player who holds the role.
- 🧩 **108 talents and 18 ultimates**, all active: extra Catalysts, shields and lightning (Arcanist), double loot and slowing auras (Harvester), traps, auto-repair and ruin refunds (Builder), banners and elite guards (Commander), merchant deals, conversions and a black market (Quartermaster), flasks up to level 4 (Alchemist), marks, trophies and secondary contracts (Bounty Hunter), sealed, doubled and tripled omens (Augur), recycling and captured siege units (Scavenger).
- 🔥 **Screens**: a new **Vocations tab** on the Renaissance Altar (role grid with Mastery, XP bar and points to spend, then each role's **talent tree** with the value per rank, the total applied and a tooltip). **Monolith → Roles** shows your Mastery, the XP earned this game, your free points and ultimate, plus a read-only view of the full tree.
- 📖 New **Vocations** page in the Codex. Operator commands: `/ws vocation info | xp | buy | ultimate | reset`.

### ⚖ Role rebalance: lower base, room to grow
Base role effects are lowered so the talents have room to shine:
- 🔮 **Arcanist**: 2nd Catalyst 20% → **10%**, purification ×2 → **×1.5**.
- ⛏ **Harvester**: Haste II → **Haste I**, double loot 25% → **15%**, no more automatic extra deposit or bigger size.
- 🔨 **Builder**: discounts −20% → **−10%**, building HP +10% → **+5%**.
- 🚩 **Commander**: the extra soldier now comes from **barracks level 2**, banner **60 s → 40 s**.
- 💰 **Quartermaster**: coins +20% → **+10%**, merchants −15% → **−8%**, interest 5% (max 100) → **3% (max 60)**.
- ⚗ **Alchemist**: flasks upgrade to **level 2** (level 3 with the *Master Alchemist* talent).
- 🎯 **Bounty Hunter**: contracts pay **−30%** (talents bring it back).
- 👁 **Augur**: **2 omens** offered per Calm instead of 3.
- ⚙ **Scavenger**: scrap chance 12% → **8%**, siege units drop ×0.8.

### ✨ Sacred & Profane Crafting
Grace and taint fragments from the Seraph Shrine now craft **food, blocks and gear**. **Consecrated** (grace) items are moderate and positive; **Profaned** (taint) items are strong but come at a price. Everything can be crafted in the Shrine's new **Crafting tab** (pick a craft, see the cost in green or red, click **Craft**: ingredients are taken from your inventory) **or at a crafting table**, for the same cost.
- 🍞 **8 foods**: **Blessed Bread**, **Sanctified Apple**, **Celestial Mead** and the placeable **Feast of Grace** (6 portions the whole team can eat), against **Tainted Meat**, **Void Fruit**, **Black Wine** and **Raw Heart**. Only **one special food effect at a time**: eating another replaces the first.
- 🏛 **Decoration blocks**: **Blessed Marble** and **Tainted Stone**, with stairs, slabs, walls, columns, polished and chiseled versions (faint glow, stonecutter recipes).
- 🕯 **6 utility blocks**: **Grace Lantern**, **Holy Fountain**, **Votive Candle** (no natural spawns around it), **Bait Totem**, **Profane Obelisk** and **Blood Altar**.
- ⚔ **6 pieces of gear**: **Dawn Blade**, **Blessed Arrows** and **Grace Totem**, against **Taint Scythe** (a missed swing costs a heart), **Tainted Arrows** and **Taint Totem**. The Dawn Blade and the Taint Scythe can be upgraded at the Shrine's Forge, keeping their alignment.
- 👼 **Seraph Armor**: a full set (helm, chestplate, greaves, sabatons) with an original winged 3D model. Netherite-level protection, toughness and knockback resistance, with more durability than netherite. Full set: the **Blessing of the Seraph**, −15% damage from undead and the Corrupted and **+2 hearts** of max health. Upgradable at the Forge with grace fragments. With **Iron's Spells** installed, each piece adds +6% Holy Spell Power and +25 max mana.
- 📖 New **Sacred & Profane Crafting** page in the Codex. Every value (effects, durations, radii, craft list, set bonus) is in `crafting_fragments.json`.

### 🏚 Ruins to explore
Rare structures, not tied to any horde, that you find, loot and sometimes defend. Find them with `/locate structure wavesurvivor:<name>` or the **Vestige Compass**.
- ⛪ **The Chapel** (`chapelle`): plains, meadows and forests. Hanging grace lanterns, pews, votive candles, **3 chests** and a graveyard. Walk in and the **bell rings**: undead rise from the graves, then two armored skeletons guard the big chest. Once per chapel.
- 🕯 **The Tainted Altar** (`autel_souille`): swamps, mangroves and dark forests. Step within 16 blocks and the **ritual begins**: the six obelisks light up, a wave of **Corrupted** rushes in (8 at Normal, ×0.75 at Easy, ×1.5 at Hard, sometimes with a Stone Brute) and the **Bait Totems** on the dais lure them to the altar. Win, and the dais **opens on the chest** (taint shards, fragments, sometimes a Heart). The ritual's Corrupted have a **chance to drop Taint Shards** and are **spared by Profane Obelisks**.
- 🔒 **The Sealed Reliquary** (`reliquaire_scelle`): very rare, on mountains and cold highlands. A quartz mausoleum whose door is closed by **12 Seal blocks**: unbreakable, they only open **from the center outwards** with a **Sealed Key** (in hand or from the Key Pouch). Inside: a Sealed Reliquary, or a Heart and shards.
- 🗝 **Sealed Key**: a horde **boss may drop one** (7%), and a horde cleared **without a single death** gives one to every player. It fits in the Key Pouch and opens no ordinary chest. Not given in Boss Rush.
- Ruins placed with `/ws arena place <name>` stay calm (no ritual, no guardians): only naturally generated ones come alive. New **Ruins** page in the Codex.

### 🏜 The Desert Kingdom: *Oasis of the Pharaohs*
A complete new Kingdom: new arena, new horde, new chaos events, new market.
- 🗺 **The Oasis of the Pharaohs**: a 181 × 181 desert arena with natural generation (`/locate structure wavesurvivor:arena_oasis`), three fixed Gates (Anubis, Sekhmet, Ra-Atum), a market quarter, a Temple of Ra with pylon, colonnade and sphinxes, and **palm trees** that never lose their leaves. The ground blends into the sand, and a **vegetation-free band** keeps trees from growing over the arena.
- ⚔ **Horde “Les Sables”**: mummies, raiders and scarabs, scorpions and jackals, archers, riders, golems and **djinns**; **Sand Profaners**; three lords, **Anubis** (Assault 4), **Sekhmet** (7) and **Ra-Atum** (10, at the King's Gate); special desert Assaults.
- 🛒 **A market that comes alive each Calm**: 4 merchants (Grocer, Armorer, Trader, **Oracle**) and **6 roulette chests**: three Reliquaries (Treasures, Abysses, Arcane) and three different **Caravans** (Provisions, Weapons, Remedies). Each lord drops the key of its Reliquary; every Calm gives a random **Caravan key**.
- 🌪 **Desert events** (with a new *Calm / Assault* filter in the chaos editor): **Quicksand**, **Scorching Sun**, **Scarab Swarm**, **Mirage** and **Oasis Flood**, plus a **sandstorm** in Kingdom.
- ☀ **Scorching Sun**: an exposed player gets the *Scorching Sun* effect and a soft pulsing **orange screen veil**; hunger drains much faster, and **nausea** sets in after 15 s of continuous exposure. Shade, a roof, the night or the **Desert Freshness** effect cancel it.
- 🎒 **New items**: **Cool Waterskin** (grants **Desert Freshness** for 3 min: immune to the sun, burning lasts half as long), **Mirage Vial** (cancels the next harmful desert event), **Reconnaissance Tablet** (shows the next Assault, gate by gate) and the **Desert Veil** (protects from sandstorms and quicksand).
- 🌴 **Editor**: the chaos *Tree* event now has a **Classic / Oasis** shape (palm tree) and the *Deposit* event a **Classic / Desert** style; the Desert Kingdom uses both by default.
- 🗝 **5 new key heads** (ankh, scorpion, sun, leaf, sword) and **3 new chest symbols** (ankh, scarab, scorpion).

### 🎰 Roulette chests reborn
A brand-new, fully customizable roulette chest. Old chests and configs keep working: every new field is optional.
- 🧰 **New 3D chest** (wooden box, domed lid, four iron corner pieces with feet, glowing trim, gem lock), drawn with grayscale textures **tinted** by your settings: accent, wood (9 presets), fittings (8 presets) and gem colors, or any `#RRGGBB`.
- 🔆 **Layered medallions** on each face (front, back, left, right, top): 21 symbols in two sizes, stacked in layers with their own colors, plus **symbols you draw yourself** on a 10 × 10 grid.
- 🗝 **Composed keys**: 13 heads × 4 bits, tinted to the material (or a free color), with a gem matching the chest.
- ✨ **Opening animation**: the dial spins up, slows down and stops upright, the lid opens on its hinge, a **beam in the rarity color** rises and the prize floats up inside it. **Reveal bonuses** by rarity: green burst, blue burst and sparks, purple shockwave, golden fireworks with a pillar of light and a harmless lightning flash.
- 🌌 **Particles** for three moments (at rest, during the roulette, on reveal): type A + optional type B, 19 shapes, with density, radius, height, speed and colored dust.
- 🛠 **New in-game editor** with a live preview (rotate, test the opening): Look, Symbols, Key, Particles, Loot and Messages tabs, with presets for the six built-in Reliquaries.

### 👝 Key Pouch
- **New item**: right-click to open a 27-slot pouch that only accepts roulette chest keys (contents are saved in the item, like a Shulker Box).
- **Use it from your inventory**: right-click a roulette chest with no key in hand and a key from the pouch is used; **sneak + right-click** uses every key of that type, with one fast animation and a **summary screen** of all the prizes. A key held in hand always comes first. Works with every roulette chest (hordes, Kingdom, Invasions, custom chests…).
- Keys you pick up go straight into the pouch (sneak + right-click in the air to toggle).
- Crafting: 4 leather, 2 string, 1 gold ingot, 1 gold nugget.

### 🧭 Vestige Compass
Craft it (compass, 4 gold ingots, 2 grace shards, 2 taint shards) to find **the nearest unclaimed structure** of the mod: arenas, Seraph Shrines and ruins. The needle turns towards it.
- Right-click for the **distance**; **sneak + right-click** to filter *All → Hordes → Shrines → Ruins*.
- A structure is **claimed** (the needle moves on) once its horde is finished, its statue touched, its chest opened or its seal broken: per player, or shared by the whole server (`vestigeShared`).
- It also finds **structures not generated yet**, from the world seed, like `/locate`, within a radius you set (`vestigeRadius`).

### 📖 Survivor's Notebook
A guide book every player receives on their first login (also craftable with a book and paper, or `/ws carnet`).
- 🚀 **Getting started**: five short pages (altar and waves, blessings, Rebirth and relics, Seraph Shrine, Kingdom), each with a **See in the Codex** button.
- ✅ **Objectives** ticked automatically, each with a small reward (Rebirth Points, emeralds or grace shards): link a horde, clear 5 waves, pick a blessing, spend RP, equip a relic, finish a horde, make a Shrine offering, play a Kingdom game. Only progress made after you receive the notebook counts. Objectives and rewards are in `carnet.json`.
- 💎 **Resources**: where each currency or resource is earned and what it is for.
- 🔎 **Codex search**: full-text search through every Codex page, with clickable results.

### ⏩ Quality of life
- **Ready button**: during a break between two waves, every player can press the new **Ready** key (G by default, rebindable). When **everyone** is ready, the next wave starts right away and each player gets a **chaining bonus**; the horde bar shows `Ready 2/3`. You can also **right-click the altar** during a break (a *Skip the break?* window asks for confirmation). Works in classic hordes, Endless, Boss Rush and Invasions. Per horde in the editor: allow Ready, bonus type (emeralds, Rebirth Points or a timed effect), amount, and **proportional to the time left**. Default: allowed, 3 emeralds scaled by the time left.
- 🏳 **Consolation prize**: a lost game now pays **30%** of the victory bonuses on top of the wave and boss Rebirth Points, scaled by the waves you survived. Set it globally (`consolationPercent` in `rules.json`) or per horde (−1 = general setting, 0 = off).
- ♾ **Endless tiers**: every **10 waves** (adjustable), the team gets a **tier chest**, more generous at each tier, then 20 seconds to choose: **Continue** (playing until defeat pays **100%** of the winnings) or **Cash out and stop** (the game ends with **90%** of the winnings, adjustable). In a team, the choice is made by **majority** or by the **host alone**, per horde.
- 👑 **Kingdom territory shape**: choose a **square** or a **circle** of the same area, per Kingdom horde. Borders, markers and map follow.

### 🌳 Heritage reworked
- **9 nodes per branch** (Survivor, Merchant, Lord), all visible at once. The branches no longer give flat stats: they give **abilities**, including new nodes for **Boss Rush**, **Endless**, **Daily Challenge**, **ruins**, the **Forge** and **Kingdom** (Mastery XP +25%, bigger Calm resources, repairs −25%, Monolith regeneration…), plus **blessing power** +5 / +10 / +15%.
- **Rank III** now offers **one more blessing choice**, and each rank has its own **aura color** (gold, orange, red, pink, cyan).
- New **4th column, “Body”**: the 8 permanent stats, bought in place (the Robustness cap rises to level 10). Wider Rebirth window.
- ♻ Players who had Survivor nodes get that branch reset and their **Rebirth Points refunded**, once, with a message at login.

### 🎨 Visual polish
- 👼 **Seraph statue** redone with flat, organic feathers and new textures for its five stages.
- ✨ **Animated icons**: grace shard, fragment and heart, taint totem, blessed bread, apple, feast and arrows, Dawn Blade, Grace Totem, and the Reliquary Seal.
- 🪔 **New 3D models** for the Holy Fountain, Blood Altar, Bait Totem, Profane Obelisk (now two blocks tall, with a spinning crystal) and Feast of Grace; the Grace Lantern has a hollow chain; Votive Candles come in 1 to 4, with golden flames.
- 🖼 New 32 × 32 icons for the Survivor's Notebook, the Seraph Armor and the desert items.

### 🐛 Fixes
- 👻 **Kingdom, ghost units**: units removed without a death event stayed counted in the Assault bar and kept the wave from ending. They are now purged.
- 🚪 **Kingdom, King's Gate**: now announced in the chat with direction and distance, and you can **no longer skip the Calm** while it is open (it used to relaunch an Assault while the final boss was waiting).
- 🚩 **War Banner (boss skill)**: banners piled up. A carrier now keeps **one batch at a time**, with at least 8 blocks between banners.
- 🃏 **Blessing cards**: text could run over the *Choose* button and long stat lines were cut. Everything now wraps correctly, and the Burden pact text is shorter.
- 🎲 **Blessing reroll by family**: it fills the whole menu and warns when a family has run out.
- ⚒ **Shrine Forge**: weapon damage and attack speed upgrades are now carried by the item (shown in its tooltip) and no longer apply twice.
- 🎯 **Bounty Hunter HUD**: the contract text wraps inside its panel instead of being cut.
- 💀 **Royal Guard**: the raised right arm no longer goes through the skull.
- 🌲 **Full-terrain arenas** (Val of the Crown and the Oasis): a 10-block band around the blend ring is cleared of trees and plants (no more half trees or floating leaves), and a **final sweep** removes trees grown from neighboring chunks. `/ws arena sweep` cleans arenas generated earlier.

### 🔧 Under the hood
- 🛠 New commands: `/ws vocation`, `/ws carnet`, `/ws vestiges`, `/ws arena sweep`.
- ⚙ New `rules.json` options: Ready, Endless tiers, consolation, Key Pouch, Vestige Compass, Tainted Altar (`altarWaveSize`, `altarShardChance`, `altarOpenOnVictory`) and Sealed Key.
- 🗂 Vocations live in **`vocations.json`** (XP curve, XP per action, ranks, values, tiers, costs, base role effects), layered like the other configs: put only the fields you change in `config/wavesurvivor/vocations.json`, and `/ws reload` applies them. The server sends the trees to clients, so servers can tune them freely.

---

**Thanks for playing!** ⚔ Bugs & ideas: [GitHub Issues](https://github.com/yoyolegrand/wave-survivor/issues) · Support the development on [Patreon](https://www.patreon.com/cw/yoyolegrand34)

## 1.8.0 — Blessings Reborn, Seraph Shrine & Arenas

> 🙏 **Blessings, rebuilt from the ground up.** Rarer cards, rerolls and bans, special blessings, curses and synergies — all editable in game. Bend the new **Seraph Shrine** towards grace or corruption to upgrade your gear, explore **eight ready-made arenas** across the world (including a giant Kingdom battlefield), and upgrade your **legendary relics**.

---

### 🙏 Blessings — full rework
- 🧱 **Blessings are now data, not code**: grouped into **categories** (Life, Armor, Force…) that hold their rarity levels (**Common, Rare, Epic, Legendary**), read from the mod at every launch like the hordes — your own changes live in `config/wavesurvivor/custom_blessings.json`.
- 🛠 New **Blessings editor** (button in the horde editor): categories on the left, and for each one the **◀ ▶ arrows** go from Common to Legendary. Every level has its own **Available** switch, heal and effects — any attribute of the game or of your mods (Apothic Attributes, Iron's Spells…) through a searchable picker. Changes to the mod's blessings are kept field by field (**[modified · N]**, **↺** restores); you can also create, duplicate and delete categories. Special effects (Execution, Bastion, Taunt…) are editable too, each with a description. Operators only, not during a horde.
- 🎲 **Rarity now matters in the draw** (it used to be a flat draw): each of the 3 cards is a **different category** whose rarity is rolled with weights (60 / 28 / 10 / 2 by default) that **shift towards rarer levels as the waves go on**.
- 🍀 **Luck matters**: the Luck attribute (blessings, potions, gear) raises the odds of rarer levels, with diminishing returns. It also improves the **Offering Brazier** rewards, the **roulette chests** and gives monsters a chance to drop **an extra loot batch** (never more than one extra per monster). Each use can be switched off.
- ↻ **Rerolls and bans**: start with **2 rerolls and 1 ban**, win **+1 of each every 5 waves**. *Reroll* redraws the cards — and you can **pick a family** (Attack, Defense, Mobility, Utility, Team, Pact, Statistics); *Ban* removes a category for the whole run. 📌 **Keep a card** locks a card while you reroll the others.
- ✨ **8 special blessings** (4 rarities each, stackable): **Execution** (bonus damage on weakened monsters), **Dawn** (absorption shield refilled every wave), **Magnet** (pulls items and XP), **Banner** (nearby allies deal more damage), **Blood Link** (shares part of your healing) and three **Pacts** that trade a drawback for power: **Shattered Glass** (much more damage, less max HP), **Berserker** (stronger and faster the more hurt you are, less armor) and **Burden** (a full tank kit: armor, toughness, knockback immunity, **Bastion**, **Taunt**, reduced projectile damage — at the price of speed). Pacts are capped at level 3.
- ☠️ **Curses**: rare red cards (about 1 menu in 10, never more than one per menu) with a big bonus and a real drawback — Curse of Blood, of the Mad Run, of Frenzy.
- 🔗 **Family synergies**: collect 3 / 5 / 7 blessings of the same family for a bonus tier, shown on the cards ("Attack synergy: 2/3").
- 👁️ **Previews on cards** ("current total → total after this pick"), a **My bonuses** screen (`/ws benediction mine`, or a button in the choice screen) and a **settings screen** (cards offered, rarity weights, change per wave, Luck, rerolls and bans, curses — with a "Mod defaults" reset).
- 📦 **Blessing packs**: export your blessings, changes and settings to a file and share them; import someone else's (`/ws benediction export|import <name>` or the "Packs" button).
- 📊 **Statistics** per world: how often each blessing is offered, picked and won with (`/ws benediction stats`, and on each blessing in the catalogue).
- 🛡 You can now only pick a blessing that was actually offered.

### 🕊 Seraph Shrine — new structure
- 🗿 An unbreakable statue with three pairs of wings, found in rare ruins of the temperate and desert biomes. One shared **faith** gauge (-600 to +600) takes it from **Pure** to **Corrupted** — and the statue changes with it (model, textures, wings, halo).
- 🎁 **Offerings**: flowers, honey, gold, golden apples… raise the gauge; rotten flesh, bones, sculk, skulls… lower it. Horde monsters killed nearby help, **killing a villager costs 50**. Every value is in `shrine_offerings.json`.
- 💎 **Shards of grace and taint** are produced by the statue according to its state: 6 new items in 3 levels (**Shard → Fragment → Heart**, fused 9 → 1; Hearts can also drop from bosses).
- ⚒ **The Forge**: weapons and armor get up to **3 upgrades** (cost 1, 2, 3 fragments), always **Consecrated** (positive only) or **Profaned** (strong bonus, real drawback) — never both. **12 consecrations and 12 corruptions** (Holy Might, Smite, Blessed Blade, Aegis, Vitality, Survival Pact, Bloodthirst, Executioner, Mark of the Beast…), bonuses capped at +30 %, all in `shrine_upgrades.json`.
- 🌈 Upgraded gear gets a **colored name**, a full tooltip and an **animated frame** on its slot.
- 💀 **The price of corruption**: a tainted statue calls **Rootlings**, a corrupted one more of them and sometimes a **Stone Brute**.

### 🏟 Ready-made arenas
- ⚰ **Necropolis of the Fallen Kings** and 🔥 **The Infernal Breach** (it **replaces about 1 ruined portal in 4** on the surface — nothing else is lost).
- 🟣 **Void Islet** (floating islands, End horde), 🌊 **Sunken Reef** (shallow seas), ☀ **Temple of Ra** (Burning Sands), ❄ **Frost Bastion** (Frozen Peaks — its shelters protect you from the storms) and ✨ **Arcane Circle** (requires *Iron's Spells 'n Spellbooks*).
- 👑 **Crown Vale**: a **181 × 181 Kingdom arena** for the Pillagers, with four fortified camps (a Gate at the center of each), a rocky hill, a quarry, a lake, a shallow river with fords, forests built with real trees and ominous banners. It places the Kingdom Gates itself **without touching your horde settings**.
- 🌍 **Natural generation** for every arena (rare, random rotation, biomes, terrain blending), each with its horde's **locked, unbreakable altar** already placed.
- ⚔ During the game, monsters appear at **the arena's own spots** (crypt, graves, rifts, portal…) and the boss at its own place; each arena has its own effects (the crypt gate opens, braziers fade, the portal blazes…) and a **reward chest** on the first victory.
- ⚙ Settings in `arenas.json`; `/ws arena list` and `/ws arena place <arena> [rotation]` for operators. The plan format is reusable for more arenas.

### 💍 Relics
- ⭐ **Legendary relics can now be upgraded** in the Forge by combining two identical legendaries (15 then 30 RP, same as other relics).
  - **Level I**: the two original relics act at level II (as before).
  - **Levels II and III**: they act at level III.
  - **Unique effects scale** (×1 / ×1.5 / ×2): Banner aura radius, Hunter's Trophy bonus, Chalice healing and absorption, Gates key damage, Watcher's invulnerability duration and reveal radius, Merchant King refund chance, Skeleton Key drop chance, Seasons burn and freeze duration.
- 🔢 Tooltips now show the **real numbers** for the relic's level (e.g. +25 / +37.5 / +50 %) instead of "×1.5".
- ⇧ Hold **Shift** on a legendary to see the real effects of its two original relics.

### 📢 Event feed
- 📜 Horde, Kingdom, Boss Rush, Endless and Invasion announcements (wave start, wave cleared, bonuses, boss arrival, Monolith at 50 % / 25 %, blessing chosen…) now appear in the **event feed on the left side** of the screen instead of the chat. Major events use a larger **important** card. The "blessings dissipated" message is gone.

### 🪲 New creatures
- 🌱 **Rootling**, 🗿 **Stone Brute** and 🦗 **Voidmantis**, with high-definition models and spawn eggs.

### ⚡ Performance & tools
- 📈 New `/ws perf` (operators): what a wave costs — **server tick time**, entities, horde units, visual effects, items on the ground and pending actions — measured every second during a horde or invasion, with the worst of each wave written to the log (and to the operators' chat with `/ws perf verbose`).
- ✨ Lighter particles on idle roulette chests and altars (only shown near a player), and faster Curios relic checks.

### 📖 Codex
- New pages: *Seraph Shrine* and *Ready-made arenas*.

### 📝 Notes
- Your config is never overwritten: your own changes are kept, and the built-in content updates on its own.

---

**Thanks for playing!** ⚔ Bugs & ideas: [GitHub Issues](https://github.com/yoyolegrand/wave-survivor/issues) · Support the development on [Patreon](https://www.patreon.com/cw/yoyolegrand34)

## 1.7.0 — Endless Mode, Burning Sands & Invasions

> ♾ **The horde never stops.** Play any horde without limit in the new **Endless mode**, cross the new **Burning Sands** desert, defend real villages from **invasions**, unlock **24 achievements** and track your career in the new **Statistics** screen — and the mod now updates its own content without ever touching your config.

---

### 🏘️ Village invasions
- 🔔 **Invasions of real villages**: the bell rings, villagers hide, a short preparation, then **waves** with pauses between them. The number of waves follows the world difficulty and the **Bad Omen** level, like the vanilla raid — and the default invasion reuses the vanilla wave composition — which you can customize in the editor (HP and damage multipliers, stats and skills per invader type, extra monsters, special waves and a chief).
- 🎲 **Bad Omen roulette**: walk into a village with the effect and the game picks one of the mod's invasions (Pillagers, Sand Raid, Snow Pack…). The classic vanilla raid is **off by default** (it can be given a weight in `invasions.json`, and then gets extra rewards and pillagers that open and break doors).
- 🏘 The top bar shows the **villagers left** and the **wave**. Lose too many villagers (half by default, configurable) or all of them and the village falls.
- 🚪 Invaders **open and break doors** and hunt the villagers. Nothing else is destroyed.
- 🏅 Victory: **Hero of the Village** (level from the omen), **raiders' loot**, Renaissance points, statistics and 3 new achievements.
- ⚙ Build your own in the editor: the mode button now has a **third state, Invasion**, which reshapes the tabs. Operators can use `/ws invasion start [name]` in the village they stand in, and `/ws invasion skip` to skip the current wave (skipping the last one wins the invasion) — same mechanic as `/ws skip` for hordes.
- 🏜 The **Sand Raid** now also fields **Djinns** (from wave 3) and a **Sandstone Colossus** (final wave), with their custom models.

### 🏜️ Burning Sands — new horde
- 🏜 A new **desert horde**: mummies, scarabs, scorpions, jackals, desert riders, pharaoh guards, sandstone golems and djinns, with special waves and **three bosses** — **Anubis**, **Sekhmet** and **Ra-Atum**, each with 7 to 9 skills.
- 🔓 Unlocks after the **Necropolis** — bind it at the altar with **chiseled sandstone and red sand**.
- 🗿 **Sand Desecrators** ignore players and rush the **Monolith** — protect it!
- ☀ **Ra-Atum's skills now all throw sand** (sand pit, geysers, sun ray, dust devil, sand barrier — no more purple or white effects), and the **Mirage** (illusions) is gone from his kit. The Sun Ray warning is now visible until the strike.
- 🎛 **Particles are selectable in the skill editor**: Sand Pit / Gravity Well, Eruption, Sun Ray, Dust Devil, Blink, Force Field, Venom… each has a **Pick** button that opens a searchable list (sand blocks first).
- 🦂 **Sekhmet is twice as big** (the Scorpion supports a body size setting, hitbox included), and her tail strike and burrow now throw **sand** instead of white puffs. Skills accept `block:<block id>` as a particle setting, and Blink has a new particle setting.
- 🪲 **Every desert creature has a custom 3D model** (not recolors): the mummified **Royal Guard** (also Anubis), the sacred **Scarab**, the articulated-tail **Scorpion** (also Sekhmet), the red-eyed pack-hunting **Cursed Jackal** (also the Alpha), the hunched **Sandstone Colossus** with its sun heart and orbiting rocks (also Ra-Atum), plus spawn eggs for all of them.
- 🧞 The **Djinn** is slower (it floats, it no longer rushes at you), and has a custom 3D model (turban, belted robe, smoke tail instead of legs) and summons **Djinn Spirits** instead of vanilla Vexes.
- 🧣 New **Desert Veil** relic (Elements family, now 4 pieces): immune to sandstorms and quicksand, **faster** (even more on sand). It drops from the bosses.

### 🌪️ Sandstorms & 🌋 Earthquakes — new chaos events
- 🌪 The **Storm** event now has a **sand look**, and a new **shelter rule**: get **under cover** (a roof, or in water) instead of near a heat source. An **immunity relic** can be set per storm. All configurable in the editor.
- 🌋 New **Earthquake** event: the ground rumbles, then **shakes** — cracks run across the floor, rubble falls from the sky and the camera trembles. No shelter helps: dodge them. Duration, damage, jolts, cracks, rubble and shake are all configurable.

### 👑 New boss skills
- ✨ Five more skill types, configurable in the editor: **Sandstorm**, **Quicksand**, **Dust Devil**, **Star Fracture** and **Earthquake**.

### ♾️ Endless mode
- ♾ New button at the altar: after the horde's **last wave**, it **keeps going** — more monsters, more HP and more damage every wave — until your team falls.
- 👑 A **boss from the horde returns every few waves**, stronger each time.
- ❤ **Shared lives** for the team. At zero lives (or when the Monolith falls), the run ends.
- 🏆 Your score is the number of **waves cleared**. Top scores are ranked per horde — check them with `/ws endless`.
- 💎 **Renaissance Points**: normal waves pay as usual, plus the victory bonus once the last normal wave is cleared — then **+1 PR every 2 waves**.
- 🔒 Unlocked by completing the horde once. Classic hordes only; no save & resume.
- ⚙ Fully configurable per horde in the editor (**Boss tab › Endless**): lives, growth per wave, monster cap, boss return, unlock, leaderboard size.

### 🏅 Achievements
- ✨ **24 achievements** (real Minecraft advancements — press **L**, tab *Wave Survivor*): first pact and victories, waves cleared, monsters and bosses slain, Boss Rush, Daily Challenge streaks, Endless waves and more.
- ⏳ They unlock on their own when you reach the thresholds. Counters start with 1.7: nothing is retroactive.

### 📊 Statistics
- 📈 New **Statistics** screen (altar button or `/ws stats`): hordes started and completed, waves cleared, monsters and bosses killed, deaths, time in hordes, Boss Rush wins, Daily Challenges, best Endless wave — and your achievements with their progress.

### 🏰 Kingdom
- 🔥 **Offering Brazier** rebalanced: it levels up as the kingdom feeds it (**4,000** and **12,000** items in total, was 1,000 and 3,000), and each player can offer up to **750 items per Calm**, **+250 per Brazier level** (was a shared 1,500 per Calm).
- 🏘 **Barracks** are now more compact: **4×3 blocks, 4 high** (was 6×4, 5 high).

### ✨ Quality of life
- 🎁 **Mystery chests**: right-clicking with a **stack of keys** now uses **all of them at once** — one 3-second roulette, then every reward is given together with a single summary.
- 🧰 **Built-in roulette chests** (Mystery, Boss, Nether…) can now be **edited in-game** like custom chests, and restored to their original version.
- 🙏 **Blessing choice**: in **solo** the game now **pauses** while you choose; in **multiplayer** you are **ignored by monsters and invulnerable** until you pick (30 s at most).

### ⚖️ Balance
- 🐎 **Tuto Vanilla**: the wave-5 boss (*Powerful Zombie*) hits for **10** instead of 15, and the **Dash** skill's damage bonus is **×1.2** instead of ×2.
- 🙏 **Blessings scale with the difficulty**: ×1 on Easy and Normal, **×1.25 on Hard**, **×1.5 on Nightmare** — in every mode (hordes, Kingdom, Boss Rush, Daily Challenge, Endless). The choice screen and the catalogue show the real values.

### 🐛 Fixes
- 💨 **The Dash skill no longer one-shots players**: its bonus damage used to land instantly on anyone within 8 blocks, touching or not; it now only hits if the boss actually reaches you during the charge, and only once.
- 🌀 **Anomalies (Unstable Ground) no longer appear between waves** — no more debuff at your feet while using the chests during a Calm. Active ones vanish when the wave ends.
- 🧟 **Horde monsters no longer transform**: a horde zombie that falls in water stays a zombie instead of turning into a Drowned (which left the wave stuck forever), and the same goes for husks, skeletons, piglins and hoglins. Killing every unit now always ends the wave.
- 🧹 **Visual effects no longer stay behind** when a horde ends or is lost: earthquake rocks and cracks, ice spikes, quicksand discs and telegraphs are all removed.
- 🐪 **Dune Riders' war camels never sit down** anymore (at night the vanilla camel lay down and left its rider stuck).
- 🌋 **Earthquake and Tremor cracks look like real cracks**: a jagged path that narrows towards the end, with branches splitting off, instead of a straight bar.
- 🧪 **Witches no longer heal themselves** (healing potion and regeneration), which made them far too tough on high difficulties.

### ⚙️ Configuration layers
- 🧱 The mod's own content (hordes, monsters, skills, altars, chests, Renaissance shop) is now **read from the mod itself at every launch**. Updates fix the built-in hordes for everyone — **no more deleting your config** to get new balance changes.
- 🧍 Your own work lives in `config/wavesurvivor/` and only stores **what you changed**, field by field: your own hordes and creations, your edits to a built-in horde (a changed boss attack, a spawn point…), and what you deleted. Everything you did not touch keeps following the mod's updates.
- 🛟 First launch on 1.7 **migrates your existing config automatically**: the whole folder is copied to `config/wavesurvivor_backup_avant_couches` first, unmodified built-in content is recognised and left to the mod, and anything you made or edited is kept.
- 🛠️ The editors show **[modified · N]** on built-in content you changed, with a **↺** button to restore the mod's version, and **↺ Deleted mod hordes** brings back built-in hordes you deleted.
- 📍 `/horde setspawn` now saves the spawn point in your own layer. The old `config/wavesurvivor/config.json` is no longer read.

### 🛠️ Editor & Codex
- 🧪 **Test any boss skill yourself**: operators can run `/ws skill <name>` (a harmless test monster appears in front of you and casts it on you, like a real boss), `/ws skill <name> me` (you cast it), and `/ws skill list` — tab completion included. Switch to survival: most skills ignore creative players.
- 📂 The horde list is sorted into **Hordes / Kingdom / Invasions** tabs (with counts); a new horde lands in the right tab by itself.
- 📝 New **Endless** settings view in the editor.
- 📖 The **Codex** has new *Endless mode*, *Statistics*, *Burning Sands* and *Village invasions* pages.

### 📝 Notes
- Your config is never overwritten: see *Configuration layers* above. Hordes get the Endless defaults automatically.

---

**Thanks for playing!** ⚔ Bugs & ideas: [GitHub Issues](https://github.com/yoyolegrand/wave-survivor/issues) · Support the development on [Patreon](https://www.patreon.com/cw/yoyolegrand34)

## 1.6.0 — Frozen Peaks, Boss Rush & Daily Challenge

> ❄ **A frozen horde, a race against the bosses, and a new challenge every day.** Brave the blizzard of the Frozen Peaks and its three bosses, fight them all back to back in **Boss Rush**, and take on the **Daily Challenge** for bonus Renaissance Points. Kingdom mode gets a new **Offering Brazier**, smarter **Gleaners** and a lot of quality-of-life.

---

### ❄️ Frozen Peaks — new horde
- 🏔 A new **horde of blizzards and frost creatures**: ten monsters, special waves, chaos events and **three bosses with their own mechanics**.
- 🔓 Unlocks after the **Necropolis** — bind it at the altar with **blue ice and snow blocks**.
- 🧊 New **Frost Golem**, **Snow Sorcerer** and **Frost Ravager** creatures, each with its own look and spawn egg.
- 🗿 **Frost Desecrators** ignore players and rush the **Monolith** — protect it!
- 🐺 A **Wolf Alpha** leads the wolf pack, the **Yeti** hurls ice boulders and buries players who stand still, and the bosses drop **frost-themed loot** (Frost Crystal, Sealed Reliquary, and a rare Heart of the Seasons from the final boss).
- 🐢 Slowness is frequent here, on purpose: it is the identity of the horde.

### 🌨️ Storms — new chaos event
- ❄ Exposed players are slowed, **frozen** (the vanilla frost bar, like powder snow) and hurt, amid dense snow and gusts of wind.
- 🔥 **A lit campfire gives shelter.** Shelter blocks, duration, damage, wind, particles and effects are all configurable.
- ♻ Reusable in **any horde** from the editor's Chaos tab.

### 👑 New boss skills
- ✨ Five new skill types, configurable in the editor: **Ice Spikes**, **Frost Nova**, **Blizzard**, **Glacier Pillars** and **Shatter** (a player trapped in ice that allies must break free).
- 🧊 Powerful attacks are now **telegraphed with ice effects** — cracks, ice spikes and falling ice boulders built from block displays: no collision, and the terrain is never modified.

### ⚔️ Boss Rush
- 🔥 New mode: play a horde with **only its bosses**, back to back — in **hordes and in Kingdom**.
- 🎯 Two modes, chosen at the altar. In Kingdom, **lives are shared** between players.
- ⚙ Configurable per horde in the editor (including the Calm between bosses, 20 s by default).
- 🏆 Records are kept — check them with `/ws bossrush`.

### 📅 Daily Challenge
- 🎲 A **daily difficulty** (Normal, Hard or Nightmare) with **three mutators** — the same for everyone on the server.
- 💎 **Bonus Renaissance Points** for the first victory of the day, growing with your streak.
- 🏰 Works in hordes and in Kingdom (higher reward in Kingdom). Check today's challenge with `/ws daily` or in the Codex.

### 🏰 Kingdom
- 🔥 **New building — Offering Brazier** (2×2, 2 high): sacrifice **any items**, only the **quantity** counts. Every full gauge rolls a reward: wood, stone, coins, iron, Breach Essence, and rarely a **Sealed Reliquary**, a **blessing choice** or Renaissance Points.
  - Levels up as you feed it (**1,000** and **3,000** items), then pick a specialization: **Abundance** (resources ×1.5), **Relics** (Reliquary and blessing chances ×2) or **War** (Repair Wave and Kingdom's Fervor: +10% tower and soldier damage for the next Assault).
  - Offerings during the **Calm** only, up to **1,500 items per Calm**. Enchanted items, mod items, keys and treasury resources are refused.
- 🧺 **Gleaners**: their storage now has **tabs** to jump between nearby Gleaners, and a **sorting filter** (Resources, Equipment, Keys, Food, Blocks, Other). Filtered Gleaners get their categories first; unfiltered ones keep the rest.
- 🧱 **Ramparts**: right-click opens a **rampart sheet** with HP, the upgrade and its **cost**, and a Reinforce button.
- 🔧 **Repair Workshop**: the **crucible** (melt gear into resources) is now available with **every specialization**. The Recycling Foundry is replaced by the **Enchanting Forge**: fully repaired gear can gain or improve an **enchantment** once per Calm.
- 🪤 **Traps** can now be placed **outside the claim**, up to 64 blocks from the Monolith.
- 🏹 **Archer towers** are limited to **4 at Town Hall level 1, +2 per level**.
- ⚖ Balance: **Fire** archers +25% damage and the target burns for 5 s; **Frost** archers freeze on the **2nd** hit for **3 s** (+60% damage taken); the **Treasury** Gleaner produces coins every **10 s** (was 20 s).

### 🛠️ Editor & Codex
- 🚫 Special waves can now **exclude chosen waves** — never on wave 1 by default.
- 📝 New editor forms for the new skill types, the Storm event and Boss Rush settings.
- 📖 The **Codex** has a new Frozen Peaks page and updated Boss and Editor pages.

### 🐛 Fixes
- Defenses, soldiers, gates and traps are now always removed at the end of a Kingdom game — including a victory won in the final boss arena.

### 📝 Notes
- Existing config files are never overwritten on update. The Frozen Peaks horde is added to your config automatically **once**; to reset a horde to its defaults, delete the file and restart the game.

---

**Thanks for playing!** ⚔ Bugs & ideas: [GitHub Issues](https://github.com/yoyolegrand/wave-survivor/issues) · Support the development on [Patreon](https://www.patreon.com/cw/yoyolegrand34)

## 1.5.0 — Relics, Renaissance & Kingdom Tools

**Minecraft 1.20.1 · Forge 47+** — the biggest update so far: relics are reworked, Renaissance becomes a full prestige system, and Kingdom mode gets repair, command and map tools.

### Relics
- Relics now belong to **6 families**, each with a **set bonus** when you wear several pieces of the same family.
- New dedicated **Relic** slot (Curios). **Only equipped relics take effect.**
- Relics have **tiers I–III**.
- New **Forge**: upgrade your relics and **fuse them into 12 legendary relics**.
- New **Sealed Reliquary**: opens to give a random relic.

### Renaissance (prestige)
- New **Heritage tree**: 3 branches × 5 nodes, rebalanced.
- New **ranks I–V**, with a title, an aura and extra slots.
- **Renaissance Points (PR) are now earned by playing.**
- Every PR spent now counts toward your Renaissance.
- Shop expanded to **16 items**.

### Kingdom mode
- **Repair Workshop** with four specializations: Blazing Forge, Field Armory, Mechanic's Workshop and Recycling Foundry.
- **Repair all** button, with a price quote before you confirm.
- **Barracks orders**, plus exclusive options for the Commander.
- **Defense sheet**: right-click any defense to see its stats.
- **Kingdom map** (3 zoom levels) and the **Kingdom Compass**. Corruption Hearths from the Purification objective show on the map for everyone and can be targeted with the Compass.
- New **Scout** unit and an **Assault report** after every Assault.
- **All towers rebalanced.**
- **Foundations are now required** — unsupported structures collapse.
- **Archer AI** reworked: line of sight and target priorities.
- **Guaranteed resources** during every Calm.
- Kingdom progress is now **saved and resumed** with the world.

### Quality of life
- New **event feed** on the left of the screen (chaos events, Breaches, Catalysts, merchants, objectives) instead of chat messages.
- **Roulette chests queue**: opening several chests in a row no longer overlaps.
- **Blessings are kept on death.**

### Notes
- Existing config files are never overwritten on update. To get the new defaults, delete the file you want to reset and restart the game.
- New relic and legendary textures are prototypes and will be refined in a later update.
