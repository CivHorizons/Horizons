package net.civhorizons.horizons.moderation

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import com.hypixel.hytale.server.core.io.ConnectionRegistry
import com.hypixel.hytale.server.core.modules.accesscontrol.AccessControlModule
import com.hypixel.hytale.server.core.modules.i18n.I18nModule
import com.hypixel.hytale.server.core.permissions.PermissionsModule
import com.hypixel.hytale.server.core.permissions.provider.HytalePermissionsProvider
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.moderation.command.ModerationCommand
import net.civhorizons.horizons.moderation.data.BanWriteDomain
import net.civhorizons.horizons.moderation.data.ModerationRepository
import net.civhorizons.horizons.moderation.data.WarningWriteDomain
import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.StaffRank
import net.civhorizons.horizons.moderation.replacements.HorizonsBanProvider
import net.civhorizons.horizons.moderation.task.WarningDelivery
import net.civhorizons.horizons.moderation.ui.BanNotice
import net.civhorizons.horizons.moderation.ui.ModerationText
import net.civhorizons.horizons.util.onWorldThread
import java.util.UUID

/**
 * Bans and warnings, and keeping banned players out.
 *
 * If the bans can't be loaded, or the config has an offense that can't be used, setup throws and stops the server.
 *
 * On Discord, bans are put into effect by the Discord bot, which reads them from the database.
 */
class ModerationModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: ModerationConfig by configFile("Config/Moderation", ModerationConfig.CODEC)

    lateinit var service: ModerationService
        private set

    private lateinit var banNotice: BanNotice
    private lateinit var warnings: WarningDelivery

    override fun setup() {
        val database = horizons.databaseModule
        val offenses = config.readOffenses()
        banNotice = BanNotice(ModerationText(I18nModule.DEFAULT_LANGUAGE), offenses, config.appealUrl)
        val repository = ModerationRepository(database.dataSource)
        repository.saveOffenses(offenses.values)
        service = ModerationService(
            repository,
            database.writer.register(BanWriteDomain),
            database.writer.register(WarningWriteDomain),
            offenses,
            onBan = ::removeFromGame,
            onWarn = { warnings.deliver(it.player) },
        )
        val (banCount, warningCount) = service.load()
        LOGGER.atInfo().log("Loaded %d bans and %d warnings", banCount, warningCount)

        AccessControlModule.get().setBanProvider(HorizonsBanProvider(service, banNotice::message))

        warnings = WarningDelivery(service)
        warnings.start(horizons.taskRegistry)
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) { event ->
            event.onWorldThread { warnings.deliverAfterReady(it.uuid) }
        }

        PermissionsModule.registerPermission(PERMISSION, HytalePermissionsProvider.GROUP_ADMIN, GROUP_MODERATOR)
        PermissionsModule.registerPermission(ADMIN_PERMISSION, HytalePermissionsProvider.GROUP_ADMIN)
        horizons.commandRegistry.registerCommand(ModerationCommand())
    }

    /**
     * Disconnect a player who was just banned. The ban is already recorded, so one who is still logging in is either
     * disconnected here or refused by [HorizonsBanProvider].
     */
    private fun removeFromGame(ban: Ban) {
        if (ban.scope.coversGame) ConnectionRegistry.get().disconnect(ban.player, banNotice.message(ban))
    }

    companion object {
        /**
         * Lets a player see everyone's record and penalize them, as far as [StaffRank.MODERATOR] goes. Moderators and
         * admins have it.
         */
        const val PERMISSION = "horizons.moderation"

        /**
         * Makes a player with [PERMISSION] a [StaffRank.ADMIN]. Admins have it.
         */
        const val ADMIN_PERMISSION = "horizons.moderation.admin"

        /**
         * The permission group for moderators. It doesn't include what other players can do, so they need to be in
         * Hytale's Adventurer group as well.
         */
        const val GROUP_MODERATOR = "horizons:Moderator"

        /**
         * The rank of [player] now, whether or not they are online, or null if they aren't staff.
         */
        fun rankOf(player: UUID): StaffRank? {
            val permissions = PermissionsModule.get()
            return when {
                !permissions.hasPermission(player, PERMISSION) -> null
                permissions.hasPermission(player, ADMIN_PERMISSION) -> StaffRank.ADMIN
                else -> StaffRank.MODERATOR
            }
        }

        val LOGGER = Horizons.LOGGER.getSubLogger("ModerationModule")
    }
}
