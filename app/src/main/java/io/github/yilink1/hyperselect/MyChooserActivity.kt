package io.github.yilink1.hyperselect

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Bundle
import android.os.StrictMode
import android.provider.OpenableColumns
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast

/** Own "Share" / "Open with" screen with a separate app list per file type and extension. */
class MyChooserActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("mychooser", MODE_PRIVATE) }
    private lateinit var source: Intent
    private var mode = "send"
    private var group = "other"
    private var ext = ""
    private var showAll = false
    private var items = listOf<ResolveInfo>()
    private var hidden = setOf<String>()
    private val adapter = AppAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        source = intent
        dump("in", source)
        mode = if (source.action == Intent.ACTION_VIEW) "view" else "send"
        val uris = uris()
        if (uris.any { it.authority?.startsWith(packageName) == true }) {
            finish()
            return
        }
        val name = uris.singleOrNull()?.let { displayName(it) }.orEmpty()
        ext = name.substringAfterLast('.', "").lowercase()
        group = groupOf(source.type, ext, uris.isEmpty())

        val pad = dp(12)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        root.addView(TextView(this).apply {
            val what = if (mode == "view") "Открыть" else "Поделиться"
            text = "$what · ${groupTitle(group)}" + if (name.isNotEmpty()) "\n$name" else ""
            textSize = 16f
            maxLines = 3
        })
        if (ext.isNotEmpty()) {
            root.addView(CheckBox(this).apply {
                text = "Отдельный список для .$ext"
                isChecked = prefs.getBoolean("$mode.ext.$ext", false)
                setOnCheckedChangeListener { _, on -> setExtensionList(on) }
            })
        }
        val grid = GridView(this).apply {
            numColumns = 4
            adapter = this@MyChooserActivity.adapter
            setOnItemClickListener { _, _, pos, _ -> launch(items[pos]) }
            setOnItemLongClickListener { _, view, pos, _ -> showMenu(view, pos); true }
        }
        root.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))
        root.addView(Button(this).apply {
            text = "Показать все"
            setOnClickListener {
                showAll = !showAll
                text = if (showAll) "Только мой список" else "Показать все"
                reload()
            }
        })
        setContentView(root)
        reload()
    }

    @Suppress("DEPRECATION")
    private fun dump(label: String, i: Intent) {
        val extras = runCatching {
            i.extras?.keySet()?.joinToString { k ->
                val v = i.extras?.get(k)
                "$k(${v?.javaClass?.simpleName})=${v.toString().take(200)}"
            }
        }.getOrElse { "unreadable: $it" }
        Log.i(
            "HSChooser",
            "$label action=${i.action} type=${i.type} data=${i.data} flags=0x${Integer.toHexString(i.flags)} " +
                "cmp=${i.component?.flattenToShortString()} clip=${i.clipData} caller=$callingPackage " +
                "referrer=$referrer extras=[$extras]"
        )
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    @Suppress("DEPRECATION")
    private fun uris(): List<Uri> = when (source.action) {
        Intent.ACTION_VIEW -> listOfNotNull(source.data)
        Intent.ACTION_SEND -> listOfNotNull(source.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        Intent.ACTION_SEND_MULTIPLE ->
            source.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        else -> emptyList()
    }

    private fun displayName(uri: Uri): String {
        if (uri.scheme == "content") {
            runCatching {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0)?.let { n -> return n }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/').orEmpty()
    }

    private fun groupOf(type: String?, ext: String, textOnly: Boolean): String {
        var mime = type.orEmpty().lowercase()
        if (mime.isEmpty() || mime == "*/*" || mime == "application/octet-stream") {
            mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: mime
        }
        return when {
            ext == "apk" || ext == "apks" || ext == "xapk" || mime == "application/vnd.android.package-archive" -> "apk"
            ext in setOf("zip", "rar", "7z", "tar", "gz", "xz", "bz2", "zst") -> "archive"
            textOnly && mode == "send" -> "link"
            mime.startsWith("image/") -> "image"
            mime.startsWith("video/") -> "video"
            mime.startsWith("audio/") -> "audio"
            ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "epub", "fb2", "djvu") -> "doc"
            mime.startsWith("text/") || ext in setOf("sh", "conf", "log", "ini", "json", "xml", "md") -> "text"
            else -> "other"
        }
    }

    private fun groupTitle(g: String) = mapOf(
        "apk" to "APK", "archive" to "Архивы", "link" to "Текст и ссылки", "image" to "Картинки",
        "video" to "Видео", "audio" to "Аудио", "doc" to "Документы", "text" to "Текстовые файлы"
    )[g] ?: "Прочее"

    private fun key() =
        if (ext.isNotEmpty() && prefs.getBoolean("$mode.ext.$ext", false)) "$mode..$ext" else "$mode.$group"

    private fun load(suffix: String): List<String> =
        prefs.getString("${key()}.$suffix", "").orEmpty().split('\n').filter { it.isNotEmpty() }

    private fun save(suffix: String, value: Collection<String>) {
        prefs.edit().putString("${key()}.$suffix", value.joinToString("\n")).apply()
    }

    private fun setExtensionList(on: Boolean) {
        val order = load("order")
        val hide = load("hidden")
        prefs.edit().putBoolean("$mode.ext.$ext", on).apply()
        // A new extension list starts as a copy of the group list.
        if (on && !prefs.contains("${key()}.order") && !prefs.contains("${key()}.hidden")) {
            save("order", order)
            save("hidden", hide)
        }
        reload()
    }

    private fun id(info: ResolveInfo) =
        ComponentName(info.activityInfo.packageName, info.activityInfo.name).flattenToString()

    private fun reload() {
        val query = Intent(source).apply {
            component = null
            `package` = null
            // A wildcard type also matches apps that did not declare this exact type.
            if (showAll) {
                if (data != null) setDataAndType(data, "*/*") else type = "*/*"
            }
        }
        val order = load("order")
        hidden = load("hidden").toSet()
        items = packageManager.queryIntentActivities(query, PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.packageName != packageName && it.activityInfo.exported }
            .filter { showAll || id(it) !in hidden }
            .sortedWith(
                compareBy<ResolveInfo> { order.indexOf(id(it)).let { i -> if (i < 0) Int.MAX_VALUE else i } }
                    .thenBy { it.loadLabel(packageManager).toString().lowercase() }
            )
        adapter.notifyDataSetChanged()
    }

    private fun showMenu(anchor: View, pos: Int) {
        val target = id(items[pos])
        PopupMenu(this, anchor).apply {
            menu.add(0, 0, 0, "Наверх")
            menu.add(0, 1, 1, "Выше")
            menu.add(0, 2, 2, "Ниже")
            menu.add(0, 3, 3, if (target in hidden) "Показывать" else "Скрыть")
            setOnMenuItemClickListener { item ->
                if (item.itemId == 3) {
                    save("hidden", if (target in hidden) hidden - target else hidden + target)
                } else {
                    // Keep the positions of apps that are not on screen now.
                    val visible = items.map { id(it) }
                    val order = (visible + load("order").filter { it !in visible }).toMutableList()
                    order.removeAt(pos)
                    val to = when (item.itemId) {
                        0 -> 0
                        1 -> maxOf(pos - 1, 0)
                        else -> minOf(pos + 1, order.size)
                    }
                    order.add(to, target)
                    save("order", order)
                }
                reload()
                true
            }
            show()
        }
    }

    private fun launch(info: ResolveInfo) {
        val grants = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val out = Intent(source).apply {
            component = ComponentName(info.activityInfo.packageName, info.activityInfo.name)
            `package` = null
            selector = null
            flags = source.flags and grants
            if (uris().any { it.scheme == "content" }) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (callingActivity != null) addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT)
        }
        dump("out", out)
        // File managers such as X-plore pass file:// links; forward them unchanged.
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build())
        runCatching { startActivity(out) }
            .onSuccess { finish() }
            .onFailure { Toast.makeText(this, "Не удалось открыть: ${it.message}", Toast.LENGTH_LONG).show() }
    }

    private inner class AppAdapter : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val cell = convertView as? LinearLayout ?: LinearLayout(this@MyChooserActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(2), dp(8), dp(2), dp(8))
                addView(ImageView(context), LinearLayout.LayoutParams(dp(44), dp(44)))
                addView(TextView(context).apply {
                    gravity = Gravity.CENTER
                    textSize = 11f
                    setLines(2)
                    ellipsize = TextUtils.TruncateAt.END
                })
            }
            val info = items[position]
            (cell.getChildAt(0) as ImageView).setImageDrawable(info.loadIcon(packageManager))
            (cell.getChildAt(1) as TextView).text = info.loadLabel(packageManager)
            cell.alpha = if (id(info) in hidden) 0.35f else 1f
            return cell
        }
    }
}
