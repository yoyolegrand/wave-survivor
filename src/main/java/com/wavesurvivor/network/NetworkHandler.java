package com.wavesurvivor.network;

import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Point d'entrée réseau du mod.
 *
 * Register des packets bidirectionnels :
 *   - SyncConfigPacket           (S->C) : envoie le ModConfig serveur au client, gzip compressé
 *   - OpenInspectionScreenPacket (S->C) : demande au client d'ouvrir WaveInspectionScreen
 *
 * Appelé une seule fois dans WaveSurvivorMod.commonSetup().
 */
public class NetworkHandler {

    private static final String PROTOCOL_VERSION = "1";

    public static SimpleChannel CHANNEL;

    public static void register() {
        CHANNEL = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(WaveSurvivorMod.MODID, "main"),
                () -> PROTOCOL_VERSION,
                PROTOCOL_VERSION::equals,
                PROTOCOL_VERSION::equals
        );

        int id = 0;
        CHANNEL.registerMessage(id++, SyncConfigPacket.class,
                SyncConfigPacket::encode, SyncConfigPacket::decode, SyncConfigPacket::handle);
        CHANNEL.registerMessage(id++, OpenInspectionScreenPacket.class,
                OpenInspectionScreenPacket::encode, OpenInspectionScreenPacket::decode, OpenInspectionScreenPacket::handle);
        CHANNEL.registerMessage(id++, OpenBenedictionScreenPacket.class,
                OpenBenedictionScreenPacket::encode, OpenBenedictionScreenPacket::decode, OpenBenedictionScreenPacket::handle);
        CHANNEL.registerMessage(id++, ChooseBenedictionPacket.class,
                ChooseBenedictionPacket::encode, ChooseBenedictionPacket::decode, ChooseBenedictionPacket::handle);
        CHANNEL.registerMessage(id++, OpenBenedictionListScreenPacket.class,
                OpenBenedictionListScreenPacket::encode, OpenBenedictionListScreenPacket::decode, OpenBenedictionListScreenPacket::handle);
        CHANNEL.registerMessage(id++, OpenAltarConfirmScreenPacket.class,
                OpenAltarConfirmScreenPacket::encode, OpenAltarConfirmScreenPacket::decode, OpenAltarConfirmScreenPacket::handle);
        CHANNEL.registerMessage(id++, TriggerAltarPacket.class,
                TriggerAltarPacket::encode, TriggerAltarPacket::decode, TriggerAltarPacket::handle);
        CHANNEL.registerMessage(id++, OpenChestBuilderPacket.class,
                OpenChestBuilderPacket::encode, OpenChestBuilderPacket::decode, OpenChestBuilderPacket::handle);
        CHANNEL.registerMessage(id++, SaveCustomChestPacket.class,
                SaveCustomChestPacket::encode, SaveCustomChestPacket::decode, SaveCustomChestPacket::handle);
        CHANNEL.registerMessage(id++, DeleteCustomChestPacket.class,
                DeleteCustomChestPacket::encode, DeleteCustomChestPacket::decode, DeleteCustomChestPacket::handle);
        CHANNEL.registerMessage(id++, RenaissanceStatePacket.class,
                RenaissanceStatePacket::encode, RenaissanceStatePacket::decode, RenaissanceStatePacket::handle);
        CHANNEL.registerMessage(id++, RenaissanceSacrificePacket.class,
                RenaissanceSacrificePacket::encode, RenaissanceSacrificePacket::decode, RenaissanceSacrificePacket::handle);
        CHANNEL.registerMessage(id++, RenaissanceBuyPacket.class,
                RenaissanceBuyPacket::encode, RenaissanceBuyPacket::decode, RenaissanceBuyPacket::handle);
        CHANNEL.registerMessage(id++, RenaissanceShopEditPacket.class,
                RenaissanceShopEditPacket::encode, RenaissanceShopEditPacket::decode, RenaissanceShopEditPacket::handle);
        CHANNEL.registerMessage(id++, RelicForgePacket.class,
                RelicForgePacket::encode, RelicForgePacket::decode, RelicForgePacket::handle);
        CHANNEL.registerMessage(id++, RelicEquipSyncPacket.class,
                RelicEquipSyncPacket::encode, RelicEquipSyncPacket::decode, RelicEquipSyncPacket::handle);
        CHANNEL.registerMessage(id++, HeritageSyncPacket.class,
                HeritageSyncPacket::encode, HeritageSyncPacket::decode, HeritageSyncPacket::handle);
        CHANNEL.registerMessage(id++, KingdomMapPackets.Request.class,
                KingdomMapPackets.Request::encode, KingdomMapPackets.Request::decode, KingdomMapPackets.Request::handle);
        CHANNEL.registerMessage(id++, KingdomMapPackets.Data.class,
                KingdomMapPackets.Data::encode, KingdomMapPackets.Data::decode, KingdomMapPackets.Data::handle);
        CHANNEL.registerMessage(id++, KingdomMapPackets.SetCompass.class,
                KingdomMapPackets.SetCompass::encode, KingdomMapPackets.SetCompass::decode, KingdomMapPackets.SetCompass::handle);
        CHANNEL.registerMessage(id++, DefenseSheetPackets.Sheet.class,
                DefenseSheetPackets.Sheet::encode, DefenseSheetPackets.Sheet::decode, DefenseSheetPackets.Sheet::handle);
        CHANNEL.registerMessage(id++, DefenseSheetPackets.Action.class,
                DefenseSheetPackets.Action::encode, DefenseSheetPackets.Action::decode, DefenseSheetPackets.Action::handle);
        CHANNEL.registerMessage(id++, EngineSheetPackets.Sheet.class,
                EngineSheetPackets.Sheet::encode, EngineSheetPackets.Sheet::decode, EngineSheetPackets.Sheet::handle);
        CHANNEL.registerMessage(id++, EngineSheetPackets.Action.class,
                EngineSheetPackets.Action::encode, EngineSheetPackets.Action::decode, EngineSheetPackets.Action::handle);
        CHANNEL.registerMessage(id++, EngineFirePacket.class,
                EngineFirePacket::encode, EngineFirePacket::decode, EngineFirePacket::handle);
        CHANNEL.registerMessage(id++, TitanCinePackets.Cine.class,
                TitanCinePackets.Cine::encode, TitanCinePackets.Cine::decode, TitanCinePackets.Cine::handle);
        CHANNEL.registerMessage(id++, TitanCinePackets.Skip.class,
                TitanCinePackets.Skip::encode, TitanCinePackets.Skip::decode, TitanCinePackets.Skip::handle);
        CHANNEL.registerMessage(id++, EventFeedPacket.class,
                EventFeedPacket::encode, EventFeedPacket::decode, EventFeedPacket::handle);
        CHANNEL.registerMessage(id++, OpenAltarBindScreenPacket.class,
                OpenAltarBindScreenPacket::encode, OpenAltarBindScreenPacket::decode, OpenAltarBindScreenPacket::handle);
        CHANNEL.registerMessage(id++, AltarBindPacket.class,
                AltarBindPacket::encode, AltarBindPacket::decode, AltarBindPacket::handle);
        CHANNEL.registerMessage(id++, AltarColorPacket.class,
                AltarColorPacket::encode, AltarColorPacket::decode, AltarColorPacket::handle);
        CHANNEL.registerMessage(id++, AltarCustomPackets.Request.class,
                AltarCustomPackets.Request::encode, AltarCustomPackets.Request::decode, AltarCustomPackets.Request::handle);
        CHANNEL.registerMessage(id++, AltarCustomPackets.SetParticle.class,
                AltarCustomPackets.SetParticle::encode, AltarCustomPackets.SetParticle::decode, AltarCustomPackets.SetParticle::handle);
        CHANNEL.registerMessage(id++, OpenAltarCustomPacket.class,
                OpenAltarCustomPacket::encode, OpenAltarCustomPacket::decode, OpenAltarCustomPacket::handle);
        CHANNEL.registerMessage(id++, MonolithShopPackets.State.class,
                MonolithShopPackets.State::encode, MonolithShopPackets.State::decode, MonolithShopPackets.State::handle);
        CHANNEL.registerMessage(id++, MonolithShopPackets.Upgrade.class,
                MonolithShopPackets.Upgrade::encode, MonolithShopPackets.Upgrade::decode, MonolithShopPackets.Upgrade::handle);
        CHANNEL.registerMessage(id++, RouletteLootPacket.class,
                RouletteLootPacket::encode, RouletteLootPacket::decode, RouletteLootPacket::handle);
        CHANNEL.registerMessage(id++, RenaissanceRarityPacket.class,
                RenaissanceRarityPacket::encode, RenaissanceRarityPacket::decode, RenaissanceRarityPacket::handle);
        // Éditeur de Hordes
        CHANNEL.registerMessage(id++, HordeEditorPackets.OpenList.class,
                HordeEditorPackets.OpenList::encode, HordeEditorPackets.OpenList::decode, HordeEditorPackets.OpenList::handle);
        CHANNEL.registerMessage(id++, HordeEditorPackets.Request.class,
                HordeEditorPackets.Request::encode, HordeEditorPackets.Request::decode, HordeEditorPackets.Request::handle);
        CHANNEL.registerMessage(id++, HordeEditorPackets.HordeData.class,
                HordeEditorPackets.HordeData::encode, HordeEditorPackets.HordeData::decode, HordeEditorPackets.HordeData::handle);
        CHANNEL.registerMessage(id++, HordeEditorPackets.Save.class,
                HordeEditorPackets.Save::encode, HordeEditorPackets.Save::decode, HordeEditorPackets.Save::handle);
        CHANNEL.registerMessage(id++, HordeEditorPackets.Delete.class,
                HordeEditorPackets.Delete::encode, HordeEditorPackets.Delete::decode, HordeEditorPackets.Delete::handle);
        CHANNEL.registerMessage(id++, HordeEditorPackets.Result.class,
                HordeEditorPackets.Result::encode, HordeEditorPackets.Result::decode, HordeEditorPackets.Result::handle);
        // Mode Kingdom : Bâton de tracé des chemins (donné depuis l'éditeur)
        CHANNEL.registerMessage(id++, HordeEditorPackets.GiveWand.class,
                HordeEditorPackets.GiveWand::encode, HordeEditorPackets.GiveWand::decode, HordeEditorPackets.GiveWand::handle);
        // « La Chute du Monolithe » : ciel rouge sang côté client
        CHANNEL.registerMessage(id++, MonolithFallPacket.class,
                MonolithFallPacket::encode, MonolithFallPacket::decode, MonolithFallPacket::handle);
        // Éditeur d'entités custom et de compétences
        CHANNEL.registerMessage(id++, EntityEditorPackets.Open.class,
                EntityEditorPackets.Open::encode, EntityEditorPackets.Open::decode, EntityEditorPackets.Open::handle);
        CHANNEL.registerMessage(id++, EntityEditorPackets.Data.class,
                EntityEditorPackets.Data::encode, EntityEditorPackets.Data::decode, EntityEditorPackets.Data::handle);
        CHANNEL.registerMessage(id++, EntityEditorPackets.Save.class,
                EntityEditorPackets.Save::encode, EntityEditorPackets.Save::decode, EntityEditorPackets.Save::handle);
        CHANNEL.registerMessage(id++, EntityEditorPackets.Delete.class,
                EntityEditorPackets.Delete::encode, EntityEditorPackets.Delete::decode, EntityEditorPackets.Delete::handle);
        CHANNEL.registerMessage(id++, EntityEditorPackets.Fork.class,
                EntityEditorPackets.Fork::encode, EntityEditorPackets.Fork::decode, EntityEditorPackets.Fork::handle);
        CHANNEL.registerMessage(id++, EntityEditorPackets.Forked.class,
                EntityEditorPackets.Forked::encode, EntityEditorPackets.Forked::decode, EntityEditorPackets.Forked::handle);
        // Langue du mod
        CHANNEL.registerMessage(id++, LangSyncPacket.class,
                LangSyncPacket::encode, LangSyncPacket::decode, LangSyncPacket::handle);
        // Trésor commun du royaume (mode Kingdom)
        CHANNEL.registerMessage(id++, KingdomTreasuryPacket.class,
                KingdomTreasuryPacket::encode, KingdomTreasuryPacket::decode, KingdomTreasuryPacket::handle);
        // Rôles du royaume (mode Kingdom)
        CHANNEL.registerMessage(id++, KingdomRolesPacket.class,
                KingdomRolesPacket::encode, KingdomRolesPacket::decode, KingdomRolesPacket::handle);
        CHANNEL.registerMessage(id++, RoleTrackerPacket.class,
                RoleTrackerPacket::encode, RoleTrackerPacket::decode, RoleTrackerPacket::handle);
        CHANNEL.registerMessage(id++, RoleStatePacket.class,
                RoleStatePacket::encode, RoleStatePacket::decode, RoleStatePacket::handle);
        // Import / export de hordes (1.4)
        CHANNEL.registerMessage(id++, HordeExchangePackets.Export.class,
                HordeExchangePackets.Export::encode, HordeExchangePackets.Export::decode, HordeExchangePackets.Export::handle);
        CHANNEL.registerMessage(id++, HordeExchangePackets.OpenImport.class,
                HordeExchangePackets.OpenImport::encode, HordeExchangePackets.OpenImport::decode, HordeExchangePackets.OpenImport::handle);
        CHANNEL.registerMessage(id++, HordeExchangePackets.DoImport.class,
                HordeExchangePackets.DoImport::encode, HordeExchangePackets.DoImport::decode, HordeExchangePackets.DoImport::handle);
        // Éditeur : tester une vague
        CHANNEL.registerMessage(id++, HordeTestPackets.Test.class,
                HordeTestPackets.Test::encode, HordeTestPackets.Test::decode, HordeTestPackets.Test::handle);
        CHANNEL.registerMessage(id++, HordeTestPackets.Clear.class,
                HordeTestPackets.Clear::encode, HordeTestPackets.Clear::decode, HordeTestPackets.Clear::handle);
        // Codex (/ws codex)
        CHANNEL.registerMessage(id++, CodexPacket.class,
                CodexPacket::encode, CodexPacket::decode, CodexPacket::handle);
        // Carnet du Survivant (/ws carnet, clic droit)
        CHANNEL.registerMessage(id++, CarnetPacket.class,
                CarnetPacket::encode, CarnetPacket::decode, CarnetPacket::handle);
        // Bouton « Prêt » pendant les pauses
        CHANNEL.registerMessage(id++, ReadyPacket.class,
                ReadyPacket::encode, ReadyPacket::decode, ReadyPacket::handle);
        // Paliers du mode Sans fin : écran de choix (serveur → client) et vote (client → serveur)
        CHANNEL.registerMessage(id++, EndlessTierPacket.class,
                EndlessTierPacket::encode, EndlessTierPacket::decode, EndlessTierPacket::handle);
        CHANNEL.registerMessage(id++, EndlessVotePacket.class,
                EndlessVotePacket::encode, EndlessVotePacket::decode, EndlessVotePacket::handle);
        // Éditeur de hordes à plusieurs (verrous par onglet)
        CHANNEL.registerMessage(id++, HordeCollabPackets.Presence.class,
                HordeCollabPackets.Presence::encode, HordeCollabPackets.Presence::decode, HordeCollabPackets.Presence::handle);
        CHANNEL.registerMessage(id++, HordeCollabPackets.Locks.class,
                HordeCollabPackets.Locks::encode, HordeCollabPackets.Locks::decode, HordeCollabPackets.Locks::handle);
        CHANNEL.registerMessage(id++, HordeCollabPackets.SectionUpdate.class,
                HordeCollabPackets.SectionUpdate::encode, HordeCollabPackets.SectionUpdate::decode, HordeCollabPackets.SectionUpdate::handle);

