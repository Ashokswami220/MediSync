@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.example.medisync.ui.screens.admin.khata

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.medisync.R
import com.example.medisync.model.UserProfile
import com.example.medisync.ui.components.TopBar
import com.example.medisync.ui.components.UserAvatar
import com.example.medisync.ui.components.sheets.CreateUserBottomSheet
import com.example.medisync.ui.components.sheets.MultiContactPickerSheet
import com.example.medisync.ui.components.sheets.MultiPatientSelectionSheet
import com.example.medisync.utils.GlobalToastManager
import com.example.medisync.utils.HapticHelper
import com.example.medisync.utils.PhoneNumberUtils
import com.example.medisync.utils.WhatsAppHelper
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class KhataFilter(val labelRes: Int) {
    ACTIVE(R.string.khata_filter_active),
    PENDING(R.string.khata_filter_pending),
    SETTLED(R.string.khata_filter_settled),
    ALL(R.string.khata_filter_all)
}

@Composable
fun AdminKhataScreen(
    onNavigateToKhataDetail: (String) -> Unit,
    viewModel: AdminKhataViewModel = koinViewModel()
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    val allPatients by viewModel.allPatients.collectAsState()
    val totalPendingDue by viewModel.totalPendingDue.collectAsState()
    val totalCollected by viewModel.totalCollected.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isCreatingCustomer by viewModel.isCreatingCustomer.collectAsState()

    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(KhataFilter.ACTIVE) }

    var showAddChoiceSheet by remember { mutableStateOf(false) }
    var showMultiContactSheet by remember { mutableStateOf(false) }
    var showCreateCustomerSheet by remember { mutableStateOf(false) }
    var showExistingPatientsSheet by remember { mutableStateOf(false) }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showMultiContactSheet = true
        } else {
            GlobalToastManager.showToast("Contacts permission denied. You can still add manually.")
            showCreateCustomerSheet = true
        }
    }

    if (isSearchActive) {
        BackHandler {
            isSearchActive = false
            searchQuery = ""
        }
    }

    val activeKhataPatients = remember(allPatients) {
        allPatients.filter {
            it.khata.hasKhataActivity || it.khata.currentBalance != 0.0 || it.khata.lastTransactionAt > 0L
        }
    }

    val alreadyInKhataUids = remember(activeKhataPatients) {
        activeKhataPatients.map { it.uid }.toSet()
    }

    val alreadyInKhataPhones = remember(activeKhataPatients) {
        activeKhataPatients.mapNotNull { PhoneNumberUtils.normalizeToE164(it.phoneNumber) }.toSet()
    }

    val filteredCustomers = remember(allPatients, activeKhataPatients, selectedFilter, searchQuery) {
        var list = when (selectedFilter) {
            KhataFilter.ACTIVE -> activeKhataPatients
            KhataFilter.PENDING -> allPatients.filter { it.khata.currentBalance > 0.0 }
                .sortedByDescending { it.khata.currentBalance }
            KhataFilter.SETTLED -> activeKhataPatients.filter { it.khata.currentBalance <= 0.0 }
            KhataFilter.ALL -> allPatients
        }

        if (searchQuery.isNotBlank()) {
            list = list.filter { user ->
                val fullName = "${user.firstName} ${user.lastName}".trim()
                fullName.contains(searchQuery, ignoreCase = true) ||
                    user.phoneNumber.contains(searchQuery, ignoreCase = true)
            }
        }
        list
    }

    val dateFormatter = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colorScheme.background)
        ) {
            TopBar(
                title = stringResource(R.string.khata),
                showName = false,
                isSearchActive = isSearchActive,
                searchQuery = searchQuery,
                onSearchActiveChange = { isSearchActive = it },
                onSearchQueryChange = { searchQuery = it }
            )

            if (!isSearchActive) {
                HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
            }

            // Summary Totals Card
            KhataOverviewSummaryCard(
                totalPendingDue = totalPendingDue,
                totalCollected = totalCollected,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )

            // Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                items(KhataFilter.entries) { filter ->
                    val isSelected = selectedFilter == filter
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                            selectedFilter = filter
                        },
                        label = {
                            Text(
                                text = stringResource(filter.labelRes),
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colorScheme.secondary.copy(alpha = 0.18f),
                            selectedLabelColor = colorScheme.secondary
                        )
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = colorScheme.outlineVariant)

            if (isLoading && allPatients.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingIndicator(
                        color = colorScheme.secondary,
                        polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons
                    )
                }
            } else if (filteredCustomers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = colorScheme.outlineVariant,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.no_khata_customers_yet),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.tap_plus_to_add_khata_customer),
                            fontSize = 13.sp,
                            color = colorScheme.outline
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 110.dp)
                ) {
                    items(filteredCustomers, key = { it.uid }) { customer ->
                        KhataCustomerRow(
                            customer = customer,
                            dateFormatter = dateFormatter,
                            onClick = {
                                HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                                onNavigateToKhataDetail(customer.uid)
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 82.dp, end = 16.dp),
                            thickness = 0.5.dp,
                            color = colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }

        // Floating Action Button to add customers to Khata
        FloatingActionButton(
            onClick = {
                HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                showAddChoiceSheet = true
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .padding(bottom = 90.dp),
            shape = CircleShape,
            containerColor = colorScheme.secondary,
            contentColor = colorScheme.onSecondary
        ) {
            Icon(
                imageVector = Icons.Default.PersonAdd,
                contentDescription = stringResource(R.string.add_khata_customer)
            )
        }
    }

    // Choice Sheet: Multi-select Contacts | Multi-select Existing Patients | Manual Entry
    if (showAddChoiceSheet) {
        val choiceSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAddChoiceSheet = false },
            sheetState = choiceSheetState,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = colorScheme.background,
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.add_khata_customer),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onBackground
                    )
                    IconButton(onClick = { showAddChoiceSheet = false }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Option 1: Multi-select from Phone Contacts
                KhataAddOptionRow(
                    icon = Icons.Default.Contacts,
                    iconTint = colorScheme.secondary,
                    title = stringResource(R.string.import_multiple_from_contacts),
                    subtitle = stringResource(R.string.new_customer_unified_hint),
                    onClick = {
                        showAddChoiceSheet = false
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_CONTACTS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            showMultiContactSheet = true
                        } else {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Option 2: Multi-select Existing MediSync Patients
                KhataAddOptionRow(
                    icon = Icons.Default.People,
                    iconTint = colorScheme.primary,
                    title = stringResource(R.string.select_existing_patients),
                    subtitle = stringResource(R.string.select_existing_patient_hint),
                    onClick = {
                        showAddChoiceSheet = false
                        showExistingPatientsSheet = true
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Option 3: Manual Single Entry
                KhataAddOptionRow(
                    icon = Icons.Default.Edit,
                    iconTint = colorScheme.tertiary,
                    title = stringResource(R.string.enter_manually),
                    subtitle = stringResource(R.string.enter_manually_hint),
                    onClick = {
                        showAddChoiceSheet = false
                        showCreateCustomerSheet = true
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Multi-Select Phone Contacts Sheet
    if (showMultiContactSheet) {
        MultiContactPickerSheet(
            alreadyAddedPhones = alreadyInKhataPhones,
            isSaving = isCreatingCustomer,
            title = stringResource(R.string.import_multiple_from_contacts),
            alreadyAddedLabel = stringResource(R.string.already_in_khata),
            onDismiss = { showMultiContactSheet = false },
            onConfirm = { contacts ->
                viewModel.addMultipleContactsForKhata(contacts) { success, msg ->
                    GlobalToastManager.showToast(message = msg)
                    if (success) {
                        showMultiContactSheet = false
                    }
                }
            }
        )
    }

    // Multi-Select Existing Patients Sheet
    if (showExistingPatientsSheet) {
        MultiPatientSelectionSheet(
            patients = allPatients,
            alreadyInKhataUids = alreadyInKhataUids,
            isSaving = isCreatingCustomer,
            onDismiss = { showExistingPatientsSheet = false },
            onConfirm = { chosenPatients ->
                viewModel.activateExistingPatients(chosenPatients) { success, msg ->
                    GlobalToastManager.showToast(message = msg)
                    if (success) {
                        showExistingPatientsSheet = false
                        if (chosenPatients.size == 1) {
                            onNavigateToKhataDetail(chosenPatients.first().uid)
                        }
                    }
                }
            }
        )
    }

    // Manual Entry Sheet (also supports multi-contact picking inside!)
    if (showCreateCustomerSheet) {
        CreateUserBottomSheet(
            title = stringResource(R.string.add_khata_customer),
            submitButtonText = stringResource(R.string.add_customer),
            alreadyAddedPhones = alreadyInKhataPhones,
            onDismiss = { showCreateCustomerSheet = false },
            onCreate = { firstName, lastName, phoneE164 ->
                viewModel.addOrOpenCustomerForKhata(firstName, lastName, phoneE164) { uid, msg ->
                    GlobalToastManager.showToast(message = msg)
                    if (uid != null) {
                        showCreateCustomerSheet = false
                        onNavigateToKhataDetail(uid)
                    }
                }
            },
            onCreateMultiple = { contacts ->
                viewModel.addMultipleContactsForKhata(contacts) { success, msg ->
                    GlobalToastManager.showToast(message = msg)
                    if (success) {
                        showCreateCustomerSheet = false
                    }
                }
            },
            isLoading = isCreatingCustomer
        )
    }
}

@Composable
private fun KhataAddOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colorScheme.surface)
            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun KhataOverviewSummaryCard(
    totalPendingDue: Double,
    totalCollected: Double,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colorScheme.surface)
            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(vertical = 16.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.you_will_get),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = WhatsAppHelper.formatRupees(totalPendingDue),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.error
            )
        }

        Box(
            modifier = Modifier
                .width(1.dp)
                .height(40.dp)
                .background(colorScheme.outlineVariant)
        )

        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.total_received),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = WhatsAppHelper.formatRupees(totalCollected),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1B873F)
            )
        }
    }
}

