package ru.vova.tender

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TenderApp() }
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
    MaterialTheme(colorScheme = darkColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF66B5FF))) {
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
                        LazyColumn { items(directions) { d ->
                            ListItem(headlineContent = { Text(d) }, trailingContent = { TextButton(onClick = { directions.remove(d) }) { Text("Удалить") } })
                        } }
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
