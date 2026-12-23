package net.civhorizons.horizons.world.command

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.command.system.CommandContext
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase
import com.hypixel.hytale.server.core.permissions.provider.HytalePermissionsProvider
import com.hypixel.hytale.server.core.universe.Universe
import net.civhorizons.horizons.world.WorldConfig
import net.civhorizons.horizons.world.pregeneration.PregenerationArea
import net.civhorizons.horizons.world.pregeneration.PregenerationProgress
import net.civhorizons.horizons.world.pregeneration.PregenerationRun
import net.civhorizons.horizons.world.pregeneration.PregenerationService
import net.civhorizons.horizons.world.pregeneration.PregenerationService.StartResult
import net.civhorizons.horizons.world.worldTranslation
import kotlin.time.Duration

/**
 * `/pregenerate` generates the default world ahead of time. For admins, in game or from the console.
 */
class PregenerateCommand(service: PregenerationService, config: () -> WorldConfig) :
    AbstractCommandCollection("pregenerate", "Generate the world ahead of time") {

    init {
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADMIN)
        addSubCommand(StartCommand(service, config))
        addSubCommand(ActionCommand("pause", "Pause pregeneration, also across restarts", service::pause))
        addSubCommand(ActionCommand("resume", "Carry on with paused pregeneration", service::resume))
        addSubCommand(ActionCommand("cancel", "End pregeneration, keeping what it generated", service::cancel))
        addSubCommand(StatusCommand(service))
    }
}

/**
 * - No arguments: everything players can see from inside the border.
 * - `<radius>`: everything within that many blocks of 0,0.
 */
private class StartCommand(private val service: PregenerationService, private val config: () -> WorldConfig) :
    CommandBase("start", "Start pregenerating the world") {

    init {
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADMIN)
        addUsageVariant(RadiusVariant(service))
    }

    override fun executeSync(context: CommandContext) =
        start(context, service, config().borderRadius + config().pregenerationMargin)
}

private class RadiusVariant(private val service: PregenerationService) :
    CommandBase("Pregenerate up to a distance from 0,0") {

    private val radiusArg = withRequiredArg("radius", "horizons-world.command.radius.description", ArgTypes.INTEGER)

    init {
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADMIN)
    }

    override fun executeSync(context: CommandContext) = start(context, service, context.get(radiusArg))
}

private fun start(context: CommandContext, service: PregenerationService, radius: Int) {
    val world = Universe.get().defaultWorld
    val message = when {
        world == null -> worldTranslation("pregeneration.noworld")
        radius !in 0..PregenerationArea.MAX_RADIUS ->
            worldTranslation("pregeneration.badradius").param("max", PregenerationArea.MAX_RADIUS)
        else -> when (service.start(world, radius)) {
            StartResult.STARTED -> worldTranslation("pregeneration.started").param("radius", radius)
            StartResult.ALREADY_STARTED -> worldTranslation("pregeneration.already")
            StartResult.NOT_SAVING -> worldTranslation("pregeneration.notsaving")
        }
    }
    context.sendMessage(message)
}

/**
 * Something to do to the run, with a message for whether [action] could.
 */
private class ActionCommand(private val key: String, description: String, private val action: () -> Boolean) :
    CommandBase(key, description) {

    init {
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADMIN)
    }

    override fun executeSync(context: CommandContext) =
        context.sendMessage(worldTranslation(if (action()) "pregeneration.$key.done" else "pregeneration.$key.nothing"))
}

private class StatusCommand(private val service: PregenerationService) :
    CommandBase("status", "Show how far pregeneration has come") {

    init {
        setPermissionGroups(HytalePermissionsProvider.GROUP_ADMIN)
    }

    override fun executeSync(context: CommandContext) {
        val run = service.run
        val progress = run?.queue?.progress() ?: service.finished
        context.sendMessage(worldTranslation("pregeneration.state.${stateKey(run)}"))
        if (progress != null) context.sendMessage(describe(progress))
        progress?.timeLeft?.takeIf { run?.paused == false }?.let {
            context.sendMessage(worldTranslation("pregeneration.timeleft").param("time", format(it)))
        }
    }

    private fun stateKey(run: PregenerationRun?): String = when {
        run == null -> if (service.finished == null) "none" else "finished"
        run.paused -> "paused"
        run.queue == null -> "preparing"
        run.checking -> "checking"
        run.waiting == PregenerationRun.Waiting.SLOW_TICKS -> "slowticks"
        run.waiting == PregenerationRun.Waiting.MEMORY -> "memory"
        else -> "running"
    }

    private fun describe(progress: PregenerationProgress): Message = worldTranslation("pregeneration.progress")
        .param("done", progress.done)
        .param("total", progress.total)
        .param("percent", progress.percent.toString())
        .param("failed", progress.failed)
        .param("speed", "%.1f".format(progress.perSecond ?: 0.0))

    private fun format(time: Duration): String = time.toComponents { hours, minutes, _, _ -> "${hours}h ${minutes}m" }
}