        // Statistiques et succès (1.7)
        CHANNEL.registerMessage(id++, StatsPackets.Request.class,
                StatsPackets.Request::encode, StatsPackets.Request::decode, StatsPackets.Request::handle);
        CHANNEL.registerMessage(id++, StatsPackets.Data.class,
                StatsPackets.Data::encode, StatsPackets.Data::decode, StatsPackets.Data::handle);

        // Secousse de caméra du séisme (1.7)
        CHANNEL.registerMessage(id++, ShakePacket.class,
                ShakePacket::encode, ShakePacket::decode, ShakePacket::handle);

        // Résumé des bonus cumulés (1.8) : serveur → client
        CHANNEL.registerMessage(id++, BlessingSummaryPacket.class,
                BlessingSummaryPacket::encode, BlessingSummaryPacket::decode, BlessingSummaryPacket::handle);

        // Relances et bannissements des bénédictions (1.8) : client → serveur
        CHANNEL.registerMessage(id++, BenedictionActionPacket.class,
                BenedictionActionPacket::encode, BenedictionActionPacket::decode, BenedictionActionPacket::handle);

        // Éditeur des bénédictions (1.8)
        CHANNEL.registerMessage(id++, BlessingEditorPackets.Open.class,
                BlessingEditorPackets.Open::encode, BlessingEditorPackets.Open::decode, BlessingEditorPackets.Open::handle);
        CHANNEL.registerMessage(id++, BlessingEditorPackets.Data.class,
                BlessingEditorPackets.Data::encode, BlessingEditorPackets.Data::decode, BlessingEditorPackets.Data::handle);
        CHANNEL.registerMessage(id++, BlessingEditorPackets.Save.class,
                BlessingEditorPackets.Save::encode, BlessingEditorPackets.Save::decode, BlessingEditorPackets.Save::handle);
        CHANNEL.registerMessage(id++, BlessingEditorPackets.Delete.class,
                BlessingEditorPackets.Delete::encode, BlessingEditorPackets.Delete::decode, BlessingEditorPackets.Delete::handle);
        CHANNEL.registerMessage(id++, BlessingEditorPackets.Revert.class,
                BlessingEditorPackets.Revert::encode, BlessingEditorPackets.Revert::decode, BlessingEditorPackets.Revert::handle);

