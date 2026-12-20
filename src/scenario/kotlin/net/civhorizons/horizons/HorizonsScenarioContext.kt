package net.civhorizons.horizons

import net.civhorizons.horizons.groups.GroupSteps
import net.civhorizons.horizons.menu.MenuSteps
import net.civhorizons.horizons.reinforcement.ReinforcementSteps
import net.civhorizons.horizons.surveillance.SurveillanceSteps
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioContext
import net.civhorizons.puppet.scenario.scenario as puppetScenario

/**
 * A scenario with Puppet's steps and every Horizons module's.
 */
fun scenario(name: String, body: HorizonsScenarioContext.() -> Unit): Scenario =
    puppetScenario(::HorizonsScenarioContext, name, body)

/**
 * Puppet's scenario steps plus each Horizons module's.
 */
class HorizonsScenarioContext(base: ScenarioContext) :
    ScenarioContext by base,
    GroupSteps,
    MenuSteps,
    ReinforcementSteps,
    SurveillanceSteps
