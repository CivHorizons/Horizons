package net.civhorizons.horizons

import net.civhorizons.horizons.aegis.AegisBucketScenarios
import net.civhorizons.horizons.aegis.AegisChangeScenarios
import net.civhorizons.horizons.aegis.AegisCooldownScenarios
import net.civhorizons.horizons.aegis.AegisEntryScenarios
import net.civhorizons.horizons.aegis.AegisFlowScenarios
import net.civhorizons.horizons.aegis.AegisFootprintScenarios
import net.civhorizons.horizons.aegis.AegisGrowthScenarios
import net.civhorizons.horizons.aegis.AegisMaturityScenarios
import net.civhorizons.horizons.aegis.AegisPageScenarios
import net.civhorizons.horizons.aegis.CitadelScenarios
import net.civhorizons.horizons.aegis.ClaimMapScenarios
import net.civhorizons.horizons.aegis.FrontierScenarios
import net.civhorizons.horizons.aegis.VaultScenarios
import net.civhorizons.horizons.chat.AnnouncementScenarios
import net.civhorizons.horizons.chat.ChatScenarios
import net.civhorizons.horizons.discord.LinkScenarios
import net.civhorizons.horizons.groups.GroupInviteScenarios
import net.civhorizons.horizons.groups.GroupLeaveScenarios
import net.civhorizons.horizons.groups.GroupLifecycleScenarios
import net.civhorizons.horizons.groups.GroupMoveScenarios
import net.civhorizons.horizons.groups.GroupRoleScenarios
import net.civhorizons.horizons.groups.MapVisibilityScenarios
import net.civhorizons.horizons.groups.SubgroupPageScenarios
import net.civhorizons.horizons.groups.SubgroupScenarios
import net.civhorizons.horizons.hud.HitBlockHudScenarios
import net.civhorizons.horizons.hud.NotificationScenarios
import net.civhorizons.horizons.hud.StatusHudScenarios
import net.civhorizons.horizons.menu.MenuScenarios
import net.civhorizons.horizons.moderation.BanScenarios
import net.civhorizons.horizons.moderation.ModerationPageScenarios
import net.civhorizons.horizons.moderation.WarningScenarios
import net.civhorizons.horizons.player.SessionScenarios
import net.civhorizons.horizons.player.WelcomeScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementAccessScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementAnimalScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementBenchScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementBreakScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementCarryScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementDoorScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementFarmingScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementFireScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementFluidScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementFootprintScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementGrowthScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementMenuScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementModeScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementRoofScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementSupportScenarios
import net.civhorizons.horizons.reinforcement.ReinforcementToolScenarios
import net.civhorizons.horizons.surveillance.SentinelLogScenarios
import net.civhorizons.horizons.surveillance.SentryAlertScenarios
import net.civhorizons.horizons.surveillance.SurveillancePageScenarios
import net.civhorizons.horizons.tasks.GettingStartedScenarios
import net.civhorizons.horizons.tasks.ReinforcementTasksScenarios
import net.civhorizons.horizons.tasks.TasksPageScenarios
import net.civhorizons.horizons.world.ForgottenTempleScenarios
import net.civhorizons.horizons.world.HorizonsWorldGenScenarios
import net.civhorizons.horizons.world.PvpScenarios
import net.civhorizons.horizons.world.RandomSpawnScenarios
import net.civhorizons.horizons.world.UncraftableItemsScenarios
import net.civhorizons.horizons.world.WorldDeletionScenarios
import net.civhorizons.puppet.scenario.ScenarioCatalog
import net.civhorizons.puppet.scenario.ScenarioRegistry

/**
 * Every Horizons scenario suite.
 */
class HorizonsScenarios : ScenarioCatalog {

    @Suppress("LongMethod") // One line per suite
    override fun register(scenarios: ScenarioRegistry) {
        scenarios.suite(GroupLifecycleScenarios())
        scenarios.suite(GroupInviteScenarios())
        scenarios.suite(GroupRoleScenarios())
        scenarios.suite(GroupMoveScenarios())
        scenarios.suite(GroupLeaveScenarios())
        scenarios.suite(SubgroupScenarios())
        scenarios.suite(SubgroupPageScenarios())
        scenarios.suite(MapVisibilityScenarios())

        scenarios.suite(ReinforcementBreakScenarios())
        scenarios.suite(ReinforcementAccessScenarios())
        scenarios.suite(ReinforcementModeScenarios())
        scenarios.suite(ReinforcementMenuScenarios())
        scenarios.suite(ReinforcementDoorScenarios())
        scenarios.suite(ReinforcementFarmingScenarios())
        scenarios.suite(ReinforcementToolScenarios())
        scenarios.suite(ReinforcementSupportScenarios())
        scenarios.suite(ReinforcementFluidScenarios())
        scenarios.suite(ReinforcementFireScenarios())
        scenarios.suite(ReinforcementBenchScenarios())
        scenarios.suite(ReinforcementCarryScenarios())
        scenarios.suite(ReinforcementAnimalScenarios())
        scenarios.suite(ReinforcementGrowthScenarios())
        scenarios.suite(ReinforcementRoofScenarios())
        scenarios.suite(ReinforcementFootprintScenarios())

        scenarios.suite(SentryAlertScenarios())
        scenarios.suite(SentinelLogScenarios())
        scenarios.suite(SurveillancePageScenarios())

        scenarios.suite(CitadelScenarios())
        scenarios.suite(AegisMaturityScenarios())
        scenarios.suite(AegisCooldownScenarios())
        scenarios.suite(VaultScenarios())
        scenarios.suite(FrontierScenarios())
        scenarios.suite(AegisBucketScenarios())
        scenarios.suite(AegisChangeScenarios())
        scenarios.suite(AegisFlowScenarios())
        scenarios.suite(AegisFootprintScenarios())
        scenarios.suite(AegisGrowthScenarios())
        scenarios.suite(AegisPageScenarios())
        scenarios.suite(AegisEntryScenarios())
        scenarios.suite(ClaimMapScenarios())

        scenarios.suite(ChatScenarios())
        scenarios.suite(AnnouncementScenarios())
        scenarios.suite(MenuScenarios())
        scenarios.suite(StatusHudScenarios())
        scenarios.suite(HitBlockHudScenarios())
        scenarios.suite(NotificationScenarios())

        scenarios.suite(ForgottenTempleScenarios())
        scenarios.suite(UncraftableItemsScenarios())
        scenarios.suite(PvpScenarios())
        scenarios.suite(HorizonsWorldGenScenarios())
        scenarios.suite(RandomSpawnScenarios())
        scenarios.suite(WorldDeletionScenarios())

        scenarios.suite(BanScenarios())
        scenarios.suite(ModerationPageScenarios())
        scenarios.suite(WarningScenarios())
        scenarios.suite(WelcomeScenarios())
        scenarios.suite(GettingStartedScenarios())
        scenarios.suite(ReinforcementTasksScenarios())
        scenarios.suite(TasksPageScenarios())
        scenarios.suite(SessionScenarios())
        scenarios.suite(LinkScenarios())
    }
}
