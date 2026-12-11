package com.example.medisync.ui.screens.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medisync.R
import com.example.medisync.data.SettingsManager
import com.example.medisync.ui.components.FiveFivePhoneVisualTransformation
import com.example.medisync.utils.GlobalToastManager
import com.example.medisync.utils.OtpCooldownPolicy
import com.example.medisync.utils.PhoneNumberUtils
import com.example.medisync.utils.SmsUserConsentEffect
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject


enum class AuthStep(val titleRes: Int) {
    LANGUAGE(R.string.choose_a_language_multiline),
    LOGIN(R.string.login),
    INFO(R.string.enter_information_multiline)
}

internal fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun AuthFlowScreen(
    onNavigateNext: () -> Unit,
    viewModel: AuthViewModel = koinViewModel()
) {
    val settingsManager = koinInject<SettingsManager>()
    var currentStep by rememberSaveable { mutableStateOf(AuthStep.LANGUAGE) }
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val authState by viewModel.authState.collectAsState()
    val otpSession by viewModel.otpSession.collectAsState()

    val isKeyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val headerWeight by animateFloatAsState(
        targetValue = if (isKeyboardVisible) 0.11f else 0.25f,
        animationSpec = tween(260),
        label = "header_weight"
    )
    val headerFontSize by animateFloatAsState(
        targetValue = if (isKeyboardVisible) 22f else 36f,
        animationSpec = tween(260),
        label = "header_font_size"
    )

    LaunchedEffect(authState) {
        when (val state = authState) {
            is AuthState.Success -> {
                GlobalToastManager.showToast(
                    message = "You have successfully logged in",
                    icon = Icons.AutoMirrored.Filled.Login
                )
                onNavigateNext()
            }

            is AuthState.NeedsInfo -> {
                currentStep = AuthStep.INFO
            }

            is AuthState.Error -> {
                val isRateLimit = state.message.contains("Try again in", ignoreCase = true) ||
                    state.message.contains("Too many", ignoreCase = true)
                GlobalToastManager.showToast(
                    message = state.message,
                    icon = if (isRateLimit) Icons.Default.Timer else Icons.Default.Info,
                    durationMillis = if (isRateLimit) 4500L else 3500L
                )
                viewModel.resetState()
            }

            is AuthState.LoggedOut -> {
                // Only switch to LOGIN if user explicitly logged out from INFO/LOGIN;
                // never override the initial LANGUAGE selection step on first launch!
                if (currentStep != AuthStep.LANGUAGE) {
                    currentStep = AuthStep.LOGIN
                }
                viewModel.resetState()
            }

            else -> {}
        }
    }

    BackHandler(enabled = currentStep != AuthStep.LANGUAGE) {
        when {
            currentStep == AuthStep.INFO -> activity?.finishAffinity()
            currentStep == AuthStep.LOGIN && otpSession != null -> viewModel.changePhoneNumber()
            currentStep == AuthStep.LOGIN -> currentStep = AuthStep.LANGUAGE
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AuthBackgroundShapes()

        Box(modifier = Modifier.fillMaxSize()) {
            // imePadding on the outer Column slides the ENTIRE bottom sheet UP cleanly with keyboard
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
            ) {
                // Header Title
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(headerWeight)
                        .statusBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    val stepTitle = stringResource(currentStep.titleRes)
                    val headerText = if (currentStep == AuthStep.LOGIN && otpSession != null) {
                        if (isKeyboardVisible) stringResource(R.string.verify_otp_inline)
                        else stringResource(R.string.verify_otp)
                    } else {
                        if (isKeyboardVisible) stepTitle.replace("\n", " ")
                        else stepTitle
                    }
                    AnimatedContent(
                        targetState = headerText,
                        transitionSpec = {
                            (slideInVertically(
                                animationSpec = tween(400)
                            ) { height -> height } + fadeIn(tween(400)))
                                .togetherWith(
                                    slideOutVertically(
                                        animationSpec = tween(400)
                                    ) { height -> -height } + fadeOut(tween(400)))
                        },
                        label = "header_animation"
                    ) { title ->
                        Text(
                            text = title,
                            color = MaterialTheme.colorScheme.onSecondary,
                            fontSize = headerFontSize.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = (headerFontSize + 8f).sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Bottom Sheets Container
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f - headerWeight)
                ) {
                    AuthSheetsStack(
                        settingsManager = settingsManager,
                        currentStep = currentStep,
                        otpSession = otpSession,
                        isKeyboardVisible = isKeyboardVisible,
                        onStepChange = { currentStep = it },
                        onSendOtp = { phone ->
                            if (activity != null) {
                                viewModel.sendOtp(activity, phone)
                            } else {
                                GlobalToastManager.showToast("Unable to start phone verification")
                            }
                        },
                        onVerifyOtp = { otp -> viewModel.verifyOtp(otp) },
                        onResendOtp = {
                            if (activity != null) viewModel.resendOtp(activity)
                        },
                        onChangeNumber = { viewModel.changePhoneNumber() },
                        onCompleteProfile = { f, l -> viewModel.completeProfile(f, l) },
                        onLogout = { viewModel.signOut() },
                        isLoading = authState is AuthState.Loading
                    )
                }
            }

            // Skip Button (Only visible on LOGIN sheet when not entering OTP)
            if (currentStep == AuthStep.LOGIN && otpSession == null) {
                TextButton(
                    onClick = onNavigateNext,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.skip),
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
fun AuthSheetsStack(
    settingsManager: SettingsManager,
    currentStep: AuthStep,
    otpSession: OtpSession?,
    isKeyboardVisible: Boolean,
    onStepChange: (AuthStep) -> Unit,
    onSendOtp: (String) -> Unit,
    onVerifyOtp: (String) -> Unit,
    onResendOtp: () -> Unit,
    onChangeNumber: () -> Unit,
    onCompleteProfile: (String, String) -> Unit,
    onLogout: () -> Unit,
    isLoading: Boolean
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        // 1. Language Sheet
        AnimatedVisibility(
            visible = true,
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(600)),
            exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(600))
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.92f),
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                color = MaterialTheme.colorScheme.background,
                shadowElevation = 8.dp
            ) {
                Box(
                    modifier = Modifier
                        .padding(24.dp)
                        .navigationBarsPadding()
                ) {
                    LangSelectionSheet(
                        settingsManager = settingsManager,
                        onNext = { onStepChange(AuthStep.LOGIN) }
                    )
                }
            }
        }

        // 2. Login Sheet (Phone + OTP)
        AnimatedVisibility(
            visible = currentStep.ordinal >= AuthStep.LOGIN.ordinal,
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(600)),
            exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(600))
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.96f),
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                color = MaterialTheme.colorScheme.background,
                shadowElevation = 16.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                        .then(if (!isKeyboardVisible) Modifier.navigationBarsPadding() else Modifier)
                ) {
                    PhoneOtpLoginSheet(
                        otpSession = otpSession,
                        isKeyboardVisible = isKeyboardVisible,
                        onSendOtp = onSendOtp,
                        onVerifyOtp = onVerifyOtp,
                        onResendOtp = onResendOtp,
                        onChangeNumber = onChangeNumber,
                        isLoading = isLoading
                    )
                }
            }
        }

        // 3. Info Sheet (Only for brand-new non-pre-registered users)
        AnimatedVisibility(
            visible = currentStep.ordinal >= AuthStep.INFO.ordinal,
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(600)),
            exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(600))
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(1f),
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                color = MaterialTheme.colorScheme.background,
                shadowElevation = 24.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                        .then(if (!isKeyboardVisible) Modifier.navigationBarsPadding() else Modifier)
                ) {
                    InfoSheet(
                        onDone = onCompleteProfile,
                        onLogout = onLogout,
                        isLoading = isLoading
                    )
                }
            }
        }
    }
}

