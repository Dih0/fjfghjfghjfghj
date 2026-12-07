package com.example.sicnorp

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun placeCall(ctx: Context, number: String) {
    val n = number.trim()
    if (n.isEmpty()) return
    try {
        ctx.getSystemService(TelecomManager::class.java)
            .placeCall(Uri.fromParts("tel", n, null), Bundle())
    } catch (e: SecurityException) {
        Toast.makeText(ctx, "Нет разрешения на звонки", Toast.LENGTH_LONG).show()
    }
}

fun lookupName(ctx: Context, number: String): String? {
    if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
    return try {
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)
        )
        ctx.contentResolver.query(
            uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null
        )?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) { null }
}

class Entry(val title: String, val subtitle: String, val number: String, val subColor: Int = 0xFFAAAAAA.toInt())

class EntryAdapter(private val ctx: Context) : BaseAdapter() {
    var items: List<Entry> = emptyList()
        set(v) { field = v; notifyDataSetChanged() }

    override fun getCount() = items.size
    override fun getItem(i: Int) = items[i]
    override fun getItemId(i: Int) = i.toLong()

    override fun getView(i: Int, convertView: View?, parent: ViewGroup?): View {
        val v: LinearLayout
        val t: TextView
        val s: TextView
        if (convertView is LinearLayout) {
            v = convertView
            t = v.getChildAt(0) as TextView
            s = v.getChildAt(1) as TextView
        } else {
            v = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(ctx.dp(16), ctx.dp(10), ctx.dp(16), ctx.dp(10))
            }
            t = TextView(ctx).apply { textSize = 18f; setTextColor(Color.WHITE) }
            s = TextView(ctx).apply { textSize = 14f }
            v.addView(t); v.addView(s)
        }
        val e = items[i]
        t.text = e.title
        s.text = e.subtitle
        s.setTextColor(e.subColor)
        return v
    }
}

class MainActivity : Activity() {

    private lateinit var contactsAdapter: EntryAdapter
    private lateinit var historyAdapter: EntryAdapter
    private lateinit var views: List<View>
    private lateinit var tabs: List<TextView>
    private lateinit var roleBtn: Button
    private lateinit var search: EditText
    private var allContacts: List<Entry> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        contactsAdapter = EntryAdapter(this)
        historyAdapter = EntryAdapter(this)

        val content = FrameLayout(this)
        views = listOf(buildDial(), buildContacts(), buildHistory())
        views.forEach { content.addView(it) }

