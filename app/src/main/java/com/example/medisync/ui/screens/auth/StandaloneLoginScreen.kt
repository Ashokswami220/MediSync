package com.example.medisync.ui.screens.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medisync.R
import com.example.medisync.utils.GlobalToastManager
import org.koin.androidx.compose.koinViewModel


@OptIn(ExperimentalAnimationApi::class)
@Composable
fun StandaloneLoginScreen(
    onNavigateBack: () -> Unit,
    onLoginSuccess: () -> Unit,
    viewModel: AuthViewModel = koinViewModel()
) {
    var currentStep by remember {
        mutableStateOf(
            if (viewModel.authState.value is AuthState.NeedsInfo) AuthStep.INFO else AuthStep.LOGIN
        )
    }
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
                onLoginSuccess()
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
                currentStep = AuthStep.LOGIN
                viewModel.resetState()
            }

            else -> {}
        }
    }

    BackHandler(enabled = true) {
        when {
            currentStep == AuthStep.INFO -> activity?.finishAffinity()
            otpSession != null -> viewModel.changePhoneNumber()
            else -> onNavigateBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AuthBackgroundShapes()

        Box(modifier = Modifier.fillMaxSize()) {
            // imePadding on outer Column slides the ENTIRE bottom sheet UP smoothly with keyboard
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

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f - headerWeight)
                ) {
                    StandaloneSheetsStack(
                        currentStep = currentStep,
                        otpSession = otpSession,
                        isKeyboardVisible = isKeyboardVisible,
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

            if (currentStep != AuthStep.INFO) {
                IconButton(
                    onClick = {
                        if (otpSession != null) {
                            viewModel.changePhoneNumber()
                        } else {
                            onNavigateBack()
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp)
                        .size(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = stringResource(R.string.back),
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun StandaloneSheetsStack(
    currentStep: AuthStep,
    otpSession: OtpSession?,
    isKeyboardVisible: Boolean,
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
        // Login Sheet (Phone + OTP)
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

        // Info Sheet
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
