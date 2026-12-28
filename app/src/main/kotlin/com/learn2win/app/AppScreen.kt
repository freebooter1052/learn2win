package com.learn2win.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val tabs = listOf(Triple(Screen.Home, "Practise", R.drawable.ic_practise), Triple(Screen.Topics, "Topics", R.drawable.ic_topics), Triple(Screen.Results, "Progress", R.drawable.ic_progress))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(model: AppViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val screen = state.screen
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it); model.dismissMessage() } }
    val up: Screen = if (screen is Screen.Topic) Screen.Topics else Screen.Home
    BackHandler(enabled = screen != Screen.Home && screen != Screen.Practice) { model.open(up) }

    Scaffold(
        topBar = {
            if (screen is Screen.Topic || screen == Screen.Add || screen == Screen.Settings) TopAppBar(
                title = { Text(when (screen) { Screen.Add -> "Add your material"; Screen.Settings -> "Settings"; else -> "" }) },
                navigationIcon = { TextButton(onClick = { model.open(up) }) { Text("Back") } },
            )
        },
        bottomBar = {
            Column {
                state.busy?.let { Working(it) }
                if (tabs.any { it.first == screen }) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    tabs.forEach { (to, label, icon) ->
                        NavigationBarItem(selected = screen == to, onClick = { model.open(to) }, icon = { Icon(painterResource(icon), null) }, label = { Text(label) })
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            when (screen) {
                Screen.Home -> HomeScreen(state, model)
                Screen.Topics -> TopicsScreen(state, model)
                Screen.Results -> ResultsScreen(state)
                is Screen.Topic -> state.library[screen.id]?.let { TopicScreen(it, state, model) }
                Screen.Practice -> state.session?.let { key(it.problem) { PracticeScreen(it, state, model) } }
                Screen.Add -> AddScreen(state, model)
                Screen.Settings -> SettingsScreen(state, model)
            }
        }
    }
}

@Composable
private fun Working(what: String) = Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
    Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Column {
            Text(what, style = MaterialTheme.typography.bodyMedium)
            Text("This can take a few minutes. Keep the app open. You can practise meanwhile.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A scrolling page with a comfortable reading width on tablets. */
@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp, 20.dp, 20.dp, 32.dp),
    Arrangement.spacedBy(16.dp), content = content,
)
