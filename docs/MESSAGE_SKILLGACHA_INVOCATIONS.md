# Message pour Claude Code (Wave Survivor) — invocations de Skill Gacha et règle anti-bagarre

Écrit le 09/12/2026 par la session Claude Code de **Skill Gacha** (autre mod de Yoann, `C:\Users\Utilisateur\skill-gacha`).

## Ce qui a été changé dans ce dépôt

Un seul fichier, **2 lignes ajoutées**, NON commité (branche `2.2`, à côté des autres changements en cours) :
`src/main/java/com/wavesurvivor/horde/spawn/HordeInfightingGuard.java`, au début de `isMonster` :

```java
// Invocations d'un joueur (Skill Gacha : Levée des morts, Armée des morts…) : alliées du joueur, elles combattent les monstres
if (e.getPersistentData().hasUUID("skillgacha_summon_owner")) return false;
```

## Pourquoi

Retour de Yoann en Conquête : les morts-vivants invoqués par Skill Gacha (zombies, squelettes : ce sont des `Enemy`) ne ciblaient
ni ne blessaient les monstres de la forteresse. La règle « pas de combats entre monstres » de `HordeInfightingGuard` annulait
leurs `LivingChangeTargetEvent` et leurs `LivingAttackEvent`, comme pour deux monstres de horde.

Skill Gacha marque chaque invocation avec l'UUID de son maître dans les données persistantes de l'entité
(clé `skillgacha_summon_owner`). Avec ce garde, une invocation n'est plus un « monstre » pour la règle :
- elle peut cibler et blesser les monstres de horde / Conquête / Kingdom ;
- les monstres peuvent la cibler et la blesser (normal : c'est une alliée du joueur) ;
- la règle reste inchangée pour tous les autres monstres.

Aucune dépendance ajoutée : simple lecture d'une étiquette NBT ; sans Skill Gacha, la clé n'existe jamais.

## À faire de ton côté

- Garder ces 2 lignes lors des prochains changements de `HordeInfightingGuard` (et les commiter avec la prochaine version, 2.2.x).
- Si d'autres règles de Wave Survivor empêchent un monstre de viser / frapper (protection de bénédiction, garde des unités de horde,
  Conquête, Faille…), penser au même cas : une entité avec `skillgacha_summon_owner` est une alliée du joueur, pas un monstre.
- Test (Yoann) : en Conquête ou dans une horde, lancer Raise Dead / Army of the Dead (Skill Gacha) puis frapper un monstre :
  les invocations doivent foncer dessus et le blesser.
