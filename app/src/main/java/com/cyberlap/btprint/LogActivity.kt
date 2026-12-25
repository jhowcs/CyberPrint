package com.cyberlap.btprint

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.cyberlap.btprint.ui.log.LogActions
import com.cyberlap.btprint.ui.log.LogPresentation
import com.cyberlap.btprint.ui.log.LogScreen
import com.cyberlap.btprint.ui.log.LogUiState
import com.cyberlap.btprint.ui.theme.IOrderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LogActivity : AppCompatActivity() {

    private var uiState by mutableStateOf(LogUiState())
    private var loadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AppLog.init(this)

        setContent {
            IOrderTheme {
                LogScreen(
                    state = uiState,
                    actions = LogActions(
                        onBack = { finish() },
                        onShare = { share() },
                        onRefresh = { refresh() },
                        onConfirmClear = { clearAll() },
                    ),
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val summary = SummaryEvents.readNewestFirst(this@LogActivity)
                val raw = AppLog.read(this@LogActivity)
                val full = LogPresentation.parseFullLog(raw)
                val file = AppLog.file(this@LogActivity)
                LogUiState(
                    summaryEventsNewestFirst = summary,
                    fullLogEntriesOldestFirst = full,
                    hasShareableLogFile = file.exists() && file.length() > 0L,
                )
            }
            uiState = loaded
        }
    }

    private fun clearAll() {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                AppLog.clear(this@LogActivity)
                SummaryEvents.clear(this@LogActivity)
            }
            uiState = LogUiState()
        }
    }

    private fun share() {
        val f = AppLog.file(this)
        if (!f.exists() || f.length() == 0L) return
        val uri = FileProvider.getUriForFile(this, "$packageName.files", f)
        val i = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.log_subject))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(i, getString(R.string.log_share)))
    }
}