        CHANNEL.registerMessage(id++, BlessingEditorPackets.SaveSettings.class,
                BlessingEditorPackets.SaveSettings::encode, BlessingEditorPackets.SaveSettings::decode, BlessingEditorPackets.SaveSettings::handle);

        CHANNEL.registerMessage(id++, BlessingEditorPackets.PackAction.class,
                BlessingEditorPackets.PackAction::encode, BlessingEditorPackets.PackAction::decode, BlessingEditorPackets.PackAction::handle);

        // Catalogue des bénédictions (1.8) : serveur → client
        CHANNEL.registerMessage(id++, BlessingCatalogPacket.class,
                BlessingCatalogPacket::encode, BlessingCatalogPacket::decode, BlessingCatalogPacket::handle);

        // Rétablir la version du mod d'un élément de la config (1.7, couches de configuration)
        CHANNEL.registerMessage(id++, HordeEditorPackets.Revert.class,
                HordeEditorPackets.Revert::encode, HordeEditorPackets.Revert::decode, HordeEditorPackets.Revert::handle);
        CHANNEL.registerMessage(id++, EntityEditorPackets.Revert.class,
                EntityEditorPackets.Revert::encode, EntityEditorPackets.Revert::decode, EntityEditorPackets.Revert::handle);

        // Vocations (1.9)
        CHANNEL.registerMessage(id++, VocationSyncPacket.class,
                VocationSyncPacket::encode, VocationSyncPacket::decode, VocationSyncPacket::handle);
        CHANNEL.registerMessage(id++, VocationActionPacket.class,
                VocationActionPacket::encode, VocationActionPacket::decode, VocationActionPacket::handle);

