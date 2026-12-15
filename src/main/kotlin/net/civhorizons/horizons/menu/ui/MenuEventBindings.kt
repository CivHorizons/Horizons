package net.civhorizons.horizons.menu.ui

import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType
import com.hypixel.hytale.server.core.ui.builder.EventData
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder

/**
 * Send a [MenuPageEvent] when the element at [selector] is clicked.
 *
 * @param target the row it was clicked on, if any
 * @param capture a UI value to send along, such as `#NameInput.Value`
 */
fun UIEventBuilder.bindAction(selector: String, action: String, target: String? = null, capture: String? = null) {
    addEventBinding(CustomUIEventBindingType.Activating, selector, menuEventData(action, target, capture), false)
}

/**
 * Send a [MenuPageEvent] when the value of the element at [selector] changes.
 */
fun UIEventBuilder.bindValueChanged(selector: String, action: String, target: String? = null, capture: String? = null) {
    addEventBinding(CustomUIEventBindingType.ValueChanged, selector, menuEventData(action, target, capture), false)
}

private fun menuEventData(action: String, target: String?, capture: String?): EventData {
    val data = EventData.of(MenuPageEvent.ACTION, action)
    if (target != null) data.append(MenuPageEvent.TARGET, target)
    if (capture != null) data.append(MenuPageEvent.VALUE, capture)
    return data
}
