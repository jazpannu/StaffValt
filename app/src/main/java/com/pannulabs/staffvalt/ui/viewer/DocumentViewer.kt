package com.pannulabs.staffvalt.ui.viewer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pannulabs.staffvalt.ui.components.SheetButton
import com.pannulabs.staffvalt.ui.theme.StatusBarIcons
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

sealed interface ViewerState {
    data object Loading : ViewerState
    class Ready(val pages: DocumentPages) : ViewerState
    /** [wrongTries] tells one wrong try from the next, so each starts with an empty box. */
    data class NeedsPassword(val wrongTries: Int) : ViewerState
    data class Failed(val message: String) : ViewerState
}

/** Shows a document's PDF or photo full screen, so no other app is needed to read it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentViewer(
    title: String,
    state: ViewerState,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onPassword: (String) -> Unit,
    onOpenElsewhere: () -> Unit,
    modifier: Modifier = Modifier,
    renderOn: CoroutineDispatcher = Dispatchers.IO
) {
    BackHandler(onBack = onClose)
    StatusBarIcons(onDarkBackground = isSystemInDarkTheme())

    val pages = (state as? ViewerState.Ready)?.pages
    val viewport = pages?.let {
        rememberSaveable(it, saver = PageViewport.saver(it.sizes, it.isPhoto)) { PageViewport(it.sizes, it.isPhoto) }
    }

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column {
            TopAppBar(
                title = {
                    Column {
                        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (viewport != null && pages.sizes.size > 1) {
                            val current by remember(viewport) { derivedStateOf { viewport.currentPage + 1 } }
                            Text(
                                "Page $current of ${pages.sizes.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("close_viewer_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onShare) { Icon(Icons.Default.Share, contentDescription = "Share") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
            when (state) {
                ViewerState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.semantics { contentDescription = "Opening the document" })
                }
                is ViewerState.Ready -> PagesView(title, state.pages, checkNotNull(viewport), renderOn = renderOn)
                is ViewerState.NeedsPassword -> PasswordForm(state.wrongTries, onPassword)
                is ViewerState.Failed -> ViewerMessage(Icons.Default.ErrorOutline, "Can't show this file", state.message) {
                    SheetButton(
                        "Open in another app",
                        Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = onOpenElsewhere,
                        modifier = Modifier.fillMaxWidth().testTag("open_elsewhere_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun PasswordForm(wrongTries: Int, onPassword: (String) -> Unit) {
    val wasWrong = wrongTries > 0
    var password by remember(wrongTries) { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    ViewerMessage(
        Icons.Default.Lock,
        "This PDF has a password",
        "Enter it to read the document. StaffVault doesn't save the password."
    ) {
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("PDF password") },
            singleLine = true,
            isError = wasWrong,
            supportingText = if (wasWrong) ({ Text("That password didn't work. Try again.") }) else null,
            visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { shown = !shown }) {
                    Icon(
                        if (shown) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (shown) "Hide password" else "Show password"
                    )
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { if (password.isNotEmpty()) onPassword(password) }),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("pdf_password_input")
        )
        SheetButton(
            "Open",
            Icons.Default.LockOpen,
            onClick = { if (password.isNotEmpty()) onPassword(password) },
            modifier = Modifier.fillMaxWidth().testTag("pdf_password_button")
        )
    }
}

@Composable
private fun ViewerMessage(icon: ImageVector, title: String, text: String, action: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.heightIn(min = 24.dp)
            )
            action()
        }
    }
}
