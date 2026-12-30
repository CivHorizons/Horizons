package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType
import com.hypixel.hytale.server.core.ui.builder.EventData
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import java.util.UUID

/**
 * Event data of the moderation pages.
 *
 * - [action]: what was clicked
 * - [target]: the row or tile it was clicked on
 * - [value]: the text of the search field, or of why a ban is lifted
 * - [reason], [notes], [days]: the texts of the penalty form
 */
class ModerationPageEvent {
    var action: String = ""
    var target: String? = null
    var value: String? = null
    var reason: String? = null
    var notes: String? = null
    var days: String? = null

    fun targetUuid(): UUID? = target?.let { runCatching { UUID.fromString(it) }.getOrNull() }

    companion object {
        private const val ACTION = "Action"
        private const val TARGET = "Target"
        const val VALUE = "@Value"
        const val REASON = "@Reason"
        const val NOTES = "@Notes"
        const val DAYS = "@Days"

        val CODEC: BuilderCodec<ModerationPageEvent> = BuilderCodec
            .builder(ModerationPageEvent::class.java, ::ModerationPageEvent)
            .append(KeyedCodec(ACTION, Codec.STRING), { event, action -> event.action = action }, { it.action }).add()
            .append(KeyedCodec(TARGET, Codec.STRING), { event, target -> event.target = target }, { it.target }).add()
            .append(KeyedCodec(VALUE, Codec.STRING), { event, value -> event.value = value }, { it.value }).add()
            .append(KeyedCodec(REASON, Codec.STRING), { event, reason -> event.reason = reason }, { it.reason }).add()
            .append(KeyedCodec(NOTES, Codec.STRING), { event, notes -> event.notes = notes }, { it.notes }).add()
            .append(KeyedCodec(DAYS, Codec.STRING), { event, days -> event.days = days }, { it.days }).add()
            .build()

        /**
         * Send a [ModerationPageEvent] when the element at [selector] is clicked, or changes if [type] says so.
         *
         * @param captures UI values to send along, by key, such as [VALUE] to `#SearchInput.Value`
         */
        fun UIEventBuilder.bind(
            selector: String,
            action: String,
            target: String? = null,
            captures: Map<String, String> = emptyMap(),
            type: CustomUIEventBindingType = CustomUIEventBindingType.Activating,
        ) {
            val data = EventData.of(ACTION, action)
            if (target != null) data.append(TARGET, target)
            captures.forEach { (key, value) -> data.append(key, value) }
            addEventBinding(type, selector, data, false)
        }
    }
}
