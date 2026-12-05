package com.wayfare.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.wayfare.app.AppContainer
import com.wayfare.app.R
import com.wayfare.app.feature.AuthUiState
import com.wayfare.app.feature.AuthViewModel
import io.github.jan.supabase.compose.auth.composable.GoogleDialogType
import io.github.jan.supabase.compose.auth.composable.rememberSignInWithGoogle
import io.github.jan.supabase.compose.auth.composeAuth

private enum class AuthMode { SignIn, SignUp, Reset }

@Composable
fun AuthScreen(state: AuthUiState, viewModel: AuthViewModel, container: AppContainer) {
    var mode by rememberSaveable { mutableStateOf(AuthMode.SignIn) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var fieldErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    // Credential Manager where the device supports it. ComposeAuth runs `fallback` when it
    // does not; onGoogleResult sends a device that tries and fails down the same path.
    val googleSignIn = container.supabase.composeAuth.rememberSignInWithGoogle(
        onResult = viewModel::onGoogleResult,
        type = GoogleDialogType.BOTTOM_SHEET,
        fallback = { viewModel.signInWithGoogleInBrowser() },
    )

    fun switchTo(next: AuthMode) {
        mode = next
        fieldErrors = emptyMap()
        viewModel.clearNotice()
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Image(
            painter = painterResource(R.drawable.login_background),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        val surface = MaterialTheme.colorScheme.surface
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to surface.copy(alpha = 0.0f),
                    0.3f to surface.copy(alpha = 0.45f),
                    0.55f to surface.copy(alpha = 0.85f),
                    1f to surface,
                ),
            ),
        )
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).imePadding()
                .padding(16.dp),
        ) {
            Brand(Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
            Spacer(Modifier.height(72.dp))
            Text(
                when (mode) {
                    AuthMode.SignIn -> "Go places.\nKeep count."
                    AuthMode.SignUp -> "Your next\nchapter."
                    AuthMode.Reset -> "A fresh\nstart."
                },
                Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.displayMediumEmphasized,
            )
            Text(
                when (mode) {
                    AuthMode.SignIn -> "A little ledger for your next big chapter."
                    AuthMode.SignUp -> "Create an account to keep every trip in one place."
                    AuthMode.Reset -> "We’ll email you a secure password reset link."
                },
                Modifier.padding(horizontal = 8.dp).padding(top = 12.dp, bottom = 24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )

            Surface(
                shape = MaterialTheme.shapes.extraLargeIncreased,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(20.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (mode == AuthMode.Reset) {
                        TextButton(onClick = { switchTo(AuthMode.SignIn) }, shapes = ButtonDefaults.shapes()) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, null)
                            Text("Back to sign in", Modifier.padding(start = 8.dp))
                        }
                    } else {
                        ModeSwitch(mode, ::switchTo)
                        GoogleButton(Modifier.fillMaxWidth(), busy = state.googleBusy) {
                            fieldErrors = emptyMap()
                            viewModel.onGoogleFlowStarted()
                            googleSignIn.startFlow()
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HorizontalDivider(Modifier.weight(1f))
                            Text(
                                "or", Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            HorizontalDivider(Modifier.weight(1f))
                        }
                    }

                    if (mode == AuthMode.SignUp) {
                        WayfareInput(
                            name, { name = it; fieldErrors = fieldErrors - "name" }, "Display name",
                            error = fieldErrors["name"], keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        )
                    }
                    WayfareInput(
                        email, { email = it; fieldErrors = fieldErrors - "email" }, "Email", error = fieldErrors["email"],
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = if (mode == AuthMode.Reset) ImeAction.Done else ImeAction.Next),
                    )
                    if (mode != AuthMode.Reset) {
                        WayfareInput(
                            password, { password = it; fieldErrors = fieldErrors - "password" }, "Password", error = fieldErrors["password"],
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        )
                    }

                    state.error?.let { Notice(it, error = true) }
                    state.message?.let { Notice(it) }

                    PrimaryButton(
                        text = when (mode) {
                            AuthMode.SignIn -> "Sign in"
                            AuthMode.SignUp -> "Create account"
                            AuthMode.Reset -> "Send reset link"
                        },
                        modifier = Modifier.fillMaxWidth(),
                        busy = state.busy,
                    ) {
                        fieldErrors = when {
                            !email.contains("@") -> mapOf("email" to "Enter a valid email address.")
                            mode == AuthMode.SignUp && name.isBlank() -> mapOf("name" to "Enter the name your travel companions will see.")
                            mode != AuthMode.Reset && password.length < 6 -> mapOf("password" to "Use a password of at least six characters.")
                            else -> emptyMap()
                        }
                        if (fieldErrors.isEmpty()) when (mode) {
                            AuthMode.SignIn -> viewModel.signIn(email, password)
                            AuthMode.SignUp -> viewModel.signUp(name, email, password)
                            AuthMode.Reset -> viewModel.requestReset(email)
                        }
                    }

                    if (mode == AuthMode.SignIn) {
                        TextButton(
                            onClick = { switchTo(AuthMode.Reset) },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Forgot your password?") }
                    }
                    if (state.message?.contains("confirm", ignoreCase = true) == true && email.isNotBlank()) {
                        TextButton(
                            enabled = !state.busy,
                            onClick = { viewModel.resendConfirmation(email) },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Resend confirmation") }
                    }
                }
            }
        }
    }
}

/** Sign in or create an account: two connected toggle buttons, one always chosen. */
@Composable
private fun ModeSwitch(mode: AuthMode, onChange: (AuthMode) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        listOf(AuthMode.SignIn to "Sign in", AuthMode.SignUp to "Create account").forEachIndexed { index, (value, label) ->
            ToggleButton(
                checked = mode == value,
                onCheckedChange = { onChange(value) },
                modifier = Modifier.weight(1f).semantics { role = Role.Tab },
                shapes = if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes()
                else ButtonGroupDefaults.connectedTrailingButtonShapes(),
            ) {
                Text(label, maxLines = 1)
            }
        }
    }
}

@Composable
fun RecoveryScreen(state: AuthUiState, viewModel: AuthViewModel) {
    var password by rememberSaveable { mutableStateOf("") }
    var confirmation by rememberSaveable { mutableStateOf("") }
    var fieldErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).imePadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        ShapedIcon(
            Icons.Outlined.Lock, MaterialShapes.Cookie9Sided, size = 72.dp, iconSize = 32.dp,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text("Choose a new password", Modifier.padding(top = 24.dp), style = MaterialTheme.typography.displaySmallEmphasized)
        Text(
            "Once saved, this password works on both Android and the web app.",
            Modifier.padding(top = 10.dp, bottom = 26.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            WayfareInput(
                password, { password = it; fieldErrors = fieldErrors - "password" }, "New password", error = fieldErrors["password"],
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            WayfareInput(
                confirmation, { confirmation = it; fieldErrors = fieldErrors - "confirmation" }, "Confirm password",
                error = fieldErrors["confirmation"], visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            state.error?.let { Notice(it, true) }
            PrimaryButton("Save password", Modifier.fillMaxWidth(), state.busy) {
                fieldErrors = when {
                    password.length < 6 -> mapOf("password" to "Use a password of at least six characters.")
                    password != confirmation -> mapOf("confirmation" to "Those passwords do not match.")
                    else -> emptyMap()
                }
                if (fieldErrors.isEmpty()) viewModel.updatePassword(password)
            }
            TextButton(
                onClick = viewModel::cancelRecovery,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("Cancel") }
        }
    }
}
