package com.nuvio.app.features.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.auth.AuthRepository
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.nexos_auth_logo
import org.jetbrains.compose.resources.painterResource

private val NexosRed = Color(0xFFFF2D3F)
private val NexosBlue = Color(0xFF2D6BFF)
private val NexosBg = Color(0xFF05060B)
private val NexosCard = Color(0xFF0E1018)
private val NexosFieldBorder = Color(0xFF2A2F42)
private val NexosTextDim = Color(0xFF9AA0B5)
private val NexosGradient = Brush.horizontalGradient(listOf(NexosBlue, NexosRed))

private enum class AuthMode { Login, SignUp, Forgot }

private fun isValidEmail(value: String): Boolean =
    Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$").matches(value.trim())

@Composable
fun NexosAuthScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(AuthMode.Login) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    fun switchMode(target: AuthMode) {
        mode = target
        error = null
        info = null
        password = ""
        confirm = ""
    }

    fun submit() {
        error = null
        info = null
        val mail = email.trim()
        when (mode) {
            AuthMode.Login -> {
                if (!isValidEmail(mail)) { error = "Digite um e-mail válido."; return }
                if (password.isEmpty()) { error = "Digite sua senha."; return }
                loading = true
                scope.launch {
                    AuthRepository.signInWithEmail(mail, password)
                        .onFailure { error = AuthRepository.friendlyError(it) }
                    loading = false
                }
            }
            AuthMode.SignUp -> {
                if (name.trim().length < 2) { error = "Digite seu nome."; return }
                if (!isValidEmail(mail)) { error = "Digite um e-mail válido."; return }
                if (password.length < 6) { error = "A senha precisa ter pelo menos 6 caracteres."; return }
                if (password != confirm) { error = "As senhas não são iguais."; return }
                loading = true
                scope.launch {
                    AuthRepository.signUpWithProfile(name.trim(), mail, password)
                        .onSuccess { needsConfirmation ->
                            if (needsConfirmation) {
                                info = "Conta criada! Enviamos um link de confirmação para $mail. Abra o e-mail e depois entre."
                                switchMode(AuthMode.Login)
                                info = "Conta criada! Enviamos um link de confirmação para $mail. Abra o e-mail e depois entre."
                            }
                        }
                        .onFailure { error = AuthRepository.friendlyError(it) }
                    loading = false
                }
            }
            AuthMode.Forgot -> {
                if (!isValidEmail(mail)) { error = "Digite um e-mail válido."; return }
                loading = true
                scope.launch {
                    AuthRepository.resetPasswordForEmail(mail)
                        .onSuccess { info = "Pronto! Se existir uma conta com $mail, enviamos o link para redefinir a senha." }
                        .onFailure { error = AuthRepository.friendlyError(it) }
                    loading = false
                }
            }
        }
    }

    fun google() {
        error = null
        info = null
        loading = true
        scope.launch {
            AuthRepository.signInWithGoogle().onFailure { error = AuthRepository.friendlyError(it) }
            loading = false
        }
    }

    val glow = rememberInfiniteTransition(label = "glow")
    val glowAlpha by glow.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(3200), RepeatMode.Reverse),
        label = "glowAlpha",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NexosBg)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(NexosBlue.copy(alpha = 0.22f * glowAlpha), Color.Transparent),
                        center = Offset(0f, 0f),
                        radius = size.maxDimension * 0.7f,
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(NexosRed.copy(alpha = 0.22f * glowAlpha), Color.Transparent),
                        center = Offset(size.width, size.height),
                        radius = size.maxDimension * 0.7f,
                    ),
                )
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 460.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))
            Image(
                painter = painterResource(Res.drawable.nexos_auth_logo),
                contentDescription = "NEXOS STREM",
                modifier = Modifier.size(150.dp),
            )
            Text(
                text = "NEXOS STREM",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp,
            )
            Spacer(Modifier.height(18.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(NexosCard)
                    .border(1.dp, Brush.horizontalGradient(listOf(NexosBlue.copy(0.6f), NexosRed.copy(0.6f))), RoundedCornerShape(24.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { (fadeIn(tween(220)) + slideInVertically { it / 12 }) togetherWith fadeOut(tween(120)) },
                    label = "authMode",
                ) { current ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = when (current) {
                                AuthMode.Login -> "Entrar"
                                AuthMode.SignUp -> "Criar minha conta"
                                AuthMode.Forgot -> "Recuperar senha"
                            },
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (current == AuthMode.Forgot) {
                            Text(
                                "Digite seu e-mail e enviaremos um link para você criar uma nova senha.",
                                color = NexosTextDim,
                                fontSize = 14.sp,
                            )
                        }
                        if (current == AuthMode.SignUp) {
                            AuthField(name, { name = it; error = null }, "Nome", Icons.Filled.Person, enabled = !loading)
                        }
                        AuthField(
                            email, { email = it; error = null }, "E-mail", Icons.Filled.Email,
                            keyboardType = KeyboardType.Email, enabled = !loading,
                        )
                        if (current != AuthMode.Forgot) {
                            AuthField(
                                password, { password = it; error = null }, "Senha", Icons.Filled.Lock,
                                keyboardType = KeyboardType.Password, isPassword = true,
                                passwordVisible = showPassword, onToggleVisible = { showPassword = !showPassword },
                                enabled = !loading,
                            )
                        }
                        if (current == AuthMode.SignUp) {
                            AuthField(
                                confirm, { confirm = it; error = null }, "Confirmar senha", Icons.Filled.Lock,
                                keyboardType = KeyboardType.Password, isPassword = true,
                                passwordVisible = showPassword, onToggleVisible = { showPassword = !showPassword },
                                enabled = !loading,
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = error != null, enter = fadeIn(), exit = fadeOut()) {
                    Text(error.orEmpty(), color = Color(0xFFFF6B77), fontSize = 14.sp)
                }
                AnimatedVisibility(visible = info != null, enter = fadeIn(), exit = fadeOut()) {
                    Text(info.orEmpty(), color = Color(0xFF6FE3A0), fontSize = 14.sp)
                }

                if (mode == AuthMode.Login) {
                    Text(
                        "Esqueceu sua senha?",
                        color = Color(0xFF7FA6FF),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .align(Alignment.End)
                            .clickable(enabled = !loading) { switchMode(AuthMode.Forgot) },
                    )
                }

                GradientButton(
                    text = when (mode) {
                        AuthMode.Login -> "Entrar"
                        AuthMode.SignUp -> "Criar conta"
                        AuthMode.Forgot -> "Enviar link"
                    },
                    loading = loading,
                    onClick = ::submit,
                )

                if (mode != AuthMode.Forgot) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f).height(1.dp).background(NexosFieldBorder))
                        Text("ou", color = NexosTextDim, fontSize = 13.sp)
                        Box(Modifier.weight(1f).height(1.dp).background(NexosFieldBorder))
                    }
                    GoogleButton(enabled = !loading, onClick = ::google)
                }

                Text(
                    text = when (mode) {
                        AuthMode.Login -> "Não tem conta? Criar minha conta"
                        AuthMode.SignUp -> "Já tem conta? Entrar"
                        AuthMode.Forgot -> "Voltar para o login"
                    },
                    color = Color(0xFF7FA6FF),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !loading) {
                            switchMode(if (mode == AuthMode.Login) AuthMode.SignUp else AuthMode.Login)
                        }
                        .padding(vertical = 6.dp),
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                "Continuar sem conta",
                color = NexosTextDim,
                fontSize = 13.sp,
                modifier = Modifier
                    .clickable(enabled = !loading) { AuthRepository.signInAnonymously() }
                    .padding(8.dp),
            )
        }
    }
}

