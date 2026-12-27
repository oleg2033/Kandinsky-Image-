package ru.kandinsky.generator.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.kandinsky.generator.ui.screens.AdvancedScreen
import ru.kandinsky.generator.ui.screens.EditScreen
import ru.kandinsky.generator.ui.screens.HistoryScreen
import ru.kandinsky.generator.ui.screens.InstructionScreen
import ru.kandinsky.generator.ui.screens.SettingsScreen
import ru.kandinsky.generator.ui.screens.SimpleScreen
import ru.kandinsky.generator.ui.screens.UpscaleScreen
import ru.kandinsky.generator.util.shareImages

private enum class Screen { MAIN, INSTRUCTION, HISTORY }

private data class Tab(val title: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("Простой", Icons.Default.Create),
    Tab("Расширенный", Icons.Default.Star),
    Tab("Редактирование", Icons.Default.Edit),
    Tab("Upscale", Icons.Default.Add),
    Tab("Настройки", Icons.Default.Settings)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot() {
    val viewModel: MainViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }

    // 401 или отсутствие токена -> страница инструкции по получению токена.
    LaunchedEffect(state.errorNeedsAuth) {
        if (state.errorNeedsAuth) {
            screen = Screen.INSTRUCTION
            selectedTab = TABS.lastIndex
            viewModel.consumeAuthError()
            viewModel.clearError()
        }
    }

    BackHandler(enabled = screen != Screen.MAIN) {
        screen = Screen.MAIN
    }

    val share: (List<String>) -> Unit = { paths ->
        runCatching { shareImages(context, paths) }
    }

    val title = when (screen) {
        Screen.MAIN -> TABS[selectedTab].title
        Screen.INSTRUCTION -> "Инструкция по получению API"
        Screen.HISTORY -> "История"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (screen != Screen.MAIN) {
                        IconButton(onClick = { screen = Screen.MAIN }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                        }
                    }
                },
                actions = {
                    if (screen == Screen.MAIN) {
                        IconButton(onClick = { screen = Screen.HISTORY }) {
                            Icon(Icons.Default.List, contentDescription = "История")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            if (screen == Screen.MAIN) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    TABS.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = { Icon(tab.icon, contentDescription = tab.title) },
                            label = {
                                Text(
                                    text = tab.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (screen) {
                Screen.INSTRUCTION -> InstructionScreen(
                    onOpenSettings = {
                        screen = Screen.MAIN
                        selectedTab = TABS.lastIndex
                    }
                )

                Screen.HISTORY -> HistoryScreen(
                    viewModel = viewModel,
                    onShare = share
                )

                Screen.MAIN -> when (selectedTab) {
                    0 -> SimpleScreen(state, viewModel, share)
                    1 -> AdvancedScreen(state, viewModel, share)
                    2 -> EditScreen(state, viewModel, share)
                    3 -> UpscaleScreen(state, viewModel, share)
                    else -> SettingsScreen(
                        state = state,
                        viewModel = viewModel,
                        onOpenInstruction = { screen = Screen.INSTRUCTION },
                        onOpenHistory = { screen = Screen.HISTORY }
                    )
                }
            }
        }
    }
}
