package com.example.medisync.ui.screens.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.example.medisync.R
import com.example.medisync.data.SettingsManager
import com.example.medisync.data.local.ContactConfig
import com.example.medisync.model.UserRole
import com.example.medisync.repo.AuthRepository
import com.example.medisync.ui.components.AdConfig.richAdId
import com.example.medisync.ui.components.RichNativeAd
import com.example.medisync.ui.components.TopBar
import com.example.medisync.ui.components.UserAvatar
import com.example.medisync.ui.components.sheets.AppearanceBottomSheet
import com.example.medisync.ui.components.sheets.LanguageBottomSheet
import com.example.medisync.ui.theme.LocalAppearance
import com.example.medisync.utils.GlobalToastManager
import com.example.medisync.utils.HapticHelper
import com.example.medisync.utils.PhoneNumberUtils
import com.example.medisync.utils.WhatsAppHelper
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun SettingsScreen(
    currentRole: UserRole = UserRole.USER,
    onNavigateToEditProfile: () -> Unit = {},
    onNavigateToEditContacts: () -> Unit = {},
    onNavigateToAboutUs: () -> Unit,
    onNavigateToDeleteAction: (DeleteActionMode) -> Unit,
    onNavigateToLogin: () -> Unit,
    onSignOut: () -> Unit,
    profileViewModel: ProfileViewModel = koinViewModel()
) {
    val authRepo: AuthRepository = koinInject()
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    val profileState by profileViewModel.profileState.collectAsState()
    val currentUser = FirebaseAuth.getInstance().currentUser
    val isLoggedIn = currentUser != null

    var name by remember { mutableStateOf("Guest") }
    var number by remember { mutableStateOf("Tap to login") }
    var avatarUrl by remember { mutableStateOf("") }
    var khataBalance by remember { mutableStateOf(0.0) }

    LaunchedEffect(profileState) {
        if (profileState is ProfileState.Success) {
            val p = (profileState as ProfileState.Success).profile
            name = "${p.firstName} ${p.lastName}".trim()
            number = PhoneNumberUtils.formatForDisplay(p.phoneNumber)
            avatarUrl = p.avatarUrl
            khataBalance = p.khata.currentBalance
        }
    }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            profileViewModel.loadProfile()
        } else {
            name = "Guest"
            number = "Tap to login"
            khataBalance = 0.0
        }
    }

    var showAppearanceSheet by remember { mutableStateOf(false) }
    var currentAppearance by LocalAppearance.current
    val settingsManager = koinInject<SettingsManager>()
    val isHaptic by settingsManager.hapticsFlow.collectAsState(initial = true)
    val coroutineScope = rememberCoroutineScope()

    var showLanguageSheet by remember { mutableStateOf(false) }
    val currentLanguage by settingsManager.languageFlow.collectAsState(initial = "English")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
    ) {
        TopBar(
            title = stringResource(R.string.settings),
            showName = false,
            showSearchIcon = false
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            if (isLoggedIn && currentRole != UserRole.ADMIN) {
                UserKhataBalanceBanner(
                    balance = khataBalance,
                    colorScheme = colorScheme
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            ProfileSection(
                isLoggedIn = isLoggedIn,
                name = name,
                number = number,
                avatarUrl = avatarUrl,
                onNavigateToEditProfile = onNavigateToEditProfile,
                onNavigateToLogin = onNavigateToLogin,
                colorScheme = colorScheme,
                context = context
            )

            if (currentRole != UserRole.ADMIN) {
                Spacer(modifier = Modifier.height(16.dp))

                val containerSize = LocalWindowInfo.current.containerSize
                val adHeight = with(LocalDensity.current) {
                    (containerSize.height * 0.15f).toDp()
                }

                RichNativeAd(
                    adUnitId = richAdId,
                    backgroundColor = colorScheme.surface,
                    textColor = colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(adHeight)
                        .border(1.dp, colorScheme.outlineVariant, RectangleShape)
                )
            }

            if (currentRole == UserRole.ADMIN) {
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colorScheme.surface)
                        .border(1.dp, colorScheme.outlineVariant)
                        .clickable {
                            HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                            onNavigateToEditContacts()
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(32.dp))
                                .background(colorScheme.secondary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Contacts,
                                contentDescription = stringResource(R.string.edit_contacts),
                                tint = colorScheme.secondary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.edit_contacts),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.manage_pharmacists_and_support),
                                fontSize = 14.sp,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.go),
                            tint = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = stringResource(R.string.app_preferences),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            PreferencesSection(
                currentLanguage = currentLanguage,
                currentAppearance = currentAppearance,
                isHaptic = isHaptic,
                onLanguageClick = {
                    HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                    showLanguageSheet = true
                },
                onAppearanceClick = {
                    HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                    showAppearanceSheet = true
                },
                onHapticChange = { checked ->
                    if (checked) {
                        HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                    }
                    coroutineScope.launch { settingsManager.setHapticsEnabled(checked) }
                },
                colorScheme = colorScheme
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.support),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            SupportSection(
                colorScheme = colorScheme, context = context,
                onNavigateToAboutUs = onNavigateToAboutUs
            )
            Spacer(modifier = Modifier.height(16.dp))
            LegalSection(colorScheme = colorScheme, uriHandler = uriHandler)

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.data_account),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            DangerZoneSection(
                isLoggedIn = isLoggedIn, colorScheme = colorScheme, context = context,
                onNavigateToDeleteAction = onNavigateToDeleteAction
            )

            Spacer(modifier = Modifier.height(32.dp))

            if (isLoggedIn) {
                SignOutSection(
                    colorScheme = colorScheme, context = context, coroutineScope = coroutineScope,
                    authRepo = authRepo, onSignOut = onSignOut
                )
            }

            Spacer(modifier = Modifier.height(100.dp))
        }

        if (showLanguageSheet) {
            LanguageBottomSheet(
                currentLanguage = currentLanguage,
                onDismissRequest = { showLanguageSheet = false },
                onLanguageSelected = { language ->
                    coroutineScope.launch { settingsManager.setLanguage(language) }
                    showLanguageSheet = false
                }
            )
        }

        if (showAppearanceSheet) {
            AppearanceBottomSheet(
                currentAppearance = currentAppearance,
                onDismiss = { showAppearanceSheet = false },
                onAppearanceSelected = { appearance ->
                    currentAppearance = appearance
                }
            )
        }
    }
}

