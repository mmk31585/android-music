package ir.muse.app.feature.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.muse.app.R
import ir.muse.app.core.designsystem.DangerCoral
import ir.muse.app.core.designsystem.MuseBrandMark
import ir.muse.app.core.designsystem.SaffronAmber
import ir.muse.app.data.auth.AuthRepository
import ir.muse.app.domain.model.PRESET_AVATARS
import ir.muse.app.domain.model.avatarUrlsMatch
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AuthStep { PHONE, OTP, PROFILE }

@Composable
fun AuthScreen(
    authRepository: AuthRepository,
    onAuthenticated: () -> Unit,
    onNewUserAuthenticated: (() -> Unit)? = null,
    onContinueAsGuest: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    var step by remember { mutableStateOf(AuthStep.PHONE) }
    var phone by remember { mutableStateOf("") }
    var requestId by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var resendCountdown by remember { mutableIntStateOf(0) }
    var completionToken by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var selectedAvatarUrl by remember { mutableStateOf(PRESET_AVATARS.first().serverUrl) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val ambientTransition = rememberInfiniteTransition(label = "authAmbient")
    val glowPulse by ambientTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glowPulse",
    )

    LaunchedEffect(resendCountdown) {
        if (resendCountdown > 0) {
            delay(1000L)
            resendCountdown--
        }
    }

    fun submitOtp() {
        if (otpCode.length != 6 || loading) return
        error = null
        loading = true
        scope.launch {
            authRepository.verifyOtp(requestId, otpCode)
                .onSuccess { res ->
                    if (res.requiresCompletion && !res.completionToken.isNullOrBlank()) {
                        completionToken = res.completionToken
                        step = AuthStep.PROFILE
                    } else {
                        onAuthenticated()
                    }
                }
                .onFailure { error = it.message ?: "کد تأیید نامعتبر است." }
            loading = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .statusBarsPadding(),
    ) {
        // Tehran After Dark dual ambient glow orbs
        Box(
            modifier = Modifier
                .size(280.dp)
                .offset(x = 90.dp, y = (-70).dp)
                .align(Alignment.TopEnd)
                .graphicsLayer {
                    scaleX = glowPulse
                    scaleY = glowPulse
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(colorScheme.primary.copy(alpha = 0.18f), Color.Transparent),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .size(240.dp)
                .offset(x = (-70).dp, y = 70.dp)
                .align(Alignment.BottomStart)
                .graphicsLayer {
                    scaleX = 2f - glowPulse
                    scaleY = 2f - glowPulse
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(SaffronAmber.copy(alpha = 0.10f), Color.Transparent),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Crisp vector MUSE logo + tracked wordmark
            MuseBrandMark(size = 64.dp, cornerRadius = 20.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "MUSE",
                style = MaterialTheme.typography.titleLarge,
                color = colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 5.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "صدایِ لحظه‌هایِ تو",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(30.dp))

            // Glass card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(colorScheme.surfaceContainer.copy(alpha = 0.94f))
                    .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(28.dp))
                    .padding(22.dp),
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (fadeIn() + slideInHorizontally { it / 4 }) togetherWith
                            (fadeOut() + slideOutHorizontally { -it / 4 })
                    },
                    label = "authStep",
                ) { currentStep ->
                    when (currentStep) {
                        AuthStep.PHONE -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    "ورود به میوز",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    "با حساب گوگل خود، در چند ثانیه وارد میوز شوید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            Button(
                                onClick = {
                                    if (loading) return@Button
                                    error = null
                                    loading = true
                                    scope.launch {
                                        when (val gRes = requestGoogleIdToken(context)) {
                                            is GoogleSignInResult.Success -> {
                                                authRepository.loginWithGoogle(gRes.idToken)
                                                    .onSuccess { res ->
                                                        if (res.isNewUser && onNewUserAuthenticated != null) {
                                                            onNewUserAuthenticated()
                                                        } else {
                                                            onAuthenticated()
                                                        }
                                                    }
                                                    .onFailure {
                                                        error = it.message ?: "ورود با گوگل ناموفق بود."
                                                    }
                                            }
                                            is GoogleSignInResult.Cancelled -> Unit
                                            is GoogleSignInResult.Error -> error = gRes.message
                                        }
                                        loading = false
                                    }
                                },
                                enabled = !loading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                shape = CircleShape,
                                elevation = ButtonDefaults.buttonElevation(
                                    defaultElevation = 4.dp,
                                    pressedElevation = 1.dp,
                                ),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF1F1F1F),
                                    disabledContainerColor = Color.White.copy(alpha = 0.65f),
                                    disabledContentColor = Color(0xFF1F1F1F).copy(alpha = 0.6f),
                                ),
                            ) {
                                if (loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color(0xFF1F1F1F),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.ic_google_logo),
                                            contentDescription = null,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Text(
                                            text = "ورود با حساب گوگل",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color(0xFF1F1F1F),
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            error?.let { err ->
                                Text(
                                    err,
                                    color = DangerCoral,
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            /* Phone OTP login temporarily commented out so users sign in with Google only.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                HorizontalDivider(modifier = Modifier.weight(1f), color = colorScheme.outlineVariant)
                                Text(
                                    text = "یا",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                                HorizontalDivider(modifier = Modifier.weight(1f), color = colorScheme.outlineVariant)
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(
                                    value = phone,
                                    onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(13) },
                                    placeholder = { Text("0912 345 6789") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.PhoneAndroid,
                                            contentDescription = null,
                                            tint = colorScheme.primary,
                                        )
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = museTextFieldColors(),
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    error = null
                                    loading = true
                                    scope.launch {
                                        authRepository.requestOtp(phone)
                                            .onSuccess { res ->
                                                requestId = res.requestId
                                                otpCode = ""
                                                resendCountdown = res.resendAfter.toInt().coerceIn(30, 120)
                                                step = AuthStep.OTP
                                            }
                                            .onFailure { error = it.message ?: "ارسال کد تأیید ناموفق بود." }
                                        loading = false
                                    }
                                },
                                enabled = phone.length >= 10 && !loading,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary,
                                    disabledContainerColor = colorScheme.primary.copy(alpha = 0.25f),
                                    disabledContentColor = colorScheme.onSurfaceVariant,
                                ),
                            ) {
                                if (loading) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colorScheme.onPrimary, strokeWidth = 2.dp)
                                } else {
                                    Text("دریافت کد تأیید", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            */
                            if (onContinueAsGuest != null) {
                                TextButton(
                                    onClick = onContinueAsGuest,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) {
                                    Text(
                                        text = "ادامه به عنوان مهمان",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        AuthStep.OTP -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("کد تأیید", style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    "کد ۶ رقمی ارسال‌شده به $phone را وارد کن.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }

                            // 6 individual LTR OTP digit boxes
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                BasicTextField(
                                    value = otpCode,
                                    onValueChange = { raw ->
                                        val digits = raw.filter(Char::isDigit).take(6)
                                        otpCode = digits
                                        if (digits.length == 6) submitOtp()
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    cursorBrush = SolidColor(colorScheme.primary),
                                    decorationBox = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                        ) {
                                            repeat(6) { index ->
                                                val char = otpCode.getOrNull(index)?.toString() ?: ""
                                                val isFocused = otpCode.length == index
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(54.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(colorScheme.surfaceContainerHigh)
                                                        .border(
                                                            width = if (isFocused || char.isNotEmpty()) 1.5.dp else 1.dp,
                                                            color = when {
                                                                isFocused -> colorScheme.primary
                                                                char.isNotEmpty() -> colorScheme.primary.copy(alpha = 0.55f)
                                                                else -> colorScheme.outlineVariant
                                                            },
                                                            shape = RoundedCornerShape(14.dp),
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = char,
                                                        style = MaterialTheme.typography.titleLarge,
                                                        color = colorScheme.onSurface,
                                                        textAlign = TextAlign.Center,
                                                    )
                                                }
                                            }
                                        }
                                    },
                                )
                            }

                            error?.let { err ->
                                Text(err, color = DangerCoral, style = MaterialTheme.typography.bodySmall)
                            }
                            Button(
                                onClick = { submitOtp() },
                                enabled = otpCode.length == 6 && !loading,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary,
                                    disabledContainerColor = colorScheme.primary.copy(alpha = 0.25f),
                                    disabledContentColor = colorScheme.onSurfaceVariant,
                                ),
                            ) {
                                if (loading) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colorScheme.onPrimary, strokeWidth = 2.dp)
                                } else {
                                    Text("تأیید و ورود", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(onClick = { step = AuthStep.PHONE; error = null }) {
                                    Text("تغییر شماره", color = colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(
                                    enabled = resendCountdown == 0,
                                    onClick = {
                                        scope.launch {
                                            authRepository.resendOtp(requestId).onSuccess { res ->
                                                resendCountdown = res.resendAfter.toInt().coerceIn(30, 120)
                                            }
                                        }
                                    },
                                ) {
                                    Text(
                                        text = if (resendCountdown > 0) "ارسال مجدد ($resendCountdown)" else "ارسال مجدد",
                                        color = if (resendCountdown > 0) colorScheme.onSurfaceVariant else colorScheme.primary,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }

                        AuthStep.PROFILE -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("ساخت پروفایل", style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    "اسمت رو بزن و یه آواتار قشنگ انتخاب کن.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                            NamedAvatarPicker(
                                selectedUrl = selectedAvatarUrl,
                                onSelect = { selectedAvatarUrl = it },
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it.take(30) },
                                    placeholder = { Text("your_name") },
                                    prefix = { Text("@", color = colorScheme.onSurfaceVariant) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = museTextFieldColors(),
                                )
                            }
                            error?.let { err ->
                                Text(err, color = DangerCoral, style = MaterialTheme.typography.bodySmall)
                            }
                            Button(
                                onClick = {
                                    error = null
                                    loading = true
                                    scope.launch {
                                        authRepository.completeProfile(completionToken, username, selectedAvatarUrl)
                                            .onSuccess { (onNewUserAuthenticated ?: onAuthenticated)() }
                                            .onFailure { error = it.message ?: "ثبت پروفایل ناموفق بود." }
                                        loading = false
                                    }
                                },
                                enabled = username.trim().length >= 3 && !loading,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary, contentColor = colorScheme.onPrimary),
                            ) {
                                if (loading) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colorScheme.onPrimary, strokeWidth = 2.dp)
                                } else {
                                    Text("شروع شنیدن", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NamedAvatarPicker(
    selectedUrl: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("آواتار خودت را انتخاب کن", style = MaterialTheme.typography.labelLarge, color = colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PRESET_AVATARS.forEach { avatar ->
                val isSelected = avatarUrlsMatch(selectedUrl, avatar.serverUrl)
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onSelect(avatar.serverUrl) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        Image(
                            painter = painterResource(id = avatar.drawableRes),
                            contentDescription = avatar.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) Color(avatar.accentHex) else colorScheme.outlineVariant,
                                    shape = CircleShape,
                                ),
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = colorScheme.onPrimary, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = avatar.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun museTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = MaterialTheme.colorScheme.primary,
)