        CHANNEL.registerMessage(id++, RouletteSummaryPacket.class,
                RouletteSummaryPacket::encode, RouletteSummaryPacket::decode, RouletteSummaryPacket::handle);

        CHANNEL.registerMessage(id++, VestigeTargetPacket.class,
                VestigeTargetPacket::encode, VestigeTargetPacket::decode, VestigeTargetPacket::handle);

        // Demande « Passer la pause ? » ouverte par le clic droit sur l'autel (1.9) : serveur → client
        CHANNEL.registerMessage(id++, ReadyPromptPacket.class,
                ReadyPromptPacket::encode, ReadyPromptPacket::decode, ReadyPromptPacket::handle);

        // Ciel de la Faille (2.0) : serveur → client
        CHANNEL.registerMessage(id++, RiftSkyPacket.class,
                RiftSkyPacket::encode, RiftSkyPacket::decode, RiftSkyPacket::handle);

        // Bonus de l'île-autel : écran à 3 cartes (2.1)
        CHANNEL.registerMessage(id++, AltarBonusPackets.Open.class,
                AltarBonusPackets.Open::encode, AltarBonusPackets.Open::decode, AltarBonusPackets.Open::handle);
        CHANNEL.registerMessage(id++, AltarBonusPackets.Choose.class,
                AltarBonusPackets.Choose::encode, AltarBonusPackets.Choose::decode, AltarBonusPackets.Choose::handle);
        // Boutique du Marchand du Néant (2.1)
        CHANNEL.registerMessage(id++, VoidMerchantPackets.Open.class,
                VoidMerchantPackets.Open::encode, VoidMerchantPackets.Open::decode, VoidMerchantPackets.Open::handle);
        CHANNEL.registerMessage(id++, VoidMerchantPackets.Buy.class,
                VoidMerchantPackets.Buy::encode, VoidMerchantPackets.Buy::decode, VoidMerchantPackets.Buy::handle);
        // Export de horde terminé : lien vers le dossier (2.1)
        CHANNEL.registerMessage(id++, HordeExchangePackets.Exported.class,
                HordeExchangePackets.Exported::encode, HordeExchangePackets.Exported::decode, HordeExchangePackets.Exported::handle);

