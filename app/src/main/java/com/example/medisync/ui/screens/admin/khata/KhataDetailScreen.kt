@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.example.medisync.ui.screens.admin.khata

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MedicalInformation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.example.medisync.R
import com.example.medisync.data.SettingsManager
import com.example.medisync.model.KhataEntry
import com.example.medisync.model.KhataEntryType
import com.example.medisync.ui.screens.common.ConfigViewModel
import com.example.medisync.utils.GlobalToastManager
import com.example.medisync.utils.HapticHelper
import com.example.medisync.utils.PhoneNumberUtils
import com.example.medisync.utils.WhatsAppHelper
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun KhataDetailScreen(
    userUid: String,
    onBackClick: () -> Unit,
    onNavigateToUserReports: (String) -> Unit,
    viewModel: KhataDetailViewModel = koinViewModel()
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val settingsManager = koinInject<SettingsManager>()
    val currentLanguage by settingsManager.languageFlow.collectAsState(initial = "English")
    val isHindi = currentLanguage == "Hindi"
    val configViewModel: ConfigViewModel = koinViewModel()
    val appConfig by configViewModel.appConfig.collectAsState()
    val shareAppUrl = appConfig.resolvedShareAppUrl()

    LaunchedEffect(userUid) {
        viewModel.loadCustomer(userUid)
    }

    val customer by viewModel.customer.collectAsState()
    val entries by viewModel.entries.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()

    var activeEntrySheetType by remember { mutableStateOf<KhataEntryType?>(null) }
    var entryToDelete by remember { mutableStateOf<KhataEntry?>(null) }

    val fullName = customer?.let { "${it.firstName} ${it.lastName}".trim() }
        ?.ifBlank { "Customer" } ?: "Khata"
    val phoneNumber = customer?.phoneNumber.orEmpty()
    val khataSummary = customer?.khata

    val dateTimeFormatter = remember {
        SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault())
    }

    Scaffold(
        containerColor = colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = fullName,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = colorScheme.onBackground
                            )
                            if (phoneNumber.isNotBlank()) {
                                Text(
                                    text = PhoneNumberUtils.formatForDisplay(phoneNumber),
                                    fontSize = 12.sp,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                                onBackClick()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowBackIosNew,
                                contentDescription = stringResource(R.string.back),
                                tint = colorScheme.onBackground
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                                onNavigateToUserReports(userUid)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.MedicalInformation,
                                contentDescription = stringResource(R.string.reports),
                                tint = colorScheme.secondary
                            )
                        }
                        IconButton(
                            onClick = {
                                HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                                if (phoneNumber.isNotBlank()) {
                                    context.startActivity(
                                        Intent(Intent.ACTION_DIAL, "tel:$phoneNumber".toUri())
                                    )
                                } else {
                                    GlobalToastManager.showToast("No phone number available")
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Call,
                                contentDescription = stringResource(R.string.call),
                                tint = colorScheme.onBackground
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colorScheme.background
                    )
                )
                HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
            }
        },
        bottomBar = {
            Surface(
                color = colorScheme.surface,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                            activeEntrySheetType = KhataEntryType.DEBIT
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colorScheme.error)
                    ) {
                        Text(
                            text = stringResource(R.string.you_gave_debt),
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = {
                            HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                            activeEntrySheetType = KhataEntryType.CREDIT
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B873F))
                    ) {
                        Text(
                            text = stringResource(R.string.you_got_received),
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (khataSummary != null) {
                val balance = khataSummary.currentBalance
                val balanceColor = when {
                    balance > 0.0 -> colorScheme.error
                    balance < 0.0 -> colorScheme.secondary
                    else -> Color(0xFF1B873F)
                }
                val balanceStatus = when {
                    balance > 0.0 -> stringResource(R.string.khata_pending_due)
                    balance < 0.0 -> stringResource(R.string.khata_advance)
                    else -> stringResource(R.string.khata_settled)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colorScheme.surface)
                        .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.net_balance),
                                fontSize = 12.sp,
                                color = colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = balanceStatus,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = balanceColor
                            )
                        }
                        Text(
                            text = WhatsAppHelper.formatRupees(balance),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = balanceColor
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.total_debt_given),
                                fontSize = 11.sp,
                                color = colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = WhatsAppHelper.formatRupees(khataSummary.totalDebit),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.error
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = stringResource(R.string.total_received),
                                fontSize = 11.sp,
                                color = colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = WhatsAppHelper.formatRupees(khataSummary.totalCredit),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1B873F)
                            )
                        }
                    }

                    if (balance > 0.0 && phoneNumber.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                                val msg = WhatsAppHelper.buildReminderMessage(
                                    customerName = fullName,
                                    pendingAmount = balance,
                                    isHindi = isHindi,
                                    appUrl = shareAppUrl
                                )
                                WhatsAppHelper.openWhatsAppChat(context, phoneNumber, msg)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF25D366)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color(0xFF1B873F)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.send_whatsapp_reminder),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            if (isLoading && entries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingIndicator(
                        color = colorScheme.secondary,
                        polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons
                    )
                }
            } else if (entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.no_khata_entries_yet),
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 15.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(entries, key = { "${it.ownerUid}_${it.id}" }) { entry ->
                        KhataEntryCard(
                            entry = entry,
                            formattedTime = dateTimeFormatter.format(Date(entry.timestamp)),
                            onShareWhatsApp = {
                                if (phoneNumber.isNotBlank()) {
                                    val msg = WhatsAppHelper.buildEntryMessage(
                                        customerName = fullName,
                                        entryType = entry.resolvedType(),
                                        amount = entry.amount,
                                        note = entry.note,
                                        paymentMode = entry.paymentMode,
                                        newBalance = khataSummary?.currentBalance ?: entry.balanceAfter,
                                        isHindi = isHindi,
                                        appUrl = shareAppUrl
                                    )
                                    WhatsAppHelper.openWhatsAppChat(context, phoneNumber, msg)
                                }
                            },
                            onDeleteClick = { entryToDelete = entry }
                        )
                    }
                }
            }
        }
    }

    if (activeEntrySheetType != null) {
        val type = activeEntrySheetType!!
        AddKhataEntryBottomSheet(
            entryType = type,
            customerName = fullName,
            isSaving = isSaving,
            onDismiss = { activeEntrySheetType = null },
            onSave = { amount, note, paymentMode, sendWhatsApp ->
                viewModel.addEntry(type, amount, note, paymentMode) { success, msg, savedEntry ->
                    GlobalToastManager.showToast(message = msg)
                    if (success) {
                        activeEntrySheetType = null
                        if (sendWhatsApp && phoneNumber.isNotBlank() && savedEntry != null) {
                            val waMsg = WhatsAppHelper.buildEntryMessage(
                                customerName = fullName,
                                entryType = type,
                                amount = savedEntry.amount,
                                note = savedEntry.note,
                                paymentMode = savedEntry.paymentMode,
                                newBalance = savedEntry.balanceAfter,
                                isHindi = isHindi,
                                appUrl = shareAppUrl
                            )
                            WhatsAppHelper.openWhatsAppChat(context, phoneNumber, waMsg)
                        }
                    }
                }
            }
        )
    }

    if (entryToDelete != null) {
        val target = entryToDelete!!
        AlertDialog(
            onDismissRequest = { entryToDelete = null },
            title = { Text(stringResource(R.string.delete_khata_entry)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.delete_khata_entry_confirm,
                        WhatsAppHelper.formatRupees(target.amount)
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteEntry(target) { _, msg ->
                            GlobalToastManager.showToast(message = msg)
                            entryToDelete = null
                        }
                    }
                ) {
                    Text(stringResource(R.string.delete), color = colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { entryToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun KhataEntryCard(
    entry: KhataEntry,
    formattedTime: String,
    onShareWhatsApp: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDebit = entry.resolvedType() == KhataEntryType.DEBIT
    val accentColor = if (isDebit) colorScheme.error else Color(0xFF1B873F)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(accentColor.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isDebit) stringResource(R.string.khata_debt_badge)
                            else stringResource(R.string.khata_received_badge),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    }
                    if (entry.paymentMode.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colorScheme.surfaceVariant)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = entry.paymentMode,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (entry.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = entry.note,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formattedTime,
                    fontSize = 11.sp,
                    color = colorScheme.onSurfaceVariant
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = (if (isDebit) "+ " else "- ") + WhatsAppHelper.formatRupees(entry.amount),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Text(
                    text = "Bal: ${WhatsAppHelper.formatRupees(entry.balanceAfter)}",
                    fontSize = 11.sp,
                    color = colorScheme.onSurfaceVariant
                )
                Row {
                    IconButton(
                        onClick = onShareWhatsApp,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share on WhatsApp",
                            tint = Color(0xFF1B873F),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete),
                            tint = colorScheme.outline,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