@Composable
fun AuthBackgroundShapes() {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    Canvas(modifier = Modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height

        val topPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(width, 0f)
            lineTo(width, height * 0.45f)
            quadraticTo(width * 0.5f, height * 0.55f, 0f, height * 0.4f)
            close()
        }
        drawPath(topPath, secondaryColor)

        drawCircle(
            color = primaryColor,
            radius = width * 0.4f,
            center = Offset(-width * 0.1f, height * 0.25f)
        )

        val rightPath = Path().apply {
            moveTo(width, height * 0.2f)
            quadraticTo(width * 0.6f, height * 0.3f, width * 0.65f, height * 0.6f)
            lineTo(width, height * 0.6f)
            close()
        }
        drawPath(rightPath, tertiaryColor)
    }
}

@Composable
fun LangSelectionSheet(settingsManager: SettingsManager, onNext: () -> Unit) {
    val coroutineScope = rememberCoroutineScope()
    val savedLanguage by settingsManager.languageFlow.collectAsState(initial = null)
    var selectedLanguage by rememberSaveable { mutableStateOf("English") }
    var hasUserPicked by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(savedLanguage) {
        if (!hasUserPicked && savedLanguage != null) {
            selectedLanguage = savedLanguage!!
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            LanguageCard(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.english),
                subtitle = stringResource(R.string.select_english_as_your_primary),
                iconText = "A",
                isSelected = selectedLanguage == "English",
                onClick = {
                    if (selectedLanguage != "English") {
                        hasUserPicked = true
                        selectedLanguage = "English"
                        coroutineScope.launch { settingsManager.setLanguage("English") }
                    }
                }
            )
            LanguageCard(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.str_4470697654581234656),
                subtitle = stringResource(R.string.str_8421783446223237316),
                iconText = "अ",
                isSelected = selectedLanguage == "Hindi",
                onClick = {
                    if (selectedLanguage != "Hindi") {
                        hasUserPicked = true
                        selectedLanguage = "Hindi"
                        coroutineScope.launch { settingsManager.setLanguage("Hindi") }
                    }
                }
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = {
                coroutineScope.launch {
                    settingsManager.setLanguage(selectedLanguage)
                }
                onNext()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(100.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
        ) {
            Text(
                stringResource(R.string.done),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun LanguageCard(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    iconText: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val borderColor =
        if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
    val bgColor =
        if (isSelected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.05f) else MaterialTheme.colorScheme.surface

    Row(
        modifier = modifier
            .height(160.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(2.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 24.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                iconText,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(subtitle, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = stringResource(R.string.select),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun PhoneOtpLoginSheet(
    otpSession: OtpSession?,
    isKeyboardVisible: Boolean,
    onSendOtp: (String) -> Unit,
    onVerifyOtp: (String) -> Unit,
    onResendOtp: () -> Unit,
    onChangeNumber: () -> Unit,
    isLoading: Boolean
) {
    var phoneNumber by rememberSaveable { mutableStateOf("") }
    var otpCode by rememberSaveable { mutableStateOf("") }
    var showPhoneError by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    // Clear OTP when returning to phone entry
    LaunchedEffect(otpSession?.verificationId) {
        if (otpSession == null) {
            otpCode = ""
        }
    }

    // Fallback: Google Play Services SMS User Consent API (1-tap native sheet, zero SMS permissions)
    SmsUserConsentEffect(
        enabled = otpSession != null && !isLoading,
        sessionKey = otpSession?.verificationId,
        onOtpReceived = { code ->
            otpCode = code
            focusManager.clearFocus()
            onVerifyOtp(code)
        }
    )

    // Pass otpSession directly as targetState with contentKey = { it != null } so exit animations
    // capture the non-null session snapshot cleanly and NEVER throw NullPointerException!
    AnimatedContent(
        targetState = otpSession,
        contentKey = { it != null },
        label = "phone_vs_otp"
    ) { session ->
        if (session == null) {
            // Phase 1: Enter Phone Number — keep illustration visible while bottom sheet slides up!
            val illustrationHeight by animateDpAsState(
                targetValue = if (isKeyboardVisible) 136.dp else 210.dp,
                animationSpec = tween(240),
                label = "login_illustration_height"
            )
            val illustrationBgHeight by animateDpAsState(
                targetValue = if (isKeyboardVisible) 116.dp else 180.dp,
                animationSpec = tween(240),
                label = "login_illustration_bg_height"
            )
            val illustrationSpacer by animateDpAsState(
                targetValue = if (isKeyboardVisible) 14.dp else 24.dp,
                animationSpec = tween(240),
                label = "login_illustration_spacer"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(illustrationHeight),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(illustrationBgHeight)
                            .background(
                                if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.04f)
                                else Color.Black.copy(alpha = 0.04f),
                                shape = RoundedCornerShape(28.dp)
                            )
                    )
                    Image(
                        painter = painterResource(id = R.drawable.login_svg2),
                        contentDescription = stringResource(R.string.login_illustration),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(illustrationHeight)
                    )
                }

                Spacer(modifier = Modifier.height(illustrationSpacer))

                // Short, crisp heading + subtitle above phone field
                Text(
                    text = stringResource(R.string.mobile_number_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.enter_phone_subtitle),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }
                        if (digits.length <= 10) {
                            phoneNumber = digits
                            showPhoneError = false
                        }
                    },
                    isError = showPhoneError,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.phone_placeholder_five_five)) },
                    visualTransformation = FiveFivePhoneVisualTransformation,
                    leadingIcon = {
                        Text(
                            text = stringResource(R.string.str_5417608170849053457),
                            modifier = Modifier.padding(start = 16.dp, end = 8.dp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            if (phoneNumber.length == 10) {
                                onSendOtp(phoneNumber)
                            } else {
                                showPhoneError = true
                            }
                        }
                    ),
                    shape = RoundedCornerShape(50.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedBorderColor = MaterialTheme.colorScheme.secondary
                    )
                )

                if (showPhoneError) {
                    Text(
                        text = stringResource(R.string.enter_exactly_10_digits),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        if (phoneNumber.length == 10) {
                            onSendOtp(phoneNumber)
                        } else {
                            showPhoneError = true
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.send_otp),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else {
            // Phase 2: Enter 6-Digit OTP (compact layout — whole sheet slides up cleanly above IME)
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.otp_sent_to),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Phone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = PhoneNumberUtils.formatForDisplay(session.phoneE164),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    TextButton(
                        onClick = {
                            focusManager.clearFocus()
                            onChangeNumber()
                        },
                        enabled = !isLoading
                    ) {
                        Text(
                            text = stringResource(R.string.change_number),
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                OtpCodeInput(
                    otpCode = otpCode,
                    onOtpChange = { value ->
                        val clean = value.filter { it.isDigit() }.take(6)
                        otpCode = clean
                        if (clean.length == 6 && !isLoading) {
                            focusManager.clearFocus()
                            onVerifyOtp(clean)
                        }
                    },
                    enabled = !isLoading
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.otp_check_spam_hint),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onVerifyOtp(otpCode)
                    },
                    enabled = !isLoading && otpCode.length == 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.verify_and_continue),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (session.resendSecondsLeft > 0) {
                        val formattedWait = OtpCooldownPolicy.formatDuration(
                            session.resendSecondsLeft.toLong()
                        )
                        Text(
                            text = stringResource(
                                R.string.resend_otp_in_time,
                                formattedWait
                            ),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        TextButton(
                            onClick = onResendOtp,
                            enabled = !isLoading
                        ) {
                            Text(
                                text = stringResource(R.string.resend_otp),
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OtpCodeInput(
    otpCode: String,
    onOtpChange: (String) -> Unit,
    enabled: Boolean
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled
            ) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
    ) {
        // Hidden input handling keyboard, paste, and SMS autofill reliably
        BasicTextField(
            value = otpCode,
            onValueChange = onOtpChange,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .focusRequester(focusRequester)
                .alpha(0.01f),
            textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
            cursorBrush = SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done
            ),
            singleLine = true
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            repeat(6) { index ->
                val char = otpCode.getOrNull(index)?.toString() ?: ""
                val isFocusedBox = index == otpCode.length || (otpCode.length == 6 && index == 5)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            width = if (isFocusedBox) 2.dp else 1.dp,
                            color = if (isFocusedBox) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = char,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun InfoSheet(
    onDone: (String, String) -> Unit,
    onLogout: () -> Unit,
    isLoading: Boolean
) {
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var showErrorFirstName by remember { mutableStateOf(false) }
    var showErrorLastName by remember { mutableStateOf(false) }

    val continueShake = remember { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    fun triggerShake(animatable: Animatable<Float, AnimationVector1D>) {
        coroutineScope.launch {
            repeat(3) {
                animatable.animateTo(15f, animationSpec = tween(50))
                animatable.animateTo(-15f, animationSpec = tween(50))
            }
            animatable.animateTo(0f, animationSpec = tween(50))
        }
    }

    val verifiedPhone = FirebaseAuth.getInstance().currentUser?.phoneNumber
        ?.let { PhoneNumberUtils.formatForDisplay(it) }
        ?.ifBlank { "Verified Phone" } ?: "Verified Phone"

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.you_are_signed_in_as),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50.dp))
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(50.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = verifiedPhone,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            IconButton(
                onClick = onLogout,
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = stringResource(R.string.log_out),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(20.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                OutlinedTextField(
                    value = firstName,
                    onValueChange = {
                        firstName = it
                        showErrorFirstName = false
                    },
                    isError = showErrorFirstName,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.first_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Next) }
                    ),
                    shape = RoundedCornerShape(50.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedBorderColor = MaterialTheme.colorScheme.secondary
                    )
                )
                if (showErrorFirstName) {
                    Text(
                        stringResource(R.string.enter_first_name),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                OutlinedTextField(
                    value = lastName,
                    onValueChange = {
                        lastName = it
                        showErrorLastName = false
                    },
                    isError = showErrorLastName,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.last_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    shape = RoundedCornerShape(50.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedBorderColor = MaterialTheme.colorScheme.secondary
                    )
                )
                if (showErrorLastName) {
                    Text(
                        stringResource(R.string.enter_last_name),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))
        Button(
            onClick = {
                var hasError = false
                if (firstName.isBlank()) {
                    showErrorFirstName = true
                    hasError = true
                }
                if (lastName.isBlank()) {
                    showErrorLastName = true
                    hasError = true
                }

                if (hasError) {
                    triggerShake(continueShake)
                } else {
                    focusManager.clearFocus()
                    onDone(firstName, lastName)
                }
            },
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(continueShake.value.dp.roundToPx(), 0) }
                .height(56.dp),
            shape = RoundedCornerShape(100.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp,
                    color = Color.White
                )
            } else {
                Text(
                    stringResource(R.string.continue_action),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
