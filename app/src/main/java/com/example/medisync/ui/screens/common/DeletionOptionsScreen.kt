package com.example.medisync.ui.screens.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medisync.R
import com.example.medisync.model.DeletionRequest
import com.example.medisync.model.DeletionRequestStatus
import com.example.medisync.model.DeletionRequestType
import com.example.medisync.utils.GlobalToastManager
import com.example.medisync.utils.HapticHelper
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DeletionOptionsScreen(
    onBackClick: () -> Unit,
    onSelectMode: (DeleteActionMode) -> Unit,
    profileViewModel: ProfileViewModel = koinViewModel()
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val requests by profileViewModel.userDeletionRequests.collectAsState()
    var cancellingId by remember { mutableStateOf<String?>(null) }

    val hasPendingData = requests.any {
        it.resolvedStatus() == DeletionRequestStatus.PENDING &&
            it.resolvedType() == DeletionRequestType.DATA
    }
    val hasPendingAccount = requests.any {
        it.resolvedStatus() == DeletionRequestStatus.PENDING &&
            it.resolvedType() == DeletionRequestType.ACCOUNT
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                    onBackClick()
                }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBackIos,
                    contentDescription = stringResource(R.string.back),
                    tint = colorScheme.onBackground,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = stringResource(R.string.data_account_deletion),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onBackground
            )
        }
        HorizontalDivider(color = colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.choose_deletion_request_type),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.deletion_request_timeline_note),
                fontSize = 14.sp,
                color = colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Two cards side-by-side in one Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DeletionOptionCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    icon = Icons.Default.DeleteSweep,
                    iconTint = Color(0xFFD97706),
                    title = stringResource(R.string.delete_my_data),
                    subtitle = stringResource(R.string.delete_my_data_card_desc),
                    isPending = hasPendingData,
                    onClick = {
                        HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                        onSelectMode(DeleteActionMode.DATA)
                    }
                )

                DeletionOptionCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    icon = Icons.Default.PersonRemove,
                    iconTint = colorScheme.error,
                    title = stringResource(R.string.delete_my_account),
                    subtitle = stringResource(R.string.delete_my_account_card_desc),
                    isPending = hasPendingAccount,
                    onClick = {
                        HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                        onSelectMode(DeleteActionMode.ACCOUNT)
                    }
                )
            }

            if (requests.isNotEmpty()) {
                Spacer(modifier = Modifier.height(28.dp))
                Text(
                    text = stringResource(R.string.your_deletion_requests),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(bottom = 10.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    requests.forEach { req ->
                        UserDeletionRequestStatusCard(
                            request = req,
                            isCancelling = cancellingId == req.id,
                            onCancelClick = {
                                HapticHelper.trigger(context, HapticHelper.Type.MEDIUM)
                                cancellingId = req.id
                                profileViewModel.cancelDeletionRequest(req.id) { success, msg ->
                                    cancellingId = null
                                    GlobalToastManager.showToast(
                                        msg,
                                        if (success) Icons.Default.CheckCircle else Icons.Default.Error
                                    )
                                }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun DeletionOptionCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    isPending: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (isPending) iconTint.copy(alpha = 0.6f) else colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 17.sp
            )
        }

        if (isPending) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(iconTint.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.HourglassTop,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.request_status_pending),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = iconTint
                )
            }
        }
    }
}

@Composable
private fun UserDeletionRequestStatusCard(
    request: DeletionRequest,
    isCancelling: Boolean,
    onCancelClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val status = request.resolvedStatus()
    val type = request.resolvedType()

    val statusColor = when (status) {
        DeletionRequestStatus.PENDING -> Color(0xFFD97706)
        DeletionRequestStatus.APPROVED -> Color(0xFF1B873F)
        DeletionRequestStatus.REJECTED -> colorScheme.error
    }
    val statusLabel = when (status) {
        DeletionRequestStatus.PENDING -> stringResource(R.string.request_status_pending)
        DeletionRequestStatus.APPROVED -> stringResource(R.string.request_status_approved)
        DeletionRequestStatus.REJECTED -> stringResource(R.string.request_status_rejected)
    }
    val typeTitle = when (type) {
        DeletionRequestType.DATA -> stringResource(R.string.delete_my_data)
        DeletionRequestType.ACCOUNT -> stringResource(R.string.delete_my_account)
    }

    val formattedDate = remember(request.requestedAt) {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(request.requestedAt))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colorScheme.surface)
            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = typeTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(statusColor.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = statusLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = formattedDate,
            fontSize = 12.sp,
            color = colorScheme.onSurfaceVariant
        )

        if (request.reason.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = request.reason,
                fontSize = 13.sp,
                color = colorScheme.onSurface
            )
        }

        if (request.adminNote.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.admin_note_format, request.adminNote),
                fontSize = 12.sp,
                color = colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }

        if (status == DeletionRequestStatus.PENDING) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onCancelClick,
                enabled = !isCancelling,
                modifier = Modifier.height(36.dp),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.error)
            ) {
                Text(
                    text = if (isCancelling) stringResource(R.string.cancelling) else stringResource(R.string.cancel_request),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
