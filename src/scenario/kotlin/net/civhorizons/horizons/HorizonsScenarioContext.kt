package net.civhorizons.horizons

import net.civhorizons.horizons.aegis.AegisSteps
import net.civhorizons.horizons.groups.GroupSteps
import net.civhorizons.horizons.hud.HudSteps
import net.civhorizons.horizons.menu.MenuSteps
import net.civhorizons.horizons.reinforcement.ReinforcementSteps
import net.civhorizons.horizons.surveillance.SurveillanceSteps
import net.civhorizons.horizons.tasks.TaskSteps
import net.civhorizons.puppet.scenario.ScenarioContext
import net.civhorizons.puppet.scenario.ScenarioScript
import net.civhorizons.puppet.scenario.scenario as puppetScenario

/**
 * A scenario with Puppet's steps and every Horizons module's, for a `@Scenario` function to return.
 */
fun scenario(body: HorizonsScenarioContext.() -> Unit): ScenarioScript = puppetScenario(::HorizonsScenarioContext, body)

/**
 * Puppet's scenario steps plus each Horizons module's.
 */
class HorizonsScenarioContext(base: ScenarioContext) :
    ScenarioContext by base,
    GroupSteps,
    HudSteps,
    MenuSteps,
    ReinforcementSteps,
    SurveillanceSteps,
    AegisSteps,
    TaskSteps
