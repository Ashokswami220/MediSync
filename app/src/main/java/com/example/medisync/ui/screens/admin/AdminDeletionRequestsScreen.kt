package com.example.medisync.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medisync.R
import com.example.medisync.model.DeletionRequestStatus
import com.example.medisync.model.DeletionRequestType
import com.example.medisync.utils.GlobalToastManager
import com.example.medisync.utils.HapticHelper
import com.example.medisync.utils.PhoneNumberUtils
import com.example.medisync.utils.WhatsAppHelper
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DeletionFilter {
    PENDING, PROCESSED, ALL
}

@Composable
fun AdminDeletionRequestsScreen(
    onBackClick: () -> Unit,
    viewModel: AdminDeletionRequestsViewModel = koinViewModel()
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val items by viewModel.items.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val processingId by viewModel.processingId.collectAsState()

    var selectedFilter by remember { mutableStateOf(DeletionFilter.PENDING) }
    var approveTarget by remember { mutableStateOf<DeletionRequestUiItem?>(null) }
    var rejectTarget by remember { mutableStateOf<DeletionRequestUiItem?>(null) }
    var dialogNote by remember { mutableStateOf("") }

    val pendingCount = items.count { it.request.resolvedStatus() == DeletionRequestStatus.PENDING }
    val filteredItems = remember(items, selectedFilter) {
        when (selectedFilter) {
            DeletionFilter.PENDING -> items.filter {
                it.request.resolvedStatus() == DeletionRequestStatus.PENDING
            }
            DeletionFilter.PROCESSED -> items.filter {
                it.request.resolvedStatus() != DeletionRequestStatus.PENDING
            }
            DeletionFilter.ALL -> items
        }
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
                text = stringResource(R.string.deletion_requests),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            if (pendingCount > 0) {
                Box(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colorScheme.error)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.pending_count_badge, pendingCount),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onError
                    )
                }
            }
        }
        HorizontalDivider(color = colorScheme.outlineVariant)

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeletionFilterChip(
                label = stringResource(R.string.request_status_pending),
                selected = selectedFilter == DeletionFilter.PENDING,
                onClick = { selectedFilter = DeletionFilter.PENDING }
            )
            DeletionFilterChip(
                label = stringResource(R.string.filter_processed),
                selected = selectedFilter == DeletionFilter.PROCESSED,
                onClick = { selectedFilter = DeletionFilter.PROCESSED }
            )
            DeletionFilterChip(
                label = stringResource(R.string.filter_all),
                selected = selectedFilter == DeletionFilter.ALL,
                onClick = { selectedFilter = DeletionFilter.ALL }
            )
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colorScheme.secondary)
            }
        } else if (filteredItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.no_deletion_requests),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredItems, key = { it.request.id }) { item ->
                    AdminDeletionRequestCard(
                        item = item,
                        isProcessing = processingId == item.request.id,
                        anyProcessing = processingId != null,
                        onApproveClick = {
                            dialogNote = ""
                            approveTarget = item
                        },
                        onRejectClick = {
                            dialogNote = ""
                            rejectTarget = item
                        }
                    )
                }
            }
        }
    }

    // Approve & Delete Confirmation Dialog
    approveTarget?.let { target ->
        val isAccount = target.request.resolvedType() == DeletionRequestType.ACCOUNT
        AlertDialog(
            onDismissRequest = { approveTarget = null },
            title = {
                Text(
                    text = if (isAccount) {
                        stringResource(R.string.confirm_approve_account_deletion)
                    } else {
                        stringResource(R.string.confirm_approve_data_deletion)
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = if (isAccount) {
                            stringResource(
                                R.string.approve_account_deletion_desc,
                                target.request.userName.ifBlank { target.request.userPhone }
                            )
                        } else {
                            stringResource(
                                R.string.approve_data_deletion_desc,
                                target.request.userName.ifBlank { target.request.userPhone }
                            )
                        },
                        fontSize = 14.sp
                    )
                    if (target.pendingKhataBalance > 0.0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(
                                R.string.khata_due_warning_format,
                                WhatsAppHelper.formatRupees(target.pendingKhataBalance)
                            ),
                            color = colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = dialogNote,
                        onValueChange = { if (it.length <= 150) dialogNote = it },
                        label = { Text(stringResource(R.string.admin_note_optional)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val req = target.request
                        val note = dialogNote
                        approveTarget = null
                        HapticHelper.trigger(context, HapticHelper.Type.HEAVY)
                        viewModel.approveRequest(req, note) { success, msg ->
                            GlobalToastManager.showToast(
                                msg,
                                if (success) Icons.Default.CheckCircle else Icons.Default.Error
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.error)
                ) {
                    Text(
                        text = stringResource(R.string.approve_and_delete),
                        color = colorScheme.onError
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { approveTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Reject Confirmation Dialog
    rejectTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            title = {
                Text(
                    text = stringResource(R.string.reject_deletion_request),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.reject_deletion_request_desc),
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = dialogNote,
                        onValueChange = { if (it.length <= 150) dialogNote = it },
                        label = { Text(stringResource(R.string.admin_note_optional)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = target.request.id
                        val note = dialogNote
                        rejectTarget = null
                        HapticHelper.trigger(context, HapticHelper.Type.MEDIUM)
                        viewModel.rejectRequest(id, note) { success, msg ->
                            GlobalToastManager.showToast(
                                msg,
                                if (success) Icons.Default.CheckCircle else Icons.Default.Error
                            )
                        }
                    }
                ) {
                    Text(stringResource(R.string.reject))
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun DeletionFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) colorScheme.secondary else colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (selected) colorScheme.secondary else colorScheme.outlineVariant,
                shape = RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) colorScheme.onSecondary else colorScheme.onSurface
        )
    }
}

@Composable
private fun AdminDeletionRequestCard(
    item: DeletionRequestUiItem,
    isProcessing: Boolean,
    anyProcessing: Boolean,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val req = item.request
    val type = req.resolvedType()
    val status = req.resolvedStatus()

    val typeColor = if (type == DeletionRequestType.ACCOUNT) colorScheme.error else Color(0xFFD97706)
    val typeLabel = if (type == DeletionRequestType.ACCOUNT) {
        stringResource(R.string.badge_delete_account)
    } else {
        stringResource(R.string.badge_delete_data)
    }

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

    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colorScheme.surface)
            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(typeColor.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = typeLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = typeColor
                )
            }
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

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = req.userName.ifBlank { "Patient" },
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onSurface
        )
        Text(
            text = PhoneNumberUtils.formatForDisplay(req.userPhone.ifBlank { req.userUid }),
            fontSize = 14.sp,
            color = colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = dateFormatter.format(Date(req.requestedAt)),
            fontSize = 12.sp,
            color = colorScheme.onSurfaceVariant
        )

        if (req.reason.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "\"${req.reason}\"",
                fontSize = 13.sp,
                color = colorScheme.onSurface
            )
        }

        if (status == DeletionRequestStatus.PENDING && item.pendingKhataBalance > 0.0) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colorScheme.error.copy(alpha = 0.10f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        R.string.khata_due_warning_format,
                        WhatsAppHelper.formatRupees(item.pendingKhataBalance)
                    ),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.error
                )
            }
        }

        if (req.adminNote.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.admin_note_format, req.adminNote),
                fontSize = 12.sp,
                color = colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }

        if (status == DeletionRequestStatus.PENDING) {
            Spacer(modifier = Modifier.height(14.dp))
            if (isProcessing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = colorScheme.secondary
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRejectClick,
                        enabled = !anyProcessing,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = stringResource(R.string.reject),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                    Button(
                        onClick = onApproveClick,
                        enabled = !anyProcessing,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = colorScheme.error)
                    ) {
                        Text(
                            text = stringResource(R.string.approve_and_delete),
                            color = colorScheme.onError,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        } else if (req.reviewedAt > 0L) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.reviewed_at_format, dateFormatter.format(Date(req.reviewedAt))),
                fontSize = 11.sp,
                color = colorScheme.onSurfaceVariant
            )
        }
    }
}
