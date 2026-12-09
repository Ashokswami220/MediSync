package com.example.medisync.ui.screens.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medisync.R
import com.example.medisync.model.DeletionRequestStatus
import com.example.medisync.utils.GlobalToastManager
import com.example.medisync.utils.HapticHelper
import org.koin.androidx.compose.koinViewModel

enum class DeleteActionMode {
    ACCOUNT, DATA
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DeleteActionScreen(
    mode: DeleteActionMode,
    profileViewModel: ProfileViewModel = koinViewModel(),
    onBackClick: () -> Unit,
    onRequestSubmitted: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    var isProcessing by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    val context = LocalContext.current
    val existingRequests by profileViewModel.userDeletionRequests.collectAsState()

    val alreadyPending = existingRequests.any {
        it.resolvedStatus() == DeletionRequestStatus.PENDING && it.type == mode.name
    }

    val title = when (mode) {
        DeleteActionMode.ACCOUNT -> stringResource(R.string.request_delete_account_title)
        DeleteActionMode.DATA -> stringResource(R.string.request_delete_data_title)
    }
    val subtitle = when (mode) {
        DeleteActionMode.ACCOUNT -> stringResource(R.string.request_delete_account_subtitle)
        DeleteActionMode.DATA -> stringResource(R.string.request_delete_data_subtitle)
    }

    LaunchedEffect(isProcessing) {
        if (isProcessing) {
            profileViewModel.submitDeletionRequest(mode, reason) { success, msg ->
                if (success) {
                    GlobalToastManager.showToast(msg, Icons.Default.CheckCircle)
                    onRequestSubmitted()
                } else {
                    GlobalToastManager.showToast(msg, Icons.Default.Error)
                    isProcessing = false
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp)
        ) {
            IconButton(
                onClick = {
                    HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                    onBackClick()
                },
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBackIos,
                    contentDescription = stringResource(R.string.back),
                    tint = colorScheme.onBackground,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = title,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onBackground,
                lineHeight = 38.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = subtitle,
                fontSize = 15.sp,
                color = colorScheme.onSurfaceVariant,
                lineHeight = 23.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            if (alreadyPending) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFD97706).copy(alpha = 0.12f))
                        .border(1.dp, Color(0xFFD97706).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.HourglassTop,
                        contentDescription = null,
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.deletion_request_already_pending),
                        fontSize = 13.sp,
                        color = colorScheme.onSurface,
                        lineHeight = 18.sp
                    )
                }
            } else {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 250) reason = it },
                    enabled = !isProcessing,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.deletion_reason_optional)) },
                    placeholder = { Text(stringResource(R.string.deletion_reason_placeholder)) },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colorScheme.onSurface,
                        unfocusedTextColor = colorScheme.onSurface,
                        unfocusedContainerColor = colorScheme.surface,
                        focusedContainerColor = colorScheme.surface,
                        unfocusedBorderColor = colorScheme.outlineVariant,
                        focusedBorderColor = colorScheme.secondary
                    )
                )
            }

            if (isProcessing) {
                Spacer(modifier = Modifier.height(16.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = colorScheme.secondary,
                    trackColor = colorScheme.outlineVariant,
                )
            }
        }

        Button(
            onClick = {
                HapticHelper.trigger(context, HapticHelper.Type.HEAVY)
                isProcessing = true
            },
            enabled = !isProcessing && !alreadyPending,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp)
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.error,
                disabledContainerColor = colorScheme.error.copy(alpha = 0.45f)
            ),
            shape = RoundedCornerShape(100.dp)
        ) {
            Text(
                text = if (alreadyPending) {
                    stringResource(R.string.request_already_submitted)
                } else {
                    stringResource(R.string.submit_deletion_request)
                },
                color = colorScheme.onError,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
