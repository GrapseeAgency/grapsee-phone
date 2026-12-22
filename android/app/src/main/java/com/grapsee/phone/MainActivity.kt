package com.grapsee.phone

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HANDOFF_UNAVAILABLE_WARNING = "No compatible phone app is available on this device."

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            val colors = if (dark) darkColorScheme(primary = Color(0xFF93E6C6), primaryContainer = Color(0xFF174D42))
                else lightColorScheme(primary = Color(0xFF146553), primaryContainer = Color(0xFFCAF4E3), background = Color(0xFFF7F9F5))
            MaterialTheme(colorScheme = colors) {
                PhoneHome(remember { LineStore(applicationContext) }) { number ->
                    try {
                        startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
                        true
                    } catch (_: ActivityNotFoundException) { false }
                      catch (_: SecurityException) { false }
                }
            }
        }
    }
}

@Composable
fun PhoneHome(store: Lines, handoff: (String) -> Boolean) {
    var number by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var lines by remember { mutableStateOf(emptyList<SavedLine>()) }
    var readable by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf("") }
    var warning by remember { mutableStateOf("") }
    var draftFeedback by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val editorFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var editorFocused by remember { mutableStateOf(false) }
    var reviewStartedFromEditor by rememberSaveable { mutableStateOf(false) }
    var restoreEditorOnClose by remember { mutableStateOf(false) }
    val draft = DialRules.inspect(number)
    val normalized = draft.number
    LaunchedEffect(dialog, tab, restoreEditorOnClose) {
        if (dialog.isEmpty() && tab == 0 && restoreEditorOnClose) {
            // Wait until the review window is gone before requesting input focus.
            withFrameNanos { }
            editorFocus.requestFocus()
            restoreEditorOnClose = false
        }
    }
    LaunchedEffect(store) {
        val result = withContext(Dispatchers.IO) { runCatching { store.read() } }
        result.onSuccess { lines = it; readable = true }.onFailure { warning = "Saved numbers could not be loaded. Your existing list has not been changed." }
    }
    fun cancelDial() {
        restoreEditorOnClose = reviewStartedFromEditor
        reviewStartedFromEditor = false
        dialog = ""
        draftFeedback = "Handoff canceled. Your number is still on the keypad."
    }
    fun persist(next: List<SavedLine>) {
        if (!readable || busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { store.write(next) }.getOrDefault(false) }
            if (ok) { lines = next; dialog = ""; warning = "" }
            else { dialog = ""; warning = "Could not save the change. Try again." }
            busy = false
        }
    }
    Scaffold(bottomBar = {
        NavigationBar {
            listOf("Keypad" to "▦", "Saved" to "☆").forEachIndexed { i, (title, mark) ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i; warning = ""; draftFeedback = null; restoreEditorOnClose = false }, icon = { Text(mark, modifier = Modifier.clearAndSetSemantics { }) }, label = { Text(title) })
            }
        }
    }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).imePadding().padding(horizontal=22.dp, vertical=16.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("GRAPSEE  /  PHONE", style = MaterialTheme.typography.labelMedium, color=MaterialTheme.colorScheme.primary)
            Text(if (tab == 0) "Keypad" else "Saved numbers", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            if (warning.isNotEmpty()) Text(warning, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (tab == 0) {
                OutlinedTextField(value=number, onValueChange={ number=it; warning=""; draftFeedback=null }, label={ Text("Phone number") },
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Phone), singleLine=true,
                    modifier=Modifier.fillMaxWidth().focusRequester(editorFocus).onFocusChanged { editorFocused = it.isFocused },
                    isError=number.isNotEmpty() && normalized==null,
                    supportingText={
                        val feedback = draftFeedback
                        val hint = when {
                            draft.requiresInternationalFormat ->
                                "Check the (0). Enter the international number exactly as it should be dialed."
                            number.isNotEmpty() && normalized == null ->
                                "Use 1–15 digits. Put + before the country code."
                            else -> "Type, paste, or use the keypad. Start international numbers with + and the country code."
                        }
                        Text(feedback ?: hint, modifier=Modifier.semantics {
                            if (feedback != null) liveRegion = LiveRegionMode.Polite
                        })
                    })
                val legends = mapOf("2" to "ABC","3" to "DEF","4" to "GHI","5" to "JKL","6" to "MNO","7" to "PQRS","8" to "TUV","9" to "WXYZ","+" to "PREFIX","⌫" to "DELETE")
                for (row in listOf(listOf("1","2","3"),listOf("4","5","6"),listOf("7","8","9"),listOf("+","0","⌫"))) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        row.forEach { key ->
                            FilledTonalButton(onClick={
                                if (editorFocused) focusManager.clearFocus(force = true)
                                number = when (key) { "⌫" -> number.dropLast(1); else -> number+key }
                                draftFeedback = if (key == "⌫" && number.isEmpty()) "Phone number cleared." else null
                                warning=""
                            }, enabled=when(key) { "+" -> number.isEmpty(); "⌫" -> number.isNotEmpty(); else -> number.length < 80 },
                            modifier=Modifier.weight(1f).heightIn(min=58.dp).semantics { contentDescription = when(key) { "⌫" -> "Delete last character"; "+" -> "International prefix plus"; else -> key } },
                            shape=RoundedCornerShape(18.dp), contentPadding=PaddingValues(4.dp)) {
                                Column(Modifier.clearAndSetSemantics { }, horizontalAlignment=Alignment.CenterHorizontally) {
                                    Text(key,style=MaterialTheme.typography.titleLarge); legends[key]?.let { Text(it,style=MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                    }
                }
                Button(onClick={
                    val reviewed = normalized ?: return@Button
                    restoreEditorOnClose = false
                    reviewStartedFromEditor = editorFocused
                    if (reviewStartedFromEditor) focusManager.clearFocus(force = true)
                    chosen = reviewed
                    draftFeedback = null
                    dialog = "dial"
                }, enabled=normalized!=null, modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)) { Text("Continue to phone") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                    TextButton(onClick={ chosen=normalized.orEmpty(); label=lines.find{ it.number==chosen }?.name.orEmpty(); dialog="save" }, enabled=readable && normalized!=null && !busy) { Text("Save number") }
                    TextButton(onClick={ number=""; warning=""; draftFeedback="Phone number cleared." },
                        enabled=number.isNotEmpty()) { Text("Clear number") }
                }
            } else {
                Text("Numbers you choose to keep here. Your device contacts are never imported.")
                if (lines.isEmpty() && readable) {
                    OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(20.dp)) {
                        Text("No saved numbers yet", style=MaterialTheme.typography.titleMedium)
                        Text("Enter a number on the keypad, then give it a name.")
                        TextButton(onClick={ tab=0 }) { Text("Open keypad") }
                    } }
                }
                lines.forEach { line ->
                    OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
                        Text(line.name,style=MaterialTheme.typography.titleMedium); Text(line.number)
                        Row {
                            TextButton(onClick={ number=line.number; draftFeedback=null; tab=0 }) { Text("Use number") }
                            TextButton(onClick={ chosen=line.number; dialog="remove" },enabled=!busy && readable) { Text("Remove") }
                        }
                    } }
                }
            }
        }
    }
    when(dialog) {
        "dial" -> AlertDialog(onDismissRequest={cancelDial()},title={Text("Check the number")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                val spoken = chosen.map { if (it == '+') "plus" else it.toString() }.joinToString(", ")
                Text(chosen, modifier=Modifier.clearAndSetSemantics { contentDescription="Number: $spoken" })
                Text("Opening your phone app does not start a call.")
            }},
            confirmButton={TextButton(onClick={
                reviewStartedFromEditor = false
                dialog = ""
                val n = DialRules.normalize(chosen)
                if (n == null || !handoff(n)) {
                    warning = HANDOFF_UNAVAILABLE_WARNING
                } else if (warning == HANDOFF_UNAVAILABLE_WARNING) {
                    // A later successful handoff should not leave the previous failure visible.
                    warning = ""
                }
            }){Text("Open phone app")}},
            dismissButton={TextButton(onClick={cancelDial()}){Text("Cancel")}})
        "save" -> AlertDialog(onDismissRequest={if(!busy) dialog=""},title={Text("Save number")},text={Column {
            Text(chosen); OutlinedTextField(value=label,onValueChange={label=it},label={Text("Name")},singleLine=true)
            Text(if(lines.size>=DialRules.capacity && lines.none{it.number==chosen}) "Your list is full. Remove a number first." else "Up to 40 characters. Saving again updates the name.")
        }},confirmButton={val next=DialRules.saved(lines,chosen,label); TextButton(onClick={if(next!=null) persist(next)},enabled=next!=null && !busy){Text("Save")}},
            dismissButton={TextButton(onClick={dialog=""},enabled=!busy){Text("Cancel")}})
        "remove" -> AlertDialog(onDismissRequest={if(!busy) dialog=""},title={Text("Remove saved number?")},text={Text(chosen+" will be removed from this app only.")},
            confirmButton={TextButton(onClick={persist(lines.filterNot{it.number==chosen})},enabled=!busy){Text("Remove")}},
            dismissButton={TextButton(onClick={dialog=""},enabled=!busy){Text("Cancel")}})
    }
}