        val tabRow = LinearLayout(this).apply { setBackgroundColor(Color.parseColor("#1A1A1A")) }
        tabs = listOf("Клавиатура", "Контакты", "История").mapIndexed { i, name ->
            TextView(this).apply {
                text = name
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, dp(16), 0, dp(16))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { showTab(i) }
            }
        }
        tabs.forEach { tabRow.addView(it) }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#262626"))
            addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(tabRow)
        })
        showTab(0)

        requestPermissions(
            arrayOf(
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.POST_NOTIFICATIONS
            ), 1
        )
    }

    override fun onResume() {
        super.onResume()
        updateRoleButton()
        loadContacts()
        loadHistory()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        loadContacts()
        loadHistory()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        updateRoleButton()
    }

    private fun showTab(index: Int) {
        views.forEachIndexed { i, v -> v.visibility = if (i == index) View.VISIBLE else View.GONE }
        tabs.forEachIndexed { i, t ->
            t.setTextColor(if (i == index) Color.WHITE else Color.parseColor("#888888"))
        }
    }

    // ---------- Клавиатура ----------
    private fun buildDial(): View {
        val number = EditText(this).apply {
            hint = "Номер телефона"
            inputType = InputType.TYPE_CLASS_PHONE
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#777777"))
        }
        val callBtn = Button(this).apply {
            text = "Позвонить"
            setOnClickListener { placeCall(this@MainActivity, number.text.toString()) }
        }
        roleBtn = Button(this).apply {
            text = "Сделать Бобофон звонилкой по умолчанию"
            setOnClickListener { requestDialerRole() }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            addView(number); addView(callBtn); addView(roleBtn)
        }
    }

    private fun isDefaultDialer() =
        getSystemService(TelecomManager::class.java).defaultDialerPackage == packageName

    private fun updateRoleButton() {
        roleBtn.visibility = if (isDefaultDialer()) View.GONE else View.VISIBLE
    }

    private fun requestDialerRole() {
        val intent = if (Build.VERSION.SDK_INT >= 29) {
            getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER)
        } else {
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
        }
        startActivityForResult(intent, 2)
    }

    // ---------- Контакты ----------
    private fun buildContacts(): View {
        search = EditText(this).apply {
            hint = "Поиск"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#777777"))
            setPadding(dp(16), dp(16), dp(16), dp(16))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = filterContacts()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        val list = ListView(this).apply {
            adapter = contactsAdapter
            setOnItemClickListener { _, _, i, _ -> placeCall(this@MainActivity, contactsAdapter.items[i].number) }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(search)
            addView(list)
        }
    }

    private fun filterContacts() {
        val q = search.text.toString().trim()
        contactsAdapter.items =
            if (q.isEmpty()) allContacts
            else allContacts.filter { it.title.contains(q, true) || it.number.contains(q) }
    }

    private fun loadContacts() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return
        Thread {
            val list = ArrayList<Entry>()
            val seen = HashSet<String>()
            try {
                val p = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                contentResolver.query(
                    p,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null, null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC"
                )?.use { c ->
                    while (c.moveToNext()) {
                        val name = c.getString(0) ?: ""
                        val num = c.getString(1) ?: continue
                        if (seen.add(name + num.filter { it.isDigit() })) {
                            list.add(Entry(name.ifBlank { num }, num, num))
                        }
                    }
                }
            } catch (e: Exception) { /* нет доступа */ }
            runOnUiThread { allContacts = list; filterContacts() }
        }.start()
    }

    // ---------- История ----------
    private fun buildHistory(): View = ListView(this).apply {
        adapter = historyAdapter
        setOnItemClickListener { _, _, i, _ -> placeCall(this@MainActivity, historyAdapter.items[i].number) }
    }

    private fun loadHistory() {
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return
        Thread {
            val list = ArrayList<Entry>()
            val fmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
            try {
                contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(
                        CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME,
                        CallLog.Calls.TYPE, CallLog.Calls.DATE
                    ),
                    null, null, "${CallLog.Calls.DATE} DESC"
                )?.use { c ->
                    while (c.moveToNext() && list.size < 200) {
                        val num = c.getString(0) ?: ""
                        val name = c.getString(1)
                        val type = c.getInt(2)
                        val date = fmt.format(Date(c.getLong(3)))
                        val (label, color) = when (type) {
                            CallLog.Calls.INCOMING_TYPE -> "↙ Входящий" to 0xFFAAAAAA.toInt()
                            CallLog.Calls.OUTGOING_TYPE -> "↗ Исходящий" to 0xFFAAAAAA.toInt()
                            CallLog.Calls.MISSED_TYPE -> "✖ Пропущенный" to 0xFFFF6B6B.toInt()
                            CallLog.Calls.REJECTED_TYPE -> "✖ Отклонённый" to 0xFFFF6B6B.toInt()
                            else -> "Звонок" to 0xFFAAAAAA.toInt()
                        }
                        val title = when {
                            !name.isNullOrBlank() -> name
                            num.isNotBlank() -> num
                            else -> "Скрытый номер"
                        }
                        list.add(Entry(title, "$label · $date", num, color))
                    }
                }
            } catch (e: Exception) { /* нет доступа */ }
            runOnUiThread { historyAdapter.items = list }
        }.start()
    }
}
