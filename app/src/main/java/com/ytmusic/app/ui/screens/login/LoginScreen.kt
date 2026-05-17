package com.ytmusic.app.ui.screens.login

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ytmusic.app.ui.theme.YTMusicBackground
import com.ytmusic.app.ui.theme.YTMusicCard
import com.ytmusic.app.ui.theme.YTMusicDivider
import com.ytmusic.app.ui.theme.YTMusicOnSurface
import com.ytmusic.app.ui.theme.YTMusicOnSurfaceVariant
import com.ytmusic.app.ui.theme.YTMusicRed
import org.koin.androidx.compose.koinViewModel

@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onSignedIn: () -> Unit = onBack,
    viewModel: LoginViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (uiState.showWebLogin) {
        WebLoginScreen(
            onBack = { viewModel.showWebLogin(false) },
            onCookiesCaptured = { viewModel.saveCapturedCookies(it) }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(YTMusicBackground)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, "Volver", tint = YTMusicOnSurface)
            }
            Text(
                "Cuenta",
                style = MaterialTheme.typography.titleLarge,
                color = YTMusicOnSurface,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(if (uiState.isLoggedIn) Color(0xFF1DB954) else YTMusicRed),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (uiState.isLoggedIn) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = if (uiState.isLoggedIn) "Sesion conectada" else "Conecta YouTube Music",
                style = MaterialTheme.typography.headlineSmall,
                color = YTMusicOnSurface,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "La app usara tu sesion guardada para feed, recomendaciones y biblioteca cuando YouTube Music lo permita.",
                style = MaterialTheme.typography.bodyMedium,
                color = YTMusicOnSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                onClick = { viewModel.showWebLogin(true) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = YTMusicRed),
                shape = RoundedCornerShape(28.dp)
            ) {
                Icon(Icons.Rounded.Login, null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text("Iniciar con Google web", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = uiState.cookieText,
                onValueChange = { viewModel.setCookieText(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp),
                placeholder = { Text("Pegar Cookie header de music.youtube.com") },
                minLines = 4,
                maxLines = 5,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = YTMusicRed,
                    unfocusedBorderColor = YTMusicDivider,
                    focusedTextColor = YTMusicOnSurface,
                    unfocusedTextColor = YTMusicOnSurface,
                    cursorColor = YTMusicRed,
                    focusedContainerColor = YTMusicCard,
                    unfocusedContainerColor = YTMusicCard
                ),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { viewModel.saveTypedCookies() },
                enabled = uiState.cookieText.isNotBlank() && !uiState.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = YTMusicCard),
                shape = RoundedCornerShape(25.dp)
            ) {
                if (uiState.isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Cookie, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Guardar sesion")
                }
            }

            if (uiState.message != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    uiState.message ?: "",
                    color = if (uiState.isLoggedIn) Color(0xFF1DB954) else YTMusicOnSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { viewModel.clearSession() },
                    enabled = uiState.isLoggedIn,
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Text("Cerrar sesion")
                }
                Button(
                    onClick = onSignedIn,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = YTMusicRed)
                ) {
                    Text("Listo")
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebLoginScreen(
    onBack: () -> Unit,
    onCookiesCaptured: (String?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(YTMusicBackground)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, "Volver", tint = YTMusicOnSurface)
            }
            Text(
                "Login Google",
                style = MaterialTheme.typography.titleLarge,
                color = YTMusicOnSurface,
                fontWeight = FontWeight.Bold
            )
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                CookieManager.getInstance().setAcceptCookie(true)
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            val manager = CookieManager.getInstance()
                            val musicCookies = manager.getCookie("https://music.youtube.com")
                            val youtubeCookies = manager.getCookie("https://www.youtube.com")
                            onCookiesCaptured(
                                listOfNotNull(musicCookies, youtubeCookies)
                                    .joinToString("; ")
                                    .takeIf { it.isNotBlank() }
                            )
                        }
                    }
                    loadUrl("https://music.youtube.com/")
                }
            }
        )
    }
}