@Composable
fun SettingsItem(
    icon: ImageVector,
    title: String,
    value: String? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    showArrow: Boolean = true,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = titleColor,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = titleColor,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Text(
                text = value,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        if (showArrow) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.next),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.surface,
                checkedTrackColor = MaterialTheme.colorScheme.secondary,
            )
        )
    }
}


fun Modifier.diagonalHatch(
    color: Color, strokeWidth: Dp = 1.dp,
    spacing: Dp = 6.dp
) = this.drawBehind {
    val strokeWidthPx = strokeWidth.toPx()
    val spacingPx = spacing.toPx()

    clipRect {
        var x = -size.height
        while (x < size.width) {
            drawLine(
                color = color,
                start = Offset(x, 0f),
                end = Offset(x + size.height, size.height),
                strokeWidth = strokeWidthPx
            )
            x += spacingPx
        }
    }
}

@Composable
fun UserKhataBalanceBanner(
    balance: Double,
    colorScheme: ColorScheme
) {
    val statusColor = when {
        balance > 0.0 -> colorScheme.error
        balance < 0.0 -> colorScheme.secondary
        else -> Color(0xFF1B873F)
    }
    val statusLabel = when {
        balance > 0.0 -> stringResource(R.string.khata_pending_due)
        balance < 0.0 -> stringResource(R.string.khata_advance)
        else -> stringResource(R.string.khata_settled)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colorScheme.surface)
            .border(1.dp, colorScheme.outlineVariant)
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(statusColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = stringResource(R.string.khata_balance),
                        tint = statusColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = stringResource(R.string.khata_balance),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = statusLabel,
                        fontSize = 12.sp,
                        color = statusColor,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Text(
                text = WhatsAppHelper.formatRupees(balance),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = statusColor
            )
        }
    }
}