@Composable
private fun KhataCustomerRow(
    customer: UserProfile,
    dateFormatter: SimpleDateFormat,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val fullName = "${customer.firstName} ${customer.lastName}".trim().ifBlank { "Customer" }
    val balance = customer.khata.currentBalance
    val balanceColor = when {
        balance > 0.0 -> colorScheme.error
        balance < 0.0 -> colorScheme.secondary
        else -> Color(0xFF1B873F)
    }
    val balanceLabel = when {
        balance > 0.0 -> stringResource(R.string.khata_due_short)
        balance < 0.0 -> stringResource(R.string.khata_advance)
        else -> stringResource(R.string.khata_settled)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (customer.isPlaceholder) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(colorScheme.secondary.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PersonAdd,
                    contentDescription = "Pre-Registered Customer",
                    tint = colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            UserAvatar(
                avatarUrl = customer.avatarUrl,
                size = 48.dp,
                borderWidth = 0.dp
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = fullName,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val subtitle = if (customer.khata.lastTransactionAt > 0L) {
                "${PhoneNumberUtils.formatForDisplay(customer.phoneNumber)} • ${
                    dateFormatter.format(Date(customer.khata.lastTransactionAt))
                }"
            } else {
                PhoneNumberUtils.formatForDisplay(customer.phoneNumber)
            }
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = WhatsAppHelper.formatRupees(balance),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = balanceColor
            )
            Text(
                text = balanceLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = balanceColor
            )
        }
    }
}