/** Tela mostrada depois que o usuário abre o link de recuperação de senha. */
@Composable
fun NexosResetPasswordScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var visible by rememberSaveable { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier.fillMaxSize().background(NexosBg),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(20.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(NexosCard)
                .border(1.dp, Brush.horizontalGradient(listOf(NexosBlue.copy(0.6f), NexosRed.copy(0.6f))), RoundedCornerShape(24.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(Res.drawable.nexos_auth_logo),
                contentDescription = "NEXOS STREM",
                modifier = Modifier.size(110.dp).align(Alignment.CenterHorizontally),
            )
            Text("Criar nova senha", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            AuthField(
                password, { password = it; error = null }, "Nova senha", Icons.Filled.Lock,
                keyboardType = KeyboardType.Password, isPassword = true,
                passwordVisible = visible, onToggleVisible = { visible = !visible }, enabled = !loading,
            )
            AuthField(
                confirm, { confirm = it; error = null }, "Confirmar nova senha", Icons.Filled.Lock,
                keyboardType = KeyboardType.Password, isPassword = true,
                passwordVisible = visible, onToggleVisible = { visible = !visible }, enabled = !loading,
            )
            error?.let { Text(it, color = Color(0xFFFF6B77), fontSize = 14.sp) }
            GradientButton(text = "Salvar nova senha", loading = loading) {
                when {
                    password.length < 6 -> error = "A senha precisa ter pelo menos 6 caracteres."
                    password != confirm -> error = "As senhas não são iguais."
                    else -> {
                        loading = true
                        scope.launch {
                            AuthRepository.updatePassword(password)
                                .onFailure { error = AuthRepository.friendlyError(it) }
                            loading = false
                        }
                    }
                }
            }
            Text(
                "Cancelar",
                color = NexosTextDim,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(enabled = !loading) { AuthRepository.cancelRecovery() }.padding(8.dp),
            )
        }
    }
}

@Composable
private fun AuthField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onToggleVisible: () -> Unit = {},
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = NexosTextDim) },
        trailingIcon = if (isPassword) {
            {
                IconButton(onClick = onToggleVisible) {
                    Icon(
                        if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (passwordVisible) "Ocultar senha" else "Mostrar senha",
                        tint = NexosTextDim,
                    )
                }
            }
        } else null,
        singleLine = true,
        enabled = enabled,
        visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = NexosBlue,
            unfocusedBorderColor = NexosFieldBorder,
            focusedLabelColor = NexosBlue,
            unfocusedLabelColor = NexosTextDim,
            cursorColor = NexosRed,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun GradientButton(text: String, loading: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(NexosGradient)
            .alpha(if (loading) 0.75f else 1f)
            .clickable(enabled = !loading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
        } else {
            Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun GoogleButton(enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(26.dp).clip(CircleShape).background(Color(0xFFF1F3F4)),
            contentAlignment = Alignment.Center,
        ) {
            Text("G", color = Color(0xFF4285F4), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.size(10.dp))
        Text("Continuar com Google", color = Color(0xFF1F1F1F), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}
