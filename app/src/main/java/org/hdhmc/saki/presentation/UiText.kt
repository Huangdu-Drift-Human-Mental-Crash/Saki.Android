package org.hdhmc.saki.presentation

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.Composable
import org.hdhmc.saki.R
import androidx.compose.ui.platform.LocalContext
import org.hdhmc.saki.data.remote.subsonic.SubsonicApiException
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.repository.QueueRemoval

sealed interface UiText {
    fun asString(context: Context): String

    data class Dynamic(val value: String) : UiText {
        override fun asString(context: Context): String = value
    }

    data class Joined(val parts: List<UiText>, val separator: String = " ") : UiText {
        override fun asString(context: Context): String = parts.joinToString(separator) { it.asString(context) }
    }

    data class Resource(
        @param:StringRes val id: Int,
        val args: List<Any> = emptyList(),
    ) : UiText {
        override fun asString(context: Context): String {
            if (args.isEmpty()) return context.getString(id)

            val resolvedArgs = args.map { arg ->
                if (arg is UiText) arg.asString(context) else arg
            }.toTypedArray()
            return context.getString(id, *resolvedArgs)
        }
    }

    data class Plural(
        @param:PluralsRes
        val id: Int,
        val quantity: Int,
        val args: List<Any> = emptyList(),
    ) : UiText {
        override fun asString(context: Context): String {
            if (args.isEmpty()) return context.resources.getQuantityString(id, quantity)

            val resolvedArgs = args.map { arg ->
                if (arg is UiText) arg.asString(context) else arg
            }.toTypedArray()
            return context.resources.getQuantityString(id, quantity, *resolvedArgs)
        }
    }

    companion object {
        fun resource(@StringRes id: Int, vararg args: Any): UiText = Resource(id, args.toList())

        fun plural(@PluralsRes id: Int, quantity: Int, vararg args: Any): UiText = Plural(id, quantity, args.toList())

        fun dynamic(value: String): UiText = Dynamic(value)
    }
}

@Composable
fun UiText.asString(): String = asString(LocalContext.current)

internal fun ServerEndpoint.displayLabel(): UiText = label.takeIf(String::isNotBlank)?.let(UiText::Dynamic)
    ?: UiText.resource(R.string.server_config_endpoint_number, order + 1)

internal fun String?.serverFeedbackOr(@StringRes fallback: Int): UiText = this?.trim()
    ?.takeIf { it.isNotBlank() && it.length <= 512 && !it.contains('\n') && !it.startsWith('<') }
    ?.takeUnless { it.startsWith("HTTP ", ignoreCase = true) || it.contains("Exception:") }
    ?.let(UiText::Dynamic) ?: UiText.resource(fallback)

fun Throwable.localizedOr(@StringRes fallback: Int): UiText =
    (this as? SubsonicApiException)?.serverMessage.serverFeedbackOr(fallback)

sealed class SnackbarAction(@param:StringRes val labelRes: Int) {
    data object Restart : SnackbarAction(R.string.snackbar_restart)
    class Undo(val removal: QueueRemoval) : SnackbarAction(R.string.snackbar_undo)
}

data class SnackbarMessage(
    val text: UiText,
    val action: SnackbarAction? = null,
    val duration: SnackbarDuration = SnackbarDuration.Short,
)