@Composable
fun ProfileSection(
    isLoggedIn: Boolean,
    name: String,
    number: String,
    avatarUrl: String,
    onNavigateToEditProfile: () -> Unit,
    onNavigateToLogin: () -> Unit,
    colorScheme: ColorScheme,
    context: Context
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colorScheme.surface)
            .border(1.dp, colorScheme.outlineVariant)
            .clickable {
                HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                if (isLoggedIn) {
                    onNavigateToEditProfile()
                } else {
                    onNavigateToLogin()
                }
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(20.dp)
        ) {
            UserAvatar(
                avatarUrl = avatarUrl,
                size = 64.dp
            )
            Spacer(modifier = Modifier.width(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isLoggedIn) name else "Guest",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isLoggedIn) number else "Tap to login to access profile",
                    fontSize = 15.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.edit_profile),
                tint = colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PreferencesSection(
    currentLanguage: String,
    currentAppearance: String,
    isHaptic: Boolean,
    onLanguageClick: () -> Unit,
    onAppearanceClick: () -> Unit,
    onHapticChange: (Boolean) -> Unit,
    colorScheme: ColorScheme
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colorScheme.surface)
            .border(1.dp, colorScheme.outlineVariant)
    ) {
        SettingsItem(
            icon = Icons.Default.Language,
            title = stringResource(R.string.app_language),
            value = currentLanguage,
            onClick = onLanguageClick
        )
        HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
        SettingsItem(
            icon = Icons.Default.DarkMode,
            title = stringResource(R.string.appearance),
            value = currentAppearance,
            onClick = onAppearanceClick
        )
        HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
        SettingsSwitchItem(
            icon = Icons.Default.Vibration,
            title = stringResource(R.string.haptic_feedback),
            checked = isHaptic,
            onCheckedChange = onHapticChange
        )
    }
}

@Composable
fun SupportSection(
    colorScheme: ColorScheme,
    context: Context,
    onNavigateToAboutUs: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colorScheme.surface)
            .border(1.dp, colorScheme.outlineVariant)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .diagonalHatch(
                        colorScheme.outlineVariant.copy(alpha = 0.5f), spacing = 6.dp
                    )
                    .clickable {
                        HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            ContactConfig.socialLinks.telegram.toUri()
                        )
                        try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                        }
                    }
                    .padding(16.dp), contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Email,
                        contentDescription = stringResource(R.string.contact_us),
                        tint = colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.contact_us), fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface
                    )
                }
            }
            VerticalDivider(color = colorScheme.outlineVariant)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .diagonalHatch(
                        colorScheme.outlineVariant.copy(alpha = 0.5f), spacing = 6.dp
                    )
                    .clickable {
                        HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                    }
                    .padding(16.dp), contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = stringResource(R.string.rate_app),
                        tint = colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.rate_app), fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface
                    )
                }
            }
            VerticalDivider(color = colorScheme.outlineVariant)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .diagonalHatch(
                        colorScheme.outlineVariant.copy(alpha = 0.5f), spacing = 6.dp
                    )
                    .clickable {
                        HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                        val shareIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Check out MediSync! The smartest way to manage your health: https://medisync-4c8c0.web.app"
                            )
                            type = "text/plain"
                        }
                        context.startActivity(
                            Intent.createChooser(shareIntent, "Share MediSync via")
                        )
                    }
                    .padding(16.dp), contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = stringResource(R.string.share),
                        tint = colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.share), fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .diagonalHatch(
                    colorScheme.outlineVariant.copy(alpha = 0.5f), spacing = 6.dp
                )
        ) {
            SettingsItem(
                icon = Icons.Default.Info,
                title = stringResource(R.string.about_us),
                showArrow = true,
                onClick = {
                    HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                    onNavigateToAboutUs()
                }
            )
        }
    }
}

