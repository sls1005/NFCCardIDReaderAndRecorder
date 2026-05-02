package test.sls1005.projects.nfccardidreaderandrecorder

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.NfcAdapter.FLAG_READER_NFC_A
import android.nfc.NfcAdapter.FLAG_READER_NFC_B
import android.nfc.NfcAdapter.FLAG_READER_NFC_BARCODE
import android.nfc.NfcAdapter.FLAG_READER_NFC_F
import android.nfc.NfcAdapter.FLAG_READER_NFC_V
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

const val maxLogMsgs = 1000

class MainActivity : AppCompatActivity() {
    private val logMsgs = ArrayDeque<String>()
    private val loggedIds = ArrayDeque<ByteArray>()
    private val loggingDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val logIsVerboseAtomic = AtomicBoolean(false)
    private val shouldCopyToClipboardAtomic = AtomicBoolean(true)
    private val useDecimalIdAtomic = AtomicBoolean(true)
    private var showInit = true
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            enableEdgeToEdge()
        }
        setContentView(R.layout.activity_main)
        findViewById<MaterialToolbar>(R.id.toolbar).also {
            setSupportActionBar(it)
        }
    }

    override fun onResume() {
        super.onResume()
        val logIsVerbose = logIsVerboseAtomic.get()
        if (logIsVerbose || showInit) { // This is intended
            printLogMsg("[Log] Setting up the NFC adapter...\n")
        }
        enableNfcAdapter()
        if (NfcAdapter.getDefaultAdapter(this)?.isEnabled() ?: false) {
            if (logIsVerbose || showInit) {
                showInit = false
                printLogMsg("[Log] The NFC adapter is set up successfully.\n")
            }
        } else {
            printLogMsg("[Error] It seems that NFC isn't enabled on this device. It should be able to be enabled in the settings (if this device supports.)\n")
            showInit = true
        }
    }

    override fun onPause() {
        if (logIsVerboseAtomic.get()) {
            printLogMsg("[Log] Paused. Stopping the NFC adapter...\n")
        }
        disableNfcAdapter()
        super.onPause()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu1, menu)
        arrayOf(
            Pair(
                R.id.action_enable_disable_verbose_log,
                logIsVerboseAtomic
            ),
            Pair(
                R.id.action_enable_disable_decimal_id,
                useDecimalIdAtomic
            ),
            Pair(
                R.id.action_enable_disable_copy_to_clipboard,
                shouldCopyToClipboardAtomic
            )
        ).forEach {
            val (id, atom) = it
            menu.findItem(id).setChecked(atom.get())
        }
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        return if (super.onPrepareOptionsMenu(menu)) {
            val idLogNotEmpty = synchronized(loggedIds) { loggedIds.isNotEmpty() }
            val logNotEmpty = synchronized(logMsgs) { logMsgs.isNotEmpty() }
            arrayOf(
                Pair(R.id.group_id_log, idLogNotEmpty),
                Pair(R.id.group_log, logNotEmpty)
            ).forEach {
                val (id, state) = it
                menu.setGroupVisible(id, state)
            }
            (true)
        } else {
            (false)
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_enable_disable_verbose_log -> {
                logIsVerboseAtomic.set(!item.isChecked())
                item.setChecked(logIsVerboseAtomic.get())
                (true)
            }
            R.id.action_enable_disable_decimal_id -> {
                useDecimalIdAtomic.set(!item.isChecked())
                item.setChecked(useDecimalIdAtomic.get())
                (true)
            }
            R.id.action_enable_disable_copy_to_clipboard -> {
                shouldCopyToClipboardAtomic.set(!item.isChecked())
                item.setChecked(shouldCopyToClipboardAtomic.get())
                (true)
            }
            R.id.action_put_ids_to_clipboard -> {
                lifecycleScope.launch(Dispatchers.Default) {
                    var empty = false
                    var d = ""
                    val useDecimalId = useDecimalIdAtomic.get()
                    synchronized(loggedIds) {
                        if (loggedIds.isEmpty()) {
                            empty = true
                        } else {
                            d = buildString {
                                loggedIds.forEach { id ->
                                    append(if (useDecimalId) { idToDecStr(id) } else { idToHexStr(id) })
                                    append('\n')
                                }
                            }
                        }
                    }
                    if (!empty) {
                        copyToClipboard(d)
                    }
                }
                (true)
            }
            R.id.action_clear_log -> {
                lifecycleScope.launch(Dispatchers.Default) {
                    synchronized(logMsgs) {
                        logMsgs.clear()
                    }
                    printLogMsg("") // for update
                    synchronized(loggedIds) {
                        loggedIds.clear()
                    }
                }
                (true)
            }
            R.id.action_about -> {
                startActivity(Intent(this@MainActivity, AboutActivity::class.java))
                (true)
            }
            else -> false
        }
    }

    private fun enableNfcAdapter() {
        NfcAdapter.getDefaultAdapter(this)?.enableReaderMode(
            this,
            { tag ->
                onNfcTagDetected(tag)
            }, FLAG_READER_NFC_A or FLAG_READER_NFC_B or FLAG_READER_NFC_F or FLAG_READER_NFC_V or FLAG_READER_NFC_BARCODE,
            null
        )
    }

    private fun onNfcTagDetected(tag: Tag) { /* Should be thread-safe */
        lifecycleScope.launch(Dispatchers.Default) {
            val shouldCopyToClipboard = shouldCopyToClipboardAtomic.get()
            val idStr = if (useDecimalIdAtomic.get()) { idToDecStr(tag.id) } else { idToHexStr(tag.id) }
            lifecycleScope.launch(Dispatchers.Default) { // thread 1
                printLogMsg(
                    buildString {
                        append("[Detected] Tag ID: $idStr")
                        if (shouldCopyToClipboard) {
                            append(" (Copied to the clipboard)")
                        }
                        append('\n')
                    }
                )
            }
            if (shouldCopyToClipboard) {
                copyToClipboard(idStr) // thread 2
            }
            synchronized(loggedIds) { // thread 0
                loggedIds.add(tag.id)
            }
        }
    }

    private inline fun disableNfcAdapter() {
        NfcAdapter.getDefaultAdapter(this)?.disableReaderMode(this)
    }

    private inline fun idToHexStr(id: ByteArray): String = id.toHexString(HexFormat { upperCase = true }).let { "0x$it" }

    private inline fun idToDecStr(id: ByteArray /* Interpreted by this app as L.E. */): String { // Should be sideeffectless or at least threadsafe
        var x = 0uL // L.E.
        var k = 0
        for (b in id) {
            x += b.toUByte().toULong() shl (8 * k)
            if (++k >= 8) {
                break
            }
        }
        val s = "$x"
        val n = arrayOf(3, 5, 8, 10, 13, 15, 17, 20).let { tmp -> tmp[(k - 1).coerceIn(0, tmp.size)] }
        return if (n > s.length) {
            buildString(n) {
                repeat(n - s.length) {
                    append('0')
                }
                append(s)
            }
        } else { s }
    }

    private fun copyToClipboard(s: String) {
        val text = s
        lifecycleScope.launch(Dispatchers.Main) {
            (this@MainActivity).getSystemService(CLIPBOARD_SERVICE).apply {
                if (this is ClipboardManager) {
                    setPrimaryClip(
                        ClipData.newPlainText("", text)
                    )
                }
            }
        }
    }

    private fun printLogMsg(msg: String) { // should be threadsafe
        lifecycleScope.launch(loggingDispatcher) {
            synchronized(logMsgs) {
                logMsgs.apply {
                    if (size >= maxLogMsgs) {
                        removeFirst()
                    }
                    add(msg)
                }
            }
            withContext(Dispatchers.Main) {
                findViewById<TextView>(R.id.log).also { log ->
                    log.text = logMsgs.joinToString("\n")
                    log.postDelayed(
                        {
                            val y = findViewById<TextView>(R.id.log).bottom.let { if (it > 1) { it - 1 } else { it } }
                            findViewById<ScrollView>(R.id.log_scroll).scrollTo(0, y)
                        },
                        10
                    )
                }
            }
        }
    }
}
