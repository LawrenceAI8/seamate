package app.seamate.ui.settings

import android.content.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.seamate.data.Service
import app.seamate.data.net.KeyCheck
import app.seamate.ui.theme.*
import kotlinx.coroutines.launch

/** Takes the user from "no key" to a stored one that works. The service is asked about the key before it is stored. */
@Composable
fun KeyDialog(s: Service, replacing: Boolean, check: suspend (String) -> KeyCheck, save: (String) -> Unit, remove: () -> Unit, onClose: () -> Unit) {
    val c = LocalSea.current; val scope = rememberCoroutineScope()
    // Never put in saved state, which Android writes to the disk.
    val key = remember { TextFieldState() }; val typed = key.text.toString().trim(); var checking by remember { mutableStateOf(false) }; var problem by remember(typed) { mutableStateOf<String?>(null) }
    fun store() { if (!checking) scope.launch {
        if (!typed.matches(Regex("[\\x21-\\x7E]{12,400}"))) { problem = if (typed.isEmpty()) "Paste your key first." else "This isn't a complete key. Copy all of it and paste it again."; return@launch }
        checking = true; val answer = check(typed); checking = false
        problem = when {
            answer == KeyCheck.REFUSED -> "${s.label} didn't accept this key. Check that you copied all of it."
            runCatching { save(typed) }.isFailure -> "The key couldn't be stored on this phone."
            else -> { onClose(); null }
        }
    } }
    AlertDialog(onClose, modifier = Modifier.safeDrawingPadding(), properties = DialogProperties(decorFitsSystemWindows = false), title = { Text("${s.label} key") },
        confirmButton = { TextButton(::store, enabled = !checking) { Text(if (checking) "Checking" else "Save key") } },
        dismissButton = { if (replacing) TextButton({ remove(); onClose() }) { Text("Remove key", color = c.text) }; TextButton(onClose) { Text("Cancel", color = c.text) } },
        text = { KeySteps(s, key, replacing, problem, ::store) })
}

@Composable
internal fun KeySteps(s: Service, key: TextFieldState, replacing: Boolean, problem: String?, onDone: () -> Unit) {
    val c = LocalSea.current; val here = LocalContext.current; val links = LocalUriHandler.current; val scroll = rememberScrollState(); val keyboard = LocalSoftwareKeyboardController.current
    // The explanation is under the field, where the keyboard or large text can hide it.
    LaunchedEffect(problem) { if (problem != null) { keyboard?.hide(); snapshotFlow { scroll.maxValue }.collect { if (it != Int.MAX_VALUE) scroll.scrollTo(it) } } }
    Column(Modifier.verticalScroll(scroll)) {
        Text(s.gain, style = Type.body, color = c.muted)
        Step("1. Create a free account at ${s.label} and copy your ${if (s == Service.OPEN_WATERS) "personal token" else "key"}")
        TextButton({ runCatching { links.openUri(s.page) } }, contentPadding = PaddingValues(0.dp)) { Text("Open ${s.label}") }
        Step("2. Come back and paste it here")
        OutlinedSecureTextField(key, Modifier.fillMaxWidth(), label = { Text(if (replacing) "New key" else "Key") }, isError = problem != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), onKeyboardAction = { onDone() },
            trailingIcon = { TextButton({ pasted(here)?.let(key::setTextAndPlaceCursorAtEnd) }, Modifier.semantics { contentDescription = "Paste the key" }) { Text("Paste") } },
            supportingText = { Text(problem ?: "Stored encrypted on this phone, and sent only to ${s.label}.", Modifier.semantics { liveRegion = LiveRegionMode.Polite }) })
    }
}

@Composable private fun Step(text: String) = Text(text, Modifier.padding(top = 16.dp, bottom = 4.dp), LocalSea.current.text, style = Type.body)

private fun pasted(context: Context) = context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.trim()?.take(400)
