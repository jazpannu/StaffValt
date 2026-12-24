package com.pannulabs.staffvalt.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pannulabs.staffvalt.R
import com.pannulabs.staffvalt.data.drive.GoogleAccountState
import com.pannulabs.staffvalt.ui.theme.HeroGradient
import com.pannulabs.staffvalt.ui.theme.StatusBarIcons
import com.pannulabs.staffvalt.ui.viewmodel.VaultViewModel

private const val STEPS = 2

/** Welcome, then connecting Google Drive. Shown once, after the app is first installed. */
@Composable
fun OnboardingScreen(viewModel: VaultViewModel, onFinish: () -> Unit, modifier: Modifier = Modifier) {
    val account by viewModel.accountState.collectAsStateWithLifecycle()
    // Not saved: if the activity is recreated during sign-in, the button must be usable again.
    var connecting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        // Every way connecting can end sends a message; only a failure is worth showing here.
        viewModel.eventFlow.collect { message ->
            connecting = false
            error = message.takeUnless { viewModel.accountState.value.isConnected }
        }
    }
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onConsentResult(result.resultCode, result.data)
    }
    LaunchedEffect(Unit) {
        viewModel.consentRequests.collect { sender ->
            consentLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    OnboardingContent(
        account = account,
        connecting = connecting && !account.isConnected,
        error = error,
        onConnect = {
            error = null
            connecting = true
            viewModel.connectGoogle()
        },
        onFinish = onFinish,
        modifier = modifier
    )
}

@Composable
fun OnboardingContent(
    account: GoogleAccountState,
    connecting: Boolean,
    error: String?,
    onConnect: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    var step by rememberSaveable { mutableStateOf(0) }
    BackHandler(enabled = step > 0) { step-- }

    BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val sideBySide = maxWidth > maxHeight
        val heroHeight = maxHeight * 0.28f
        StatusBarIcons(onDarkBackground = !sideBySide || isSystemInDarkTheme())
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val direction = if (targetState > initialState) 1 else -1
                (slideInHorizontally { direction * it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -direction * it / 4 } + fadeOut())
            },
            label = "onboarding step"
        ) { shown ->
            val hero: @Composable (Modifier) -> Unit = { heroModifier ->
                Hero(shown, account.isConnected, onBack = { step-- }, modifier = heroModifier)
            }
            val body: @Composable (Modifier) -> Unit = { bodyModifier ->
                if (shown == 0) {
                    WelcomeStep(onNext = { step = 1 }, modifier = bodyModifier)
                } else {
                    ConnectStep(account, connecting, error, onConnect, onFinish, bodyModifier)
                }
            }
            if (sideBySide) {
                Row(Modifier.fillMaxSize()) {
                    hero(Modifier.weight(0.4f).fillMaxHeight())
                    body(
                        Modifier.weight(0.6f).fillMaxHeight().windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                        )
                    )
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    hero(Modifier.fillMaxWidth().height(heroHeight))
                    body(
                        Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun Hero(step: Int, connected: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.background(HeroGradient)) {
        Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.Center) {
            if (step == 0) {
                Image(
                    painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    // The launcher icon keeps a wide empty margin, so it is drawn larger than its box.
                    modifier = Modifier.size(144.dp).scale(1.7f)
                )
            } else {
                Box(
                    Modifier.size(104.dp).clip(RoundedCornerShape(32.dp)).background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (connected) Icons.Filled.CloudDone else Icons.Filled.CloudUpload,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(56.dp)
                    )
                }
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                        .padding(4.dp)
                        .testTag("onboarding_back")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep(onNext: () -> Unit, modifier: Modifier = Modifier) {
    StepLayout(
        step = 0,
        title = "Your whole service record, in one safe place",
        text = "Welcome to StaffVault. Keep every order, letter and personal document on your phone.",
        modifier = modifier,
        content = {
            Feature(Icons.Filled.DocumentScanner, "Scan with your camera", "Cropped and saved as a PDF.")
            Feature(Icons.Filled.FolderCopy, "Sorted into folders", "Joining, transfers, promotions and more.")
            Feature(Icons.Filled.Fingerprint, "Locked and encrypted", "Opens with your phone's screen lock.")
        },
        actions = {
            Button(
                onClick = onNext,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("onboarding_next")
            ) { Text("Get started", style = MaterialTheme.typography.titleSmall) }
        }
    )
}

@Composable
private fun ConnectStep(
    account: GoogleAccountState,
    connecting: Boolean,
    error: String?,
    onConnect: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    StepLayout(
        step = 1,
        title = if (account.isConnected) "Google Drive is connected" else "Back up to your Google Drive",
        text = if (account.isConnected) "You're all set. New documents will be backed up to your Drive."
        else "Connect your Google account so your documents are safe if you lose or change your phone.",
        modifier = modifier,
        content = {
            if (account.isConnected) ConnectedAccount(account.email.orEmpty())
            Feature(Icons.Filled.FolderShared, "Stays in your own Drive", "In a folder named StaffVault Documents.")
            Feature(Icons.Filled.VerifiedUser, "Sees only its own files", "The rest of your Drive stays private.")
        },
        actions = {
            if (error != null && !account.isConnected) ErrorMessage(error)
            Button(
                onClick = if (account.isConnected) onFinish else onConnect,
                enabled = !connecting,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("onboarding_connect")
            ) {
                when {
                    account.isConnected -> Text("Open my vault", style = MaterialTheme.typography.titleSmall)
                    connecting -> {
                        CircularProgressIndicator(
                            Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("Connecting…", style = MaterialTheme.typography.titleSmall)
                    }
                    else -> {
                        Icon(Icons.Filled.AddToDrive, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Connect Google Drive", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            if (!account.isConnected) {
                TextButton(
                    onClick = onFinish,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("onboarding_skip")
                ) { Text("Skip for now") }
            }
        }
    )
}

/** Scrolling text with the buttons always in view below it. */
@Composable
private fun StepLayout(
    step: Int,
    title: String,
    text: String,
    modifier: Modifier,
    content: @Composable () -> Unit,
    actions: @Composable () -> Unit
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp)
        ) {
            StepIndicator(step)
            Spacer(Modifier.height(16.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(8.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
        }
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) { actions() }
    }
}

@Composable
private fun StepIndicator(step: Int) {
    Row(
        Modifier.clearAndSetSemantics { contentDescription = "Step ${step + 1} of $STEPS" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(STEPS) { i ->
            Box(
                Modifier
                    .size(width = if (i == step) 24.dp else 8.dp, height = 8.dp)
                    .clip(CircleShape)
                    .background(if (i == step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
            )
        }
        Text(
            "Step ${step + 1} of $STEPS",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ConnectedAccount(email: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(12.dp))
            Text(
                "Connected as $email",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ErrorMessage(message: String) {
    Row(
        Modifier.fillMaxWidth().testTag("onboarding_error").semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(8.dp))
        Text(
            "${message.trimEnd('.')}. You can try again or skip for now.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
    }
}
