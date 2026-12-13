package ca.sekhrit.alarmpro.util

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/**
 * Access to localized texts from code that has no Context at hand (formatters,
 * enums, receivers, view models). Initialized once by [ca.sekhrit.alarmpro.AlarmProApp].
 *
 * The application context follows the system language (and the per-app language on
 * Android 13+). Activities are recreated when the language changes, so screens
 * always pick up the new texts.
 */
object Strings {
    /** Replaces resource lookup, used by unit tests which have no Android resources. */
    interface Resolver {
        fun string(id: Int, args: Array<out Any>): String
        fun plural(id: Int, quantity: Int, args: Array<out Any>): String
    }

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var resolver: Resolver? = null

    fun install(context: Context) {
        appContext = context.applicationContext
    }

    fun installResolver(resolver: Resolver?) {
        this.resolver = resolver
    }

    fun get(@StringRes id: Int, vararg args: Any): String {
        resolver?.let { return it.string(id, args) }
        val context = appContext ?: error("Strings.install() was not called")
        return if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
    }

    fun plural(@PluralsRes id: Int, quantity: Int, vararg args: Any): String {
        resolver?.let { return it.plural(id, quantity, args) }
        val context = appContext ?: error("Strings.install() was not called")
        return context.resources.getQuantityString(id, quantity, *args)
    }
}
