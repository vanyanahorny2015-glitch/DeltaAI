package com.deltaai

import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.deltaai.data.LocalAuth
import com.deltaai.ui.AuthScreen
import com.deltaai.ui.ChatScreen
import com.deltaai.ui.ChatViewModel
import com.deltaai.ui.DefaultThemeColor
import com.deltaai.ui.DeltaTheme
import com.deltaai.ui.DrawerContent
import com.deltaai.ui.SplashScreen
import com.deltaai.ui.Weather
import com.deltaai.ui.WeatherState
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Тёмные системные панели: светлые значки на прозрачном фоне
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { DeltaApp() }
    }
}

@Composable
fun DeltaApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("deltaai", Context.MODE_PRIVATE) }
    var themeArgb by remember { mutableStateOf(prefs.getInt("theme", DefaultThemeColor.toArgb())) }
    // восстанавливаем выбранный эффект фона
    remember {
        WeatherState.current.value =
            Weather.entries.firstOrNull { it.name == prefs.getString("weather", null) } ?: Weather.NONE
    }
    var splashDone by rememberSaveable { mutableStateOf(false) }
    val seed = Color(themeArgb)

    DeltaTheme(seed) {
        val auth = remember { LocalAuth(context.applicationContext) }
        var user by remember { mutableStateOf(auth.currentUser()) }
        val screen = when {
            !splashDone -> "splash"
            user == null -> "auth"
            else -> "chat"
        }
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                (fadeIn(tween(600)) + scaleIn(tween(600), initialScale = 0.92f)) togetherWith
                    (fadeOut(tween(350)) + scaleOut(tween(350), targetScale = 1.08f))
            },
            label = "screen",
        ) { target ->
            when (target) {
                "splash" -> SplashScreen(onFinish = { splashDone = true })
                "auth" -> AuthScreen(auth, onDone = { user = auth.currentUser() })
                else -> {
                    // при выходе имя запоминаем, чтобы экран чата доиграл анимацию
                    val name = remember { user.orEmpty() }
                    MainScreen(
                        userName = name,
                        themeColor = seed,
                        onTheme = {
                            themeArgb = it.toArgb()
                            prefs.edit().putInt("theme", themeArgb).apply()
                        },
                        onLogout = {
                            auth.logout()
                            user = null
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun MainScreen(userName: String, themeColor: Color, onTheme: (Color) -> Unit, onLogout: () -> Unit) {
    val app = LocalContext.current.applicationContext as Application
    val vm: ChatViewModel = viewModel(
        key = userName.lowercase(),
        factory = viewModelFactory { initializer { ChatViewModel(app, userName) } },
    )
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    BackHandler(enabled = drawer.isOpen) {
        scope.launch { drawer.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            DrawerContent(
                vm = vm,
                themeColor = themeColor,
                onTheme = onTheme,
                onPicked = { scope.launch { drawer.close() } },
                onLogout = onLogout,
            )
        },
    ) {
        ChatScreen(vm = vm, onMenu = { scope.launch { drawer.open() } })
    }
}