@Composable
fun LegalSection(
    colorScheme: ColorScheme,
    uriHandler: UriHandler
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = {
                uriHandler.openUri("https://sites.google.com/view/balajimedilab-legal/home")
            },
            modifier = Modifier
                .weight(1f)
                .height(44.dp),
            shape = RoundedCornerShape(
                topStartPercent = 50, bottomStartPercent = 50, topEndPercent = 0,
                bottomEndPercent = 0
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colorScheme.surface,
                contentColor = colorScheme.onSurfaceVariant
            ),
            border = BorderStroke(1.dp, colorScheme.outlineVariant)
        ) {
            Text(
                text = "Privacy Policy",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        OutlinedButton(
            onClick = {
                uriHandler.openUri(
                    "https://sites.google.com/view/balajimedilab-legal/terms-and-conditions"
                )
            },
            modifier = Modifier
                .weight(1f)
                .height(44.dp),
            shape = RoundedCornerShape(
                topStartPercent = 0, bottomStartPercent = 0, topEndPercent = 50,
                bottomEndPercent = 50
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colorScheme.surface,
                contentColor = colorScheme.onSurfaceVariant
            ),
            border = BorderStroke(1.dp, colorScheme.outlineVariant)
        ) {
            Text(
                text = "Terms of Service",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun DangerZoneSection(
    isLoggedIn: Boolean,
    colorScheme: ColorScheme,
    context: Context,
    onNavigateToDeleteAction: (DeleteActionMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colorScheme.surface)
            .border(1.dp, colorScheme.outlineVariant)
    ) {
        SettingsItem(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.clear_downloaded_reports),
            titleColor = colorScheme.onSurfaceVariant,
            showArrow = false,
            onClick = {
                HapticHelper.trigger(context, HapticHelper.Type.HEAVY)
                onNavigateToDeleteAction(DeleteActionMode.REPORTS)
            }
        )
        HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
        SettingsItem(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.delete_my_data),
            titleColor = if (isLoggedIn) colorScheme.error else colorScheme.onSurfaceVariant,
            showArrow = false,
            onClick = {
                if (isLoggedIn) {
                    HapticHelper.trigger(context, HapticHelper.Type.HEAVY)
                    onNavigateToDeleteAction(DeleteActionMode.DATA)
                }
            }
        )
        HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)
        SettingsItem(
            icon = Icons.Default.PersonRemove,
            title = stringResource(R.string.delete_my_account),
            titleColor = if (isLoggedIn) colorScheme.error else colorScheme.onSurfaceVariant,
            showArrow = false,
            onClick = {
                if (isLoggedIn) {
                    HapticHelper.trigger(context, HapticHelper.Type.HEAVY)
                    onNavigateToDeleteAction(DeleteActionMode.ACCOUNT)
                }
            }
        )
    }
}

@Composable
fun SignOutSection(
    colorScheme: ColorScheme,
    context: Context,
    coroutineScope: CoroutineScope,
    authRepo: AuthRepository,
    onSignOut: () -> Unit
) {
    OutlinedButton(
        onClick = {
            HapticHelper.trigger(context, HapticHelper.Type.HEAVY)
            coroutineScope.launch {
                authRepo.signOut()
                onSignOut()
                GlobalToastManager.showToast(
                    message = "You have Logged out successfully",
                    icon = Icons.AutoMirrored.Filled.Logout
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        border = BorderStroke(1.dp, colorScheme.error),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = colorScheme.error
        )
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
            contentDescription = stringResource(R.string.sign_out),
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.sign_out),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}