        // Tuto du Kingdom (2.1)
        CHANNEL.registerMessage(id++, KingdomTutoPackets.Hud.class,
                KingdomTutoPackets.Hud::encode, KingdomTutoPackets.Hud::decode, KingdomTutoPackets.Hud::handle);
        CHANNEL.registerMessage(id++, KingdomTutoPackets.Action.class,
                KingdomTutoPackets.Action::encode, KingdomTutoPackets.Action::decode, KingdomTutoPackets.Action::handle);
        // Conquête : carte en 3D, événements, vote (2.2)
        CHANNEL.registerMessage(id++, ConquestPackets.MapOpen.class,
                ConquestPackets.MapOpen::encode, ConquestPackets.MapOpen::decode, ConquestPackets.MapOpen::handle);
        CHANNEL.registerMessage(id++, ConquestPackets.EventOpen.class,
                ConquestPackets.EventOpen::encode, ConquestPackets.EventOpen::decode, ConquestPackets.EventOpen::handle);
        CHANNEL.registerMessage(id++, ConquestPackets.Vote.class,
                ConquestPackets.Vote::encode, ConquestPackets.Vote::decode, ConquestPackets.Vote::handle);
        CHANNEL.registerMessage(id++, ConquestPackets.Close.class,
                ConquestPackets.Close::encode, ConquestPackets.Close::decode, ConquestPackets.Close::handle);
        // Conquête : étendards (2.2)
        CHANNEL.registerMessage(id++, ConquestBannerPackets.Open.class,
                ConquestBannerPackets.Open::encode, ConquestBannerPackets.Open::decode, ConquestBannerPackets.Open::handle);
        CHANNEL.registerMessage(id++, ConquestBannerPackets.Choose.class,
                ConquestBannerPackets.Choose::encode, ConquestBannerPackets.Choose::decode, ConquestBannerPackets.Choose::handle);
        CHANNEL.registerMessage(id++, ConquestBannerPackets.Key.class,
                ConquestBannerPackets.Key::encode, ConquestBannerPackets.Key::decode, ConquestBannerPackets.Key::handle);

