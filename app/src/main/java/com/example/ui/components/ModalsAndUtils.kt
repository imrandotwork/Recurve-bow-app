package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Competition
import com.example.data.buildCompetitionPrintHtml
import com.example.ui.ConfirmDialogState
import com.example.ui.TextPanelState

@Composable
fun ScorebookConfirmDialog(
    state: ConfirmDialogState,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(state.message, style = MaterialTheme.typography.bodyLarge) },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_cancel_button")
            ) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = state.onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_ok_button")
            ) {
                Text(state.confirmLabel)
            }
        }
    )
}

@Composable
fun TextExportImportDialog(
    panel: TextPanelState,
    onTextChange: (String) -> Unit,
    onImport: () -> Unit,
    onPanelMessage: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(panel.title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = panel.text,
                    onValueChange = { if (panel.isImport) onTextChange(it) },
                    readOnly = !panel.isImport,
                    placeholder = {
                        if (panel.isImport) Text("Paste backup JSON here")
                    },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 300.dp)
                        .testTag("panel_text_field")
                )
                if (!panel.message.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = panel.message,
                        color = if (panel.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (panel.isImport) {
                        Button(
                            onClick = onImport,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("panel_import_button")
                        ) {
                            Text("Import")
                        }
                    } else {
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText(panel.title, panel.text))
                                onPanelMessage("Copied.", false)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("panel_copy_button")
                        ) {
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = if (panel.title.contains("CSV", ignoreCase = true)) "text/csv" else "application/json"
                                    putExtra(Intent.EXTRA_SUBJECT, panel.title)
                                    putExtra(Intent.EXTRA_TEXT, panel.text)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, panel.title))
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("panel_share_button")
                        ) {
                            Text("Share")
                        }
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("panel_close_button")
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

private var activePrintWebView: WebView? = null

fun printCompetitionResults(context: Context, competition: Competition) {
    val webView = WebView(context).apply {
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                val jobName = "Recurve Scorebook - ${competition.name}"
                if (printManager != null && view != null) {
                    val printAdapter = view.createPrintDocumentAdapter(jobName)
                    printManager.print(jobName, printAdapter, PrintAttributes.Builder().build())
                }
                activePrintWebView = null
            }
        }
    }
    activePrintWebView = webView
    webView.loadDataWithBaseURL(
        null,
        buildCompetitionPrintHtml(competition),
        "text/html",
        "UTF-8",
        null
    )
}
