package com.example.medisync.ui.screens.admin

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.example.medisync.R
import com.example.medisync.model.AppConfig
import com.example.medisync.ui.screens.common.ConfigViewModel
import com.example.medisync.utils.GlobalToastManager
import com.example.medisync.utils.HapticHelper
import org.koin.androidx.compose.koinViewModel

@Composable
fun AdminEditLegalLinksScreen(
    onBackClick: () -> Unit,
    configViewModel: ConfigViewModel = koinViewModel()
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val appConfig by configViewModel.appConfig.collectAsState()

    var privacyUrl by remember { mutableStateOf(appConfig.resolvedPrivacyPolicyUrl()) }
    var termsUrl by remember { mutableStateOf(appConfig.resolvedTermsOfServiceUrl()) }
    var contactUrl by remember { mutableStateOf(appConfig.resolvedContactUsUrl()) }
    var rateUrl by remember { mutableStateOf(appConfig.resolvedRateAppUrl()) }
    var shareUrl by remember { mutableStateOf(appConfig.resolvedShareAppUrl()) }
    var hasUserEdited by remember { mutableStateOf(false) }

    var privacyError by remember { mutableStateOf(false) }
    var termsError by remember { mutableStateOf(false) }
    var contactError by remember { mutableStateOf(false) }
    var rateError by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(
        appConfig.privacyPolicyUrl,
        appConfig.termsOfServiceUrl,
        appConfig.contactUsUrl,
        appConfig.rateAppUrl,
        appConfig.shareAppUrl
    ) {
        if (!hasUserEdited) {
            privacyUrl = appConfig.resolvedPrivacyPolicyUrl()
            termsUrl = appConfig.resolvedTermsOfServiceUrl()
            contactUrl = appConfig.resolvedContactUsUrl()
            rateUrl = appConfig.resolvedRateAppUrl()
            shareUrl = appConfig.resolvedShareAppUrl()
        }
    }

    fun openTestUrl(url: String) {
        HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, url.trim().toUri())
            context.startActivity(intent)
        }.onFailure {
            GlobalToastManager.showToast("Unable to open link", Icons.Default.Error)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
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
                    text = stringResource(R.string.legal_links),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onBackground
                )
            }
            HorizontalDivider(color = colorScheme.outlineVariant)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Info Note
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colorScheme.secondary.copy(alpha = 0.10f))
                        .border(
                            1.dp,
                            colorScheme.secondary.copy(alpha = 0.30f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = colorScheme.secondary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.legal_links_info_note),
                        fontSize = 13.sp,
                        color = colorScheme.onSurface,
                        lineHeight = 19.sp
                    )
                }

                Text(
                    text = stringResource(R.string.legal),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )

                LegalLinkInputCard(
                    icon = Icons.Default.PrivacyTip,
                    title = stringResource(R.string.privacy_policy_url),
                    value = privacyUrl,
                    isError = privacyError,
                    errorText = stringResource(R.string.invalid_https_url_error),
                    enabled = !isSaving,
                    imeAction = ImeAction.Next,
                    onValueChange = {
                        privacyUrl = it
                        hasUserEdited = true
                        privacyError = false
                    },
                    onTestClick = {
                        if (AppConfig.isValidHttpsUrl(privacyUrl)) {
                            openTestUrl(privacyUrl)
                        } else {
                            privacyError = true
                        }
                    }
                )

                LegalLinkInputCard(
                    icon = Icons.Default.Description,
                    title = stringResource(R.string.terms_of_service_url),
                    value = termsUrl,
                    isError = termsError,
                    errorText = stringResource(R.string.invalid_https_url_error),
                    enabled = !isSaving,
                    imeAction = ImeAction.Next,
                    onValueChange = {
                        termsUrl = it
                        hasUserEdited = true
                        termsError = false
                    },
                    onTestClick = {
                        if (AppConfig.isValidHttpsUrl(termsUrl)) {
                            openTestUrl(termsUrl)
                        } else {
                            termsError = true
                        }
                    }
                )

                Text(
                    text = stringResource(R.string.support_and_app_links),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )

                LegalLinkInputCard(
                    icon = Icons.Default.Email,
                    title = stringResource(R.string.contact_us_url),
                    value = contactUrl,
                    isError = contactError,
                    errorText = stringResource(R.string.invalid_contact_url_error),
                    placeholder = "https://wa.me/... or https://t.me/... or mailto:...",
                    enabled = !isSaving,
                    imeAction = ImeAction.Next,
                    onValueChange = {
                        contactUrl = it
                        hasUserEdited = true
                        contactError = false
                    },
                    onTestClick = {
                        if (AppConfig.isValidContactUrl(contactUrl)) {
                            openTestUrl(contactUrl)
                        } else {
                            contactError = true
                        }
                    }
                )

                LegalLinkInputCard(
                    icon = Icons.Default.Star,
                    title = stringResource(R.string.rate_app_url),
                    value = rateUrl,
                    isError = rateError,
                    errorText = stringResource(R.string.invalid_https_url_error),
                    enabled = !isSaving,
                    imeAction = ImeAction.Next,
                    onValueChange = {
                        rateUrl = it
                        hasUserEdited = true
                        rateError = false
                    },
                    onTestClick = {
                        if (AppConfig.isValidHttpsUrl(rateUrl)) {
                            openTestUrl(rateUrl)
                        } else {
                            rateError = true
                        }
                    }
                )

                LegalLinkInputCard(
                    icon = Icons.Default.Share,
                    title = stringResource(R.string.share_app_url),
                    value = shareUrl,
                    isError = shareError,
                    errorText = stringResource(R.string.invalid_https_url_error),
                    enabled = !isSaving,
                    imeAction = ImeAction.Done,
                    onValueChange = {
                        shareUrl = it
                        hasUserEdited = true
                        shareError = false
                    },
                    onTestClick = {
                        if (AppConfig.isValidHttpsUrl(shareUrl)) {
                            openTestUrl(shareUrl)
                        } else {
                            shareError = true
                        }
                    }
                )

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    TextButton(
                        onClick = {
                            HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                            privacyUrl = AppConfig.DEFAULT_PRIVACY_POLICY_URL
                            termsUrl = AppConfig.DEFAULT_TERMS_OF_SERVICE_URL
                            contactUrl = AppConfig.DEFAULT_CONTACT_US_URL
                            rateUrl = AppConfig.DEFAULT_RATE_APP_URL
                            shareUrl = AppConfig.DEFAULT_SHARE_APP_URL
                            hasUserEdited = true
                            privacyError = false
                            termsError = false
                            contactError = false
                            rateError = false
                            shareError = false
                        },
                        enabled = !isSaving
                    ) {
                        Text(
                            text = stringResource(R.string.reset_default_links),
                            color = colorScheme.secondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Bottom Save Button
            Button(
                onClick = {
                    focusManager.clearFocus()
                    val validPrivacy = AppConfig.isValidHttpsUrl(privacyUrl)
                    val validTerms = AppConfig.isValidHttpsUrl(termsUrl)
                    val validContact = AppConfig.isValidContactUrl(contactUrl)
                    val validRate = AppConfig.isValidHttpsUrl(rateUrl)
                    val validShare = AppConfig.isValidHttpsUrl(shareUrl)
                    privacyError = !validPrivacy
                    termsError = !validTerms
                    contactError = !validContact
                    rateError = !validRate
                    shareError = !validShare
                    if (!validPrivacy || !validTerms || !validContact || !validRate || !validShare) {
                        return@Button
                    }

                    HapticHelper.trigger(context, HapticHelper.Type.MEDIUM)
                    isSaving = true
                    configViewModel.updateAppLinks(
                        privacyPolicyUrl = privacyUrl,
                        termsOfServiceUrl = termsUrl,
                        contactUsUrl = contactUrl,
                        rateAppUrl = rateUrl,
                        shareAppUrl = shareUrl
                    ) { success, msg ->
                        isSaving = false
                        GlobalToastManager.showToast(
                            msg,
                            if (success) Icons.Default.CheckCircle else Icons.Default.Error
                        )
                        if (success) {
                            hasUserEdited = false
                            onBackClick()
                        }
                    }
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(50.dp),
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colorScheme.secondary)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = colorScheme.onSecondary
                    )
                } else {
                    Text(
                        text = stringResource(R.string.save_legal_links),
                        color = colorScheme.onSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun LegalLinkInputCard(
    icon: ImageVector,
    title: String,
    value: String,
    isError: Boolean,
    errorText: String,
    placeholder: String = "https://...",
    enabled: Boolean,
    imeAction: ImeAction,
    onValueChange: (String) -> Unit,
    onTestClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colorScheme.surface)
            .border(1.dp, colorScheme.outlineVariant)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface
                )
            }

            TextButton(
                onClick = onTestClick,
                enabled = enabled
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = stringResource(R.string.test_link),
                    tint = colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.test_link),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.secondary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            isError = isError,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(placeholder) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = imeAction
            ),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colorScheme.onSurface,
                unfocusedTextColor = colorScheme.onSurface,
                unfocusedContainerColor = colorScheme.background,
                focusedContainerColor = colorScheme.background,
                unfocusedBorderColor = colorScheme.outlineVariant,
                focusedBorderColor = colorScheme.secondary
            )
        )

        if (isError) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = errorText,
                color = colorScheme.error,
                fontSize = 12.sp
            )
        }
    }
}