        // Conquête : encart permanent à gauche (2.2)
        CHANNEL.registerMessage(id++, ConquestHudPacket.class,
                ConquestHudPacket::encode, ConquestHudPacket::decode, ConquestHudPacket::handle);
        CHANNEL.registerMessage(id++, ConquestMinimapPacket.class,
                ConquestMinimapPacket::encode, ConquestMinimapPacket::decode, ConquestMinimapPacket::handle);
        CHANNEL.registerMessage(id++, ConquestRoomsPacket.class,
                ConquestRoomsPacket::encode, ConquestRoomsPacket::decode, ConquestRoomsPacket::handle);
        CHANNEL.registerMessage(id++, ConquestSkyPacket.class,
                ConquestSkyPacket::encode, ConquestSkyPacket::decode, ConquestSkyPacket::handle);
        CHANNEL.registerMessage(id++, ConquestLoadingPacket.class,
                ConquestLoadingPacket::encode, ConquestLoadingPacket::decode, ConquestLoadingPacket::handle);
        CHANNEL.registerMessage(id++, ScreenFxPacket.class,
                ScreenFxPacket::encode, ScreenFxPacket::decode, ScreenFxPacket::handle);
        CHANNEL.registerMessage(id++, BannerXpPacket.class,
                BannerXpPacket::encode, BannerXpPacket::decode, BannerXpPacket::handle);
        CHANNEL.registerMessage(id++, ConquestMusicPacket.class,
                ConquestMusicPacket::encode, ConquestMusicPacket::decode, ConquestMusicPacket::handle);
        // 2.2 — Chronique de fin de run (S→C) et demande d'une chronique gardée (C→S)
        CHANNEL.registerMessage(id++, ChroniclePacket.class,
                ChroniclePacket::encode, ChroniclePacket::decode, ChroniclePacket::handle);
        CHANNEL.registerMessage(id++, ChroniclePacket.Request.class,
                ChroniclePacket.Request::encode, ChroniclePacket.Request::decode, ChroniclePacket.Request::handle);
        // 2.2 — Étendard personnalisé (C→S)
        CHANNEL.registerMessage(id++, ConquestBannerPackets.SaveDesign.class,
                ConquestBannerPackets.SaveDesign::encode, ConquestBannerPackets.SaveDesign::decode, ConquestBannerPackets.SaveDesign::handle);
        // 2.2 — Doctrine des étendards et titre (C→S)
        CHANNEL.registerMessage(id++, ConquestBannerPackets.Doctrine.class,
                ConquestBannerPackets.Doctrine::encode, ConquestBannerPackets.Doctrine::decode, ConquestBannerPackets.Doctrine::handle);
        // 2.2 — Salle forte : crochetage (S→C) et résultat (C→S)
        CHANNEL.registerMessage(id++, VaultPackets.Open.class, VaultPackets.Open::encode, VaultPackets.Open::decode, VaultPackets.Open::handle);
        CHANNEL.registerMessage(id++, VaultPackets.Result.class, VaultPackets.Result::encode, VaultPackets.Result::decode, VaultPackets.Result::handle);
        // 2.2 — Une seule barre par boss : infos de nos barres (S→C)
        CHANNEL.registerMessage(id++, BossBarMetaPacket.class, BossBarMetaPacket::encode, BossBarMetaPacket::decode, BossBarMetaPacket::handle);
        // 2.3 — Fiche « Le mode » hors de l'autel : record du joueur (C→S puis S→C)
        CHANNEL.registerMessage(id++, ModeInfoPackets.Request.class, ModeInfoPackets.Request::encode, ModeInfoPackets.Request::decode, ModeInfoPackets.Request::handle);
        CHANNEL.registerMessage(id++, ModeInfoPackets.Show.class, ModeInfoPackets.Show::encode, ModeInfoPackets.Show::decode, ModeInfoPackets.Show::handle);
        // 2.3 — Catalogue des bâtiments (S→C)
        CHANNEL.registerMessage(id++, BuildingCatalogPacket.class, BuildingCatalogPacket::encode, BuildingCatalogPacket::decode, BuildingCatalogPacket::handle);
        // 2.3 — Menace des villages (S→C) et Lettre de défi (S→C puis C→S)
        CHANNEL.registerMessage(id++, ThreatBarPacket.class, ThreatBarPacket::encode, ThreatBarPacket::decode, ThreatBarPacket::handle);
        CHANNEL.registerMessage(id++, ChallengePackets.Offer.class, ChallengePackets.Offer::encode, ChallengePackets.Offer::decode, ChallengePackets.Offer::handle);
        CHANNEL.registerMessage(id++, ChallengePackets.Confirm.class, ChallengePackets.Confirm::encode, ChallengePackets.Confirm::decode, ChallengePackets.Confirm::handle);
        // 2.3 — Foyers : écran du Cœur (S→C) et actions (C→S)
        CHANNEL.registerMessage(id++, HearthPackets.Sync.class, HearthPackets.Sync::encode, HearthPackets.Sync::decode, HearthPackets.Sync::handle);
        CHANNEL.registerMessage(id++, HearthPackets.Action.class, HearthPackets.Action::encode, HearthPackets.Action::decode, HearthPackets.Action::handle);
        // 2.3 — Écran Construire (Kingdom et Foyers) et pose par hologramme
        CHANNEL.registerMessage(id++, BuildPackets.Open.class, BuildPackets.Open::encode, BuildPackets.Open::decode, BuildPackets.Open::handle);
        CHANNEL.registerMessage(id++, BuildPackets.State.class, BuildPackets.State::encode, BuildPackets.State::decode, BuildPackets.State::handle);
        CHANNEL.registerMessage(id++, BuildPackets.Action.class, BuildPackets.Action::encode, BuildPackets.Action::decode, BuildPackets.Action::handle);
        CHANNEL.registerMessage(id++, BuildPackets.StartPlace.class, BuildPackets.StartPlace::encode, BuildPackets.StartPlace::decode, BuildPackets.StartPlace::handle);
        CHANNEL.registerMessage(id++, BuildPackets.Place.class, BuildPackets.Place::encode, BuildPackets.Place::decode, BuildPackets.Place::handle);
        CHANNEL.registerMessage(id++, BuildPackets.Cancel.class, BuildPackets.Cancel::encode, BuildPackets.Cancel::decode, BuildPackets.Cancel::handle);
        CHANNEL.registerMessage(id++, BuildPackets.PlaceResult.class, BuildPackets.PlaceResult::encode, BuildPackets.PlaceResult::decode, BuildPackets.PlaceResult::handle);
        // 2.3 — Panneau de la réserve du foyer (S→C)
        CHANNEL.registerMessage(id++, HearthHudPacket.class, HearthHudPacket::encode, HearthHudPacket::decode, HearthHudPacket::handle);
        // 2.4 — Provocation du Boss à l'arrivée sur une île de la Conquête (S→C)
        CHANNEL.registerMessage(id++, TauntCinePacket.class, TauntCinePacket::encode, TauntCinePacket::decode, TauntCinePacket::handle);
        // 2.4 — Ermite de la montagne : dialogue (S→C), quête acceptée (C→S), bannière d'annonce (S→C)
        CHANNEL.registerMessage(id++, HermitPackets.Dialog.class, HermitPackets.Dialog::encode, HermitPackets.Dialog::decode, HermitPackets.Dialog::handle);
        CHANNEL.registerMessage(id++, HermitPackets.Accept.class, HermitPackets.Accept::encode, HermitPackets.Accept::decode, HermitPackets.Accept::handle);
        CHANNEL.registerMessage(id++, HermitPackets.Banner.class, HermitPackets.Banner::encode, HermitPackets.Banner::decode, HermitPackets.Banner::handle);

        WaveSurvivorMod.LOGGER.info("[Network] Channel 'main' enregistré (protocol v{}, {} packets)",
                PROTOCOL_VERSION, id);
    }
}
