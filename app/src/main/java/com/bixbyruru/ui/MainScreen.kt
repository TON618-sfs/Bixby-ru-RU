package com.bixbyruru.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bixbyruru.R
import com.bixbyruru.voice.EngineState

/**
 * Main screen: title, big mic button, recognition indicator, editable
 * transcript field, retry & send-to-Bixby actions, error banner.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Surface one-shot notices via snackbar.
    val noticeRes = state.notice?.messageResId
    LaunchedEffect(noticeRes) {
        if (noticeRes != null) {
            snackbarHostState.showSnackbar(msg(noticeRes))
            viewModel.consumeNotice()
        }
    }

    // Mic tap handler: if permission is missing, launch the system dialog first.
    val onMicTap: () -> Unit = {
        if (!permissionGranted) {
            onRequestPermission()
            viewModel.onMicClicked(permissionGranted = false)
        } else {
            viewModel.onMicClicked(permissionGranted = true)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 22.sp
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState())
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            MicButton(
                listening = state.engineState == EngineState.LISTENING,
                enabled = true,
                onClick = onMicTap
            )

            Spacer(Modifier.height(16.dp))

            StatusLine(state)

            // Availability / error banner (engine or language missing, etc.)
            val err = state.error
            val bannerText = when {
                state.engineAvailable == false ->
                    stringResource(R.string.err_engine_unavailable)

                err != null && state.engineState == EngineState.ERROR ->
                    stringResource(err.messageResId)

                else -> null
            }
            if (bannerText != null) {
                Spacer(Modifier.height(12.dp))
                ErrorBanner(bannerText)
            }

            Spacer(Modifier.height(24.dp))

            TranscriptField(
                value = state.transcript,
                onValueChange = { viewModel.onTranscriptEdited(it) }
            )

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedActionButton(
                    modifier = Modifier.weight(1f),
                    icon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                    label = stringResource(R.string.btn_retry),
                    onClick = { viewModel.onRetry(permissionGranted) }
                )
                ActionButton(
                    modifier = Modifier.weight(1.4f),
                    icon = { Icon(Icons.Filled.Send, contentDescription = null) },
                    label = stringResource(R.string.btn_send_bixby),
                    enabled = state.transcript.isNotBlank(),
                    onClick = { viewModel.onSendToBixby(context) }
                )
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.privacy_note),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

/* ---------------------------------------------------------------- UI bits */

@Composable
private fun MicButton(
    listening: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    // Pulsating halo while listening.
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (listening) 1.15f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val base = if (listening) BixbyBluePressed else BixbyBlue
    val containerColor = if (enabled) base else SurfaceVariant

    Box(contentAlignment = Alignment.Center) {
        // Outer glow ring
        Box(
            modifier = Modifier
                .size(if (listening) 190.dp * pulse else 170.dp)
                .background(
                    color = if (listening) base.copy(alpha = 0.18f) else Color.Transparent,
                    shape = CircleShape
                )
        )
        androidx.compose.material3.FilledIconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(150.dp),
            shape = CircleShape,
            colors = ButtonDefaults.filledIconButtonColors(
                containerColor = containerColor,
                contentColor = Color.White,
                disabledContainerColor = SurfaceVariant,
                disabledContentColor = TextSecondary
            )
        ) {
            if (!enabled) {
                CircularProgressIndicator(
                    modifier = Modifier.size(36.dp),
                    color = TextSecondary,
                    strokeWidth = 3.dp
                )
            } else {
                Icon(
                    imageVector = if (listening) Icons.Outlined.GraphicEq else Icons.Filled.Mic,
                    contentDescription = stringResource(
                        if (listening) R.string.status_listening else R.string.status_idle
                    ),
                    modifier = Modifier.size(56.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusLine(state: MainViewModel.UiState) {
    val textRes = when {
        state.awaitingPermission -> R.string.status_permission
        state.engineState == EngineState.LISTENING -> R.string.status_listening
        state.transcript.isNotBlank() && state.engineState == EngineState.IDLE ->
            R.string.status_done

        state.engineState == EngineState.ERROR -> R.string.status_error
        else -> R.string.status_idle
    }
    val color = when (state.engineState) {
        EngineState.LISTENING -> BixbyBlue
        EngineState.ERROR -> ErrorRed
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = stringResource(textRes),
        color = color,
        style = MaterialTheme.typography.labelLarge
    )
}

@Composable
private fun ErrorBanner(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = ErrorRed.copy(alpha = 0.12f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.MicOff,
                contentDescription = null,
                tint = ErrorRed,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                color = TextPrimary,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun TranscriptField(value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp),
        placeholder = {
            Text(
                stringResource(R.string.transcript_hint),
                color = TextSecondary
            )
        },
        shape = RoundedCornerShape(20.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = BixbyBlue,
            unfocusedBorderColor = OutlineSubtle,
            focusedContainerColor = SurfaceCard,
            unfocusedContainerColor = SurfaceCard,
            cursorColor = BixbyBlue
        )
    )
}

@Composable
private fun ActionButton(
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(54.dp),
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = BixbyBlue,
            contentColor = Color.White,
            disabledContainerColor = SurfaceVariant,
            disabledContentColor = TextSecondary
        )
    ) {
        icon()
        Spacer(Modifier.width(8.dp))
        Text(label, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun OutlinedActionButton(
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(54.dp),
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = SurfaceVariant,
            contentColor = TextPrimary
        )
    ) {
        icon()
        Spacer(Modifier.width(8.dp))
        Text(label, fontWeight = FontWeight.Medium)
    }
}

/* Localizable helper kept out of composables for clarity. */
@Composable
private fun msg(resId: Int): String = stringResource(resId)

// Small indirection so the Composable file does not capture Activity directly.
@Composable
private fun androidContextOf(): android.content.Context =
    androidx.compose.ui.platform.LocalContext.current
