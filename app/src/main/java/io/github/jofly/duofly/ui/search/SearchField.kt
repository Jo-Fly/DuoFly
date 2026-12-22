package io.github.jofly.duofly.ui.search

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jofly.duofly.ui.IconAction
import io.github.jofly.duofly.ui.Icons

/** Suchfeld anstelle der Kopfzeile, 64 dp hoch. Ist es noch leer, geht gleich die Tastatur auf. */
@Composable
fun SearchField(
    text: String,
    placeholder: String,
    backLabel: String,
    onChange: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Kommt man mit fertigem Text hierher, soll der Cursor dahinter stehen.
    var value by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    if (value.text != text) value = TextFieldValue(text, TextRange(text.length))
    LaunchedEffect(Unit) { if (text.isEmpty()) focus.requestFocus() }
    TextField(
        value = value,
        onValueChange = {
            value = it
            onChange(it.text)
        },
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).focusRequester(focus),
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { IconAction(Icons.Back, backLabel, onBack) },
        trailingIcon = {
            if (text.isNotEmpty()) IconAction(Icons.Close, "Eingabe löschen", {
                onChange("")
                focus.requestFocus()
                keyboard?.show()
            })
        },
        singleLine = true,
        shape = CircleShape,
        // Die Wörter sind oft fremdsprachig; die Autokorrektur würde sie verdrehen.
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}
