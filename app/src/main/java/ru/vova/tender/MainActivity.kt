package ru.vova.tender

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var showSplash by remember { mutableStateOf(true) }
            Box(Modifier.fillMaxSize()) {
                TenderApp()
                if (showSplash) SplashScreen(onFinished = { showSplash = false })
            }
        }
    }
}

@Composable
private fun SplashScreen(onFinished: () -> Unit) {
    LaunchedEffect(Unit) { delay(2000); onFinished() }
    val scale by animateFloatAsState(1f, animationSpec = tween(650), label = "logo-scale")
    val transition = rememberInfiniteTransition(label = "orbit")
    val rotation by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "orbit-rotation"
    )
    Box(Modifier.fillMaxSize().background(Color(0xFFF7FAFF)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(208.dp).graphicsLayer { scaleX = scale; scaleY = scale }, contentAlignment = Alignment.Center) {
                Text("V", color = Color(0xFF123D91), fontSize = 148.sp, fontWeight = FontWeight.Black)
                Box(Modifier.fillMaxWidth().height(8.dp).rotate(-24f).background(Color(0xFF20A7F5), CircleShape))
                Box(
                    Modifier.size(76.dp).align(Alignment.BottomEnd).rotate(rotation)
                        .border(7.dp, Color(0xFF123D91), CircleShape).background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("✓", color = Color(0xFF1689E8), fontSize = 42.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("VOVA", color = Color(0xFF10264D), fontSize = 29.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(6.dp))
                Text("TENDER", color = Color(0xFF1678DA), fontSize = 29.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(8.dp))
            Text("МОНИТОРИНГ  •  АНАЛИТИКА  •  ЗАЩИТА", color = Color(0xFF54708F), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TenderApp() {
    var tab by remember { mutableStateOf("Мониторинг") }
    var query by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var newDirection by remember { mutableStateOf("") }
    val directions = remember { mutableStateListOf("Охранные услуги", "Уборка помещений") }
    MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF1769D2), background = Color(0xFFF7FAFF), surface = Color.White)) {
        Scaffold(topBar = { TopAppBar(title = { Text("VOVA TENDER") }) }) { pad ->
            Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Мониторинг закупок • 44-ФЗ / 223-ФЗ", style = MaterialTheme.typography.titleMedium)
                ScrollableTabRow(selectedTabIndex = listOf("Мониторинг","Направления","Жалобщик","Документы").indexOf(tab)) {
                    listOf("Мониторинг","Направления","Жалобщик","Документы").forEach { t -> Tab(selected = tab == t, onClick = { tab = t }, text = { Text(t) }) }
                }
                when (tab) {
                    "Мониторинг" -> {
                        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Поиск закупок") })
                        Text("Ваши направления", style = MaterialTheme.typography.titleMedium)
                        directions.forEach { ElevatedCard(Modifier.fillMaxWidth()) { Text(it, Modifier.padding(16.dp)) } }
                        Text("Пока это демонстрационный интерфейс. Подключение источников закупок будет следующим этапом.", style = MaterialTheme.typography.bodySmall)
                    }
                    "Направления" -> {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Направления мониторинга", style = MaterialTheme.typography.titleMedium)
                            Button(onClick = { showAdd = true }) { Text("Добавить") }
                        }
                        LazyColumn { items(directions) { d -> ListItem(headlineContent = { Text(d) }, trailingContent = { TextButton(onClick = { directions.remove(d) }) { Text("Удалить") } }) } }
                    }
                    "Жалобщик" -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("ИИ-эксперт по закупкам", style = MaterialTheme.typography.titleMedium)
                        Text("Проверка документации, требований, протоколов и действий комиссии по 44-ФЗ и 223-ФЗ.")
                        Text("Подготовка проекта жалобы с нормами права и доказательствами. Все выводы требуют проверки специалистом.")
                        Button(onClick = {}) { Text("Начать анализ — скоро") }
                    }
                    else -> Text("Документы закупки, протоколы и подготовленные проекты документов появятся после подключения сервера.")
                }
            }
        }
        if (showAdd) AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Новое направление") },
            text = { OutlinedTextField(newDirection, { newDirection = it }, label = { Text("Название") }) },
            confirmButton = { TextButton(onClick = { if (newDirection.isNotBlank()) directions.add(newDirection.trim()); newDirection = ""; showAdd = false }) { Text("Добавить") } },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Отмена") } }
        )
    }
}
