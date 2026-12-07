package com.earstats.app.xposed

import android.app.Activity
import android.content.*
import android.net.Uri
import android.os.*
import de.robv.android.xposed.*
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam
import java.lang.ref.WeakReference
import java.lang.reflect.Proxy
import java.util.WeakHashMap
import java.util.concurrent.Executors

internal object SettingsEntryHook {
    private const val KEY = "earstats_settings_entry"
    private const val CARD = "earstats_settings_card"
    private val provider = Uri.parse("content://com.earstats.app.provider")
    private val io = Executors.newSingleThreadExecutor { Thread(it, "EarStats-settings").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val revisions = WeakHashMap<Any, Long>() // main thread only
    private val anchors = mapOf(
        "BLUETOOTH" to listOf("bluetooth_device_name", "paired_devices", "bt_paired_devices", "bluetooth_enable", "available_devices"),
        "SOUND" to listOf("sound_assist", "audio_effect", "headset_settings", "miui_sound_effect", "sound_effects", "volume_category", "media_volume"),
        "HOME" to listOf("bluetooth_settings", "sound_settings", "top_level_connected_devices", "top_level_sound")
    )
    private fun call(obj: Any, name: String, vararg args: Any?): Any? = XposedHelpers.callMethod(obj, name, *args)
    private fun optional(obj: Any, name: String, vararg args: Any?) = runCatching { call(obj, name, *args) }.getOrNull()
    private fun find(screen: Any, key: String) = optional(screen, "findPreference", key)

    fun install(lp: LoadPackageParam) {
        val pages = mapOf(
            "BLUETOOTH" to listOf("bluetooth.MiuiBluetoothSettings", "bluetooth.BluetoothSettings", "connecteddevice.BluetoothDashboardFragment"),
            "SOUND" to listOf("MiuiSoundSettings", "sound.SoundSettings", "HeadsetSettings"),
            "HOME" to listOf("MiuiSettings", "homepage.TopLevelSettings")
        ).flatMap { (mount, names) -> names.mapNotNull { name -> runCatching { XposedHelpers.findClass("com.android.settings.$name", lp.classLoader) to mount }.getOrNull() } }.toMap()
        val installed = mutableSetOf<Pair<Class<*>, String>>()
        for (page in pages.keys) for (method in listOf("onCreate", "onResume")) runCatching {
            val signature = if (method == "onCreate") arrayOf(Bundle::class.java) else emptyArray()
            // findAndHookMethod only accepts declared methods; filter inherited callbacks by instance.
            val owner = generateSequence<Class<*>>(page) { it.superclass }.first { runCatching { it.getDeclaredMethod(method, *signature) }.isSuccess }
            if (installed.add(owner to method)) XposedHelpers.findAndHookMethod(owner, method, *signature, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    runCatching {
                        val fragment = param.thisObject
                        val mount = generateSequence<Class<*>>(fragment.javaClass) { it.superclass }.firstNotNullOfOrNull { pages[it] } ?: return
                        val activity = optional(fragment, "getActivity") as? Activity ?: return
                        sync(fragment, activity, mount, lp.classLoader)
                    }
                }
            })
        }
    }

    private fun sync(fragment: Any, activity: Activity, mount: String, loader: ClassLoader) {
        val ref = WeakReference(fragment)
        val revision = (revisions[fragment] ?: 0L) + 1
        revisions[fragment] = revision
        val resolver = activity.applicationContext.contentResolver
        io.execute {
            val config = runCatching { resolver.call(provider, "get_config", null, null) }.getOrNull()
            main.post { runCatching {
                val f = ref.get() ?: return@post
                if (revisions[f] != revision) return@post
                val host = optional(f, "getActivity") as? Activity ?: return@post
                if (host.isDestroyed || host.isFinishing) return@post
                val screen = optional(f, "getPreferenceScreen") ?: return@post
                val target = config?.getString("settings_mount_target")
                if (config?.getBoolean("show_in_system_settings") != true || !(target == mount || target == "BOTH" && mount != "HOME")) remove(screen)
                else render(host, loader, screen, mount, config)
            }; Unit }
        }
    }

    private fun instantiate(loader: ClassLoader, ctx: Context, names: List<String>) = names.firstNotNullOfOrNull { runCatching { XposedHelpers.findClass(it, loader).getConstructor(Context::class.java).newInstance(ctx) }.getOrNull() }
    private fun add(group: Any, child: Any) { check(call(group, "addPreference", child) != false) }
    private fun detach(group: Any, child: Any) { check(call(group, "removePreference", child) != false) }
    private fun isKind(obj: Any, name: String) = generateSequence<Class<*>>(obj.javaClass) { it.superclass }.any { it.simpleName == name }

    private fun remove(screen: Any) {
        find(screen, KEY)?.let { entry -> optional(entry, "getParent")?.let { detach(it, entry) } }
        val card = find(screen, CARD) ?: return
        val parent = optional(card, "getParent") ?: return
        while ((call(card, "getPreferenceCount") as Int) > 0) {
            val child = call(card, "getPreference", 0) ?: return
            detach(card, child)
            try { add(parent, child) } catch (e: Throwable) { add(card, child); throw e }
        }
        detach(parent, card)
    }

    private fun render(host: Activity, loader: ClassLoader, screen: Any, mount: String, config: Bundle) {
        val anchor = anchors.getValue(mount).firstNotNullOfOrNull { find(screen, it) }
        val ctx = (anchor?.let { optional(it, "getContext") } ?: optional(screen, "getContext")) as? Context ?: host
        val groupAnchor = anchor != null && isKind(anchor, "PreferenceGroup")
        val existing = find(screen, KEY)
        val entry = existing ?: instantiate(loader, ctx, listOfNotNull(anchor?.takeUnless { groupAnchor }?.javaClass?.name, "com.android.settingslib.miuisettings.preference.Preference", "androidx.preference.Preference")) ?: return
        call(entry, "setTitle", config.getString("settings_entry_title").orEmpty().ifBlank { "耳机使用统计" })
        XposedHelpers.callMethod(entry, "setSummary", arrayOf<Class<*>>(CharSequence::class.java), config.getString("today_summary_subtitle").orEmpty().takeIf { it.isNotBlank() })
        if (existing != null) return
        call(entry, "setKey", KEY); call(entry, "setPersistent", false)
        if (anchor != null && !groupAnchor) for (prop in listOf("LayoutResource", "WidgetLayoutResource")) optional(anchor, "get$prop")?.let { optional(entry, "set$prop", it) }
        optional(entry, "setShowRightArrow", true)
        val listener = XposedHelpers.findClass("androidx.preference.Preference\$OnPreferenceClickListener", loader)
        call(entry, "setOnPreferenceClickListener", Proxy.newProxyInstance(loader, arrayOf(listener)) { proxy, method, args ->
            when (method.name) {
                "onPreferenceClick" -> {
                    val intent = Intent().setComponent(ComponentName("com.earstats.app", "com.earstats.app.MainActivity")).putExtra("from_system_settings", true)
                    runCatching { host.startActivity(intent) }.recoverCatching { ctx.applicationContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
                }
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.firstOrNull()
                "toString" -> KEY
                else -> null
            }
        })
        val parent = if (groupAnchor) anchor!! else anchor?.let { optional(it, "getParent") } ?: screen
        val order = anchor?.let { optional(it, "getOrder") as? Int } ?: Int.MAX_VALUE
        if (!groupAnchor) call(entry, "setOrder", if (order == Int.MAX_VALUE) order else order + 1)
        val layout = ctx.resources.getIdentifier("miuix_preference_category_layout_empty", "layout", ctx.packageName)
        if (anchor != null && !groupAnchor && parent === screen && layout != 0) {
            val card = instantiate(loader, ctx, listOf("miuix.preference.PreferenceCategory", "androidx.preference.PreferenceCategory"))
            if (card != null) {
                call(card, "setLayoutResource", layout); call(card, "setOrder", order); call(card, "setKey", CARD)
                add(parent, card)
                try { detach(parent, anchor); add(card, anchor); add(card, entry) }
                catch (e: Throwable) {
                    if (optional(anchor, "getParent") === card) detach(card, anchor)
                    if (optional(anchor, "getParent") == null) add(parent, anchor)
                    detach(parent, card); throw e
                }
                return
            }
        }
        add(parent, entry)
    }
}
