package com.example.medisync.ui.components.sheets

import android.content.Context
import android.provider.ContactsContract
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medisync.R
import com.example.medisync.model.UserProfile
import com.example.medisync.ui.components.UserAvatar
import com.example.medisync.utils.HapticHelper
import com.example.medisync.utils.PhoneNumberUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SelectedPhoneContact(
    val firstName: String,
    val lastName: String,
    val phoneE164: String
) {
    val fullName: String
        get() = "$firstName $lastName".trim().ifBlank { PhoneNumberUtils.formatForDisplay(phoneE164) }
}

suspend fun loadDevicePhoneContacts(context: Context): List<SelectedPhoneContact> =
    withContext(Dispatchers.IO) {
        val uniqueByPhone = LinkedHashMap<String, SelectedPhoneContact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val rawNumber = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                    val e164 = PhoneNumberUtils.normalizeToE164(rawNumber) ?: continue
                    if (uniqueByPhone.containsKey(e164)) continue

                    val rawName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val parts = rawName.split(Regex("\\s+"), limit = 2)
                    val first = parts.getOrNull(0).orEmpty().ifBlank {
                        PhoneNumberUtils.extractTenDigits(e164)
                    }
                    val last = parts.getOrNull(1).orEmpty()

                    uniqueByPhone[e164] = SelectedPhoneContact(
                        firstName = first,
                        lastName = last,
                        phoneE164 = e164
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        uniqueByPhone.values.sortedBy { it.fullName.lowercase() }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiContactPickerSheet(
    alreadyAddedPhones: Set<String>,
    isSaving: Boolean,
    title: String = stringResource(R.string.select_contacts),
    alreadyAddedLabel: String = stringResource(R.string.already_added),
    onDismiss: () -> Unit,
    onConfirm: (List<SelectedPhoneContact>) -> Unit
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var allContacts by remember { mutableStateOf<List<SelectedPhoneContact>>(emptyList()) }
    var isLoadingContacts by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    val selectedPhones = remember { mutableStateListOf<String>() }

    LaunchedEffect(Unit) {
        isLoadingContacts = true
        allContacts = loadDevicePhoneContacts(context)
        isLoadingContacts = false
    }

    val filteredContacts = remember(allContacts, searchQuery) {
        if (searchQuery.isBlank()) allContacts
        else allContacts.filter {
            it.fullName.contains(searchQuery, ignoreCase = true) ||
                it.phoneE164.contains(searchQuery, ignoreCase = true)
        }
    }

    val selectableFiltered = remember(filteredContacts, alreadyAddedPhones) {
        filteredContacts.filter { it.phoneE164 !in alreadyAddedPhones }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colorScheme.background,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onBackground
                    )
                    Text(
                        text = if (selectedPhones.isEmpty()) {
                            stringResource(R.string.tap_contacts_to_select_multiple)
                        } else {
                            stringResource(R.string.selected_count_format, selectedPhones.size)
                        },
                        fontSize = 13.sp,
                        color = if (selectedPhones.isEmpty()) colorScheme.onSurfaceVariant
                        else colorScheme.secondary,
                        fontWeight = if (selectedPhones.isEmpty()) FontWeight.Normal else FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Search box
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.search_contacts_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear))
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colorScheme.secondary,
                    unfocusedBorderColor = colorScheme.outlineVariant,
                    focusedContainerColor = colorScheme.surface,
                    unfocusedContainerColor = colorScheme.surface
                )
            )

            // Select All / Clear action bar
            if (!isLoadingContacts && selectableFiltered.isNotEmpty()) {
                val allFilteredSelected = selectableFiltered.all { it.phoneE164 in selectedPhones }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${filteredContacts.size} contacts",
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                    Row {
                        if (selectedPhones.isNotEmpty()) {
                            TextButton(onClick = { selectedPhones.clear() }) {
                                Text(
                                    text = stringResource(R.string.clear),
                                    color = colorScheme.error,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                if (allFilteredSelected) {
                                    selectableFiltered.forEach { selectedPhones.remove(it.phoneE164) }
                                } else {
                                    selectableFiltered.forEach { contact ->
                                        if (contact.phoneE164 !in selectedPhones) {
                                            selectedPhones.add(contact.phoneE164)
                                        }
                                    }
                                }
                            }
                        ) {
                            Text(
                                text = if (allFilteredSelected) stringResource(R.string.deselect_all)
                                else stringResource(R.string.select_all),
                                color = colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Contacts List
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (isLoadingContacts) {
                    Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colorScheme.secondary)
                    }
                } else if (filteredContacts.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.no_contacts_found),
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        items(filteredContacts, key = { it.phoneE164 }) { contact ->
                            val isAlreadyAdded = contact.phoneE164 in alreadyAddedPhones
                            val isSelected = contact.phoneE164 in selectedPhones

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (isAlreadyAdded) 0.55f else 1f)
                                    .clickable(enabled = !isAlreadyAdded && !isSaving) {
                                        HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                                        if (isSelected) selectedPhones.remove(contact.phoneE164)
                                        else selectedPhones.add(contact.phoneE164)
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) colorScheme.secondary
                                            else colorScheme.secondary.copy(alpha = 0.14f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Text(
                                            text = contact.firstName.firstOrNull()?.uppercase() ?: "#",
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.secondary,
                                            fontSize = 16.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.fullName,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = PhoneNumberUtils.formatForDisplay(contact.phoneE164),
                                        fontSize = 12.sp,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }

                                if (isAlreadyAdded) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colorScheme.surfaceVariant)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = alreadyAddedLabel,
                                            fontSize = 11.sp,
                                            color = colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                } else {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            if (checked) {
                                                if (contact.phoneE164 !in selectedPhones) {
                                                    selectedPhones.add(contact.phoneE164)
                                                }
                                            } else {
                                                selectedPhones.remove(contact.phoneE164)
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = colorScheme.secondary
                                        )
                                    )
                                }
                            }
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Confirm Button
            Button(
                onClick = {
                    val chosen = allContacts.filter { it.phoneE164 in selectedPhones }
                    if (chosen.isNotEmpty()) {
                        onConfirm(chosen)
                    }
                },
                enabled = !isSaving && selectedPhones.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Text(
                        text = if (selectedPhones.isEmpty()) {
                            stringResource(R.string.select_contacts)
                        } else {
                            stringResource(R.string.add_selected_count, selectedPhones.size)
                        },
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiPatientSelectionSheet(
    patients: List<UserProfile>,
    alreadyInKhataUids: Set<String>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (List<UserProfile>) -> Unit
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var searchQuery by remember { mutableStateOf("") }
    val selectedUids = remember { mutableStateListOf<String>() }

    // Show patients NOT yet in Khata first, then already-added patients
    val sortedFiltered = remember(patients, alreadyInKhataUids, searchQuery) {
        patients
            .filter { user ->
                if (searchQuery.isBlank()) true
                else {
                    val fullName = "${user.firstName} ${user.lastName}".trim()
                    fullName.contains(searchQuery, ignoreCase = true) ||
                        user.phoneNumber.contains(searchQuery, ignoreCase = true)
                }
            }
            .sortedWith(
                compareBy<UserProfile> { it.uid in alreadyInKhataUids }
                    .thenBy { "${it.firstName} ${it.lastName}".trim().lowercase() }
            )
    }

    val selectableFiltered = remember(sortedFiltered, alreadyInKhataUids) {
        sortedFiltered.filter { it.uid !in alreadyInKhataUids }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colorScheme.background,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.select_existing_patients),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onBackground
                    )
                    Text(
                        text = if (selectedUids.isEmpty()) {
                            stringResource(R.string.tap_patients_to_select_multiple)
                        } else {
                            stringResource(R.string.selected_count_format, selectedUids.size)
                        },
                        fontSize = 13.sp,
                        color = if (selectedUids.isEmpty()) colorScheme.onSurfaceVariant
                        else colorScheme.secondary,
                        fontWeight = if (selectedUids.isEmpty()) FontWeight.Normal else FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.search_users)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear))
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colorScheme.secondary,
                    unfocusedBorderColor = colorScheme.outlineVariant,
                    focusedContainerColor = colorScheme.surface,
                    unfocusedContainerColor = colorScheme.surface
                )
            )

            if (selectableFiltered.isNotEmpty()) {
                val allFilteredSelected = selectableFiltered.all { it.uid in selectedUids }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectableFiltered.size} available",
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariant
                    )
                    Row {
                        if (selectedUids.isNotEmpty()) {
                            TextButton(onClick = { selectedUids.clear() }) {
                                Text(
                                    text = stringResource(R.string.clear),
                                    color = colorScheme.error,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                if (allFilteredSelected) {
                                    selectableFiltered.forEach { selectedUids.remove(it.uid) }
                                } else {
                                    selectableFiltered.forEach { user ->
                                        if (user.uid !in selectedUids) selectedUids.add(user.uid)
                                    }
                                }
                            }
                        ) {
                            Text(
                                text = if (allFilteredSelected) stringResource(R.string.deselect_all)
                                else stringResource(R.string.select_all),
                                color = colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (sortedFiltered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.no_users_found),
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        items(sortedFiltered, key = { it.uid }) { user ->
                            val alreadyInKhata = user.uid in alreadyInKhataUids
                            val isSelected = user.uid in selectedUids
                            val fullName = "${user.firstName} ${user.lastName}".trim().ifBlank { "User" }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (alreadyInKhata) 0.55f else 1f)
                                    .clickable(enabled = !alreadyInKhata && !isSaving) {
                                        HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                                        if (isSelected) selectedUids.remove(user.uid)
                                        else selectedUids.add(user.uid)
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (user.isPlaceholder) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(colorScheme.secondary.copy(0.18f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PersonAdd,
                                            contentDescription = null,
                                            tint = colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                } else {
                                    UserAvatar(
                                        avatarUrl = user.avatarUrl,
                                        size = 40.dp,
                                        borderWidth = 0.dp
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fullName,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (user.phoneNumber.isNotBlank()) {
                                        Text(
                                            text = PhoneNumberUtils.formatForDisplay(user.phoneNumber),
                                            fontSize = 12.sp,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (alreadyInKhata) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colorScheme.surfaceVariant)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.already_in_khata),
                                            fontSize = 11.sp,
                                            color = colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                } else {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            if (checked) {
                                                if (user.uid !in selectedUids) selectedUids.add(user.uid)
                                            } else {
                                                selectedUids.remove(user.uid)
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = colorScheme.secondary
                                        )
                                    )
                                }
                            }
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    val chosen = patients.filter { it.uid in selectedUids }
                    if (chosen.isNotEmpty()) {
                        onConfirm(chosen)
                    }
                },
                enabled = !isSaving && selectedUids.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Text(
                        text = if (selectedUids.isEmpty()) {
                            stringResource(R.string.select_existing_patients)
                        } else {
                            stringResource(R.string.add_selected_to_khata_count, selectedUids.size)
                        },
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
